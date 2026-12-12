package app.lrvdlinden.standr.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume

/**
 * HomeWizard P1-meter en watermeter via de lokale API, alleen in het eigen wifi-netwerk.
 *
 * - API v1: http://<ip>/api/v1/data. Moet aan staan in de HomeWizard-app (Lokale API). De watermeter kent alleen v1,
 *   en alleen als hij via USB stroom krijgt.
 * - API v2 (P1 met firmware 6 of nieuwer): https://<ip>/api/... met header X-Api-Version: 2 en een token. Het token
 *   krijg je met POST /api/user nadat iemand op de knop van de meter drukt. De meter heeft een eigen certificaat; Standr
 *   onthoudt bij het koppelen de SHA-256 van dat certificaat en vertrouwt daarna alleen precies dat certificaat.
 *
 * De meters bewaren zelf geen historie: Standr bouwt die op door de meterstanden op te slaan.
 */
object HomeWizard {
    /** Een gevonden meter (nog niet gekoppeld). */
    data class Found(val id: String, val name: String, val productType: String, val host: String, val apiVersion: Int, val v1Enabled: Boolean)

    /** Laatste meting. Alles is optioneel; welke velden er zijn hangt af van de meter. */
    data class Measurement(
        val powerW: Double? = null,
        val importKwh: Double? = null,
        val exportKwh: Double? = null,
        val gasM3: Double? = null,
        val waterM3: Double? = null,
        val waterLpm: Double? = null,
        val at: Long = System.currentTimeMillis(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private fun JsonElement?.str(k: String): String? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.content
    private fun JsonElement?.dbl(k: String): Double? = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.doubleOrNull

    // MARK: - Verbindingen

    /** Vertrouwt alleen een certificaat met deze SHA-256 (hex); met `pin = null` elk certificaat en onthoudt hij het. */
    private class PinTrust(private val pin: String?) : X509TrustManager {
        var seen: String? = null
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull() ?: throw java.security.cert.CertificateException("Geen certificaat")
            val fp = sha256(leaf.encoded)
            seen = fp
            if (pin != null && !fp.equals(pin, ignoreCase = true)) {
                throw java.security.cert.CertificateException("Certificaat van de meter is veranderd")
            }
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class Reply(val code: Int, val body: String, val certSha256: String?)

    private suspend fun request(
        url: String, method: String = "GET", body: String? = null, token: String? = null, pin: String? = null, v2: Boolean = false,
        timeoutMs: Int = 5_000,
    ): Reply = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        var trust: PinTrust? = null
        if (c is HttpsURLConnection) {
            trust = PinTrust(pin)
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf<TrustManager>(trust), null)
            c.sslSocketFactory = ctx.socketFactory
            // De meter heeft een certificaat op zijn eigen naam, niet op het IP-adres; het certificaat zelf wordt gecontroleerd.
            c.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
        }
        c.requestMethod = method
        c.connectTimeout = timeoutMs
        c.readTimeout = timeoutMs
        c.setRequestProperty("Accept", "application/json")
        if (v2) c.setRequestProperty("X-Api-Version", "2")
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            Reply(code, text, trust?.seen)
        } finally {
            c.disconnect()
        }
    }

    // MARK: - Zoeken en herkennen

    /** Herkent een meter op een IP-adres of hostnaam: eerst API v2 (https), dan v1 (http). */
    suspend fun identify(host: String): Found? {
        val h = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        if (h.isEmpty()) return null
        // v2: GET /api geeft de apparaatgegevens ook zonder token.
        val v2 = try { request("https://$h/api", v2 = true) } catch (_: Exception) { null }
        if (v2 != null && v2.code in 200..299) {
            val o = try { json.parseToJsonElement(v2.body) } catch (_: Exception) { null }
            val type = o.str("product_type")
            if (type != null) {
                return Found(o.str("serial") ?: h, o.str("product_name") ?: productName(type), type, h, 2, false)
            }
        }
        val v1 = try { request("http://$h/api") } catch (_: Exception) { null }
        if (v1 != null && v1.code in 200..299) {
            val o = try { json.parseToJsonElement(v1.body) } catch (_: Exception) { null }
            val type = o.str("product_type") ?: return null
            val apiV = o.str("api_version") ?: "v1"
            return Found(o.str("serial") ?: h, o.str("product_name") ?: productName(type), type, h, if (apiV == "v2") 2 else 1, true)
        }
        return null
    }

    fun productName(type: String): String = when (type.uppercase()) {
        "HWE-P1" -> "P1-meter"
        "HWE-WTR" -> "Watermeter"
        else -> type
    }

