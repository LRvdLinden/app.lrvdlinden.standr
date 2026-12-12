package app.lrvdlinden.standr.data

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToLong

/** Hoe je een voorziening betaalt. Gelijk aan Settlement.swift van de iOS-app. */
@Serializable
enum class BillingMode(val label: String, val explanation: String) {
    VOORSCHOT("Voorschot + jaarafrekening",
        "Je betaalt een vast termijnbedrag. Eén keer per jaar volgt de jaarafrekening: bijbetalen of terugkrijgen."),
    WERKELIJK("Elke maand werkelijk verbruik",
        "Geen jaarafrekening: je betaalt elke maand je werkelijke verbruik.");

    companion object {
        /** Leveranciers met dynamische contracten die elke maand het werkelijke verbruik afrekenen. */
        val MONTHLY_ACTUAL_SUPPLIERS = setOf("tibber", "frank energie", "anwb energie", "zonneplan")

        /**
         * Standaard betaalwijze: water, stadsverwarming (bv. Ennatuurlijk: vast maandvoorschot) en niet-dynamische
         * energie hebben een voorschot + jaarafrekening; alleen dynamische leveranciers rekenen elke maand werkelijk af.
         */
        fun default(u: Utility, supplier: Supplier?): BillingMode = when {
            u == Utility.WATER || u == Utility.WARMTE -> VOORSCHOT
            supplier != null && (supplier.isDynamic || supplier.name.trim().lowercase() in MONTHLY_ACTUAL_SUPPLIERS) -> WERKELIJK
            else -> VOORSCHOT
        }
    }
}

@Serializable
data class BillingSettings(
    val utility: Utility,
    val mode: BillingMode = BillingMode.VOORSCHOT,
    val advanceAmount: Double = 0.0,
    val advancesPerYear: Int = 12,
    /** Maand van de jaarafrekening (1–12), 0 = nog niet gekozen. */
    val settlementMonth: Int = 0,
    /** Alleen bij stroom: één termijnbedrag voor stroom en gas bij dezelfde leverancier. */
    val combinedWithGas: Boolean = false,
    /** Heeft de gebruiker de betaalwijze zelf gekozen? Zo niet, dan volgt die uit voorziening + leverancier. */
    val modeChosen: Boolean = false,
) {
    /** Voor de indicatie is alleen het voorschot nodig. Zonder afrekenmaand rekent Standr vanaf de eerste meting. */
    val isComplete: Boolean get() = advanceAmount > 0
    val hasSettlementMonth: Boolean get() = settlementMonth in 1..12

    /** Valt er een termijn in maand [index] (0..11) van de periode? n termijnen gelijk over 12 maanden. */
    fun hasAdvance(index: Int): Boolean {
        val n = advancesPerYear.coerceIn(1, 12)
        return (index + 1) * n / 12 > index * n / 12
    }

    companion object {
        val frequencies = listOf(12 to "Per maand (12×)", 10 to "10× per jaar", 6 to "Per 2 maanden (6×)", 4 to "Per kwartaal (4×)")
        fun frequencyLabel(n: Int) = frequencies.firstOrNull { it.first == n }?.second ?: "$n× per jaar"
    }
}

enum class SettlementConfidence(val label: String) {
    LAAG("Zekerheid laag: nog minder dan 3 maanden gegevens"),
    GEMIDDELD("Zekerheid gemiddeld"),
    HOOG("Zekerheid hoog: bijna een heel jaar gegevens"),
}

