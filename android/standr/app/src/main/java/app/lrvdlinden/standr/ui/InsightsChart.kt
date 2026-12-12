@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.lrvdlinden.standr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** Gegevens voor één grafiek: een waarde per vak (null = nog geen gegevens), plus labels op de x-as. */
data class ChartData(
    val values: List<Double?>,
    val xLabels: List<Pair<Int, String>>,
    val pointLabels: List<String>,
)

/**
 * Grafiek in Homey Insights-stijl: één kleur per meetwaarde, vloeiende lijn van 2 dp met afgeronde uiteinden,
 * verloopvlak (35 % → 0 %), gestippeld raster, y-as links met de eenheid bovenaan, kleine grijze tijdlabels,
 * selectie met een dunne verticale lijn en een ring-punt.
 */
@Composable
fun InsightsChart(
    data: ChartData,
    color: Color,
    unit: String,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    emptyText: String,
    format: (Double) -> String,
) {
    val grid = S.c.chartGrid
    val muted = S.c.muted
    val ringFill = S.c.chartCard
    val slots = max(data.values.size, 1)
    val present = data.values.withIndex().filter { it.value != null }
    val maxV = present.maxOfOrNull { it.value!! } ?: 0.0
    val top = niceMax(maxV)
    val leftPad = 44f
    val topPad = 22f
    val bottomPad = 26f

    Box(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = "Grafiek in $unit" }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .pointerInput(data) {
                    fun pick(x: Float) {
                        val w = size.width - leftPad
                        val idx = (((x - leftPad) / w) * (slots - 1)).roundToInt().coerceIn(0, slots - 1)
                        val nearest = present.minByOrNull { kotlin.math.abs(it.index - idx) }?.index
                        onSelect(nearest)
                    }
                    detectTapGestures(onTap = { pick(it.x) })
                }
                .pointerInput(data) {
                    detectDragGestures(onDragEnd = {}, onDrag = { change, _ ->
                        val w = size.width - leftPad
                        val idx = (((change.position.x - leftPad) / w) * (slots - 1)).roundToInt().coerceIn(0, slots - 1)
                        onSelect(present.minByOrNull { kotlin.math.abs(it.index - idx) }?.index)
                    })
                },
        ) {
            val w = size.width - leftPad
            val h = size.height - topPad - bottomPad
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true; textSize = 11.sp.toPx(); this.color = muted.toArgb()
            }
            // raster + y-labels
            for (i in 0..3) {
                val v = top * i / 3
                val y = topPad + h - (h * i / 3f)
                drawLine(grid, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1f,
                    pathEffect = if (i == 0) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawContext.canvas.nativeCanvas.drawText(format(v), 0f, y + 4f, paint)
            }
            drawContext.canvas.nativeCanvas.drawText(unit, 0f, 12f, paint)
            // x-labels
            data.xLabels.forEach { (i, label) ->
                val x = leftPad + w * (if (slots == 1) 0.5f else i.toFloat() / (slots - 1))
                val tw = paint.measureText(label)
                drawContext.canvas.nativeCanvas.drawText(label, (x - tw / 2).coerceIn(leftPad - 6f, size.width - tw), size.height - 6f, paint)
            }
            if (present.isEmpty() || top <= 0.0) return@Canvas
            val pts = present.map { (i, v) ->
                Offset(leftPad + w * (if (slots == 1) 0.5f else i.toFloat() / (slots - 1)), (topPad + h - h * (v!! / top)).toFloat())
            }
            val line = smoothPath(pts, topPad + h)
            val area = Path().apply {
                addPath(line)
                lineTo(pts.last().x, topPad + h)
                lineTo(pts.first().x, topPad + h)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0f)), startY = topPad, endY = topPad + h))
            drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (pts.size == 1) drawCircle(color, 4.dp.toPx(), pts[0])
            selected?.let { sel ->
                val p = present.indexOfFirst { it.index == sel }.takeIf { it >= 0 }?.let { pts[it] } ?: return@let
                drawLine(muted.copy(alpha = 0.6f), Offset(p.x, topPad), Offset(p.x, topPad + h), strokeWidth = 1.dp.toPx())
                drawCircle(ringFill, 5.dp.toPx(), p)
                drawCircle(color, 5.dp.toPx(), p, style = Stroke(width = 2.dp.toPx()))
            }
        }
        if (present.isEmpty()) {
            Text(emptyText, color = S.c.muted, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}

private fun smoothPath(p: List<Offset>, floorY: Float): Path {
    val path = Path()
    if (p.isEmpty()) return path
    path.moveTo(p[0].x, p[0].y)
    for (i in 0 until p.size - 1) {
        val p0 = p[max(i - 1, 0)]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[minOf(i + 2, p.size - 1)]
        val c1 = Offset(p1.x + (p2.x - p0.x) / 6f, minOf(p1.y + (p2.y - p0.y) / 6f, floorY))
        val c2 = Offset(p2.x - (p3.x - p1.x) / 6f, minOf(p2.y - (p3.y - p1.y) / 6f, floorY))
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
    }
    return path
}

/** Mooie bovengrens voor de y-as. */
fun niceMax(v: Double): Double {
    if (v <= 0) return 0.0
    val exp = floor(log10(v))
    val base = 10.0.pow(exp)
    val f = v / base
    val nice = when { f <= 1.2 -> 1.2; f <= 1.5 -> 1.5; f <= 2 -> 2.0; f <= 3 -> 3.0; f <= 4 -> 4.0; f <= 6 -> 6.0; f <= 8 -> 8.0; else -> 10.0 }
    return ceil(nice * base * 1000) / 1000
}

/**
 * Kosten als gestapelde staven: elke staaf verdeeld over stroom, gas, water, warmte (en eenmalig),
 * in de kleur van de voorziening. Zelfde raster en y-as als [InsightsChart]. Tik op een staaf om hem te kiezen.
 */
@Composable
fun CostBarsChart(
    segments: List<List<CostSegment>>,
    xLabels: List<Pair<Int, String>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    emptyText: String,
    format: (Double) -> String,
) {
    val grid = S.c.chartGrid
    val muted = S.c.muted
    val slots = max(segments.size, 1)
    val totals = segments.map { s -> s.filter { it.value > 0 }.sumOf { it.value } }
    val top = niceMax(totals.maxOrNull() ?: 0.0)
    val leftPad = 44f
    val topPad = 22f
    val bottomPad = 26f
    val names = segments.flatten().map { it.name to it.color }.distinctBy { it.first }

    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = "Staafgrafiek van de kosten per voorziening" }) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .pointerInput(segments) {
                        detectTapGestures(onTap = { pos ->
                            val w = size.width - leftPad
                            val idx = (((pos.x - leftPad) / w) * slots).toInt().coerceIn(0, slots - 1)
                            onSelect(if (totals.getOrNull(idx)?.let { it > 0 } == true && selected != idx) idx else null)
                        })
                    }
                    .pointerInput(segments) {
                        detectDragGestures(onDragEnd = {}, onDrag = { change, _ ->
                            val w = size.width - leftPad
                            val idx = (((change.position.x - leftPad) / w) * slots).toInt().coerceIn(0, slots - 1)
                            if ((totals.getOrNull(idx) ?: 0.0) > 0) onSelect(idx)
                        })
                    },
            ) {
                val w = size.width - leftPad
                val h = size.height - topPad - bottomPad
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true; textSize = 11.sp.toPx(); this.color = muted.toArgb()
                }
                for (i in 0..3) {
                    val v = top * i / 3
                    val y = topPad + h - (h * i / 3f)
                    drawLine(grid, Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1f,
                        pathEffect = if (i == 0) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    drawContext.canvas.nativeCanvas.drawText(format(v), 0f, y + 4f, paint)
                }
                drawContext.canvas.nativeCanvas.drawText("€", 0f, 12f, paint)
                val slotW = w / slots
                xLabels.forEach { (i, label) ->
                    val x = leftPad + slotW * (i + 0.5f)
                    val tw = paint.measureText(label)
                    drawContext.canvas.nativeCanvas.drawText(label, (x - tw / 2).coerceIn(leftPad - 6f, size.width - tw), size.height - 6f, paint)
                }
                if (top <= 0.0) return@Canvas
                val barW = slotW * 0.7f
                val gap = 1.dp.toPx()
                segments.forEachIndexed { i, segs ->
                    val dim = selected != null && selected != i
                    var y = topPad + h
                    val x = leftPad + slotW * i + (slotW - barW) / 2
                    segs.filter { it.value > 0 }.forEach { s ->
                        val bh = (h * (s.value / top)).toFloat()
                        drawRect(
                            s.color.copy(alpha = if (dim) 0.35f else 1f),
                            topLeft = Offset(x, y - bh),
                            size = androidx.compose.ui.geometry.Size(barW, (bh - gap).coerceAtLeast(0.5f)),
                        )
                        y -= bh
                    }
                }
            }
            if (totals.all { it <= 0 }) {
                Text(emptyText, color = S.c.muted, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
        // Legenda
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            names.forEach { (name, c) ->
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(c, androidx.compose.foundation.shape.CircleShape))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(5.dp))
                    Text(name, fontSize = 12.sp, color = S.c.muted)
                }
            }
        }
    }
}
