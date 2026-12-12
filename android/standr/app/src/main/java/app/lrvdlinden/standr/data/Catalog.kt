package app.lrvdlinden.standr.data

/**
 * Ingebouwde leveranciers en tarieven 2026 (incl. btw). Gelijk aan Shared/Model/Catalog.swift van de iOS-app.
 * Wie een ander contract heeft, past de tarieven aan of maakt een eigen leverancier.
 */
object Tariffs {
    const val YEAR = 2026
    const val ENERGY_TAX_ELECTRICITY = 0.1108
    const val ENERGY_TAX_GAS = 0.7268
    const val REDUCTION = 628.96
    const val TAP_WATER_TAX = 0.477
    const val GRID_ELECTRICITY = 462.0
    const val GRID_GAS = 262.0

    private fun electricity(name: String, dynamic: Boolean, fixedPerMonth: Double, unitPrice: Double = 0.27) = Supplier(
        id = "tpl-stroom-$name", name = name, utility = Utility.STROOM, isDynamic = dynamic,
        unitPrice = unitPrice, dynamicMarkup = if (dynamic) 0.0242 else 0.0,
        energyTaxPerUnit = if (dynamic) ENERGY_TAX_ELECTRICITY else 0.0,
        fixedPerYear = fixedPerMonth * 12, gridPerYear = GRID_ELECTRICITY, reductionPerYear = REDUCTION,
        note = if (dynamic) "Dynamisch: marktprijs + opslag + energiebelasting." else "Vast of variabel tarief: controleer je contract.",
    )

    private fun gas(name: String, dynamic: Boolean, fixedPerMonth: Double, unitPrice: Double = 1.38) = Supplier(
        id = "tpl-gas-$name", name = name, utility = Utility.GAS, isDynamic = dynamic,
        unitPrice = unitPrice, dynamicMarkup = if (dynamic) 0.09 else 0.0,
        energyTaxPerUnit = if (dynamic) ENERGY_TAX_GAS else 0.0,
        fixedPerYear = fixedPerMonth * 12, gridPerYear = GRID_GAS,
        note = if (dynamic) "Dynamisch: dagprijs + opslag + energiebelasting." else "Controleer je contract.",
    )

    private fun water(name: String, perM3: Double, fixedPerYear: Double, note: String = "Tarieven 2026") = Supplier(
        id = "tpl-water-$name", name = name, utility = Utility.WATER, unitPrice = perM3,
        extraTaxPerUnit = TAP_WATER_TAX, fixedPerYear = fixedPerYear, note = note,
    )

    /** Warmte 2026: ACM-maximum, ook wat Ennatuurlijk rekent (€ 40,97 per GJ, vast € 615,66, meet € 33,73). */
    private fun heat(name: String) = Supplier(
        id = "tpl-warmte-$name", name = name, utility = Utility.WARMTE, year = 2026, unitPrice = 40.97,
        fixedPerYear = 615.66, meterPerYear = 33.73, rentPerYear = 178.51,
        note = "Tarieven 2026 (ACM-maximum). De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude, " +
            "en is de set van jou, dan betaal je geen huur. Zet hem dan op 0 of op het bedrag van je rekening.",
    )

    /** Warmte 2027: ACM-maximum € 59,31 per GJ en max. € 903,53 vaste kosten in totaal (verdeeld naar rato van 2026). */
    private fun heat2027(name: String) = Supplier(
        id = "tpl-warmte-$name-2027", name = name, utility = Utility.WARMTE, year = 2027, unitPrice = 59.31,
        fixedPerYear = 671.89, meterPerYear = 36.81, rentPerYear = 194.83,
        note = "ACM-maximum 2027, controleer bij je leverancier. De afleverset verschilt per situatie (0 als de set van jou is).",
    )

