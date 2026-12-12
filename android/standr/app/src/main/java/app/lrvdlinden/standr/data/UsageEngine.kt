package app.lrvdlinden.standr.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

val ZONE: ZoneId = ZoneId.of("Europe/Amsterdam")
val NL: Locale = Locale.forLanguageTag("nl-NL")

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZONE).toLocalDate()
fun LocalDate.startMillis(): Long = atStartOfDay(ZONE).toInstant().toEpochMilli()

/**
 * Rekent metingen om naar verbruik per dag. Meterstanden worden van elkaar afgetrokken; het verbruik tussen
 * twee standen wordt naar rato van de tijd over de dagen ertussen verdeeld. Gelijk aan UsageEngine.swift.
 */
object UsageEngine {

    fun daily(readings: List<Reading>): Map<LocalDate, Double> {
        val result = HashMap<LocalDate, Double>()
        val sorted = readings.sortedBy { it.date }
        for (r in sorted.filter { it.kind != ReadingKind.STAND }) {
            val start = r.periodStart ?: (r.date - 86_400_000L)
            spread(r.value, start, r.date, result)
        }
        val stands = sorted.filter { it.kind == ReadingKind.STAND }
        stands.zipWithNext().forEach { (prev, next) ->
            if (next.isNewMeter) return@forEach
            val delta = next.value - prev.value
            if (delta >= 0 && next.date > prev.date) spread(delta, prev.date, next.date, result)
        }
        return result
    }

    /** Echte kosten per dag (alleen uit metingen met een bedrag van de leverancier, zoals Tibber). */
    fun dailyCost(readings: List<Reading>): Map<LocalDate, Double> {
        val result = HashMap<LocalDate, Double>()
        for (r in readings) {
            if (r.kind == ReadingKind.STAND) continue
            val c = r.cost ?: continue
            spread(c, r.periodStart ?: (r.date - 86_400_000L), r.date, result)
        }
        return result
    }

    fun spread(amount: Double, start: Long, end: Long, into: MutableMap<LocalDate, Double>) {
        val total = (end - start).toDouble()
        if (total <= 0) {
            val d = end.toLocalDate(); into[d] = (into[d] ?: 0.0) + amount; return
        }
        var cursor = start
        while (cursor < end) {
            val day = cursor.toLocalDate()
            val next = day.plusDays(1).startMillis()
            val sliceEnd = min(next, end)
            into[day] = (into[day] ?: 0.0) + amount * (sliceEnd - cursor) / total
            cursor = sliceEnd
        }
    }

    /** Controle vóór het opslaan van een nieuwe stand; geeft een waarschuwing of null. */
    fun check(value: Double, date: Long, isNewMeter: Boolean, existing: List<Reading>): String? {
        if (isNewMeter) return null
        val stands = existing.filter { it.kind == ReadingKind.STAND }.sortedBy { it.date }
        val prev = stands.lastOrNull { it.date < date } ?: return null
        if (value < prev.value) return "Deze stand is lager dan de vorige (${Format.number(prev.value, prev.utility.decimals)}). Is de meter vervangen?"
        val rates = stands.zipWithNext().filter { !it.second.isNewMeter && it.second.value >= it.first.value }
            .map { (a, b) -> (b.value - a.value) / max((b.date - a.date) / 86_400_000.0, 0.5) }
        if (rates.size >= 2) {
            val avg = rates.average()
            val rate = (value - prev.value) / max((date - prev.date) / 86_400_000.0, 0.5)
            if (avg > 0 && rate > avg * 3) return "Dit verbruik is ruim drie keer hoger dan normaal. Klopt de stand?"
        }
        return null
    }

    fun lastStand(readings: List<Reading>, before: Long = Long.MAX_VALUE): Reading? =
        readings.filter { it.kind == ReadingKind.STAND && it.date < before }.maxByOrNull { it.date }

    fun sum(daily: Map<LocalDate, Double>, from: LocalDate, untilExclusive: LocalDate): Double =
        daily.entries.sumOf { (d, v) -> if (!d.isBefore(from) && d.isBefore(untilExclusive)) v else 0.0 }

