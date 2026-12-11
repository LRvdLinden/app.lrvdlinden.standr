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

    private fun heat(name: String) = Supplier(
        id = "tpl-warmte-$name", name = name, utility = Utility.WARMTE, unitPrice = 40.97,
        fixedPerYear = 615.66, meterPerYear = 33.73, rentPerYear = 178.51,
        note = "ACM-maximum 2026. In 2027 stijgt het maximum naar € 59,31 per GJ.",
    )

    /** Leveranciers met een Tibber-koppeling. */
    val tibberSuppliers = setOf("Tibber")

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

    private val heatSuppliers = listOf("Ennatuurlijk", "Vattenfall", "Eneco", "HVC", "Firan").map(::heat)

    fun templates(u: Utility): List<Supplier> = when (u) {
        Utility.STROOM -> electricitySuppliers
        Utility.GAS -> gasSuppliers
        Utility.WATER -> waterSuppliers
        Utility.WARMTE -> heatSuppliers
    }

    fun template(name: String, u: Utility): Supplier? = templates(u).firstOrNull { it.name.equals(name, ignoreCase = true) }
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
