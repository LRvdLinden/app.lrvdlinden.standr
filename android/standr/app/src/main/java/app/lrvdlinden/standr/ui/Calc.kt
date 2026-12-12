package app.lrvdlinden.standr.ui

import app.lrvdlinden.standr.data.AppData
import app.lrvdlinden.standr.data.Costs
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.UsageEngine
import app.lrvdlinden.standr.data.Utility
import app.lrvdlinden.standr.data.ZONE
import app.lrvdlinden.standr.data.toLocalDate
import app.lrvdlinden.standr.net.PricePoint
import app.lrvdlinden.standr.net.Tibber
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters

/** Een deel van een kostenstaaf: wat één voorziening (of eenmalige kosten) kost. */
data class CostSegment(val name: String, val color: androidx.compose.ui.graphics.Color, val value: Double)

val OneOffColor = androidx.compose.ui.graphics.Color(0xFF8E8E93)

/** Samenvatting van één voorziening voor de huidige maand. */
data class UtilityMonth(
    val utility: Utility,
    val usageSoFar: Double,
    val usageForecast: Double,
    val costSoFar: Double,
    val costForecast: Double,
    val costPrevious: Double,
    val hasData: Boolean,
)

object Calc {
    fun month(data: AppData, u: Utility, market: Double?, today: LocalDate = LocalDate.now(ZONE)): UtilityMonth {
        val daily = UsageEngine.daily(data.readings(u))
        val status = UsageEngine.monthStatus(daily, today)
        val supplier = data.supplierFor(u, today.year)
        val ym = YearMonth.from(today)
        val fraction = today.dayOfMonth.toDouble() / ym.lengthOfMonth()
        val prev = ym.minusMonths(1)
        val prevUsage = UsageEngine.sum(daily, prev.atDay(1), ym.atDay(1))
        val costs = UsageEngine.dailyCost(data.readings(u))
        val fixed = Costs.fixedNet(supplier)
        val price = supplier?.effectiveUnitPrice(market) ?: 0.0
        // Echte kosten van de leverancier (Tibber) voor de dagen die er al zijn; de rest van de maand geschat.
        val usageSoFarCost = if (Costs.hasActual(costs, ym.atDay(1), today.plusDays(1)))
            Costs.usageCost(data, u, ym.atDay(1), today.plusDays(1), market, daily, costs) else status.soFar * price
        val prevHasData = prevUsage > 0 || Costs.hasActual(costs, prev.atDay(1), ym.atDay(1))
        return UtilityMonth(
            utility = u,
            usageSoFar = status.soFar,
            usageForecast = status.forecast,
            costSoFar = if (supplier == null) 0.0 else usageSoFarCost + fixed * fraction,
            costForecast = if (supplier == null) 0.0 else usageSoFarCost + kotlin.math.max(status.forecast - status.soFar, 0.0) * price + fixed,
            costPrevious = if (prevHasData) Costs.usageCost(data, u, prev.atDay(1), ym.atDay(1), market, daily, costs) +
                Costs.fixedNet(data.supplierFor(u, prev.year)) else 0.0,
            hasData = status.hasData,
        )
    }

    fun oneOffsThisMonth(data: AppData, today: LocalDate = LocalDate.now(ZONE)): Double =
        data.oneOffs.filter { YearMonth.from(it.date.toLocalDate()) == YearMonth.from(today) }.sumOf { it.amount }
}

enum class Period(val letter: String) { U("U"), D("D"), W("W"), M("M"), J("J") }

sealed class Metric(val title: String, val unit: String) {
    class Usage(val utility: Utility) : Metric(utility.title, utility.unit)
    data object Kosten : Metric("Kosten", "€")
    data object Stroomprijs : Metric("Stroomprijs", "€/kWh")
}

/** Bouwt de reeks voor de Insights-grafiek. */
object InsightsData {
    fun compareOptions(p: Period): List<String> = when (p) {
        Period.U -> listOf("Afgelopen 12 uur")
        Period.D -> listOf("Vandaag", "Gisteren")
        Period.W -> listOf("Deze week", "Vorige week")
        Period.M -> listOf("Deze maand", "Vorige maand")
        Period.J -> listOf("Dit jaar", "Vorig jaar", "2 jaar terug")
    }

    data class Result(
        val chart: ChartData, val heading: String, val subheading: String, val total: Double?, val isAverage: Boolean,
        /** Alleen bij kosten (W, M, J): per staaf de verdeling over de voorzieningen. */
        val segments: List<List<CostSegment>>? = null,
    )

