package app.lrvdlinden.standr.net

import app.lrvdlinden.standr.data.ZONE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private val json = Json { ignoreUnknownKeys = true }

private fun JsonElement?.obj(key: String): JsonElement? = (this as? JsonObject)?.get(key)
private fun JsonElement?.str(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.content
private fun JsonElement?.dbl(key: String): Double? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.doubleOrNull

private suspend fun http(url: String, method: String = "GET", body: String? = null, headers: Map<String, String> = emptyMap()): String =
    withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Standr-Android/1.0 (+https://standr.lrvdlinden.app)")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ApiException("Serverfout $code")
            text
        } finally {
            c.disconnect()
        }
    }

class ApiException(message: String) : Exception(message)

/** Adres opzoeken via de Locatieserver van PDOK (gratis, zonder sleutel). */
object Pdok {
    data class Address(val street: String, val houseNumber: String, val city: String, val province: String, val postcode: String)

    suspend fun lookup(postcode: String, houseNumber: String): Address? {
        val pc = postcode.replace(" ", "").uppercase()
        val nr = houseNumber.trim().takeWhile { it.isDigit() }
        if (pc.length != 6 || nr.isEmpty()) return null
        val q = URLEncoder.encode("postcode:$pc and huisnummer:$nr", "UTF-8")
        val text = http("https://api.pdok.nl/bzk/locatieserver/search/v3_1/free?q=$q&fq=type:adres&rows=1")
        val doc = json.parseToJsonElement(text).obj("response").obj("docs")?.jsonArray?.firstOrNull() ?: return null
        return Address(
            street = doc.str("straatnaam") ?: "",
            houseNumber = houseNumber.trim(),
            city = doc.str("woonplaatsnaam") ?: "",
            province = doc.str("provincienaam") ?: "",
            postcode = doc.str("postcode") ?: pc,
        )
    }
}

/** Een prijs voor een tijdvak (marktprijs incl. btw, zonder opslag en energiebelasting). */
data class PricePoint(val start: Instant, val price: Double)

/** Dynamische prijzen van EnergyZero (gratis, zonder sleutel). */
object EnergyZero {
    private val iso = DateTimeFormatter.ISO_INSTANT

    suspend fun electricity(day: LocalDate = LocalDate.now(ZONE)): List<PricePoint> = prices(day, 1)

    /** Gasprijs van vandaag (één prijs per dag). */
    suspend fun gas(day: LocalDate = LocalDate.now(ZONE)): Double? {
        val p = prices(day, 3).ifEmpty { prices(day, 4) }
        return p.lastOrNull()?.price
    }

    private suspend fun prices(day: LocalDate, usageType: Int): List<PricePoint> = try {
        val from = day.atStartOfDay(ZONE).toInstant()
        val till = day.plusDays(1).atStartOfDay(ZONE).toInstant().minusMillis(1)
        val url = "https://api.energyzero.nl/v1/energyprices?fromDate=${iso.format(from)}&tillDate=${iso.format(till)}" +
            "&interval=4&usageType=$usageType&inclBtw=true"
        val root = json.parseToJsonElement(http(url))
        (root.obj("Prices") as? JsonArray)?.mapNotNull { p ->
            val price = p.dbl("price") ?: return@mapNotNull null
            val date = p.str("readingDate") ?: return@mapNotNull null
            PricePoint(Instant.parse(date), price)
        }?.sortedBy { it.start } ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }
}

/** Tibber: prijzen en verbruik via de GraphQL-API met je persoonlijke token. */
object Tibber {
    data class Usage(val from: Instant, val to: Instant, val kwh: Double, val cost: Double?)
    data class Result(val homeName: String, val prices: List<PricePoint>, val daily: List<Usage>, val hourly: List<Usage>)

    private const val QUERY = """
    { viewer { homes { appNickname address { address1 }
        currentSubscription { priceInfo { today { total energy startsAt } tomorrow { total energy startsAt } } }
        daily: consumption(resolution: DAILY, last: 400) { nodes { from to consumption cost } }
        hourly: consumption(resolution: HOURLY, last: 72) { nodes { from to consumption cost } }
    } } }
    """

    suspend fun fetch(token: String): Result {
        val body = buildJsonObject { put("query", QUERY) }.toString()
        val text = http("https://api.tibber.com/v1-beta/gql", "POST", body, mapOf("Authorization" to "Bearer $token"))
        val root = json.parseToJsonElement(text)
        root.obj("errors")?.let { errs ->
            val msg = (errs as? JsonArray)?.firstOrNull().str("message") ?: "onbekende fout"
            throw ApiException("Tibber: $msg")
        }
        val home = root.obj("data").obj("viewer").obj("homes")?.jsonArray?.firstOrNull()
            ?: throw ApiException("Geen woning gevonden bij deze Tibber-token.")
        val name = home.str("appNickname") ?: home.obj("address").str("address1") ?: "Tibber"
        val info = home.obj("currentSubscription").obj("priceInfo")
        val prices = listOf("today", "tomorrow").flatMap { key ->
            (info.obj(key) as? JsonArray)?.mapNotNull { p ->
                val energy = p.dbl("energy") ?: return@mapNotNull null
                val start = p.str("startsAt") ?: return@mapNotNull null
                PricePoint(OffsetDateTime.parse(start).toInstant(), energy)
            } ?: emptyList()
        }
        fun usage(key: String): List<Usage> = (home.obj(key).obj("nodes") as? JsonArray)?.mapNotNull { n ->
            val kwh = n.dbl("consumption") ?: return@mapNotNull null
            val from = n.str("from") ?: return@mapNotNull null
            val to = n.str("to") ?: return@mapNotNull null
            Usage(OffsetDateTime.parse(from).toInstant(), OffsetDateTime.parse(to).toInstant(), kwh, n.dbl("cost"))
        } ?: emptyList()
        return Result(name, prices, usage("daily"), usage("hourly"))
    }
}
