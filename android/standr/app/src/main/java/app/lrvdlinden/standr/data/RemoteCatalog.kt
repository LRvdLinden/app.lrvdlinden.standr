package app.lrvdlinden.standr.data

import android.content.Context
import app.lrvdlinden.standr.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.round

/**
 * Tarievencatalogus van de Standr-server (contract: docs/tariff-catalog.md).
 *
 * De apps halen hoogstens één keer per 24 uur `standr_catalog` op, bewaren het antwoord lokaal en voegen het samen met
 * de ingebouwde lijst ([Tariffs]). Offline of bij een ongeldig antwoord: de cache, en anders alleen de ingebouwde lijst.
 * De server levert alleen sjablonen; gegevens van de gebruiker worden hier nooit aangeraakt.
 */
object RemoteCatalog {
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private val json = Json { ignoreUnknownKeys = true }

    private var cacheFile: File? = null
    private var prefs: android.content.SharedPreferences? = null

    /** Sjablonen van de server (al gevalideerd), leeg als er (nog) geen geldige catalogus is. */
    @Volatile var templates: List<Supplier> = emptyList()
        private set

    /** Leveranciers met een Tibber-koppeling volgens de server. */
    @Volatile var tibberNames: Set<String> = emptySet()
        private set

    private val _updatedAt = MutableStateFlow<Long?>(null)
    /** Moment waarop de servertarieven voor het laatst zijn opgehaald en toegepast (epoch ms), of null. */
    val updatedAt: StateFlow<Long?> = _updatedAt

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    /** Laadt de cache (snel, zonder netwerk). Aanroepen bij het starten van de app, vóór de Store. */
    fun init(context: Context) {
        cacheFile = File(context.filesDir, "catalog.json")
        val p = context.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        prefs = p
        try {
            val text = cacheFile?.takeIf { it.exists() }?.readText()
            if (text != null) parse(text)?.let { apply(it) }
            if (templates.isNotEmpty()) _updatedAt.value = p.getLong("appliedAt", 0L).takeIf { it > 0 }
        } catch (_: Exception) {
            templates = emptyList()
        }
    }

    /**
     * Haalt de catalogus op als dat langer dan 24 uur geleden is (of altijd met [force]).
     * Geeft true als er een nieuwe, geldige catalogus is toegepast.
     */
    suspend fun refresh(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!AccountConfig.available) return@withContext false
        val p = prefs ?: return@withContext false
        val last = p.getLong("lastFetch", 0L)
        if (!force && System.currentTimeMillis() - last < DAY_MS) return@withContext false
        _refreshing.value = true
        try {
            val text = get("/rest/v1/standr_catalog?select=*&active=eq.true&order=utility,sort,name,year")
            p.edit().putLong("lastFetch", System.currentTimeMillis()).apply()
            val rows = parse(text) ?: return@withContext false   // ongeldig: hele antwoord negeren, cache blijft
            cacheFile?.let { f ->
                val tmp = File(f.parentFile, "catalog.json.tmp")
                tmp.writeText(text)
                tmp.renameTo(f)
            }
            apply(rows)
            val now = System.currentTimeMillis()
            p.edit().putLong("appliedAt", now).apply()
            _updatedAt.value = now
            true
        } catch (_: Exception) {
            false   // offline of serverfout: cache of ingebouwde lijst blijft gelden
        } finally {
            _refreshing.value = false
        }
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * Ophalen op de achtergrond (≤ 1× per 24 uur, of altijd met [force]) en daarna de gegevens van de gebruiker
     * veilig bijwerken: ontbrekende jaarrecords aanmaken en ongewijzigde sjabloonrecords bijwerken.
     */
    fun refreshInBackground(force: Boolean = false) {
        scope.launch { refreshAndApply(force) }
    }

    suspend fun refreshAndApply(force: Boolean = false): Boolean {
        val applied = refresh(force)
        if (applied) withContext(Dispatchers.Main) {
            val store = app.lrvdlinden.standr.StandrApp.store
            store.ensureYearRecords()
            store.applyTemplateUpdates()
            store.removeDuplicates()
        }
        return applied
    }