    fun build(
        data: AppData, metric: Metric, period: Period, compare: Int,
        prices: List<PricePoint>, hourly: List<Tibber.Usage>, market: Double?,
        today: LocalDate = LocalDate.now(ZONE),
    ): Result {
        val heading = compareOptions(period).getOrElse(compare) { compareOptions(period).first() }
        val nowHour = java.time.ZonedDateTime.now(ZONE).hour
        return when (period) {
            Period.U, Period.D -> {
                val day = today.minusDays(compare.toLong())
                val values: List<Double?>
                val labels: List<String>
                if (period == Period.U) {
                    val end = java.time.ZonedDateTime.now(ZONE).withMinute(0).withSecond(0).withNano(0)
                    val hours = (11 downTo 0).map { end.minusHours(it.toLong()) }
                    labels = hours.map { "%02d:00".format(it.hour) }
                    values = hours.map { h -> hourValue(data, metric, h.toInstant(), prices, hourly, market) }
                } else {
                    labels = (0..23).map { "%02d:00".format(it) }
                    values = (0..23).map { h ->
                        val start = day.atTime(h, 0).atZone(ZONE)
                        if (day == today && metric !is Metric.Stroomprijs && h > nowHour) null
                        else hourValue(data, metric, start.toInstant(), prices, hourly, market)
                    }
                }
                val x = if (period == Period.U) listOf(0 to labels[0], 6 to labels[6], 11 to labels[11])
                else listOf(0 to "00:00", 6 to "06:00", 12 to "12:00", 18 to "18:00", 23 to "23:00")
                val sub = if (period == Period.U) "per uur" else day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", NL))
                Result(ChartData(values, x, labels), heading, sub, total(values, metric), metric is Metric.Stroomprijs)
            }
            Period.W -> {
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(compare.toLong())
                val days = (0..6).map { monday.plusDays(it.toLong()) }
                val segs: List<List<CostSegment>>? = if (metric is Metric.Kosten) days.map { d -> if (d.isAfter(today)) emptyList() else daySegments(data, d, market) } else null
                val values: List<Double?> = segs?.map { s -> if (s.isEmpty()) null else s.sumOf { it.value } }
                    ?: days.map { d -> if (d.isAfter(today)) null else dayValue(data, metric, d, market) }
                val x = days.mapIndexed { i, d -> i to d.dayOfWeek.getDisplayName(TextStyle.SHORT, NL) }
                val sub = "${days.first().format(fmt("d MMM"))} – ${days.last().format(fmt("d MMM"))}"
                Result(ChartData(values, x, days.map { it.format(fmt("EEEE d MMMM")) }), heading, sub, total(values, metric), false, segs)
            }
            Period.M -> {
                val ym = YearMonth.from(today).minusMonths(compare.toLong())
                val days = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
                val segs: List<List<CostSegment>>? = if (metric is Metric.Kosten) days.map { d -> if (d.isAfter(today)) emptyList() else daySegments(data, d, market) } else null
                val values: List<Double?> = segs?.map { s -> if (s.isEmpty()) null else s.sumOf { it.value } }
                    ?: days.map { d -> if (d.isAfter(today)) null else dayValue(data, metric, d, market) }
                val x = listOf(1, 8, 15, 22, 29).filter { it <= days.size }.map { it - 1 to "$it" }
                Result(ChartData(values, x, days.map { it.format(fmt("d MMMM")) }), heading, ym.format(fmt("MMMM yyyy")), total(values, metric), false, segs)
            }
            Period.J -> {
                val year = today.year - compare
                val months = (1..12).map { YearMonth.of(year, it) }
                val segs: List<List<CostSegment>>? = if (metric is Metric.Kosten) months.map { m -> if (m.atDay(1).isAfter(today)) emptyList() else monthSegments(data, m, market) } else null
                val values: List<Double?> = segs?.map { s -> if (s.isEmpty()) null else s.sumOf { it.value } }
                    ?: months.map { m -> if (m.atDay(1).isAfter(today)) null else monthValue(data, metric, m, market) }
                val x = months.mapIndexed { i, m -> i to m.month.getDisplayName(TextStyle.NARROW, NL).uppercase(NL) }
                Result(ChartData(values, x, months.map { it.format(fmt("MMMM yyyy")) }), heading, "$year", total(values, metric), false, segs)
            }
        }
    }

    private fun fmt(p: String) = java.time.format.DateTimeFormatter.ofPattern(p, NL)

    /** Kosten per voorziening op één dag: verbruik (echte Tibber-kosten waar die er zijn) + vaste kosten / dagen; plus eenmalig. */
    private fun daySegments(data: AppData, day: LocalDate, market: Double?): List<CostSegment> {
        val len = YearMonth.from(day).lengthOfMonth()
        val list = data.activeUtilities.mapNotNull { u ->
            val usage = UsageEngine.daily(data.readings(u))[day] ?: return@mapNotNull null
            val s = data.supplierFor(u, day.year) ?: return@mapNotNull null
            val usageCost = UsageEngine.dailyCost(data.readings(u))[day] ?: (usage * s.effectiveUnitPrice(market))
            CostSegment(u.title, u.color, usageCost + Costs.fixedNet(s) / len)
        }.toMutableList()
        val oneOff = data.oneOffs.filter { it.date.toLocalDate() == day }.sumOf { it.amount }
        if (oneOff != 0.0) list.add(CostSegment("Eenmalig", OneOffColor, oneOff))
        return list
    }

