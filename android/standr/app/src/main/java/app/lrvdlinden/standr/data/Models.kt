package app.lrvdlinden.standr.data

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import java.util.UUID

/** De vier nutsvoorzieningen die Standr bijhoudt. */
@Serializable
enum class Utility(val title: String, val unit: String, val decimals: Int, val argb: Long) {
    STROOM("Stroom", "kWh", 0, 0xFF7ED321),
    GAS("Gas", "m³", 1, 0xFFD83CF2),
    WATER("Water", "m³", 2, 0xFF3B82F6),
    WARMTE("Stadsverwarming", "GJ", 2, 0xFFF2683A);

    val shortTitle: String get() = if (this == WARMTE) "Warmte" else title
    val color: Color get() = Color(argb)
    val supportsAutomatic: Boolean get() = this == STROOM || this == GAS
}

/** Hoe het verbruik van een voorziening binnenkomt. */
@Serializable
enum class InputMode(val label: String, val explanation: String) {
    STAND("Meterstand", "Je vult de stand van de meter in. Standr rekent het verbruik uit."),
    VERBRUIK("Verbruik", "Je vult zelf het verbruik in, bijvoorbeeld van je jaarafrekening."),
    AUTOMATISCH("Automatisch", "Standr haalt je verbruik op via Tibber. Je kunt het altijd controleren en aanpassen.")
}

@Serializable
enum class ReadingKind { STAND, VERBRUIK, AUTOMATISCH }

/** Eén meting: een meterstand, een zelf ingevuld verbruik of een automatisch opgehaald verbruik. */
@Serializable
data class Reading(
    val id: String = UUID.randomUUID().toString(),
    val utility: Utility,
    val kind: ReadingKind,
    /** Moment van de stand, of het einde van de periode bij verbruik (epoch ms). */
    val date: Long,
    /** Begin van de periode bij verbruik en automatisch. */
    val periodStart: Long? = null,
    val value: Double,
    /** Bij een meterwissel: deze stand is de beginstand van een nieuwe meter. */
    val isNewMeter: Boolean = false,
    val note: String = "",
    /** Echte kosten van deze periode volgens de leverancier (Tibber: energie incl. energiebelasting en btw). Leeg = berekenen. */
    val cost: Double? = null,
)

/** Een leverancier met zijn tarieven voor één jaar (alle bedragen incl. btw). */
@Serializable
data class Supplier(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val utility: Utility,
    val year: Int = Tariffs.YEAR,
    val isCustom: Boolean = false,
    val isDynamic: Boolean = false,
    val unitPrice: Double = 0.0,
    val dynamicMarkup: Double = 0.0,
    val energyTaxPerUnit: Double = 0.0,
    val extraTaxPerUnit: Double = 0.0,
    val fixedPerYear: Double = 0.0,
    val gridPerYear: Double = 0.0,
    val meterPerYear: Double = 0.0,
    val rentPerYear: Double = 0.0,
    val reductionPerYear: Double = 0.0,
    val note: String = "",
    /**
     * Vingerafdruk van de tarieven van het sjabloon waaruit dit record is gemaakt ([RemoteCatalog.fingerprint]).
     * Alleen zolang de huidige tarieven daar nog precies gelijk aan zijn, mag een nieuw sjabloon (van de server) ze
     * bijwerken. Leeg bij eigen leveranciers en records van vóór deze versie. Wordt niet gesynchroniseerd.
     */
    val templateFingerprint: String? = null,
) {
    /** Vaste kosten per maand (zonder vermindering). */
    val fixedPerMonth: Double get() = (fixedPerYear + gridPerYear + meterPerYear + rentPerYear) / 12

    /** Prijs per eenheid die Standr gebruikt; bij dynamisch de live marktprijs als die er is. */
    fun effectiveUnitPrice(market: Double?): Double =
        if (isDynamic && market != null) market + dynamicMarkup + energyTaxPerUnit + extraTaxPerUnit
        else unitPrice + extraTaxPerUnit
}

@Serializable
data class OneOffCost(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val utility: Utility,
    val amount: Double,
    val date: Long,
)

@Serializable
data class UtilitySetup(
    val utility: Utility,
    val isActive: Boolean = false,
    val supplierId: String? = null,
    val mode: InputMode = InputMode.STAND,
)

