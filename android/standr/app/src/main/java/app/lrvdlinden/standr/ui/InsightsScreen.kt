package app.lrvdlinden.standr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Euro
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lrvdlinden.standr.StandrApp
import app.lrvdlinden.standr.data.Format
import app.lrvdlinden.standr.data.NL
import app.lrvdlinden.standr.data.Utility
import kotlin.math.roundToInt

private val CostColor = Color(0xFF4C6BFF)
private val PriceColor = Color(0xFFF5B731)

@Composable
fun InsightsScreen() {
    val data by StandrApp.store.data.collectAsStateWithLifecycle()
    val prices by StandrApp.live.prices.collectAsStateWithLifecycle()
    val hourly by StandrApp.live.hourly.collectAsStateWithLifecycle()
    var metricKey by rememberSaveable { mutableStateOf("kosten") }
    var period by rememberSaveable { mutableStateOf(Period.M) }
    var compare by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember(metricKey, period, compare) { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf(false) }

    val metrics = buildList {
        add(Metric.Kosten)
        data.activeUtilities.forEach { add(Metric.Usage(it)) }
        if (data.setup(Utility.STROOM).isActive) add(Metric.Stroomprijs)
    }
    fun key(m: Metric) = when (m) { is Metric.Usage -> m.utility.name; Metric.Kosten -> "kosten"; Metric.Stroomprijs -> "prijs" }
    val metric = metrics.firstOrNull { key(it) == metricKey } ?: Metric.Kosten
    val color = when (metric) { is Metric.Usage -> metric.utility.color; Metric.Kosten -> CostColor; Metric.Stroomprijs -> PriceColor }
    val decimals = when (metric) { is Metric.Usage -> metric.utility.decimals; Metric.Kosten -> 2; Metric.Stroomprijs -> 3 }
    val result = InsightsData.build(data, metric, period, compare, prices, hourly, StandrApp.live.averageMarket())
    fun fmt(v: Double) = when (metric) {
        Metric.Kosten -> Format.euro(v)
        Metric.Stroomprijs -> Format.price(v)
        is Metric.Usage -> Format.number(v, decimals)
    }
    fun axis(v: Double) = when (metric) {
        Metric.Kosten -> Format.number(v, if (v < 10) 1 else 0)
        Metric.Stroomprijs -> Format.number(v, 2)
        is Metric.Usage -> Format.number(v, if (v < 10) 1 else 0)
    }

    ScreenList("Insights") {
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(S.c.chartCard).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(data.home.addressLine.ifBlank { "Thuis" }, fontWeight = FontWeight.SemiBold, color = S.c.text, textAlign = TextAlign.Center)
                // Meetwaarde-kiezer
                Box {
                    Row(
                        Modifier.clip(CircleShape).background(S.c.chartPill).clickable { menu = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            when (metric) { is Metric.Usage -> metric.utility.icon; Metric.Kosten -> Icons.Filled.Paid; Metric.Stroomprijs -> Icons.Filled.Euro },
                            contentDescription = null, tint = color, modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(metric.title, color = color, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Meetwaarde kiezen", tint = S.c.muted)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        metrics.forEach { m ->
                            DropdownMenuItem(text = { Text(m.title) }, onClick = { metricKey = key(m); menu = false })
                        }
                    }
                }
                // Kop
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        val label = selected?.let { result.chart.pointLabels.getOrNull(it) }
                        Text(if (label != null) label.replaceFirstChar { it.titlecase(NL) } else result.heading,
                            fontSize = 22.sp, fontWeight = FontWeight.Bold, color = S.c.text)
                        Text(if (label != null) result.heading else result.subheading, fontSize = 13.sp, color = S.c.muted)
                    }
                    val value = selected?.let { result.chart.values.getOrNull(it) } ?: result.total
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(value?.let { fmt(it) } ?: "–", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
                        if (metric is Metric.Usage) {
                            Spacer(Modifier.width(4.dp))
                            Text(metric.unit, fontSize = 14.sp, color = color.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 3.dp))
                        }
                    }
                }
                if (selected == null && result.total != null) {
                    Text(if (result.isAverage) "gemiddeld" else "totaal", fontSize = 11.sp, color = S.c.muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
                }
                val segs = result.segments
                if (segs != null) {
                    CostBarsChart(
                        segments = segs, xLabels = result.chart.xLabels, selected = selected,
                        onSelect = { selected = it }, emptyText = emptyText(metric, period), format = ::axis,
                    )
                } else {
                    InsightsChart(
                        data = result.chart, color = color, unit = metric.unit, selected = selected,
                        onSelect = { selected = it },
                        emptyText = emptyText(metric, period),
                        format = ::axis,
                    )
                }
                PillRow(Modifier.fillMaxWidth()) {
                    Period.entries.forEach { p ->
                        Pill(p.letter, period == p, { period = p; compare = 0 }, Modifier.weight(1f))
                    }
                }
                PillRow(Modifier.fillMaxWidth()) {
                    InsightsData.compareOptions(period).forEachIndexed { i, label ->
                        Pill(label, compare == i, { compare = i }, Modifier.weight(1f))
                    }
                }
            }
        }
        result.segments?.let { segs ->
            if (segs.any { it.isNotEmpty() }) item {
                val sel = selected
                CostBreakdown(
                    segments = if (sel != null) segs.getOrElse(sel) { emptyList() } else segs.flatten(),
                    periodLabel = sel?.let { result.chart.pointLabels.getOrNull(it)?.replaceFirstChar { c -> c.titlecase(NL) } }
                        ?: result.subheading,
                )
            }
        }
        item {
            Text("U = per uur, D = dag, W = week, M = maand, J = jaar. Tik of sleep in de grafiek voor een waarde.",
                fontSize = 12.sp, color = S.c.muted)
        }
    }
}

