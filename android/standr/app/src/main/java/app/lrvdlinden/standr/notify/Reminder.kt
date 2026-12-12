package app.lrvdlinden.standr.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrvdlinden.standr.MainActivity
import app.lrvdlinden.standr.R
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.InputMode
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.ZONE
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.concurrent.TimeUnit

/**
 * Herinnering op de 1e van de maand: "Vul je meterstanden van november in". Gaat alles automatisch,
 * dan "Je overzicht van november staat klaar". Daarna plant hij zichzelf voor de volgende maand.
 */
object Reminder {
    const val CHANNEL = "maandelijks"
    private const val WORK = "standr-maandherinnering"

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Maandelijkse herinnering", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Op de 1e van de maand: meterstanden invullen of je maandoverzicht bekijken"
            }
        )
    }

    fun nextFire(hour: Int, now: ZonedDateTime = ZonedDateTime.now(ZONE)): ZonedDateTime {
        var candidate = now.withDayOfMonth(1).withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusMonths(1)
        return candidate
    }

    fun schedule(context: Context) {
        val data = StandrApp.store.data.value
        val wm = WorkManager.getInstance(context)
        if (!data.reminderEnabled || !data.onboarded) {
            wm.cancelUniqueWork(WORK); return
        }
        val delay = Duration.between(ZonedDateTime.now(ZONE), nextFire(data.reminderHour)).toMillis().coerceAtLeast(60_000)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context) {
        val data = StandrApp.store.data.value
        val active = data.activeUtilities
        if (active.isEmpty() || !canNotify(context)) return
        val previous = LocalDate.now(ZONE).minusMonths(1).month.getDisplayName(TextStyle.FULL, NL)
        val manual = active.filter { data.setup(it).mode != InputMode.AUTOMATISCH && !data.homeWizardFed(it) }
        val (title, text, link) = if (manual.isNotEmpty()) {
            Triple(
                "Vul je meterstanden van $previous in",
                manual.joinToString(", ") { it.shortTitle.lowercase(NL) }.replaceFirstChar { it.titlecase(NL) } + ": even de standen noteren.",
                "standr://invullen",
            )
        } else {
            Triple("Je overzicht van $previous staat klaar", "Bekijk wat stroom, gas, water en warmte je kostten.", "standr://overzicht")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(1001, n)
        } catch (_: SecurityException) { }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Reminder.show(applicationContext)
        Reminder.schedule(applicationContext)
        return Result.success()
    }
}