    /**
     * Zoekt HomeWizard-meters in het wifi-netwerk via mDNS (_hwenergy._tcp voor v1, _homewizard._tcp voor v2).
     * Geeft na [seconds] seconden terug wat er is gevonden.
     */
    suspend fun discover(context: Context, seconds: Long = 6): List<Found> {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return emptyList()
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val lock = wifi?.createMulticastLock("standr-homewizard")?.apply { setReferenceCounted(false); acquire() }
        val services = ConcurrentHashMap<String, NsdServiceInfo>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val hosts = linkedSetOf<String>()
        try {
            for (type in listOf("_hwenergy._tcp.", "_homewizard._tcp.")) {
                val l = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String?) {}
                    override fun onDiscoveryStopped(serviceType: String?) {}
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                    override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                        serviceInfo ?: return
                        services["${serviceInfo.serviceType}/${serviceInfo.serviceName}"] = serviceInfo
                    }
                }
                listeners += l
                try { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l) } catch (_: Exception) {}
            }
            delay(seconds * 1000)
            listeners.forEach { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
            listeners.clear()
            // Eén voor één oplossen: oudere Android-versies kunnen maar één resolve tegelijk.
            for (info in services.values) resolve(nsd, info)?.let { hosts += it }
        } finally {
            listeners.forEach { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
            try { lock?.release() } catch (_: Exception) {}
        }
        val found = mutableListOf<Found>()
        for (h in hosts) identify(h)?.let { f -> if (found.none { it.id == f.id }) found += f }
        return found
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): String? = withTimeoutOrNull(4_000) {
        suspendCancellableCoroutine<String?> { cont ->
            try {
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo?) {
                        val addr: InetAddress? = if (Build.VERSION.SDK_INT >= 34) {
                            serviceInfo?.hostAddresses?.firstOrNull { it is java.net.Inet4Address } ?: serviceInfo?.hostAddresses?.firstOrNull()
                        } else serviceInfo?.host
                        if (cont.isActive) cont.resume(addr?.hostAddress)
                    }
                })
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    // MARK: - Koppelen (API v2)

    data class Pairing(val token: String, val certSha256: String)

    /**
     * Vraagt een token aan. De meter geeft pas een token als iemand binnen 30 seconden op de knop drukt; tot dan
     * antwoordt hij met 403. [onWaiting] krijgt de resterende seconden.
     */
    suspend fun pair(host: String, onWaiting: (Int) -> Unit = {}): Pairing {
        val name = "local/standr_android"
        val started = System.currentTimeMillis()
        var pin: String? = null
        while (System.currentTimeMillis() - started < 30_000) {
            val left = (30 - (System.currentTimeMillis() - started) / 1000).toInt()
            onWaiting(left)
            val r = try { request("https://$host/api/user", "POST", """{"name":"$name"}""", pin = pin, v2 = true) }
            catch (e: Exception) { throw ApiException("De meter is niet bereikbaar. Zit je telefoon op hetzelfde wifi-netwerk?") }
            // Het eerste certificaat onthouden; daarna moet het hetzelfde blijven.
            if (pin == null) pin = r.certSha256
            if (r.code in 200..299) {
                val token = try { json.parseToJsonElement(r.body).str("token") } catch (_: Exception) { null }
                    ?: throw ApiException("De meter gaf geen token.")
                return Pairing(token, pin ?: r.certSha256 ?: throw ApiException("Geen certificaat van de meter ontvangen."))
            }
            if (r.code != 403) throw ApiException("De meter antwoordde met ${r.code}.")
            delay(2_000)
        }
        throw ApiException("Niet op tijd op de knop gedrukt. Probeer het opnieuw en druk binnen 30 seconden op de knop van de meter.")
    }

    // MARK: - Meten

    /**
     * Laatste meting. Bij API v2 met [token] en [pin]; lukt v2 niet (of is er geen token), dan v1.
     * Gooit een fout als de meter niet bereikbaar is.
     */
    suspend fun measure(host: String, apiVersion: Int, token: String?, pin: String?): Measurement {
        if (apiVersion >= 2 && token != null && pin != null) {
            val r = request("https://$host/api/measurement", token = token, pin = pin, v2 = true)
            if (r.code == 401) throw ApiException("De meter herkent het token niet meer. Koppel hem opnieuw.")
            if (r.code !in 200..299) throw ApiException("De meter antwoordde met ${r.code}.")
            val o = json.parseToJsonElement(r.body)
            val gas = ((o as? JsonObject)?.get("external") as? JsonArray)
                ?.lastOrNull { it.str("type") == "gas_meter" }?.dbl("value")
            return Measurement(
                powerW = o.dbl("power_w"),
                importKwh = o.dbl("energy_import_kwh"),
                exportKwh = o.dbl("energy_export_kwh"),
                gasM3 = gas,
            )
        }
        val r = request("http://$host/api/v1/data")
        if (r.code == 403) throw ApiException("Zet ‘Lokale API’ aan in de HomeWizard-app.")
        if (r.code !in 200..299) throw ApiException("De meter antwoordde met ${r.code}.")
        val o = json.parseToJsonElement(r.body)
        return Measurement(
            powerW = o.dbl("active_power_w"),
            importKwh = o.dbl("total_power_import_kwh"),
            exportKwh = o.dbl("total_power_export_kwh"),
            gasM3 = o.dbl("total_gas_m3"),
            waterM3 = o.dbl("total_liter_m3"),
            waterLpm = o.dbl("active_liter_lpm"),
        )
    }
}
