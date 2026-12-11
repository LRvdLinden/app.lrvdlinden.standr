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
    val isComplete: Boolean get() = advanceAmount > 0 && settlementMonth in 1..12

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
) {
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
        val (start, month) = period(billing.settlementMonth, today) ?: return SettlementStatus.Incomplete
        if (!billing.isComplete) return SettlementStatus.Incomplete
        val end = month.plusMonths(1).atDay(1)

        val group = buildList {
            add(u)
            if (u == Utility.STROOM && billing.combinedWithGas && data.setup(Utility.GAS).isActive) add(Utility.GAS)
        }
        var soFar = 0.0
        var rest = 0.0
        var coveredDays = 0.0
        for (g in group) {
            val daily = UsageEngine.daily(data.readings(g))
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
                val usage = when {
                    first != null && last != null && !day.isBefore(first) && !day.isAfter(last) -> {
                        if (g == u) coveredDays += 1
                        daily[day] ?: 0.0
                    }
                    daily[day.minusYears(1)] != null -> daily[day.minusYears(1)]!!
                    else -> average
                }
                val cost = usage * price(day.year)
                if (day.isBefore(today)) soFar += cost else rest += cost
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
        val months = coveredDays / 30.4
        val confidence = when { months < 3 -> SettlementConfidence.LAAG; months < 9 -> SettlementConfidence.GEMIDDELD; else -> SettlementConfidence.HOOG }
        return SettlementStatus.Ready(
            SettlementResult(group, start, end, month, soFar, rest, past + future, billing.advancesPerYear, billing.advanceAmount, months, confidence)
        )
    }
}