    /**
     * Water 2027: alleen Vitens heeft de tarieven al bekendgemaakt (€ 1,38 per m³, vastrecht € 58,53, incl. 9% btw).
     * De belasting op leidingwater 2027 is nog niet definitief: voorstel € 0,551 per m³ excl. btw (≈ € 0,601 incl. btw).
     */
    const val TAP_WATER_TAX_2027 = 0.601
    private val waterSuppliers2027 = listOf(
        Supplier(
            id = "tpl-water-Vitens-2027", name = "Vitens", utility = Utility.WATER, year = 2027, unitPrice = 1.38,
            extraTaxPerUnit = TAP_WATER_TAX_2027, fixedPerYear = 58.53,
            note = "Tarieven 2027 van Vitens. De belasting op leidingwater 2027 is nog een verwachting (€ 0,551 excl. btw).",
        ),
    )

    /** Leveranciers met een Tibber-koppeling (ingebouwd en volgens de server). */
    val tibberSuppliers: Set<String> get() = setOf("Tibber") + RemoteCatalog.tibberNames

    private val electricitySuppliers = listOf(
        electricity("Tibber", true, 5.99),
        electricity("Frank Energie", true, 4.99),
        electricity("ANWB Energie", true, 5.99),
        electricity("Zonneplan", true, 6.25),
        electricity("Vattenfall", false, 7.00),
        electricity("Eneco", false, 7.50),
        electricity("Essent", false, 7.25),
        electricity("Greenchoice", false, 7.00),
        electricity("Budget Energie", false, 6.50),
        electricity("Vandebron", false, 8.00),
    )

    private val gasSuppliers = listOf(
        gas("Tibber", true, 5.99),
        gas("Frank Energie", true, 4.99),
        gas("ANWB Energie", true, 5.99),
        gas("Vattenfall", false, 7.00),
        gas("Eneco", false, 7.50),
        gas("Essent", false, 7.25),
        gas("Greenchoice", false, 7.00),
        gas("Budget Energie", false, 6.50),
    )

    private val waterSuppliers = listOf(
        water("Vitens", 1.34, 56.68),
        water("Dunea", 1.58, 98.55),
        water("WML", 1.28, 90.00, "Controleer het vastrecht op je rekening."),
        water("Brabant Water", 1.20, 75.00, "Controleer de tarieven op je rekening."),
        water("Evides", 1.45, 80.00, "Controleer de tarieven op je rekening."),
        water("Oasen", 1.40, 80.00, "Controleer de tarieven op je rekening."),
        water("PWN", 1.75, 75.00, "Controleer de tarieven op je rekening."),
        water("Waternet", 1.40, 70.00, "Controleer de tarieven op je rekening."),
        water("Waterbedrijf Groningen", 1.05, 80.00, "Controleer de tarieven op je rekening."),
        water("WMD Drinkwater", 1.10, 105.00, "Controleer de tarieven op je rekening."),
    )

    private val heatNames = listOf("Ennatuurlijk", "Vattenfall", "Eneco", "HVC", "Firan")
    private val heatSuppliers = heatNames.map(::heat)
    private val heatSuppliers2027 = heatNames.map(::heat2027)

    /** Jaren waarvoor er (ook) ingebouwde tarieven zijn naast [YEAR]. */
    private val BUNDLED_EXTRA_YEARS = listOf(2027)

    // --- Ingebouwde lijst (terugval als de server niet bereikbaar is of nog nooit is opgehaald) ---

    private fun bundledTemplates(u: Utility): List<Supplier> = when (u) {
        Utility.STROOM -> electricitySuppliers
        Utility.GAS -> gasSuppliers
        Utility.WATER -> waterSuppliers
        Utility.WARMTE -> heatSuppliers
    }