data class SettlementResult(
    val utilities: List<Utility>,
    val periodStart: LocalDate,
    val periodEndExclusive: LocalDate,
    val settlementMonth: YearMonth,
    val costSoFar: Double,
    val costRest: Double,
    val oneOffs: Double,
    val advancesCount: Int,
    val advanceAmount: Double,
    val monthsOfData: Double,
    val confidence: SettlementConfidence,
    /** Per maand van de periode: kosten, voorschot en status. */
    val months: List<SettlementMonth> = emptyList(),
    /** Betaalde voorschotten t/m de huidige maand. */
    val advancesPaidSoFar: Double = 0.0,
    /** Afrekenmaand niet ingevuld: periode vanaf de eerste meting. */
    val settlementMonthAssumed: Boolean = false,
) {
    /** > 0: meer verbruikt dan betaald, < 0: meer betaald dan verbruikt. */
    val balanceSoFar get() = costSoFar - advancesPaidSoFar
    val isAheadSoFar get() = balanceSoFar < 0
    private val roundedSoFar: String get() = Format.euro(abs(balanceSoFar).roundToLong().toDouble()).removeSuffix(",00")

    /** Regel op de kaart in Overzicht. */
    val soFarShort: String get() = when {
        abs(balanceSoFar) < 5 -> "Tot nu toe: voorschot ≈ verbruik"
        isAheadSoFar -> "Tot nu toe ~ $roundedSoFar te veel betaald"
        else -> "Tot nu toe ~ $roundedSoFar te weinig betaald"
    }

    val soFarText: String get() = when {
        abs(balanceSoFar) < 5 -> "Tot nu toe: verbruik en voorschot zijn ongeveer gelijk."
        isAheadSoFar -> "Tot nu toe ~ $roundedSoFar meer betaald dan verbruikt"
        else -> "Tot nu toe ~ $roundedSoFar meer verbruikt dan betaald"
    }

    val totalCost get() = costSoFar + costRest
    val advancesTotal get() = advanceAmount * advancesCount
    /** > 0: bijbetalen, < 0: terugkrijgen. */
    val difference get() = totalCost - advancesTotal
    val advice get() = if (advancesCount > 0) totalCost / advancesCount else 0.0
    val isRefund get() = difference < 0
    val isEven get() = abs(difference) < 5

    /** "Afrekening mrt 2027" */
    val monthLabel: String get() = "Afrekening " + settlementMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", NL)).replace(".", "")

    private val rounded: String get() = Format.euro(abs(difference).roundToLong().toDouble()).removeSuffix(",00")

    /** "~ € 84 terug" of "~ € 120 bijbetalen" */
    val shortText: String get() = when { isEven -> "~ quitte"; isRefund -> "~ $rounded terug"; else -> "~ $rounded bijbetalen" }

    val sentence: String get() = when {
        isEven -> "Indicatie: je speelt ongeveer quitte."
        isRefund -> "Indicatie: ongeveer $rounded terug."
        else -> "Indicatie: ongeveer $rounded bijbetalen."
    }

    companion object {
        const val DISCLAIMER = "Dit is een indicatie. De echte jaarafrekening hangt af van de meterstanden en tarieven die je leverancier gebruikt."
        const val BIG_DISCLAIMER_TITLE = "Alleen een indicatie"
        const val BIG_DISCLAIMER = "Alle bedragen in Standr zijn schattingen op basis van wat jij invult en de tarieven in de app. Je leverancier rekent met eigen meterstanden, exacte tarieven, kortingen en data. De echte jaarafrekening kan dus flink afwijken. Aan deze indicatie kun je geen rechten ontlenen."
        const val OVERVIEW_NOTICE = "Alle bedragen zijn een indicatie. Je leverancier rekent met eigen meterstanden en tarieven."
    }
}

/** Eén maand in de afrekenperiode. */
data class SettlementMonth(
    val month: YearMonth,
    val cost: Double,
    val advance: Double,
    val isPast: Boolean,
    val isCurrent: Boolean,
    val hasMeasuredData: Boolean,
) {
    /** > 0: duurder dan het voorschot. */
    val difference get() = cost - advance
    val status: String get() = when {
        isCurrent -> "lopende maand"
        !isPast -> "verwacht"
        hasMeasuredData -> "gemeten"
        else -> "geschat"
    }
}

sealed class SettlementStatus {
    data object NoSettlement : SettlementStatus()
    data object Incomplete : SettlementStatus()
    data object CombinedWithElectricity : SettlementStatus()
    data class Ready(val result: SettlementResult) : SettlementStatus()
}

object Settlement {
    /** De afrekenperiode: 12 maanden die eindigen met de eerstvolgende afrekenmaand (inclusief). */
    fun period(settlementMonth: Int, today: LocalDate = LocalDate.now(ZONE)): Pair<LocalDate, YearMonth>? {
        if (settlementMonth !in 1..12) return null
        val year = if (settlementMonth >= today.monthValue) today.year else today.year + 1
        val month = YearMonth.of(year, settlementMonth)
        val end = month.plusMonths(1).atDay(1)
        return end.minusMonths(12) to month
    }

