package app.lrvdlinden.standr.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Bewaart alle gegevens als één JSON-bestand op het toestel (niets op een server). */
class Store(context: Context) {
    private val file = File(context.filesDir, "standr.json")
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Is de hele Tibber-historie al een keer opgehaald? */
    var tibberHistoryComplete: Boolean
        get() = prefs.getBoolean("tibber.historyComplete", false)
        set(value) { prefs.edit().putBoolean("tibber.historyComplete", value).apply() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data

    private val secure: SharedPreferences = try {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        context.getSharedPreferences("secure", Context.MODE_PRIVATE)
    }

    private fun load(): AppData = try {
        if (file.exists()) json.decodeFromString<AppData>(file.readText()) else AppData()
    } catch (e: Exception) {
        AppData()
    }

    @Synchronized
    fun update(change: (AppData) -> AppData) {
        val next = change(_data.value)
        _data.value = next
        try {
            val tmp = File(file.parentFile, "standr.json.tmp")
            tmp.writeText(json.encodeToString(next))
            tmp.renameTo(file)
        } catch (_: Exception) { }
        // Optioneel account: na een wijziging (met 2 s vertraging) synchroniseren.
        Account.onLocalChange()
    }

    init {
        ensureYearRecords()
        removeDuplicates()
    }

    /**
     * Ruimt dubbele leveranciers op: zelfde voorziening, naam, jaar en soort, met precies dezelfde tarieven (ontstaan als
     * twee toestellen, of app en site, hetzelfde tarief los aanmaken). Het record dat in gebruik is blijft staan, anders
     * dat met het kleinste id (zelfde regel als de accountsync en de iOS-app). Records met andere waarden blijven altijd
     * staan. Met een account gaat het verwijderen als tombstone mee naar de server.
     */
    fun removeDuplicates() {
        val d = _data.value
        val used = d.setups.mapNotNull { it.supplierId }.toSet()
        val drop = mutableMapOf<String, String>() // verwijderd id -> behouden id
        d.suppliers.groupBy { "${it.utility}|${it.name.lowercase()}|${it.year}|${it.isCustom}" }.values
            .filter { it.size > 1 }
            .forEach { group ->
                val sorted = group.sortedWith(compareBy<Supplier>({ if (it.id in used) 0 else 1 }, { it.id.lowercase() }))
                val keep = sorted.first()
                val fp = RemoteCatalog.fingerprint(keep)
                sorted.drop(1).filter { RemoteCatalog.fingerprint(it) == fp }.forEach { drop[it.id] = keep.id }
            }
        if (drop.isEmpty()) return
        update { cur ->
            cur.copy(
                suppliers = cur.suppliers.filter { it.id !in drop },
                setups = cur.setups.map { st -> st.supplierId?.let { drop[it] }?.let { st.copy(supplierId = it) } ?: st },
            )
        }
    }

    /** Maakt voor de gekozen (ingebouwde) leveranciers automatisch de records van volgende jaren aan, bv. warmte 2027. */
    fun ensureYearRecords() {
        val d = _data.value
        var list = d.suppliers
        for (u in d.activeUtilities) {
            val base = d.supplier(u) ?: continue
            if (base.isCustom) continue
            for (y in Tariffs.extraYears(u)) {
                if (base.year == y) continue
                if (list.none { it.utility == u && it.year == y && !it.isCustom && it.name.equals(base.name, ignoreCase = true) }) {
                    Tariffs.template(base.name, u, y)?.let { t ->
                        list = list + t.copy(id = java.util.UUID.randomUUID().toString(), templateFingerprint = RemoteCatalog.fingerprint(t))
                    }
                }
            }
        }
        if (list.size != d.suppliers.size) update { it.copy(suppliers = list) }
    }

    /**
     * Neemt nieuwe sjabloontarieven (van de server) over in records van ingebouwde leveranciers, maar alleen als de
     * gebruiker die records niet heeft aangepast (docs/tariff-catalog.md):
     * - met vingerafdruk: alleen als de huidige tarieven nog precies die vingerafdruk hebben;
     * - zonder vingerafdruk (records van vóór deze versie): alleen als ze exact gelijk zijn aan het ingebouwde sjabloon.
     * Eigen leveranciers, aangepaste tarieven en alle andere gegevens blijven altijd zoals ze zijn.
     */
    fun applyTemplateUpdates() {
        val d = _data.value
        var changed = false
        val list = d.suppliers.map { s ->
            if (s.isCustom) return@map s
            val t = Tariffs.template(s.name, s.utility, s.year) ?: return@map s
            val current = RemoteCatalog.fingerprint(s)
            val target = RemoteCatalog.fingerprint(t)
            // Al precies gelijk aan het sjabloon (bv. op een ander toestel bijgewerkt en gesynchroniseerd): alleen de
            // vingerafdruk vastleggen, de tarieven blijven zoals ze zijn.
            if (current == target) {
                if (s.templateFingerprint == target) return@map s
                changed = true
                return@map s.copy(templateFingerprint = target)
            }
            val unmodified = when (val fp = s.templateFingerprint) {
                null -> Tariffs.bundledTemplate(s.name, s.utility, s.year)?.let { RemoteCatalog.fingerprint(it) == current } ?: false
                else -> fp == current
            }
            if (!unmodified) return@map s
            changed = true
            s.copy(
                isDynamic = t.isDynamic, unitPrice = t.unitPrice, dynamicMarkup = t.dynamicMarkup,
                energyTaxPerUnit = t.energyTaxPerUnit, extraTaxPerUnit = t.extraTaxPerUnit, fixedPerYear = t.fixedPerYear,
                gridPerYear = t.gridPerYear, meterPerYear = t.meterPerYear, rentPerYear = t.rentPerYear,
                reductionPerYear = t.reductionPerYear, note = t.note, templateFingerprint = target,
            )
        }
        if (changed) update { it.copy(suppliers = list) }
    }

    var tibberToken: String?
        get() = secure.getString("tibber.token", null)?.takeIf { it.isNotBlank() }
        set(value) { secure.edit().putString("tibber.token", value).apply() }

    // HomeWizard: token (API v2) en de SHA-256 van het certificaat van de meter, per serienummer, versleuteld.
    fun homeWizardToken(id: String): String? = secure.getString("hw.$id.token", null)?.takeIf { it.isNotBlank() }
    fun homeWizardPin(id: String): String? = secure.getString("hw.$id.pin", null)?.takeIf { it.isNotBlank() }
    fun setHomeWizardSecret(id: String, token: String?, pin: String?) {
        secure.edit().apply {
            if (token == null) remove("hw.$id.token") else putString("hw.$id.token", token)
            if (pin == null) remove("hw.$id.pin") else putString("hw.$id.pin", pin)
        }.apply()
    }

    fun saveHomeWizard(device: HomeWizardDevice) = update { d ->
        val list = if (d.homeWizard.any { it.id == device.id }) d.homeWizard.map { if (it.id == device.id) device else it } else d.homeWizard + device
        d.copy(homeWizard = list)
    }

    fun removeHomeWizard(id: String) {
        setHomeWizardSecret(id, null, null)
        update { d -> d.copy(homeWizard = d.homeWizard.filter { it.id != id }) }
    }

    // Handige bewerkingen

    fun setSetup(u: Utility, change: (UtilitySetup) -> UtilitySetup) = update { d ->
        d.copy(setups = Utility.entries.map { if (it == u) change(d.setup(it)) else d.setup(it) })
    }

    /** Kies een leverancier: een kopie van de ingebouwde tarieven die je daarna kunt aanpassen. */
    fun chooseSupplier(u: Utility, template: Supplier) = update { d ->
        val copy = template.copy(id = java.util.UUID.randomUUID().toString(), templateFingerprint = RemoteCatalog.fingerprint(template))
        val old = d.setup(u).supplierId
        d.copy(
            suppliers = d.suppliers.filter { it.id != old || it.isCustom } + copy,
            setups = d.setups.map { if (it.utility == u) it.copy(supplierId = copy.id) else it },
        )
    }.also { ensureYearRecords() }

    fun saveSupplier(s: Supplier, select: Boolean) = update { d ->
        val list = if (d.suppliers.any { it.id == s.id }) d.suppliers.map { if (it.id == s.id) s else it } else d.suppliers + s
        d.copy(suppliers = list, setups = if (select) d.setups.map { if (it.utility == s.utility) it.copy(supplierId = s.id) else it } else d.setups)
    }

    fun deleteSupplier(id: String) = update { d ->
        d.copy(suppliers = d.suppliers.filter { it.id != id }, setups = d.setups.map { if (it.supplierId == id) it.copy(supplierId = null) else it })
    }

    fun setBilling(u: Utility, change: (BillingSettings) -> BillingSettings) = update { d ->
        val next = change(d.billing(u))
        d.copy(billings = d.billings.filter { it.utility != u } + next)
    }

    fun addReading(r: Reading) = update { it.copy(readings = it.readings + r) }
    fun deleteReading(id: String) = update { d -> d.copy(readings = d.readings.filter { it.id != id }) }

    /**
     * Automatische metingen (Tibber) bijwerken: één per dag. Dagen die in [items] zitten worden vervangen,
     * oudere opgehaalde dagen en eigen invoer blijven staan.
     */
    fun replaceAutomatic(u: Utility, items: List<Reading>) = update { d ->
        val days = items.map { (it.periodStart ?: it.date).toLocalDate() }.toSet()
        // Bestaande dagen houden hun id (anders telt elke Tibber-ronde als nieuwe metingen bij het synchroniseren).
        val existing = d.readings.filter { it.utility == u && it.kind == ReadingKind.AUTOMATISCH }
            .associateBy { (it.periodStart ?: it.date).toLocalDate() }
        val keep = d.readings.filter { !(it.utility == u && it.kind == ReadingKind.AUTOMATISCH && (it.periodStart ?: it.date).toLocalDate() in days) }
        val merged = items.map { n -> existing[(n.periodStart ?: n.date).toLocalDate()]?.let { o -> n.copy(id = o.id) } ?: n }
        d.copy(readings = keep + merged)
    }

    fun addOneOff(o: OneOffCost) = update { it.copy(oneOffs = it.oneOffs + o) }
    fun deleteOneOff(id: String) = update { d -> d.copy(oneOffs = d.oneOffs.filter { it.id != id }) }
}