    private fun apply(rows: List<Row>) {
        templates = rows.map { it.toSupplier() }
        tibberNames = rows.filter { it.supportsTibber }.map { it.name }.toSet()
    }

    private fun get(path: String): String {
        val c = URL(AccountConfig.URL + path).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("apikey", AccountConfig.ANON_KEY)
            c.setRequestProperty("Authorization", "Bearer ${AccountConfig.ANON_KEY}")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "Standr-Android/${BuildConfig.VERSION_NAME}")
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Eén serverrij. */
    private data class Row(
        val utility: Utility, val name: String, val year: Int, val isDynamic: Boolean, val supportsTibber: Boolean,
        val unitPrice: Double, val dynamicMarkup: Double, val energyTaxPerUnit: Double, val extraTaxPerUnit: Double,
        val fixedPerYear: Double, val gridPerYear: Double, val meterPerYear: Double, val rentPerYear: Double,
        val reductionPerYear: Double, val note: String,
    ) {
        fun toSupplier() = Supplier(
            id = "tpl-${utility.name.lowercase()}-$name" + (if (year != Tariffs.YEAR) "-$year" else ""),
            name = name, utility = utility, year = year, isCustom = false, isDynamic = isDynamic,
            unitPrice = unitPrice, dynamicMarkup = dynamicMarkup, energyTaxPerUnit = energyTaxPerUnit,
            extraTaxPerUnit = extraTaxPerUnit, fixedPerYear = fixedPerYear, gridPerYear = gridPerYear,
            meterPerYear = meterPerYear, rentPerYear = rentPerYear, reductionPerYear = reductionPerYear, note = note,
        )
    }

    /** Valideert het hele antwoord; één foute rij = alles negeren (null). */
    private fun parse(text: String): List<Row>? {
        val arr = try { json.parseToJsonElement(text) as? JsonArray } catch (_: Exception) { null } ?: return null
        if (arr.isEmpty()) return null
        val rows = ArrayList<Row>(arr.size)
        for (el in arr) {
            val o = el as? JsonObject ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun n(k: String): Double? {
                val v = (o[k] as? JsonPrimitive) ?: return 0.0          // ontbreekt: 0 (zelfde als de standaard op de server)
                val d = v.doubleOrNull ?: v.content.toDoubleOrNull() ?: return null
                return d.takeIf { it.isFinite() && it >= 0 }
            }
            fun b(k: String) = (o[k] as? JsonPrimitive)?.booleanOrNull ?: false
            val utility = when (s("utility")) {
                "stroom" -> Utility.STROOM; "gas" -> Utility.GAS; "water" -> Utility.WATER; "warmte" -> Utility.WARMTE
                else -> return null
            }
            val name = s("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val year = (o["year"] as? JsonPrimitive)?.intOrNull ?: return null
            if (year !in 2020..2100) return null
            rows += Row(
                utility, name, year, b("is_dynamic"), b("supports_tibber"),
                n("unit_price") ?: return null, n("dynamic_markup") ?: return null, n("energy_tax_per_unit") ?: return null,
                n("extra_tax_per_unit") ?: return null, n("fixed_per_year") ?: return null, n("grid_per_year") ?: return null,
                n("meter_per_year") ?: return null, n("rent_per_year") ?: return null, n("reduction_per_year") ?: return null,
                s("note") ?: "",
            )
        }
        return rows
    }

    /**
     * Vingerafdruk van de tariefvelden van een leverancier (unit_price t/m reduction_per_year en is_dynamic, bedragen
     * afgerond op 6 decimalen). Gelijk = de gebruiker heeft niets aangepast ten opzichte van het sjabloon.
     */
    fun fingerprint(s: Supplier): String {
        fun r(v: Double) = round(v * 1_000_000.0).toLong().toString()
        return listOf(
            r(s.unitPrice), r(s.dynamicMarkup), r(s.energyTaxPerUnit), r(s.extraTaxPerUnit), r(s.fixedPerYear),
            r(s.gridPerYear), r(s.meterPerYear), r(s.rentPerYear), r(s.reductionPerYear), s.isDynamic.toString(),
        ).joinToString("|")
    }
}