    fun status(u: Utility, data: AppData, market: Double?, now: ZonedDateTime = ZonedDateTime.now(ZONE)): SettlementStatus {
        if (!data.setup(u).isActive) return SettlementStatus.Incomplete
        val billing = data.billing(u)
        val stroom = data.billing(Utility.STROOM)
        if (u == Utility.GAS && stroom.combinedWithGas && stroom.mode == BillingMode.VOORSCHOT && data.setup(Utility.STROOM).isActive)
            return SettlementStatus.CombinedWithElectricity
        if (billing.mode != BillingMode.VOORSCHOT) return SettlementStatus.NoSettlement
        val today = now.toLocalDate()
        if (!billing.isComplete) return SettlementStatus.Incomplete

        val group = buildList {
            add(u)
            if (u == Utility.STROOM && billing.combinedWithGas && data.setup(Utility.GAS).isActive) add(Utility.GAS)
        }
        // Zonder afrekenmaand: de periode begint in de maand van de eerste meting (ouder dan een jaar: lopende periode).
        var assumed = false
        val (start, month) = period(billing.settlementMonth, today) ?: run {
            val firstDay = group.mapNotNull { UsageEngine.daily(data.readings(it)).keys.minOrNull() }.minOrNull() ?: today
            var s0 = YearMonth.from(firstDay).atDay(1)
            while (!s0.plusMonths(12).isAfter(today)) s0 = s0.plusMonths(12)
            assumed = true
            s0 to YearMonth.from(s0.plusMonths(11))
        }
        val end = month.plusMonths(1).atDay(1)
        val monthCost = DoubleArray(12)
        val monthMeasured = BooleanArray(12)
        fun monthIndex(d: LocalDate): Int =
            java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(d)).toInt().coerceIn(0, 11)
        var soFar = 0.0
        var rest = 0.0
        var coveredDays = 0.0
        for (g in group) {
            val daily = UsageEngine.daily(data.readings(g))
            val actualCosts = UsageEngine.dailyCost(data.readings(g))
            val first = daily.keys.minOrNull()
            val last = daily.keys.maxOrNull()
            val average = UsageEngine.averagePerDay(daily, 30, today)
                ?: if (daily.isEmpty()) 0.0 else daily.values.sum() / daily.size
            // Prijs per jaar: een periode over de jaarwissel rekent elke dag met het tarief van zijn eigen jaar.
            val thisYear = today.year
            val priceByYear = HashMap<Int, Double>()
            fun price(year: Int) = priceByYear.getOrPut(year) {
                data.supplierFor(g, year)?.effectiveUnitPrice(if (g == Utility.STROOM && year == thisYear) market else null) ?: 0.0
            }
            var day = start
            while (day.isBefore(end)) {
                val measured = first != null && last != null && !day.isBefore(first) && !day.isAfter(last)
                val usage = when {
                    measured -> {
                        if (g == u) coveredDays += 1
                        daily[day] ?: 0.0
                    }
                    daily[day.minusYears(1)] != null -> daily[day.minusYears(1)]!!
                    else -> average
                }
                // Echte kosten van de leverancier (Tibber) als die er zijn, anders verbruik × prijs.
                val cost = (if (measured) actualCosts[day] else null) ?: (usage * price(day.year))
                if (day.isBefore(today)) soFar += cost else rest += cost
                monthCost[monthIndex(day)] += cost
                if (measured) monthMeasured[monthIndex(day)] = true
                day = day.plusDays(1)
            }
            // Vaste kosten (min vermindering energiebelasting) per maand, naar rato tot vandaag.
            var m = YearMonth.from(start)
            while (m.atDay(1).isBefore(end)) {
                val fixed = data.supplierFor(g, m.year)?.let { it.fixedPerMonth - it.reductionPerYear / 12 } ?: 0.0
                val mStart = m.atDay(1).atStartOfDay(ZONE)
                val mEnd = m.plusMonths(1).atDay(1).atStartOfDay(ZONE)
                val total = java.time.Duration.between(mStart, mEnd).seconds.toDouble()
                val elapsed = (java.time.Duration.between(mStart, now).seconds / total).coerceIn(0.0, 1.0)
                soFar += fixed * elapsed
                rest += fixed * (1 - elapsed)
                monthCost[monthIndex(m.atDay(1))] += fixed
                m = m.plusMonths(1)
            }
        }
        val nowMs = now.toInstant().toEpochMilli()
        val startMs = start.startMillis()
        val endMs = end.startMillis()
        val list = data.oneOffs.filter { it.utility in group && it.date in startMs until endMs }
        val past = list.filter { it.date < nowMs }.sumOf { it.amount }
        val future = list.filter { it.date >= nowMs }.sumOf { it.amount }
        soFar += past
        rest += future
        for (o in list) {
            val d = java.time.Instant.ofEpochMilli(o.date).atZone(ZONE).toLocalDate()
            monthCost[monthIndex(d)] += o.amount
        }
        val currentMonth = YearMonth.from(today)
        var paidSoFar = 0.0
        val monthRows = (0 until 12).map { i ->
            val ym = YearMonth.from(start).plusMonths(i.toLong())
            val advance = if (billing.hasAdvance(i)) billing.advanceAmount else 0.0
            val isPast = ym.isBefore(currentMonth)
            val isCurrent = ym == currentMonth
            if (isPast || isCurrent) paidSoFar += advance
            SettlementMonth(ym, monthCost[i], advance, isPast, isCurrent, monthMeasured[i])
        }
        val monthsData = coveredDays / 30.4
        val confidence = when { monthsData < 3 -> SettlementConfidence.LAAG; monthsData < 9 -> SettlementConfidence.GEMIDDELD; else -> SettlementConfidence.HOOG }
        return SettlementStatus.Ready(
            SettlementResult(group, start, end, month, soFar, rest, past + future, billing.advancesPerYear, billing.advanceAmount,
                monthsData, confidence, monthRows, paidSoFar, assumed)
        )
    }
}