    /** Ingebouwd sjabloon van een leverancier voor een jaar (zonder servergegevens). */
    fun bundledTemplate(name: String, u: Utility, year: Int): Supplier? = when {
        year == YEAR -> bundledTemplates(u).firstOrNull { it.name.equals(name, ignoreCase = true) }
        u == Utility.WARMTE && year == 2027 -> heatSuppliers2027.firstOrNull { it.name.equals(name, ignoreCase = true) }
        u == Utility.WATER && year == 2027 -> waterSuppliers2027.firstOrNull { it.name.equals(name, ignoreCase = true) }
        else -> null
    }

    private fun bundledYears(u: Utility): Set<Int> = setOf(YEAR) + when (u) {
        Utility.WARMTE, Utility.WATER -> BUNDLED_EXTRA_YEARS
        else -> emptyList()
    }

    // --- Samengevoegd met de server (docs/tariff-catalog.md) ---
    // Een serverrij met dezelfde (voorziening, naam, jaar) vervangt het ingebouwde sjabloon; rijen die alleen op de
    // server staan komen erbij; ingebouwde rijen die niet op de server staan blijven.

    /** Alle jaren met sjablonen voor een voorziening (ingebouwd + server). */
    fun years(u: Utility): Set<Int> = bundledYears(u) + RemoteCatalog.templates.filter { it.utility == u }.map { it.year }

    /** Jaren naast [YEAR] waarvoor de app automatisch records aanmaakt (bv. 2027). */
    fun extraYears(u: Utility): List<Int> = years(u).filter { it != YEAR }.sorted()

    /** Sjablonen van een jaar, in de volgorde van de ingebouwde lijst en daarna de nieuwe van de server. */
    fun templates(u: Utility, year: Int): List<Supplier> {
        val remote = RemoteCatalog.templates.filter { it.utility == u && it.year == year }
        val bundled = when (year) {
            YEAR -> bundledTemplates(u)
            else -> (heatSuppliers2027 + waterSuppliers2027).filter { it.utility == u && it.year == year }
        }
        val merged = bundled.map { b -> remote.firstOrNull { it.name.equals(b.name, ignoreCase = true) } ?: b }
        val extra = remote.filter { r -> bundled.none { it.name.equals(r.name, ignoreCase = true) } }
        return merged + extra
    }

    /** Keuzelijst van het huidige tariefjaar. */
    fun templates(u: Utility): List<Supplier> = templates(u, YEAR)

    fun template(name: String, u: Utility): Supplier? = template(name, u, YEAR)

    /** Sjabloon van een leverancier voor een bepaald jaar (server, anders ingebouwd), of null. */
    fun template(name: String, u: Utility, year: Int): Supplier? =
        RemoteCatalog.templates.firstOrNull { it.utility == u && it.year == year && it.name.equals(name, ignoreCase = true) }
            ?: bundledTemplate(name, u, year)
}

/** Voorstel voor netbeheerder en waterbedrijf op basis van de provincie. Altijd te wijzigen. */
object Region {
    fun gridOperator(province: String): String = when (province.lowercase()) {
        "gelderland", "noord-holland", "friesland", "fryslân", "flevoland" -> "Liander"
        "groningen", "drenthe", "overijssel", "limburg", "noord-brabant" -> "Enexis"
        "zuid-holland", "utrecht", "zeeland" -> "Stedin"
        else -> "Liander"
    }

    fun waterCompany(province: String, city: String): String {
        val c = city.lowercase()
        if (c == "amsterdam") return "Waternet"
        return when (province.lowercase()) {
            "gelderland", "overijssel", "flevoland", "friesland", "fryslân", "utrecht" -> "Vitens"
            "groningen" -> "Waterbedrijf Groningen"
            "drenthe" -> "WMD Drinkwater"
            "noord-brabant" -> "Brabant Water"
            "limburg" -> "WML"
            "zeeland" -> "Evides"
            "zuid-holland" -> if (c in setOf("rotterdam", "dordrecht", "schiedam")) "Evides" else "Dunea"
            "noord-holland" -> "PWN"
            else -> "Vitens"
        }
    }
}
