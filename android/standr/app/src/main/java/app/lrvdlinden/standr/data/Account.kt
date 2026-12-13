package app.lrvdlinden.standr.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lrvdlinden.standr.BuildConfig
import app.lrvdlinden.standr.StandrApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Optioneel Standr-account met synchronisatie (contract: docs/account-sync.md).
 * Inloggen met e-mail en wachtwoord via Supabase Auth; gegevens via PostgREST. Zonder account werkt alles lokaal zoals altijd.
 */
object AccountConfig {
    const val URL = "https://njkdbcfiptrkgodvfgun.supabase.co"
    const val ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im5qa2RiY2ZpcHRya2dvZHZmZ3VuIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTcwNzcyOTQsImV4cCI6MjExMjY1MzI5NH0.C6UotF-Hz2d2q28jO9AFQt2NpSu5rYOb4tKVXyPS1Ts"
    const val CONFIRM_REDIRECT = "https://standr.lrvdlinden.app/account/bevestigen/"
    val available: Boolean get() = URL.startsWith("https://") && !ANON_KEY.startsWith("TODO")
}

class AccountException(message: String, val code: String? = null) : Exception(message)

data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val userId: String, val email: String)

/** Wat de gebruiker kiest bij het eerste inloggen als zowel het toestel als het account gegevens heeft. */
enum class FirstSyncChoice { MERGE, ACCOUNT, DEVICE }

object Account {
    private const val WORK = "standr.sync"
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var debounce: Job? = null
    @Volatile private var applyingRemote = false

    private lateinit var secure: SharedPreferences
    private lateinit var state: SharedPreferences
    private lateinit var appContext: Context

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session
    private val _lastSync = MutableStateFlow<Long?>(null)
    val lastSync: StateFlow<Long?> = _lastSync
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing
    /** true = toestel en account hebben allebei gegevens: de gebruiker moet kiezen. */
    private val _needsChoice = MutableStateFlow(false)
    val needsChoice: StateFlow<Boolean> = _needsChoice

