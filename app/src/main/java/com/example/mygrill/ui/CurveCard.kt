package com.example.mygrill.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mygrill.R
import com.example.mygrill.core.CookHistory
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.Numeric
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

private class Line(val values: List<Pair<Long, Double>>, val color: Color, val label: String)

/**
 * The cook as it went: the meat on its own scale with the pull point and the target, and, under it
 * on the same clock, the grill. Time runs left to right. Where there is an estimate, a dashed line
 * shows when the meat gets to the pull point.
 */
@Composable
fun CurveCard(state: UiState, probes: List<ProbeEntry>) {
    if (state.curve.size < 3) return
    val f = state.unitsF
    val meat = probes.mapNotNull { p ->
        val k = CookHistory.KEYS.indexOf(p.key)
        val pts = state.curve.mapNotNull { s -> s[k]?.let { s.at to it } }
        if (pts.size < 2) null else Line(pts, probeColour(p.key, state), p.label)
    }
    val grill = state.curve.mapNotNull { s -> s[0]?.let { s.at to it } }.takeIf { it.size >= 2 }?.let { Line(it, G.lineGrill, stringResource(R.string.temp_grill)) }
    val air = state.curve.mapNotNull { s -> s[1]?.let { s.at to it } }.takeIf { it.size >= 2 }?.let { Line(it, G.lineGrill.copy(alpha = 0.45f), stringResource(R.string.temp_air)) }
    val stop = state.autoStop
    val rest = state.lastCook
    val pull = stop?.pullC ?: rest?.pullC
    val target = stop?.targetC ?: rest?.targetC
    val lead = stop?.probeKey ?: rest?.probeKey
    val eta = state.pullEtaSec?.takeIf { stop != null }
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.merge(Numeric).copy(color = G.textSecondary)
    val grid = G.track
    val heat = G.heat
    val ok = G.ok
    val now = state.curve.last().at
    val from = state.curve.first().at
    val until = max(now + (eta ?: 0) * 1000L, from + 3 * 60_000L)
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault())
    val leadColour = lead?.let { probeColour(it, state) } ?: G.lineA

    Card(padding = 16) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.curve_title), style = MaterialTheme.typography.titleSmall, color = G.text, modifier = Modifier.weight(1f))
            (meat + listOfNotNull(grill)).forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(l.color))
                    Spacer(Modifier.width(5.dp))
                    Text(l.label, style = MaterialTheme.typography.labelMedium, color = G.textSecondary)
                }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (meat.isNotEmpty()) {
                Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(132.dp)) {
                    val top = ceil((max(target?.toDouble() ?: 0.0, meat.maxOf { l -> l.values.maxOf { it.second } }) + 6) / 10) * 10
                    val low = (meat.minOf { l -> l.values.minOf { it.second } } / 10).toInt() * 10.0
                    plot(measurer, small, grid, low, top, 2, f, from, until) { x, y ->
                        pull?.let { mark(measurer, small.copy(color = heat), x(from), y(it.toDouble()), heat, degrees(it.toDouble(), f), below = true) }
                        target?.takeIf { it != pull }?.let { mark(measurer, small.copy(color = ok), x(from), y(it.toDouble()), ok, degrees(it.toDouble(), f), below = false) }
                        meat.forEach { line(it, x, y, if (it.color == leadColour) 2.6f else 2f, fill = it.color == leadColour) }
                        val leadLine = meat.firstOrNull { it.color == leadColour }
                        if (eta != null && pull != null && leadLine != null) {
                            val a = Offset(x(leadLine.values.last().first), y(leadLine.values.last().second))
                            val b = Offset(x(now + eta * 1000L), y(pull.toDouble()))
                            drawLine(leadColour.copy(alpha = 0.7f), a, b, 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                            drawCircle(heat, 4.dp.toPx(), b)
                        }
                    }
                }
            }
            if (grill != null) {
                Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(if (meat.isEmpty()) 120.dp else 70.dp)) {
                    val top = ceil((grill.values.maxOf { it.second } + 10) / 50) * 50
                    plot(measurer, small, grid, 0.0, top, if (meat.isEmpty()) 2 else 1, f, from, until) { x, y ->
                        air?.let { line(it, x, y, 1.6f, fill = false) }
                        line(grill, x, y, 2.2f, fill = true)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(clock.format(Date(from)), style = small, modifier = Modifier.weight(1f))
                Text(
                    if (eta != null && eta > 60) stringResource(R.string.curve_pull_at, ltr(clock.format(Date(now + eta * 1000L)))) else clock.format(Date(until)),
                    style = small.copy(textDirection = TextDirection.ContentOrRtl),
                )
            }
        }
    }
}

/** Frame, two or three grid lines with their degrees on the right, and the lines inside. */
private fun DrawScope.plot(
    measurer: TextMeasurer, style: TextStyle, grid: Color, low: Double, high: Double, steps: Int, unitsF: Boolean, from: Long, until: Long,
    content: DrawScope.(x: (Long) -> Float, y: (Double) -> Float) -> Unit,
) {
    val right = 34.dp.toPx()
    val w = size.width - right
    val span = (high - low).coerceAtLeast(1.0)
    val x = { t: Long -> w * ((t - from).toFloat() / (until - from).coerceAtLeast(1L)) }
    val y = { v: Double -> (size.height * (1 - (v - low) / span)).toFloat() }
    for (i in 0..steps) {
        val v = low + span * i / steps
        drawLine(grid, Offset(0f, y(v)), Offset(w, y(v)), 1.dp.toPx())
        val t = measurer.measure(degrees(v, unitsF), style)
        drawText(t, topLeft = Offset(size.width - t.size.width, (y(v) - t.size.height / 2f).coerceIn(-t.size.height / 2f, size.height - t.size.height / 2f)))
    }
    content(x, y)
}

private fun DrawScope.mark(measurer: TextMeasurer, style: TextStyle, left: Float, y: Float, color: Color, label: String, below: Boolean) {
    val right = size.width - 34.dp.toPx()
    drawLine(color, Offset(left, y), Offset(right, y), 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    val t = measurer.measure(label, style)
    drawText(t, topLeft = Offset(left + 2.dp.toPx(), if (below) y + 1.dp.toPx() else y - t.size.height - 1.dp.toPx()))
}

private fun DrawScope.line(l: Line, x: (Long) -> Float, y: (Double) -> Float, width: Float, fill: Boolean) {
    val path = Path()
    l.values.forEachIndexed { i, (t, v) -> if (i == 0) path.moveTo(x(t), y(v)) else path.lineTo(x(t), y(v)) }
    if (fill) {
        val area = Path().apply {
            addPath(path)
            lineTo(x(l.values.last().first), size.height)
            lineTo(x(l.values.first().first), size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(l.color.copy(alpha = 0.20f), Color.Transparent)))
    }
    drawPath(path, l.color, style = Stroke(width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    val end = l.values.last()
    drawCircle(l.color, (width + 1.4f).dp.toPx(), Offset(x(end.first), y(end.second)))
}

/** A probe's colour everywhere: the black and white wireless probes, then the grill's two wired ones. */
@Composable
fun probeColour(key: String, state: UiState): Color = when (key) {
    "ext0" -> if (state.extWhiteFirst) G.lineB else G.lineA
    "ext1" -> if (state.extWhiteFirst) G.lineA else G.lineB
    "ninja0" -> G.lineB
    else -> G.cloud
}