private fun emptyText(metric: Metric, period: Period): String = when {
    metric is Metric.Stroomprijs && period !in setOf(Period.U, Period.D) -> "Stroomprijzen zijn er per uur (U en D)"
    (period == Period.U || period == Period.D) && !(metric is Metric.Usage && metric.utility == Utility.STROOM) && metric !is Metric.Kosten && metric !is Metric.Stroomprijs ->
        "Per uur alleen met een automatische koppeling"
    period == Period.U || period == Period.D -> "Nog geen uurgegevens. Koppel Tibber."
    else -> "Nog geen gegevens voor deze periode"
}


/** Waar de kosten uit bestaan: één verdeelde balk en per voorziening bedrag en aandeel. */
@Composable
private fun CostBreakdown(segments: List<CostSegment>, periodLabel: String) {
    val parts = segments.groupBy { it.name }
        .map { (name, list) -> CostSegment(name, list.first().color, list.sumOf { it.value }) }
        .filter { it.value != 0.0 }
        .sortedByDescending { it.value }
    val total = parts.sumOf { it.value }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(S.c.chartCard).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Waar je kosten uit bestaan", fontWeight = FontWeight.SemiBold, color = S.c.text)
                Text(periodLabel, fontSize = 12.sp, color = S.c.muted)
            }
            Text(Format.euro(total), fontWeight = FontWeight.SemiBold, color = S.c.text)
        }
        val positive = parts.filter { it.value > 0 }
        val posTotal = positive.sumOf { it.value }
        Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            positive.forEach { p ->
                Box(Modifier.weight((p.value / posTotal).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(p.color))
            }
        }
        parts.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(p.color))
                Spacer(Modifier.width(10.dp))
                Text(p.name, color = S.c.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(if (total > 0) "${(p.value / total * 100).roundToInt()} %" else "–", color = S.c.muted, fontSize = 14.sp,
                    textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                Text(Format.euro(p.value), color = S.c.text, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
            }
        }
        Text("Per voorziening: verbruik plus vaste kosten (bij Tibber de echte kosten per dag). Tik op een staaf om die maand of dag te zien.",
            fontSize = 12.sp, color = S.c.muted)
    }
}
