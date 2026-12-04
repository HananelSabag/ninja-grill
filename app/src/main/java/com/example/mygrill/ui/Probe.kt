package com.example.mygrill.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mygrill.R
import com.example.mygrill.core.Source
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.LiveNumeral
import com.example.mygrill.ui.theme.Numeric
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Any probe the app can read: the grill's two ports and the owner's Tempwise probes, alike. */
data class ProbeEntry(
    val key: String,
    val label: String,
    val tempC: Double?,
    val targetC: Int?,
    val source: Source?,
    /** A wireless probe's handle sits outside the meat: the air right around it. */
    val ambientC: Int? = null,
    val battery: Int? = null,
)

/**
 * Every probe the app can read, named so it's obvious which is which: the wireless Tempwise probes
 * by colour (white, black; first, since they're the ones in use), then the grill's wired ports as
 * internal 1 and 2. Probes in the base or unplugged carry no reading and stay out of the lists.
 */
@Composable
fun probeEntries(state: UiState): List<ProbeEntry> {
    val ext = state.external?.let { e ->
        val reading = e.reading?.takeIf { e.connected }
        (0..1).map { i ->
            val key = "ext$i"
            val c = reading?.probesC?.getOrNull(i)
            ProbeEntry(
                key, externalName(state, i), c, state.autoStop?.takeIf { it.probeKey == key }?.targetC, Source.BLE,
                ambientC = reading?.handlesC?.getOrNull(i)?.takeIf { c != null }, battery = reading?.probeBatteryPct?.getOrNull(i),
            )
        }
    }.orEmpty()
    val ninja = (0..1).map { i ->
        val p = state.view?.probes?.getOrNull(i)
        val key = "ninja$i"
        ProbeEntry(key, stringResource(R.string.probe_n, i + 1), p?.tempC, state.autoStop?.takeIf { it.probeKey == key }?.targetC ?: p?.targetC, p?.source)
    }
    return ext + ninja
}

/** Slot [i] of the Tempwise base by its colour, as the owner set it. */
@Composable
fun externalName(state: UiState, i: Int): String =
    stringResource(if ((i == 0) == state.extWhiteFirst) R.string.probe_white else R.string.probe_black)

/** The probe itself, as a dot: black, white (ringed), or the colour its line has. */
@Composable
fun ProbeDot(key: String, state: UiState, size: Int = 12) {
    val colour = when {
        key.startsWith("ext") -> if ((key == "ext0") == state.extWhiteFirst) Color.White else Color(0xFF14181D)
        else -> probeColour(key, state)
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(colour).border(1.5.dp, G.textMuted.copy(alpha = 0.55f), CircleShape))
}

/** The probes as short tiles: which one, what it reads, which way it's going, and the air around it. */
@Composable
fun ProbeTiles(probes: List<ProbeEntry>, state: UiState, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        probes.forEach { p ->
            Row(
                Modifier.weight(1f).heightIn(min = 60.dp).glass(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProbeDot(p.key, state)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.label, style = MaterialTheme.typography.labelLarge, color = G.text, maxLines = 1)
                    when {
                        p.battery != null && p.battery in 1..15 -> Text(stringResource(R.string.ext_battery, p.battery), style = MaterialTheme.typography.labelSmall, color = G.heat, maxLines = 1)
                        p.ambientC != null -> Text(stringResource(R.string.around, temp(p.ambientC.toDouble(), state.unitsF, false)), style = MaterialTheme.typography.labelSmall, color = G.textSecondary, maxLines = 1)
                    }
                }
                TrendArrow(state.rates[p.key])
                RollingNumber(temp(p.tempC, state.unitsF, withUnit = false), p.tempC?.toInt(), MaterialTheme.typography.titleLarge.merge(Numeric), G.text)
            }
        }
    }
}

/**
 * The probe a cook is riding on: its reading as the biggest number on the screen, how close it is,
 * when it's time to pull, and what the app will do about it.
 */