@Serializable
data class Home(
    val postcode: String = "",
    val houseNumber: String = "",
    val street: String = "",
    val city: String = "",
    val province: String = "",
    val gridOperator: String = "",
    val waterCompany: String = "",
    val heatSupplier: String = "",
) {
    val addressLine: String
        get() = listOf(listOf(street, houseNumber).filter { it.isNotBlank() }.joinToString(" "), city)
            .filter { it.isNotBlank() }.joinToString(", ")
}

/** Alles wat Standr bewaart, als één JSON-bestand op het toestel. */
@Serializable
data class AppData(
    val onboarded: Boolean = false,
    val home: Home = Home(),
    val setups: List<UtilitySetup> = Utility.entries.map { UtilitySetup(it) },
    val suppliers: List<Supplier> = emptyList(),
    val readings: List<Reading> = emptyList(),
    val oneOffs: List<OneOffCost> = emptyList(),
    val appearance: String = "system",
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 9,
    /** Voorschot/jaarafrekening per voorziening. Ontbreekt er een, dan volgt de standaard uit het contract. */
    val billings: List<BillingSettings> = emptyList(),
    /** Gekoppelde HomeWizard-meters (P1 en watermeter). Tokens en certificaten staan versleuteld apart. */
    val homeWizard: List<HomeWizardDevice> = emptyList(),
) {
    /** Voorzieningen waarvan HomeWizard de meterstanden opslaat (geen herinnering nodig). */
    fun homeWizardFed(u: Utility): Boolean = homeWizard.any { it.stores(u) }

    fun billing(u: Utility): BillingSettings {
        val fallback = BillingMode.default(u, supplier(u))
        val stored = billings.firstOrNull { it.utility == u } ?: return BillingSettings(utility = u, mode = fallback)
        // Nooit zelf gekozen: afleiden uit voorziening + leverancier (ook voor eerder opgeslagen instellingen).
        return if (stored.modeChosen) stored else stored.copy(mode = fallback)
    }

    /**
     * Leverancier met de tarieven van een bepaald jaar: het gekozen record als dat jaar klopt, anders een record van
     * dezelfde leverancier voor dat jaar, anders de ingebouwde tarieven van dat jaar, anders het gekozen record.
     */
    fun supplierFor(u: Utility, year: Int): Supplier? {
        val base = supplier(u) ?: return null
        if (base.year == year) return base
        return suppliers.firstOrNull { it.utility == u && it.year == year && it.isCustom == base.isCustom && it.name.equals(base.name, ignoreCase = true) }
            ?: (if (!base.isCustom) Tariffs.template(base.name, u, year) else null)
            ?: base
    }

    /** Leverancier met de tarieven van dit jaar. */
    fun currentSupplier(u: Utility): Supplier? = supplierFor(u, java.time.LocalDate.now(ZONE).year)

    fun setup(u: Utility): UtilitySetup = setups.firstOrNull { it.utility == u } ?: UtilitySetup(u)
    fun supplier(u: Utility): Supplier? = setup(u).supplierId?.let { id -> suppliers.firstOrNull { it.id == id } }
    val activeUtilities: List<Utility> get() = Utility.entries.filter { setup(it).isActive }
    fun readings(u: Utility): List<Reading> = readings.filter { it.utility == u }
}

/** Een gekoppelde HomeWizard-meter in het eigen wifi-netwerk. */
@Serializable
data class HomeWizardDevice(
    /** Serienummer van de meter. */
    val id: String,
    val name: String,
    /** HWE-P1 of HWE-WTR. */
    val productType: String,
    /** IP-adres of hostnaam in het eigen netwerk. */
    val host: String,
    /** 1 = lokale API v1 (http, aan te zetten in de HomeWizard-app), 2 = API v2 (https met token). */
    val apiVersion: Int = 1,
    /** Live verbruik tonen op Overzicht. */
    val live: Boolean = true,
    /** Meterstanden opslaan als metingen. */
    val store: Boolean = true,
    /** Alleen P1: stroom en gas apart aan of uit. */
    val storeStroom: Boolean = true,
    val storeGas: Boolean = true,
) {
    val isP1: Boolean get() = productType.equals("HWE-P1", ignoreCase = true)
    val isWater: Boolean get() = productType.equals("HWE-WTR", ignoreCase = true)
    val typeName: String get() = when { isP1 -> "P1-meter"; isWater -> "Watermeter"; else -> productType }

    /** Slaat deze meter de standen van [u] op? */
    fun stores(u: Utility): Boolean = store && when (u) {
        Utility.STROOM -> isP1 && storeStroom
        Utility.GAS -> isP1 && storeGas
        Utility.WATER -> isWater
        Utility.WARMTE -> false
    }
}