    fun averagePerDay(daily: Map<LocalDate, Double>, lastDays: Int = 30, before: LocalDate = LocalDate.now(ZONE)): Double? {
        val keys = daily.keys.filter { it.isBefore(before) }.sorted().takeLast(lastDays)
        if (keys.isEmpty()) return null
        return keys.sumOf { daily[it] ?: 0.0 } / keys.size
    }

    data class MonthStatus(val soFar: Double, val forecast: Double, val hasData: Boolean)

    fun monthStatus(daily: Map<LocalDate, Double>, today: LocalDate = LocalDate.now(ZONE)): MonthStatus {
        val ym = YearMonth.from(today)
        val first = ym.atDay(1)
        val soFar = sum(daily, first, today.plusDays(1))
        val lastDataDay = daily.keys.filter { !it.isBefore(first) && !it.isAfter(ym.atEndOfMonth()) }.maxOrNull()
        val covered = lastDataDay?.let { it.dayOfMonth.toDouble() } ?: 0.0
        val rate = averagePerDay(daily, before = today) ?: if (covered > 0) soFar / covered else 0.0
        val forecast = soFar + rate * max(ym.lengthOfMonth() - covered, 0.0)
        return MonthStatus(soFar, forecast, daily.isNotEmpty())
    }
}

/** Kosten van een voorziening over een periode. */
object Costs {
    /** Vaste kosten per maand na aftrek van de vermindering energiebelasting. */
    fun fixedNet(supplier: Supplier?): Double = supplier?.let { it.fixedPerMonth - it.reductionPerYear / 12 } ?: 0.0

    /**
     * Kosten van het verbruik van [from] t/m [untilExclusive] (zonder vaste kosten), dag voor dag: het echte bedrag van de
     * leverancier (Tibber) als dat er is, anders verbruik × prijs.
     */
    fun usageCost(data: AppData, u: Utility, from: LocalDate, untilExclusive: LocalDate, market: Double? = null,
                  daily: Map<LocalDate, Double> = UsageEngine.daily(data.readings(u)),
                  costs: Map<LocalDate, Double> = UsageEngine.dailyCost(data.readings(u))): Double {
        val prices = HashMap<Int, Double>()
        fun price(y: Int) = prices.getOrPut(y) { data.supplierFor(u, y)?.effectiveUnitPrice(market) ?: 0.0 }
        var total = 0.0
        for ((d, v) in daily) if (!d.isBefore(from) && d.isBefore(untilExclusive)) total += costs[d] ?: (v * price(d.year))
        for ((d, c) in costs) if (!d.isBefore(from) && d.isBefore(untilExclusive) && daily[d] == null) total += c
        return total
    }

    /** Heeft de periode echte kosten van de leverancier? */
    fun hasActual(costs: Map<LocalDate, Double>, from: LocalDate, untilExclusive: LocalDate): Boolean =
        costs.keys.any { !it.isBefore(from) && it.isBefore(untilExclusive) }

    /** Kosten van een maand: verbruik × prijs + vaste kosten − vermindering. */
    fun month(usage: Double, supplier: Supplier?, market: Double? = null): Double {
        if (supplier == null) return 0.0
        return usage * supplier.effectiveUnitPrice(market) + supplier.fixedPerMonth - supplier.reductionPerYear / 12
    }

    /** Kosten van een deel van een maand: de vaste kosten naar rato. */
    fun partial(usage: Double, supplier: Supplier?, fraction: Double, market: Double? = null): Double {
        if (supplier == null) return 0.0
        return usage * supplier.effectiveUnitPrice(market) + (supplier.fixedPerMonth - supplier.reductionPerYear / 12) * fraction
    }
}

object Format {
    fun number(v: Double, decimals: Int): String = String.format(NL, "%,.${decimals}f", v)
    fun euro(v: Double): String = (if (v < 0) "− € " else "€ ") + String.format(NL, "%,.2f", kotlin.math.abs(v))
    fun price(v: Double): String = "€ " + String.format(NL, "%.3f", v)
    fun usage(v: Double, u: Utility): String = number(v, u.decimals) + " " + u.unit
}
