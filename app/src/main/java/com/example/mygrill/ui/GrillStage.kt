package com.example.mygrill.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mygrill.R
import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookPhase
import com.example.mygrill.core.CookSpecs
import com.example.mygrill.core.GrillView
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.Numeric
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Both grill pictures (res/drawable-nodpi/grill_closed / grill_open: Ninja's product photos of the
 * OG901, cut out) share one canvas (720×715) at one scale, aligned on the control panel's display,
 * so opening the lid never resizes the grill. The fractions below are that canvas's display window.
 */
private const val PHOTO_ASPECT = 720f / 715f
private const val HEADROOM = 168f / 715f
/** Where the feet touch the ground. */
private const val FEET = 0.982f
private const val LCD_LEFT = 0.4167f
private const val LCD_TOP = 0.8084f
private const val LCD_RIGHT = 0.5806f
private const val LCD_BOTTOM = 0.8657f
/** The mode LEDs (Smoker, Grill, Air fry, Roast, Bake, Dehydrate, Reheat) and the Woodfire flame. */
private const val LED_LEFT = 0.3375f
private const val LED_RIGHT = 0.3500f
private val LED_ROWS = listOf(0.8120f, 0.8201f, 0.8282f, 0.8364f, 0.8445f, 0.8529f, 0.8613f)
private const val FLAME_LEFT = 0.3680f
private const val FLAME_TOP = 0.8085f
private const val FLAME_RIGHT = 0.4000f
private const val FLAME_BOTTOM = 0.8630f

/** The program the panel shows while the grill waits (the one being put together in the app). */
data class PanelPlan(val mode: CookMode, val heat: String, val time: String, val smoke: Boolean)

/** A cook is on: heating, waiting for the lid, resting or just done. */
fun running(phase: CookPhase?): Boolean = phase != null &&
    (phase.heating || phase == CookPhase.WAITING_LID || phase == CookPhase.RESTING || phase == CookPhase.DONE)

/** Grill mode's target in °C even when a channel reports the level (1–3). */
fun setpointC(view: GrillView): Int? {
    val sp = view.setpoint ?: return null
    return if (view.mode == CookMode.GRILL && sp in 1..3) CookSpecs.GRILL_LEVEL_C[sp - 1] else sp
}

/**
 * The grill on its stage, and the app's main instrument: it turns with the phone (or under a
 * finger), its lid follows the real one, its display and lights show what the real ones do, fire
 * glows through it while it heats, and each of its own sensors hangs off the part it measures.
 */