@Composable
fun MeatLead(entry: ProbeEntry, state: UiState, pullC: Int?, capLine: String?) {
    val f = state.unitsF
    val reading = entry.tempC
    val target = entry.targetC
    val auto = state.autoStop?.takeIf { it.probeKey == entry.key }
    val eta = state.pullEtaSec?.takeIf { auto != null }
    val reached = target != null && reading != null && reading >= target
    val pulled = pullC != null && reading != null && reading >= pullC
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProbeDot(entry.key, state)
            Spacer(Modifier.width(8.dp))
            Text(
                listOfNotNull(entry.label, target?.let { donenessName(it) }).joinToString(" · "),
                style = MaterialTheme.typography.titleSmall, color = G.text, modifier = Modifier.weight(1f),
            )
            when {
                reached -> Pill(stringResource(R.string.probe_reached), G.okContainer, G.onOkContainer)
                pulled -> Pill(stringResource(R.string.probe_pull_now), G.heatContainer, G.onHeatContainer)
                eta != null -> Pill(stringResource(R.string.eta_short, etaText(eta)), G.primaryContainer, G.onPrimaryContainer, icon = R.drawable.ic_timer)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (reading == null) {
                Text(stringResource(R.string.probe_unplugged), style = MaterialTheme.typography.headlineSmall, color = G.textSecondary, modifier = Modifier.padding(vertical = 14.dp).weight(1f))
            } else {
                RollingNumber(temp(reading, f, withUnit = false), reading.toInt(), LiveNumeral, if (reached) G.ok else G.text)
                Spacer(Modifier.width(8.dp))
                TrendArrow(state.rates[entry.key])
                Spacer(Modifier.weight(1f))
            }
            if (target != null && pullC != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Aim(stringResource(R.string.aim_pull), temp(pullC.toDouble(), f, false), G.heat)
                    Aim(stringResource(R.string.target_word), temp(target.toDouble(), f, false), G.ok)
                }
            }
        }
        if (target != null && pullC != null && reading != null) {
            VSpace(6)
            DonenessTrack(reading, pullC, target)
            VSpace(10)
        }
        val clock = SimpleDateFormat("HH:mm", Locale.getDefault())
        val lines = listOfNotNull(
            auto?.let { stringResource(R.string.auto_stop_footer, temp(it.pullC.toDouble(), f, withUnit = false)) },
            eta?.takeIf { it > 60 }?.let { stringResource(R.string.about_at, ltr(clock.format(Date(state.nowMillis + it * 1000L)))) },
            capLine,
        ).joinToString(" · ")
        if (lines.isNotEmpty()) Text(lines, style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary)
        entry.ambientC?.let {
            Text(stringResource(R.string.around_meat, temp(it.toDouble(), f, false)), style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary)
        }
    }
}

@Composable
private fun Aim(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = G.textSecondary)
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Numeric), color = color)
    }
}

/**
 * Reading against pull point and target on one line. The window starts 35° under the target so
 * the last stretch, the part that matters, fills most of the width. Fills right-to-left in RTL.
 */
@Composable
private fun DonenessTrack(tempC: Double, pullC: Int, targetC: Int) {
    val start = targetC - 35.0
    val end = targetC + 4.0
    fun frac(v: Double) = ((v - start) / (end - start)).toFloat().coerceIn(0f, 1f)
    val fill by animateFloatAsState(frac(tempC), tween(500), label = "track")
    val color by animateColorAsState(
        when {
            tempC >= targetC -> G.ok
            tempC >= pullC -> G.heat
            else -> G.heatFill
        },
        tween(400), label = "trackColor",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = G.track
    val pullColor = G.heat
    val targetColor = G.ok
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        fun x(f: Float) = if (rtl) size.width * (1 - f) else size.width * f
        val h = size.height
        drawRoundRect(track, size = Size(size.width, h), cornerRadius = CornerRadius(h / 2))
        val left = if (rtl) x(fill) else 0f
        drawRoundRect(color, Offset(left, 0f), Size(size.width * fill, h), CornerRadius(h / 2))
        for ((v, c) in listOf(pullC to pullColor, targetC to targetColor)) {
            val mx = x(frac(v.toDouble()))
            drawRoundRect(Color.White, Offset(mx - 3.dp.toPx(), -4.dp.toPx()), Size(6.dp.toPx(), h + 8.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(c, Offset(mx - 1.8.dp.toPx(), -3.dp.toPx()), Size(3.6.dp.toPx(), h + 6.dp.toPx()), CornerRadius(1.8.dp.toPx()))
        }
    }
}

/**
 * A timed cook's lead: the countdown as the screen's big number, the clock time it ends, and a bar
 * of how much has gone.
 */
@Composable
fun TimeLead(secondsLeft: Int?, secondsSet: Int?, nowMillis: Long, onMore: () -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_timer), contentDescription = null, tint = G.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.time_left_title), style = MaterialTheme.typography.titleSmall, color = G.text, modifier = Modifier.weight(1f))
            if (secondsLeft != null) {
                val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis + secondsLeft * 1000L))
                Pill(stringResource(R.string.ends_at, ltr(end)), G.primaryContainer, G.onPrimaryContainer)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The grill's own clock: hours and minutes (0:06 is six minutes, 6:00 six hours); seconds in the last ten minutes.
            val text = when {
                secondsLeft == null -> "—"
                secondsLeft < 600 -> countdown(secondsLeft)
                else -> hm((secondsLeft + 59) / 60)
            }
            Text(text, style = LiveNumeral, color = G.text, modifier = Modifier.weight(1f))
            GlassButton(stringResource(R.string.action_more_time), R.drawable.ic_plus, onMore)
        }
        val done = if (secondsLeft != null && secondsSet != null && secondsSet > 0) 1f - secondsLeft / secondsSet.toFloat() else null
        if (done != null) {
            VSpace(8)
            Bar(done.coerceIn(0f, 1f), G.heatFill)
        }
    }
}

/** A plain progress bar that fills from the reading direction's start. */
@Composable
fun Bar(fraction: Float, color: Color, height: Int = 14) {
    val f by animateFloatAsState(fraction, tween(500), label = "bar")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = G.track
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val h = size.height
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(h / 2))
        val w = size.width * f
        drawRoundRect(color, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, h), CornerRadius(h / 2))
    }
}
