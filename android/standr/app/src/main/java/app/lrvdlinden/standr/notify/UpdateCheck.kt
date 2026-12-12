package app.lrvdlinden.standr.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrvdlinden.standr.BuildConfig
import app.lrvdlinden.standr.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Melding bij een nieuwe versie (zoals A-Alerts): Standr vraagt de centrale functie `lrbeheer` (actie
 * `standr_messages`) om berichten na het laatst geziene id. Zonder FCM: elke 6 uur en bij het openen van de app.
 * Er gaat alleen een willekeurig apparaatnummer mee, plus platform, versie en build.
 */
object UpdateCheck {
    const val CHANNEL = "nieuwe-versie"
    private const val WORK = "standr-update-check"
    private const val WORK_NOW = "standr-update-check-nu"
    private const val ENDPOINT = "https://vbhkewgyujzgbukkbtml.supabase.co/functions/v1/lrbeheer"
    private const val PREFS = "updates"

    /** Nieuwste update-bericht met een hogere build dan deze app (voor de banner op Overzicht). */
    data class Pending(val version: String, val build: Int, val url: String, val title: String)

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("enabled", true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("enabled", on).apply()
        schedule(context)
    }

    fun deviceId(context: Context): String {
        val p = prefs(context)
        return p.getString("device_id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("device_id", it).apply() }
    }

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Nieuwe versie", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Een melding als er een nieuwe versie van Standr klaarstaat"
            }
        )
    }

    /** Plant de controle elke 6 uur en doet er nu meteen één (of zet alles uit). */
    fun schedule(context: Context) {
        loadPending(context)
        val wm = WorkManager.getInstance(context)
        if (!enabled(context)) {
            wm.cancelUniqueWork(WORK); wm.cancelUniqueWork(WORK_NOW); return
        }
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS).setConstraints(net).build())
        wm.enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(net).build())
    }

    private fun loadPending(context: Context) {
        val p = prefs(context)
        val build = p.getInt("pending.build", 0)
        _pending.value = if (build > BuildConfig.VERSION_CODE) {
            Pending(p.getString("pending.version", "") ?: "", build, p.getString("pending.url", "") ?: "", p.getString("pending.title", "") ?: "")
        } else null
    }

    private data class Message(val id: Long, val kind: String, val title: String, val body: String, val url: String, val version: String, val build: Int)

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun fetch(context: Context, after: Long): Pair<List<Message>, Long>? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("action", "standr_messages")
            put("device_id", deviceId(context))
            put("platform", "android")
            put("app_version", BuildConfig.VERSION_NAME)
            put("build", BuildConfig.VERSION_CODE)
            put("after", after)
        }.toString()
        val c = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "Standr-Android/${BuildConfig.VERSION_NAME}")
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode !in 200..299) return@withContext null
            val o = json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }).jsonObject
            fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content ?: ""
            val list = (o["messages"]?.jsonArray ?: emptyList()).mapNotNull { e ->
                val m = e as? JsonObject ?: return@mapNotNull null
                val id = (m["id"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                Message(id, m.s("kind").ifBlank { "message" }, m.s("title"), m.s("body"), m.s("url"), m.s("version"),
                    (m["build"] as? JsonPrimitive)?.intOrNull ?: 0)
            }
            val latest = (o["latest"] as? JsonPrimitive)?.longOrNull ?: list.maxOfOrNull { it.id } ?: after
            list to latest
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /** Eén controle. De eerste keer worden oude berichten niet getoond, behalve een update die nieuwer is dan deze app. */
    suspend fun check(context: Context) {
        if (!enabled(context)) return
        val p = prefs(context)
        val first = !p.contains("after")
        val after = p.getLong("after", 0L)
        val (messages, latest) = fetch(context, after) ?: return
        val newestUpdate = messages.filter { it.kind == "update" && it.build > BuildConfig.VERSION_CODE }.maxByOrNull { it.build }
        if (newestUpdate != null) {
            p.edit().putInt("pending.build", newestUpdate.build).putString("pending.version", newestUpdate.version)
                .putString("pending.url", newestUpdate.url).putString("pending.title", newestUpdate.title).apply()
        }
        val toShow = if (first) listOfNotNull(newestUpdate) else messages.filter { it.kind != "update" || it.build > BuildConfig.VERSION_CODE }
        toShow.forEach { notify(context, it) }
        p.edit().putLong("after", maxOf(latest, after)).apply()
        loadPending(context)
    }

    private fun notify(context: Context, m: Message) {
        if (!Reminder.canNotify(context)) return
        val title = m.title.ifBlank { if (m.kind == "update") "Nieuwe versie van Standr" else "Standr" }
        val text = m.body.ifBlank { if (m.kind == "update") "Versie ${m.version} (${m.build}) staat klaar. Tik om te downloaden." else "" }
        val link = m.url.ifBlank { "https://standr.lrvdlinden.app/android/" }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(context, (m.id % Int.MAX_VALUE).toInt(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(2000 + (m.id % 100_000).toInt(), n)
        } catch (_: SecurityException) { }
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        UpdateCheck.check(applicationContext)
        return Result.success()
    }
}