@Composable
fun GrillStage(state: UiState, plan: PanelPlan?, probes: List<ProbeEntry>, modifier: Modifier = Modifier, onSensors: () -> Unit) {
    val view = state.view
    val phase = view?.phase
    val asleep = view == null || phase == CookPhase.OFF
    val heating = phase?.heating == true
    val open = view?.lidOpen == true
    val saturation by animateFloatAsState(if (asleep) 0f else 1f, tween(700), label = "sat")
    val alpha by animateFloatAsState(if (asleep) 0.6f else 1f, tween(700), label = "alpha")
    val filter = if (saturation < 1f) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) }) else null
    val fire by animateFloatAsState(if (heating) fireLevel(view) else 0f, tween(1200), label = "fire")
    val tilt = rememberTilt()
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = AbsoluteAlignment.TopLeft) {
            val floor = 16.dp
            val gw = minOf(maxWidth * 0.82f, (maxHeight - floor) * PHOTO_ASPECT)
            val gh = gw / PHOTO_ASPECT
            val gx = (maxWidth - gw) / 2
            val gy = maxHeight - floor - gh

            // Behind it: the glow of the fire, the disc it stands on, its reflection.
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2
                if (fire > 0f) {
                    val c = Offset(cx, (gy + gh * 0.55f).toPx())
                    val r = gw.toPx() * 0.86f
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A3D).copy(alpha = 0.42f * fire), Color.Transparent), c, r), r, c)
                }
                val base = Offset(cx + tilt.value.x * 5.dp.toPx(), (gy + gh * 0.975f).toPx())
                val rx = gw.toPx() * 0.64f
                scale(1f, 0.16f, base) {
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.22f), Color.Transparent), base, rx), rx, base)
                    drawCircle(Brush.radialGradient(listOf(Color(0x8F06203C), Color(0x3306203C), Color.Transparent), base, rx * 0.82f), rx * 0.82f, base)
                }
            }
            val picture = painterResource(if (open) R.drawable.grill_open else R.drawable.grill_closed)
            Canvas(
                Modifier.absoluteOffset(gx, gy + gh * FEET).size(gw, floor + gh * (1f - FEET)).clipToBounds()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                val feet = (gh * FEET).toPx()
                withTransform({
                    translate(0f, feet)
                    scale(1f, -1f, Offset.Zero)
                }) { with(picture) { draw(Size(gw.toPx(), gh.toPx()), alpha = 0.9f, colorFilter = filter) } }
                drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent)), blendMode = BlendMode.DstIn)
            }

            Box(
                Modifier.absoluteOffset(gx, gy).size(gw, gh)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { scope.launch { drag.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 160f)) } },
                            onDragCancel = { scope.launch { drag.animateTo(0f) } },
                        ) { _, dx -> scope.launch { drag.snapTo((drag.value + dx / size.width * 2.2f).coerceIn(-1.6f, 1.6f)) } }
                    }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = stringResource(R.string.sensors_title), onClick = onSensors)
                    .graphicsLayer {
                        rotationY = (tilt.value.x + drag.value) * 9f
                        rotationX = tilt.value.y * 4f
                        translationX = tilt.value.x * 7.dp.toPx()
                        cameraDistance = 9f * this.density
                    },
            ) {
                HeatRising(heating = heating, smoke = view?.smoke == true, modifier = Modifier.matchParentSize())
                // Picture and the panel drawn over it fade together, so a sleeping grill dims as one piece.
                Box(Modifier.matchParentSize().alpha(alpha)) {
                    // The crossfade fills the box itself: its own wrapper would otherwise size to nothing.
                    Crossfade(targetState = open, modifier = Modifier.matchParentSize(), animationSpec = tween(420), label = "lid") { o ->
                        Image(
                            painterResource(if (o) R.drawable.grill_open else R.drawable.grill_closed),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            colorFilter = filter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    FireWithin(fire, open, Modifier.matchParentSize())
                    GrillDisplay(view, asleep, plan, state.unitsF, Modifier.matchParentSize())
                }
            }

            // The sensors, each tied to the part it reads.
            if (view != null && !asleep) {
                // Larger text needs larger tags; past a point the grill needs the room more.
                val big = LocalDensity.current.fontScale.coerceIn(1f, 1.22f)
                val tagW = 106.dp * big
                val tagH = 62.dp * big
                val edge = 14.dp
                val grillAt = if (open) 0.22f to 0.60f else 0.235f to 0.585f
                val airAt = if (open) 0.60f to 0.13f else 0.645f to 0.285f
                val smokeAt = if (open) 0.36f to 0.265f else 0.935f to 0.53f + (big - 1f) * 0.45f
                val line = G.text
                val halo = if (G.dark) Color(0xFF0B1D33) else Color.White
                val smokeShown = view.smoke == true && view.smokeC != null
                Canvas(Modifier.fillMaxSize()) {
                    fun at(f: Pair<Float, Float>) = Offset((gx + gw * f.first).toPx() + tilt.value.x * 7.dp.toPx(), (gy + gh * f.second).toPx())
                    if (view.grillC != null) leader(Offset((edge + tagW * 0.5f).toPx(), (tagH + 4.dp).toPx()), at(grillAt), line, halo)
                    if (view.airC != null) leader(Offset((maxWidth - edge - tagW).toPx(), 34.dp.toPx()), at(airAt), line, halo)
                    if (smokeShown) leader(Offset((maxWidth - edge - tagW * 0.5f).toPx(), (tagH * 2 + 12.dp).toPx()), at(smokeAt), line, halo)
                }
                val target = setpointC(view)?.takeIf { running(phase) }
                if (view.grillC != null) SensorTag(
                    stringResource(R.string.temp_grill), view.grillC, target, state.unitsF, state.rates["grill"], hot = view.grillC > 60,
                    modifier = Modifier.absoluteOffset(edge, 4.dp).size(tagW, tagH), onClick = onSensors,
                )
                Box(Modifier.absoluteOffset(maxWidth - edge - tagW, 4.dp)) {
                    Tagged(view.airC != null) {
                        SensorTag(stringResource(R.string.temp_air), view.airC, null, state.unitsF, state.rates["air"], hot = (view.airC ?: 0.0) > 60, Modifier.size(tagW, tagH), onSensors)
                    }
                }
                // Nothing cooks yet: the thermometers that read wait beside it, ready to be picked.
                val waiting = if (running(phase)) emptyList() else probes.filter { it.tempC != null }.take(3)
                Column(Modifier.absoluteOffset(maxWidth - edge - tagW, 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    waiting.forEach { p -> ProbeTag(p, state, Modifier.size(tagW, 44.dp * big), onSensors) }
                }
                Box(Modifier.absoluteOffset(maxWidth - edge - tagW, tagH + 12.dp)) {
                    Tagged(smokeShown) {
                        SensorTag(stringResource(R.string.temp_smoke), view.smokeC, null, state.unitsF, state.rates["smoke"], hot = true, Modifier.size(tagW, tagH), onSensors)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tagged(show: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(show, enter = fadeIn(tween(260)) + scaleIn(tween(260), 0.85f), exit = fadeOut(tween(160)) + scaleOut(tween(160), 0.9f)) { content() }
}

/** How bright the fire looks: the grill's own reading against the hottest it goes. */
private fun fireLevel(view: GrillView?): Float = (0.45 + ((view?.grillC ?: 60.0) - 40) / 420.0).coerceIn(0.45, 1.0).toFloat()

private fun DrawScope.leader(from: Offset, to: Offset, ink: Color, halo: Color) {
    drawLine(halo.copy(alpha = 0.7f), from, to, 3.dp.toPx(), StrokeCap.Round)
    drawLine(ink.copy(alpha = 0.8f), from, to, 1.2.dp.toPx(), StrokeCap.Round)
    drawCircle(halo, 5.dp.toPx(), to)
    drawCircle(ink, 3.dp.toPx(), to)
}

/** One of the grill's sensors: what it measures, its reading, where it's headed. */
@Composable
private fun SensorTag(label: String, c: Double?, targetC: Int?, unitsF: Boolean, rate: Double?, hot: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.glass(shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalAlignment = AbsoluteAlignment.Right,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (targetC != null) Text(ltr("/ " + degrees(targetC.toDouble(), unitsF)), style = MaterialTheme.typography.labelMedium.merge(Numeric), color = G.textSecondary, maxLines = 1)
            Spacer(Modifier.weight(1f))
            TrendArrow(rate)
            Text(label, style = MaterialTheme.typography.labelMedium, color = G.textSecondary, maxLines = 1)
        }
        RollingNumber(temp(c, unitsF, withUnit = false), c?.toInt(), MaterialTheme.typography.titleLarge.merge(Numeric), if (hot) G.heat else G.text)
    }
}

@Composable
private fun ProbeTag(p: ProbeEntry, state: UiState, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.glass(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(temp(p.tempC, state.unitsF, withUnit = false), style = MaterialTheme.typography.titleMedium.merge(Numeric), color = G.text, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Text(p.label, style = MaterialTheme.typography.labelMedium, color = G.textSecondary, maxLines = 1)
        Spacer(Modifier.width(7.dp))
        ProbeDot(p.key, state, 11)
    }
}

/** Rising or falling, when the last minutes say so clearly. */
@Composable
fun TrendArrow(perMin: Double?) {
    if (perMin == null || perMin in -0.3..0.3) return
    Icon(
        painterResource(R.drawable.ic_trend), contentDescription = null, tint = if (perMin > 0) G.heat else G.primary,
        modifier = Modifier.padding(end = 4.dp).size(12.dp).graphicsLayer { scaleY = if (perMin > 0) 1f else -1f },
    )
}

/** Fire seen through the grill: a seam of light under the hood, or the plate lit from below when it's open. */
@Composable
private fun FireWithin(level: Float, open: Boolean, modifier: Modifier) {
    if (level <= 0.01f) return
    val flicker by rememberInfiniteTransition(label = "fire").animateFloat(0.78f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "flicker")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val a = level * flicker
        if (open) {
            val c = Offset(w * 0.5f, h * 0.60f)
            scale(1f, 0.36f, c) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A3D).copy(alpha = 0.50f * a), Color(0xFFE2470A).copy(alpha = 0.18f * a), Color.Transparent), c, w * 0.44f), w * 0.44f, c, blendMode = BlendMode.Screen)
            }
        } else {
            val c = Offset(w * 0.5f, h * 0.738f)
            scale(1f, 0.30f, c) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFF7A1F).copy(alpha = 0.75f * a), Color(0xFFE2470A).copy(alpha = 0.22f * a), Color.Transparent), c, w * 0.42f), w * 0.42f, c, blendMode = BlendMode.Screen)
            }
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFC07A).copy(alpha = 0.9f * a), Color(0xFFFFE0B0).copy(alpha = a), Color(0xFFFFC07A).copy(alpha = 0.9f * a), Color.Transparent), w * 0.16f, w * 0.84f),
                Offset(w * 0.16f, h * 0.7405f), Offset(w * 0.84f, h * 0.7405f), 2.2.dp.toPx(), StrokeCap.Round,
            )
        }
    }
}