/** Eén maand bij een contract dat elke maand het werkelijke verbruik afrekent (zoals Tibber). Gelijk aan iOS. */
data class MonthlyBill(
    val month: YearMonth,
    val usage: Double,
    /** Kosten van het verbruik: het echte bedrag van de leverancier waar dat er is, anders berekend. */
    val usageCost: Double,
    /** Vaste kosten, netbeheer en vermindering energiebelasting uit het tarief (lopende maand: tot nu toe). */
    val fixed: Double,
    val oneOff: Double,
    val dataDays: Int,
    val actualDays: Int,
    val isCurrent: Boolean,
) {
    val total get() = usageCost + fixed + oneOff
    /** Alle dagen met verbruik hebben het echte bedrag van de leverancier. */
    val isActual get() = dataDays > 0 && actualDays == dataDays
    val averagePrice: Double? get() = if (usage > 0) usageCost / usage else null
    val source: String get() = when {
        isActual -> "echt"
        actualDays > 0 -> "$actualDays van $dataDays dagen echt"
        else -> "berekend"
    }

    companion object {
        const val FOOTER_ACTUAL = "‘Echt’ is het bedrag dat Tibber per dag rekent voor je stroom, inclusief energiebelasting, inkoopvergoeding en btw. Vaste leveringskosten, netbeheerkosten en de vermindering energiebelasting komen uit je tarief en zijn een indicatie."
        const val FOOTER_CALCULATED = "Berekend met je verbruik en tarief. Alle bedragen zijn een indicatie."
    }
}

/** Maandafrekeningen vanaf de eerste meting (hoogstens [maxMonths] terug), nieuwste eerst. */
fun Settlement.monthlyBills(u: Utility, data: AppData, market: Double?, maxMonths: Int = 36,
                            now: ZonedDateTime = ZonedDateTime.now(ZONE)): List<MonthlyBill> {
    val readings = data.readings(u)
    val daily = UsageEngine.daily(readings)
    val costs = UsageEngine.dailyCost(readings)
    val firstDay = (daily.keys + costs.keys).minOrNull() ?: return emptyList()
    val today = now.toLocalDate()
    val current = YearMonth.from(today)
    var m = YearMonth.from(firstDay)
    val limit = current.minusMonths((maxMonths - 1).toLong())
    if (m.isBefore(limit)) m = limit
    val bills = mutableListOf<MonthlyBill>()
    while (!m.isAfter(current)) {
        val from = m.atDay(1)
        val until = m.plusMonths(1).atDay(1)
        val isCurrent = m == current
        val elapsed = if (isCurrent) {
            val total = java.time.Duration.between(from.atStartOfDay(ZONE), until.atStartOfDay(ZONE)).seconds.toDouble()
            (java.time.Duration.between(from.atStartOfDay(ZONE), now).seconds / total).coerceIn(0.0, 1.0)
        } else 1.0
        val days = daily.keys.filter { !it.isBefore(from) && it.isBefore(until) }
        val fromMs = from.startMillis()
        val untilMs = until.startMillis()
        bills += MonthlyBill(
            month = m,
            usage = UsageEngine.sum(daily, from, until),
            usageCost = Costs.usageCost(data, u, from, until, if (isCurrent) market else null, daily, costs),
            fixed = Costs.fixedNet(data.supplierFor(u, m.year)) * elapsed,
            oneOff = data.oneOffs.filter { it.utility == u && it.date in fromMs until untilMs }.sumOf { it.amount },
            dataDays = days.size,
            actualDays = days.count { costs[it] != null },
            isCurrent = isCurrent,
        )
        m = m.plusMonths(1)
    }
    return bills.reversed()
}
