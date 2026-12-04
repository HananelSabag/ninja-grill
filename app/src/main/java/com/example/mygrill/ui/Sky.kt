package com.example.mygrill.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.mygrill.core.CookPhase
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.SkyMood

/** The sky follows the grill: clear while it waits, dawn while it lights, sunset while it cooks, fresh when the meat is done, grey when it's off. */
fun skyMood(state: UiState): SkyMood {
    val phase = state.view?.phase
    return when {
        phase == null || phase == CookPhase.OFF -> SkyMood.OFF
        phase == CookPhase.IGNITION || phase == CookPhase.PREHEAT -> SkyMood.DAWN
        phase.heating || phase == CookPhase.WAITING_LID -> SkyMood.WARM
        phase == CookPhase.RESTING || phase == CookPhase.DONE || state.lastCook != null -> SkyMood.DONE
        else -> SkyMood.DAY
    }
}

/**
 * The page is one continuous sky, the same from the status bar to the navigation bar: four colour
 * stops that cross-fade when the grill's state changes, a soft sun behind the grill, and at night
 * a few stars. Everything else floats on it as glass.
 */
@Composable
fun Sky(mood: SkyMood, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = G
    val stops = c.sky(mood)
    val a = fade(stops[0])
    val b = fade(stops[1])
    val d = fade(stops[2])
    val e = fade(stops[3])
    val sun = fade(c.sun(mood))
    val drift by rememberInfiniteTransition(label = "sky").animateFloat(
        0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
    )
    Box(
        modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(0f to a.value, 0.34f to b.value, 0.68f to d.value, 1f to e.value))
            // The sun stands behind the grill and breathes sideways a little, so the page is never quite still.
            val at = Offset(size.width * (0.42f + 0.16f * drift), minOf(size.height * 0.25f, 250.dp.toPx()))
            val r = size.width * 0.86f
            drawCircle(Brush.radialGradient(0f to sun.value, 0.45f to sun.value.copy(alpha = sun.value.alpha * 0.42f), 1f to Color.Transparent, center = at, radius = r), r, at)
            if (c.dark) {
                for ((x, y, s) in STARS) drawCircle(Color.White.copy(alpha = 0.10f + 0.25f * s * (0.6f + 0.4f * drift)), (0.6f + s).dp.toPx(), Offset(size.width * x, size.height * y))
            }
        },
    ) { content() }
}

@Composable
private fun fade(c: Color): State<Color> = animateColorAsState(c, tween(1600), label = "sky")

private val STARS = listOf(
    Triple(0.08f, 0.10f, 0.6f), Triple(0.19f, 0.21f, 0.3f), Triple(0.31f, 0.07f, 0.4f), Triple(0.47f, 0.13f, 0.2f), Triple(0.62f, 0.06f, 0.7f),
    Triple(0.74f, 0.18f, 0.3f), Triple(0.88f, 0.11f, 0.5f), Triple(0.95f, 0.26f, 0.3f), Triple(0.05f, 0.33f, 0.4f), Triple(0.91f, 0.41f, 0.2f),
)