/**
 * Off the hood: thin wavy lines of heat, or soft puffs of smoke when Woodfire is on, rising into
 * the space above it and thinning as they go.
 */
@Composable
private fun HeatRising(heating: Boolean, smoke: Boolean, modifier: Modifier) {
    val on by animateFloatAsState(if (heating) 1f else 0f, tween(900), label = "aura")
    if (on <= 0.01f) return
    val rise by rememberInfiniteTransition(label = "heat").animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "rise")
    val wave = G.heatFill
    val puff = if (G.dark) Color(0xFFB9C6D4) else Color(0xFF6F7E8E)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bottom = h * (HEADROOM + 0.05f)
        if (smoke) {
            for (i in 0..7) {
                val t = (rise + i / 8f) % 1f
                val x = w * (0.47f + 0.05f * sin(i * 2.4f)) + sin((t * 2f + i * 0.7f) * PI.toFloat()) * w * 0.035f
                val y = bottom - t * (bottom + h * 0.06f)
                val r = w * (0.035f + 0.085f * t)
                val a = 0.55f * on * sin(t * PI.toFloat())
                drawCircle(Brush.radialGradient(listOf(puff.copy(alpha = a), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
            }
            return@Canvas
        }
        val span = bottom - h * 0.01f
        for (i in 0..3) {
            val x0 = w * (0.385f + 0.077f * i)
            val t = (rise + i * 0.27f) % 1f
            val path = Path()
            for (s in 0..24) {
                val f = s / 24f
                val y = bottom - span * 0.62f * f - span * 0.34f * t
                val x = x0 + sin((f * 2.1f + t * 2f + i) * PI.toFloat()) * w * 0.014f
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, wave.copy(alpha = 0.62f * on * sin(t * PI.toFloat())), style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/**
 * Covers the picture's printed digits with a live display: heat on the left, time on the right, the
 * way the grill writes them (HI, 180, PrE, 0:23). Dark when the panel is off.
 */
@Composable
private fun GrillDisplay(view: GrillView?, asleep: Boolean, plan: PanelPlan?, unitsF: Boolean, modifier: Modifier) {
    val lit by animateColorAsState(if (asleep) Color(0x00EAF2FF) else Color(0xFFEAF2FF), tween(600), label = "lcd")
    val cooking = running(view?.phase)
    // Waiting: the panel shows the program being put together; cooking: what the grill reports.
    val heatText = if (!cooking && plan != null) plan.heat else view?.let(::lcdHeat).orEmpty()
    val timeText = if (!cooking && plan != null) plan.time else view?.let(::lcdTime).orEmpty()
    val mode = if (cooking) view?.mode else plan?.mode
    val smoke = if (cooking) view?.smoke == true else plan?.smoke == true
    val led = when (mode) {
        CookMode.SMOKER -> 0; CookMode.GRILL -> 1; CookMode.AIR_CRISP -> 2; CookMode.ROAST -> 3
        CookMode.BAKE -> 4; CookMode.DEHYDRATE -> 5; CookMode.REHEAT -> 6; else -> null
    }
    val numeric = heatText.isNotEmpty() && heatText.all { it.isDigit() }
    val shownHeat = if (numeric) (if (unitsF) "${(heatText.toInt() * 9 / 5.0 + 32).toInt()}°" else "$heatText°") else heatText
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val panel = Color(0xFF191B1F)
        // The mode LEDs and the Woodfire flame, drawn over the picture's own (a photo shows Smoker lit).
        drawRect(panel, Offset(w * LED_LEFT, h * (LED_ROWS.first() - 0.004f)), Size(w * (LED_RIGHT - LED_LEFT), h * (LED_ROWS.last() - LED_ROWS.first() + 0.008f)))
        if (!asleep && led != null) {
            drawRoundRect(Color(0xFFF2F6FF), Offset(w * (LED_LEFT + 0.002f), h * LED_ROWS[led] - 0.9.dp.toPx()), Size(w * (LED_RIGHT - LED_LEFT - 0.004f), 1.8.dp.toPx()), CornerRadius(1.dp.toPx()))
        }
        if (asleep || !smoke) drawRect(panel.copy(alpha = 0.78f), Offset(w * FLAME_LEFT, h * FLAME_TOP), Size(w * (FLAME_RIGHT - FLAME_LEFT), h * (FLAME_BOTTOM - FLAME_TOP)))
        val box = Size(w * (LCD_RIGHT - LCD_LEFT), h * (LCD_BOTTOM - LCD_TOP))
        val at = Offset(w * LCD_LEFT, h * LCD_TOP)
        drawRoundRect(Color(0xFF12161B), at, box, CornerRadius(2.dp.toPx()))
        if (asleep || view == null) return@Canvas
        val room = box.width * 0.92f
        val units = segWidth(shownHeat) + segWidth(timeText) + 0.35f
        val digit = minOf(box.height * 0.60f, room / units)
        val y = at.y + (box.height - digit) / 2
        drawSegments(shownHeat, Offset(at.x + box.width * 0.04f, y), digit, lit, ghost = 0f)
        drawSegments(timeText, Offset(at.x + box.width * 0.96f - segWidth(timeText) * digit, y), digit, lit, ghost = 0f)
    }
}

private fun lcdHeat(v: GrillView): String = when {
    !running(v.phase) -> "---"
    v.mode == CookMode.GRILL -> when (CookSpecs.grillLevel(v.setpoint)) { 1 -> "LO"; 2 -> "MED"; 3 -> "HI"; else -> "---" }
    v.setpoint != null -> "${v.setpoint}"
    else -> "---"
}

private fun lcdTime(v: GrillView): String = when (v.phase) {
    CookPhase.IGNITION -> "IGn"
    CookPhase.PREHEAT -> "PrE"
    CookPhase.DONE -> "End"
    CookPhase.WAITING_LID -> "Lid"
    // Hours and minutes, rounded up, like the grill: 23 minutes left reads 0:23.
    CookPhase.COOKING, CookPhase.RESTING -> v.secondsLeft?.let { s -> ((s + 59) / 60).let { m -> "%d:%02d".format(m / 60, m % 60) } } ?: "-:--"
    else -> "-:--"
}