    fun init(context: Context) {
        appContext = context.applicationContext
        secure = try {
            val key = MasterKey.Builder(appContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(appContext, "account_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        } catch (e: Exception) {
            appContext.getSharedPreferences("account_secure", Context.MODE_PRIVATE)
        }
        state = appContext.getSharedPreferences("account_sync", Context.MODE_PRIVATE)
        _session.value = readSession()
        _lastSync.value = state.getLong("lastSync", 0L).takeIf { it > 0 }
        _needsChoice.value = state.getBoolean("needsChoice", false)
        schedule()
    }

    /** Eenmalige vraag om een account te maken (bestaande gebruikers zien hem één keer). */
    val promptShown: Boolean get() = state.getBoolean("promptShown", false)
    fun markPromptShown() { state.edit().putBoolean("promptShown", true).apply() }

    // MARK: sessie

    private fun readSession(): Session? {
        val raw = secure.getString("standr.session", null) ?: return null
        return try {
            val o = json.parseToJsonElement(raw).jsonObject
            Session(o.s("access_token"), o.s("refresh_token"), o.l("expires_at"), o.s("user_id"), o.s("email"))
                .takeIf { it.refreshToken.isNotBlank() }
        } catch (_: Exception) { null }
    }

    private fun saveSession(s: Session?) {
        if (s == null) secure.edit().remove("standr.session").apply()
        else secure.edit().putString("standr.session", buildJsonObject {
            put("access_token", s.accessToken); put("refresh_token", s.refreshToken); put("expires_at", s.expiresAt)
            put("user_id", s.userId); put("email", s.email)
        }.toString()).apply()
        _session.value = s
    }

    private fun sessionFrom(o: JsonObject, fallbackEmail: String = ""): Session {
        val user = o["user"] as? JsonObject
        val expiresIn = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600
        return Session(o.s("access_token"), o.s("refresh_token"), System.currentTimeMillis() + expiresIn * 1000,
            user?.s("id") ?: "", user?.s("email")?.ifBlank { fallbackEmail } ?: fallbackEmail)
    }

    // MARK: HTTP

    private class Resp(val code: Int, val body: String)

    private suspend fun http(path: String, method: String = "GET", body: String? = null, token: String? = null,
                             headers: Map<String, String> = emptyMap()): Resp = withContext(Dispatchers.IO) {
        val c = URL(AccountConfig.URL + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("apikey", AccountConfig.ANON_KEY)
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "Standr-Android/${BuildConfig.VERSION_NAME}")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            Resp(code, text)
        } catch (e: java.io.IOException) {
            throw AccountException("Geen verbinding met de Standr-server.")
        } finally {
            c.disconnect()
        }
    }

    private fun errorOf(r: Resp): Pair<String, String> {
        val o = try { json.parseToJsonElement(r.body) as? JsonObject } catch (_: Exception) { null }
        val code = o?.s("error_code")?.ifBlank { null } ?: o?.s("code")?.ifBlank { null } ?: o?.s("error") ?: ""
        val msg = o?.s("msg")?.ifBlank { null } ?: o?.s("message")?.ifBlank { null } ?: o?.s("error_description") ?: ""
        return code to msg
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // MARK: inloggen en account

    /** Account maken. `website` is het honeypot-veld: gevuld = bot, dan niets versturen maar wel "Check je mail". */
    suspend fun signUp(email: String, password: String, firstName: String, website: String, fillMs: Long) {
        ensureAvailable()
        if (website.isNotBlank()) return
        if (password.length < 8) throw AccountException("Je wachtwoord moet minstens 8 tekens zijn.")
        val body = buildJsonObject {
            put("email", email.trim()); put("password", password)
            put("data", buildJsonObject {
                if (firstName.isNotBlank()) put("first_name", firstName.trim())
                put("app", "android"); put("hp", website); put("fill_ms", fillMs)
            })
        }.toString()
        val r = http("/auth/v1/signup?redirect_to=${enc(AccountConfig.CONFIRM_REDIRECT)}", "POST", body)
        if (r.code in 200..299) return
        val (code, msg) = errorOf(r)
        throw AccountException(when {
            r.code == 429 || msg.contains("Too many", true) -> "Te veel aanmeldingen vanaf dit netwerk. Probeer het later opnieuw."
            msg.contains("permanent", true) -> "Gebruik een vast e-mailadres, geen wegwerpadres."
            code == "weak_password" || msg.contains("password", true) -> "Kies een sterker wachtwoord van minstens 8 tekens."
            code == "user_already_exists" || msg.contains("registered", true) -> "Er bestaat al een account met dit e-mailadres. Log in of vraag een nieuw wachtwoord aan."
            code == "validation_failed" || msg.contains("email", true) -> "Dit e-mailadres klopt niet."
            else -> "Aanmelden lukte niet. Probeer het opnieuw."
        }, code)
    }

    suspend fun signIn(email: String, password: String) {
        ensureAvailable()
        val body = buildJsonObject { put("email", email.trim()); put("password", password) }.toString()
        val r = http("/auth/v1/token?grant_type=password", "POST", body)
        if (r.code !in 200..299) {
            val (code, msg) = errorOf(r)
            throw when {
                code == "email_not_confirmed" || msg.contains("not confirmed", true) ->
                    AccountException("Bevestig eerst je e-mailadres via de link in de mail.", "email_not_confirmed")
                r.code == 429 -> AccountException("Te veel pogingen. Wacht even en probeer het opnieuw.")
                else -> AccountException("Onjuist e-mailadres of wachtwoord.", code)
            }
        }
        val s = sessionFrom(json.parseToJsonElement(r.body).jsonObject, email.trim())
        // Een ander account dan de vorige keer: synchronisatiestatus opnieuw beginnen.
        if (state.getString("userId", null) != s.userId) resetSyncState()
        state.edit().putString("userId", s.userId).apply()
        saveSession(s)
        syncNow()
    }

    suspend fun resendConfirmation(email: String) {
        ensureAvailable()
        val r = http("/auth/v1/resend", "POST", buildJsonObject { put("type", "signup"); put("email", email.trim()) }.toString())
        if (r.code == 429) throw AccountException("Wacht een minuut voordat je de mail opnieuw laat sturen.")
        if (r.code !in 200..299) throw AccountException("De mail opnieuw sturen lukte niet.")
    }

    suspend fun recoverPassword(email: String) {
        ensureAvailable()
        val r = http("/auth/v1/recover?redirect_to=${enc(AccountConfig.CONFIRM_REDIRECT)}", "POST",
            buildJsonObject { put("email", email.trim()) }.toString())
        if (r.code == 429) throw AccountException("Te veel aanvragen. Probeer het over een paar minuten opnieuw.")
        // Verder altijd hetzelfde antwoord, ook als er geen account is.
    }

    suspend fun signOut() {
        val s = _session.value
        if (s != null) try { http("/auth/v1/logout", "POST", "{}", s.accessToken) } catch (_: Exception) { }
        clearLocalAccount()
    }

    /** Wist alles op de server en het account; de gegevens op dit toestel blijven. */
    suspend fun deleteAccount() {
        val token = validToken()
        val r = http("/rest/v1/rpc/standr_delete_account", "POST", "{}", token)
        if (r.code !in 200..299) throw AccountException("Account verwijderen lukte niet. Probeer het opnieuw.")
        clearLocalAccount()
    }

    private fun clearLocalAccount() {
        saveSession(null)
        resetSyncState()
        state.edit().remove("userId").apply()
        _status.value = null
    }

    private fun resetSyncState() {
        val keep = state.getString("userId", null)
        state.edit().clear().apply()
        if (keep != null) state.edit().putString("userId", keep).apply()
        _lastSync.value = null
        _needsChoice.value = false
    }

    private fun ensureAvailable() {
        if (!AccountConfig.available) throw AccountException("Accounts zijn nog niet beschikbaar.")
    }

    /** Geldig access-token; vernieuwt als het binnen 60 s verloopt. */
    private suspend fun validToken(): String {
        val s = _session.value ?: throw AccountException("Je bent niet ingelogd.")
        if (s.expiresAt - System.currentTimeMillis() > 60_000) return s.accessToken
        val r = http("/auth/v1/token?grant_type=refresh_token", "POST", buildJsonObject { put("refresh_token", s.refreshToken) }.toString())
        if (r.code in 400..499) {
            clearLocalAccount()
            throw AccountException("Je sessie is verlopen. Log opnieuw in.")
        }
        if (r.code !in 200..299) throw AccountException("Geen verbinding met de Standr-server.")
        val next = sessionFrom(json.parseToJsonElement(r.body).jsonObject, s.email)
        saveSession(next.copy(userId = next.userId.ifBlank { s.userId }))
        return next.accessToken
    }

    // MARK: planning

    fun schedule() {
        val wm = WorkManager.getInstance(appContext)
        if (_session.value == null) { wm.cancelUniqueWork(WORK); return }
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(net).build())
    }

    /** Na een lokale wijziging: 2 s wachten, dan synchroniseren. */
    fun onLocalChange() {
        if (applyingRemote || _session.value == null) return
        debounce?.cancel()
        debounce = scope.launch { delay(2_000); sync() }
    }

    fun syncNow() { scope.launch { sync() } }

    /** Eén ronde: eerst pushen, dan pullen. Geeft false als er niets kon. */
    suspend fun sync(): Boolean {
        if (_session.value == null || !AccountConfig.available) return false
        return mutex.withLock {
            _syncing.value = true
            try {
                val token = validToken()
                if (!state.getBoolean("firstDone", false)) {
                    if (!firstSync(token)) return@withLock false
                }
                if (_needsChoice.value) return@withLock false
                for (t in TABLES) push(t, token)
                for (t in TABLES) pull(t, token)
                // Dubbelen die via de sync binnenkwamen opruimen; de verwijdering gaat bij de volgende sync mee.
                withContext(Dispatchers.Main) { StandrApp.store.removeDuplicates() }
                val now = System.currentTimeMillis()
                state.edit().putLong("lastSync", now).apply()
                _lastSync.value = now
                _status.value = null
                schedule()
                true
            } catch (e: AccountException) {
                _status.value = e.message
                false
            } catch (e: Exception) {
                _status.value = "Synchroniseren lukte niet. Standr probeert het later opnieuw."
                false
            } finally {
                _syncing.value = false
            }
        }
    }

    /** Eerste keer op dit toestel: account leeg → alles pushen; toestel leeg → alles pullen; beide → vragen. */
    private suspend fun firstSync(token: String): Boolean {
        val remote = remoteHasData(token)
        val d = StandrApp.store.data.value
        val local = d.readings.isNotEmpty() || d.oneOffs.isNotEmpty() || d.suppliers.any { it.isCustom } || d.home.postcode.isNotBlank()
        when {
            remote && local -> {
                state.edit().putBoolean("needsChoice", true).apply()
                _needsChoice.value = true
                return false
            }
            remote -> markLocalClean(homesAndSetupsOnly = false) // toestel leeg: alles van het account overnemen
            else -> Unit                                         // account leeg: lege snapshot = alles wordt gepusht
        }
        state.edit().putBoolean("firstDone", true).apply()
        return true
    }

    /** De keuze bij het eerste inloggen uitvoeren. */
    suspend fun resolveFirstSync(choice: FirstSyncChoice) {
        val token = validToken()
        when (choice) {
            FirstSyncChoice.MERGE -> Unit // alles pushen, daarna alles pullen (dubbelingen worden bij het pullen samengevoegd)
            FirstSyncChoice.ACCOUNT -> {
                withRemoteApply {
                    StandrApp.store.update { it.copy(readings = emptyList(), oneOffs = emptyList(), suppliers = it.suppliers.filter { s -> !s.isCustom }) }
                }
                markLocalClean(homesAndSetupsOnly = false)
            }
            FirstSyncChoice.DEVICE -> {
                // Alles van het account als verwijderd markeren; daarna pusht dit toestel alles (zelfde id's komen terug).
                for (t in TABLES.filter { it.hasId }) {
                    val r = http("/rest/v1/${t.name}?deleted=eq.false", "PATCH", """{"deleted":true}""", token,
                        mapOf("Prefer" to "return=minimal"))
                    if (r.code !in 200..299) throw AccountException("Het account leegmaken lukte niet.")
                }
            }
        }
        state.edit().putBoolean("firstDone", true).putBoolean("needsChoice", false).apply()
        _needsChoice.value = false
        sync()
    }

    private suspend fun remoteHasData(token: String): Boolean {
        for (t in TABLES) {
            val filter = if (t.hasId) "&deleted=eq.false" else ""
            val r = http("/rest/v1/${t.name}?select=updated_at$filter&limit=1", token = token)
            if (r.code !in 200..299) throw AccountException("De Standr-server gaf een fout (${r.code}).")
            if (t.name == "standr_utility_setups") continue // setups bestaan altijd, zegt niets over echte gegevens
            if ((json.parseToJsonElement(r.body) as? JsonArray)?.isNotEmpty() == true) return true
        }
        return false
    }

    private fun markLocalClean(homesAndSetupsOnly: Boolean) {
        val d = StandrApp.store.data.value
        for (t in TABLES) {
            if (homesAndSetupsOnly && t.hasId) continue
            saveSnapshot(t, t.local(d).mapValues { it.value.toString() })
        }
    }

    // MARK: push en pull

    private suspend fun push(t: Table, token: String) {
        val snap = snapshot(t).toMutableMap()
        val local = t.local(StandrApp.store.data.value).mapValues { it.value.toString() }
        val changed = local.filter { (k, v) -> snap[k] != v }
        val tombstones = if (t.hasId) snap.keys.filter { it !in local } else emptyList()
        val rows = mutableListOf<Pair<String, JsonObject>>()
        changed.forEach { (k, v) -> rows += k to json.parseToJsonElement(v).jsonObject }
        tombstones.forEach { k ->
            val old = json.parseToJsonElement(snap.getValue(k)).jsonObject
            rows += k to JsonObject(old + ("deleted" to JsonPrimitive(true)))
        }
        if (rows.isEmpty()) return
        for (chunk in rows.chunked(500)) {
            val body = buildJsonArray { chunk.forEach { add(it.second) } }.toString()
            val r = http("/rest/v1/${t.name}?on_conflict=${t.conflict}", "POST", body, token,
                mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
            if (r.code !in 200..299) throw AccountException("Opslaan op de Standr-server lukte niet (${r.code}).")
            for ((k, row) in chunk) {
                if (k in tombstones) snap.remove(k) else snap[k] = row.toString()
            }
            saveSnapshot(t, snap)
        }
    }

    private suspend fun pull(t: Table, token: String) {
        val cursorKey = "lastPull.${t.name}"
        val cursor = state.getString(cursorKey, null)
        val filter = cursor?.let {
            val back = try { OffsetDateTime.parse(it).minusSeconds(2).toString() } catch (_: Exception) { it }
            "&updated_at=gte.${enc(back)}"
        } ?: ""
        val incoming = mutableListOf<JsonObject>()
        var offset = 0
        while (true) {
            val r = http("/rest/v1/${t.name}?select=*$filter&order=updated_at.asc${if (t.hasId) ",id.asc" else ""}&limit=1000&offset=$offset", token = token)
            if (r.code !in 200..299) throw AccountException("Ophalen van de Standr-server lukte niet (${r.code}).")
            val page = (json.parseToJsonElement(r.body) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
            incoming += page
            if (page.size < 1000) break
            offset += 1000
        }
        if (incoming.isEmpty()) return
        val snap = snapshot(t).toMutableMap()
        val localNow = t.local(StandrApp.store.data.value).mapValues { it.value.toString() }
        val dirty = localNow.filter { (k, v) -> snap[k] != v }.keys
        val apply = incoming.filter { t.key(it) !in dirty }
        withRemoteApply {
            StandrApp.store.update { d -> t.apply(d, apply) }
        }
        // Snapshot: de lokale vorm van wat nu van de server komt (zodat het niet als gewijzigd telt).
        val after = t.local(StandrApp.store.data.value).mapValues { it.value.toString() }
        for (row in apply) {
            val k = t.key(row)
            if (row.b("deleted") == true) snap.remove(k) else after[k]?.let { snap[k] = it }
        }
        // Lokale records die bij het samenvoegen zijn weggehaald (dubbel met een serverrij) blijven in de snapshot,
        // zodat de volgende push ze als verwijderd markeert.
        saveSnapshot(t, snap)
        incoming.mapNotNull { it.s("updated_at").ifBlank { null } }.maxOrNull()?.let { state.edit().putString(cursorKey, it).apply() }
    }

    private inline fun withRemoteApply(block: () -> Unit) {
        applyingRemote = true
        try { block() } finally { applyingRemote = false }
    }

    private fun snapshot(t: Table): Map<String, String> {
        val raw = state.getString("snap.${t.name}", null) ?: return emptyMap()
        return try {
            json.parseToJsonElement(raw).jsonObject.mapValues { (it.value as JsonPrimitive).content }
        } catch (_: Exception) { emptyMap() }
    }

    private fun saveSnapshot(t: Table, m: Map<String, String>) {
        state.edit().putString("snap.${t.name}", JsonObject(m.mapValues { JsonPrimitive(it.value) }).toString()).apply()
    }

    // MARK: tabellen

    private abstract class Table(val name: String, val conflict: String, val hasId: Boolean) {
        /** Lokale records als serverrijen (zonder user_id en updated_at), op sleutel. */
        abstract fun local(d: AppData): Map<String, JsonObject>
        abstract fun key(row: JsonObject): String
        abstract fun apply(d: AppData, rows: List<JsonObject>): AppData
    }

    private val TABLES: List<Table> = listOf(Homes, Suppliers, Setups, Readings, OneOffs)

    private object Homes : Table("standr_homes", "user_id", false) {
        override fun local(d: AppData) = mapOf("home" to buildJsonObject {
            val h = d.home
            put("postcode", h.postcode); put("house_number", h.houseNumber); put("street", h.street); put("city", h.city)
            put("province", h.province); put("grid_operator", h.gridOperator); put("water_company", h.waterCompany); put("heat_supplier", h.heatSupplier)
        })
        override fun key(row: JsonObject) = "home"
        override fun apply(d: AppData, rows: List<JsonObject>): AppData {
            val r = rows.lastOrNull() ?: return d
            return d.copy(home = Home(r.s("postcode"), r.s("house_number"), r.s("street"), r.s("city"), r.s("province"),
                r.s("grid_operator"), r.s("water_company"), r.s("heat_supplier")))
        }
    }

    private object Setups : Table("standr_utility_setups", "user_id,utility", false) {
        override fun local(d: AppData) = Utility.entries.associate { u ->
            val s = d.setup(u)
            val b = d.billing(u)
            u.wire to buildJsonObject {
                put("utility", u.wire); put("is_active", s.isActive)
                val sid = s.supplierId?.takeIf { isUuid(it) }
                if (sid != null) put("supplier_id", sid) else put("supplier_id", JsonNull)
                put("input_mode", s.mode.name.lowercase()); put("billing_mode", b.mode.name.lowercase())
                put("billing_mode_chosen", b.modeChosen); put("advance_amount", b.advanceAmount)
                put("advances_per_year", b.advancesPerYear.coerceIn(1, 12)); put("settlement_month", b.settlementMonth.coerceIn(0, 12))
                put("combined_with_gas", b.combinedWithGas)
            }
        }
        override fun key(row: JsonObject) = row.s("utility")
        override fun apply(d: AppData, rows: List<JsonObject>): AppData {
            var setups = d.setups
            var billings = d.billings
            for (r in rows) {
                val u = utilityOf(r.s("utility")) ?: continue
                val mode = InputMode.entries.firstOrNull { it.name.equals(r.s("input_mode"), true) } ?: InputMode.STAND
                val setup = UtilitySetup(u, r.b("is_active") ?: false, r.s("supplier_id").ifBlank { null }, mode)
                setups = Utility.entries.map { if (it == u) setup else (setups.firstOrNull { s -> s.utility == it } ?: UtilitySetup(it)) }
                val billing = BillingSettings(
                    utility = u,
                    mode = BillingMode.entries.firstOrNull { it.name.equals(r.s("billing_mode"), true) } ?: BillingMode.VOORSCHOT,
                    advanceAmount = r.d("advance_amount") ?: 0.0,
                    advancesPerYear = r.i("advances_per_year") ?: 12,
                    settlementMonth = r.i("settlement_month") ?: 0,
                    combinedWithGas = r.b("combined_with_gas") ?: false,
                    modeChosen = r.b("billing_mode_chosen") ?: false,
                )
                billings = billings.filter { it.utility != u } + billing
            }
            return d.copy(setups = setups, billings = billings)
        }
    }

    private object Suppliers : Table("standr_suppliers", "id", true) {
        override fun local(d: AppData) = d.suppliers.filter { isUuid(it.id) }.associate { s ->
            s.id to buildJsonObject {
                put("id", s.id); put("name", s.name.take(80)); put("utility", s.utility.wire); put("year", s.year)
                put("is_custom", s.isCustom); put("is_dynamic", s.isDynamic); put("unit_price", s.unitPrice)
                put("dynamic_markup", s.dynamicMarkup); put("energy_tax_per_unit", s.energyTaxPerUnit)
                put("extra_tax_per_unit", s.extraTaxPerUnit); put("fixed_per_year", s.fixedPerYear); put("grid_per_year", s.gridPerYear)
                put("meter_per_year", s.meterPerYear); put("rent_per_year", s.rentPerYear); put("reduction_per_year", s.reductionPerYear)
                put("note", s.note.take(500)); put("deleted", false)
            }
        }
        override fun key(row: JsonObject) = row.s("id")
        override fun apply(d: AppData, rows: List<JsonObject>): AppData {
            val map = d.suppliers.associateBy { it.id }.toMutableMap()
            for (r in rows) {
                val id = r.s("id")
                if (r.b("deleted") == true) { map.remove(id); continue }
                val u = utilityOf(r.s("utility")) ?: continue
                val previous = map[id]
                map[id] = Supplier(id = id, name = r.s("name"), utility = u, year = r.i("year") ?: Tariffs.YEAR,
                    isCustom = r.b("is_custom") ?: false, isDynamic = r.b("is_dynamic") ?: false,
                    unitPrice = r.d("unit_price") ?: 0.0, dynamicMarkup = r.d("dynamic_markup") ?: 0.0,
                    energyTaxPerUnit = r.d("energy_tax_per_unit") ?: 0.0, extraTaxPerUnit = r.d("extra_tax_per_unit") ?: 0.0,
                    fixedPerYear = r.d("fixed_per_year") ?: 0.0, gridPerYear = r.d("grid_per_year") ?: 0.0,
                    meterPerYear = r.d("meter_per_year") ?: 0.0, rentPerYear = r.d("rent_per_year") ?: 0.0,
                    reductionPerYear = r.d("reduction_per_year") ?: 0.0, note = r.s("note"),
                    // De vingerafdruk van het sjabloon is lokaal (niet op de server): bewaren.
                    templateFingerprint = previous?.templateFingerprint)
            }
            return d.copy(suppliers = map.values.toList())
        }
    }

    private object Readings : Table("standr_readings", "id", true) {
        override fun local(d: AppData) = d.readings.filter { isUuid(it.id) }.associate { r ->
            r.id to buildJsonObject {
                put("id", r.id); put("utility", r.utility.wire); put("kind", r.kind.name.lowercase())
                put("date", iso(r.date))
                if (r.periodStart != null) put("period_start", iso(r.periodStart)) else put("period_start", JsonNull)
                put("value", r.value); put("is_new_meter", r.isNewMeter); put("note", r.note.take(500))
                if (r.cost != null) put("cost", r.cost) else put("cost", JsonNull)
                put("created_at", iso(r.date)); put("deleted", false)
            }
        }
        override fun key(row: JsonObject) = row.s("id")
        override fun apply(d: AppData, rows: List<JsonObject>): AppData {
            val list = d.readings.toMutableList()
            for (row in rows) {
                val id = row.s("id")
                list.removeAll { it.id == id }
                if (row.b("deleted") == true) continue
                val u = utilityOf(row.s("utility")) ?: continue
                val kind = ReadingKind.entries.firstOrNull { it.name.equals(row.s("kind"), true) } ?: ReadingKind.STAND
                val r = Reading(id = id, utility = u, kind = kind, date = ms(row.s("date")) ?: continue,
                    periodStart = row.s("period_start").ifBlank { null }?.let { ms(it) }, value = row.d("value") ?: 0.0,
                    isNewMeter = row.b("is_new_meter") ?: false, note = row.s("note"), cost = row.d("cost"))
                // Dubbel met een lokaal record (zelfde dag van Tibber, of zelfde voorziening, datum en waarde): het lokale
                // record krijgt het server-id. Het oude id blijft in de snapshot en wordt bij de volgende push verwijderd.
                list.removeAll { o ->
                    o.utility == r.utility && o.kind == r.kind && (
                        (r.kind == ReadingKind.AUTOMATISCH && r.periodStart != null && o.periodStart != null &&
                            o.periodStart.toLocalDate() == r.periodStart.toLocalDate()) ||
                        (o.date == r.date && o.value == r.value))
                }
                list += r
            }
            return d.copy(readings = list)
        }
    }

    private object OneOffs : Table("standr_one_off_costs", "id", true) {
        override fun local(d: AppData) = d.oneOffs.filter { isUuid(it.id) }.associate { o ->
            o.id to buildJsonObject {
                put("id", o.id); put("name", o.name.take(120)); put("utility", o.utility.wire); put("amount", o.amount)
                put("date", iso(o.date)); put("deleted", false)
            }
        }
        override fun key(row: JsonObject) = row.s("id")
        override fun apply(d: AppData, rows: List<JsonObject>): AppData {
            val map = d.oneOffs.associateBy { it.id }.toMutableMap()
            for (r in rows) {
                val id = r.s("id")
                if (r.b("deleted") == true) { map.remove(id); continue }
                val u = utilityOf(r.s("utility")) ?: continue
                map[id] = OneOffCost(id = id, name = r.s("name"), utility = u, amount = r.d("amount") ?: 0.0, date = ms(r.s("date")) ?: continue)
            }
            return d.copy(oneOffs = map.values.sortedBy { it.date })
        }
    }

    // MARK: hulp

    private val Utility.wire: String get() = name.lowercase()
    private fun utilityOf(s: String) = Utility.entries.firstOrNull { it.name.equals(s, true) }
    private fun isUuid(s: String) = try { UUID.fromString(s); s.length == 36 } catch (_: Exception) { false }
    private fun iso(ms: Long): String = Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC).toString()
    private fun ms(s: String): Long? = try { OffsetDateTime.parse(s).toInstant().toEpochMilli() } catch (_: Exception) {
        try { Instant.parse(s).toEpochMilli() } catch (_: Exception) { null }
    }

    private fun JsonObject.s(k: String): String = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: ""
    private fun JsonObject.l(k: String): Long = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.d(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
    private fun JsonObject.i(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull
    private fun JsonObject.b(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.booleanOrNull
    @Suppress("unused") private fun JsonElement?.isNullish() = this == null || this is JsonNull
}

/** Elke 6 uur synchroniseren (met netwerk), zolang er een account is. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Account.sync()
        return Result.success()
    }
}