    /** Kosten per voorziening in een maand: verbruik + volledige vaste kosten; plus eenmalig. */
    private fun monthSegments(data: AppData, m: YearMonth, market: Double?): List<CostSegment> {
        val list = data.activeUtilities.mapNotNull { u ->
            val daily = UsageEngine.daily(data.readings(u))
            if (daily.keys.none { YearMonth.from(it) == m }) return@mapNotNull null
            val supplier = data.supplierFor(u, m.year) ?: return@mapNotNull null
            CostSegment(u.title, u.color,
                Costs.usageCost(data, u, m.atDay(1), m.plusMonths(1).atDay(1), market, daily) + Costs.fixedNet(supplier))
        }.toMutableList()
        val oneOff = data.oneOffs.filter { YearMonth.from(it.date.toLocalDate()) == m }.sumOf { it.amount }
        if (oneOff != 0.0) list.add(CostSegment("Eenmalig", OneOffColor, oneOff))
        return list
    }

    private fun total(values: List<Double?>, metric: Metric): Double? {
        val v = values.filterNotNull()
        if (v.isEmpty()) return null
        return if (metric is Metric.Stroomprijs) v.average() else v.sum()
    }

    private fun hourValue(data: AppData, metric: Metric, start: Instant, prices: List<PricePoint>, hourly: List<Tibber.Usage>, market: Double?): Double? {
        val end = start.plusSeconds(3600)
        return when (metric) {
            is Metric.Stroomprijs -> {
                val s = data.supplier(Utility.STROOM)
                val p = prices.filter { !it.start.isBefore(start) && it.start.isBefore(end) }.map { it.price }
                if (p.isEmpty()) null else s?.effectiveUnitPrice(p.average()) ?: p.average()
            }
            is Metric.Usage -> if (metric.utility == Utility.STROOM) hourly.firstOrNull { it.from == start }?.kwh else null
            is Metric.Kosten -> {
                val h = hourly.firstOrNull { it.from == start } ?: return null
                h.cost?.let { return it }
                val s = data.supplier(Utility.STROOM)
                val p = prices.firstOrNull { !it.start.isBefore(start) && it.start.isBefore(end) }?.price ?: market
                h.kwh * (s?.effectiveUnitPrice(p) ?: 0.0)
            }
        }
    }

    private fun dayValue(data: AppData, metric: Metric, day: LocalDate, market: Double?): Double? = when (metric) {
        is Metric.Stroomprijs -> null
        is Metric.Usage -> UsageEngine.daily(data.readings(metric.utility))[day]
        is Metric.Kosten -> {
            val len = YearMonth.from(day).lengthOfMonth()
            val parts = data.activeUtilities.mapNotNull { u ->
                val usage = UsageEngine.daily(data.readings(u))[day] ?: return@mapNotNull null
                val s = data.supplierFor(u, day.year) ?: return@mapNotNull null
                val usageCost = UsageEngine.dailyCost(data.readings(u))[day] ?: (usage * s.effectiveUnitPrice(market))
                usageCost + Costs.fixedNet(s) / len
            }
            if (parts.isEmpty()) null else parts.sum()
        }
    }

    private fun monthValue(data: AppData, metric: Metric, m: YearMonth, market: Double?): Double? = when (metric) {
        is Metric.Stroomprijs -> null
        is Metric.Usage -> {
            val daily = UsageEngine.daily(data.readings(metric.utility))
            val keys = daily.keys.filter { YearMonth.from(it) == m }
            if (keys.isEmpty()) null else keys.sumOf { daily[it] ?: 0.0 }
        }
        is Metric.Kosten -> {
            val parts = data.activeUtilities.mapNotNull { u ->
                val daily = UsageEngine.daily(data.readings(u))
                val keys = daily.keys.filter { YearMonth.from(it) == m }
                if (keys.isEmpty()) return@mapNotNull null
                val supplier = data.supplierFor(u, m.year) ?: return@mapNotNull null
                Costs.usageCost(data, u, m.atDay(1), m.plusMonths(1).atDay(1), market, daily) + Costs.fixedNet(supplier)
            }
            val oneOff = data.oneOffs.filter { YearMonth.from(it.date.toLocalDate()) == m }.sumOf { it.amount }
            if (parts.isEmpty() && oneOff == 0.0) null else parts.sum() + oneOff
        }
    }
}
