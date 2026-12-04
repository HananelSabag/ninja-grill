package com.example.mygrill.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mygrill.R
import com.example.mygrill.core.CookPhase
import com.example.mygrill.core.EndReason
import com.example.mygrill.core.GrillView
import com.example.mygrill.core.Prompt
import com.example.mygrill.data.CommandStatus
import com.example.mygrill.data.CookSummary
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.LiveNumeral
import com.example.mygrill.ui.theme.Numeric
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ------------------------------------------------------------------ where the cook stands

private class Step(val label: Int, val icon: Int)

/** The cook's road: light (Woodfire only), heat, food in, cook, done; and where it is on it. */
@Composable
fun JourneyRail(state: UiState) {
    val v = state.view
    val smoke = v?.smoke == true || state.lastRequest?.smoke == true
    val light = Step(R.string.step_light, R.drawable.ic_mode_smoke)
    val warm = Step(R.string.step_warm, R.drawable.ic_flame)
    val food = Step(R.string.step_food, R.drawable.ic_lid)
    val cook = Step(R.string.step_cook, R.drawable.ic_mode_grill)
    val end = Step(R.string.step_done, R.drawable.ic_plate)
    val steps = listOfNotNull(light.takeIf { smoke }, warm, food, cook, end)
    val at = when {
        v?.phase == CookPhase.RESTING || v?.phase == CookPhase.DONE || v?.prompt == Prompt.GET_FOOD || v?.prompt == Prompt.DONE -> end
        v?.prompt == Prompt.ADD_FOOD -> food
        v?.phase == CookPhase.COOKING -> cook
        v?.phase == CookPhase.PREHEAT -> warm
        else -> steps.first()
    }
    val index = steps.indexOf(at)
    val pulse by rememberInfiniteTransition(label = "step").animateFloat(1f, 1.14f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")
    val done = G.heatFill
    val ahead = G.track
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).drawBehind {
            val n = steps.size
            val y = 15.dp.toPx()
            fun x(i: Int) = size.width * (i + 0.5f) / n
            for (i in 0 until n - 1) {
                val a = if (rtl) size.width - x(i) else x(i)
                val b = if (rtl) size.width - x(i + 1) else x(i + 1)
                drawLine(if (i < index) done else ahead, Offset(a, y), Offset(b, y), 3.dp.toPx(), StrokeCap.Round)
            }
        },
    ) {
        steps.forEachIndexed { i, s ->
            val here = i == index
            val past = i < index
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(30.dp).graphicsLayer { if (here) { scaleX = pulse; scaleY = pulse } }.clip(CircleShape)
                        .background(if (here || past) G.heatFill else G.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (past) R.drawable.ic_check else s.icon), contentDescription = null,
                        tint = if (here || past) Color.White else G.textMuted, modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    stringResource(s.label), style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (here) FontWeight.Bold else FontWeight.Medium),
                    color = if (here) G.text else G.textSecondary, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ what needs doing now

/**
 * The one thing that needs a hand right now, loud: shut the lid, put the food in, flip it, a fault,
 * a lost thermometer or link. Nothing here when nothing is asked.
 */
@Composable
fun MomentBanner(state: UiState, probes: List<ProbeEntry>) {
    val v = state.view
    val cooking = v?.phase?.heating == true
    val armed = state.autoStop?.let { a -> probes.firstOrNull { it.key == a.probeKey } }
    val lidLong = cooking && v.lidOpen == true
    when {
        (v?.error ?: 0) > 0 -> Banner(R.drawable.ic_warning, R.string.notif_error, stringResource(R.string.notif_error_text, v?.error ?: 0), danger = true)
        state.waitingForLid -> Banner(R.drawable.ic_lid, R.string.notif_lid, stringResource(R.string.notif_lid_text))
        state.cookStartedAt != null && v != null && v.sources.isEmpty() -> Banner(R.drawable.ic_warning, R.string.notif_link_lost, stringResource(if (state.autoStop != null) R.string.notif_link_lost_armed else R.string.notif_link_lost_text), danger = true)
        cooking && state.autoStop != null && armed != null && armed.tempC == null -> Banner(
            R.drawable.ic_thermo, R.string.banner_probe_lost,
            stringResource(R.string.notif_probe_lost_text, temp(state.autoStop.pullC.toDouble(), state.unitsF, false)), danger = true,
        )
        v?.prompt == Prompt.ADD_FOOD -> Banner(R.drawable.ic_mode_grill, R.string.banner_food, stringResource(R.string.banner_food_text))
        v?.prompt == Prompt.FLIP_FOOD -> Banner(R.drawable.ic_refresh, R.string.prompt_flip_food, stringResource(R.string.banner_flip_text))
        v?.prompt == Prompt.GET_FOOD || v?.prompt == Prompt.DONE -> Banner(R.drawable.ic_check, R.string.prompt_done, stringResource(R.string.prompt_get_food), ok = true)
        lidLong -> Banner(R.drawable.ic_lid, R.string.notif_lid, stringResource(R.string.banner_lid_text))
    }
}

@Composable
private fun Banner(@DrawableRes icon: Int, title: Int, text: String, danger: Boolean = false, ok: Boolean = false) {
    val bg = if (danger) G.dangerContainer else if (ok) G.okContainer else G.heatContainer
    val fg = if (danger) G.onDangerContainer else if (ok) G.onOkContainer else G.onHeatContainer
    val dot = if (danger) G.danger else if (ok) G.ok else G.heatFill
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bg).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(dot), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = fg)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
        }
    }
}

// ------------------------------------------------------------------ the cook under way

@Composable
fun CookingPanel(state: UiState, view: GrillView, probes: List<ProbeEntry>, onSkip: () -> Unit, onChange: (PlanField, Int) -> Unit, onSensors: () -> Unit) {
    val auto = state.autoStop
    val lead = probes.firstOrNull { it.key == auto?.probeKey } ?: probes.firstOrNull { it.tempC != null && it.targetC != null }
    val warming = view.phase == CookPhase.PREHEAT || view.phase == CookPhase.IGNITION
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JourneyRail(state)
        MomentBanner(state, probes)
        when {
            warming || view.phase == CookPhase.WAITING_LID -> WarmLead(state, view, lead, onSkip)
            lead != null -> MeatLead(
                lead, state,
                pullC = auto?.takeIf { it.probeKey == lead.key }?.pullC ?: lead.targetC?.minus(state.carryoverC),
                capLine = view.secondsLeft?.takeIf { auto != null }?.let { stringResource(R.string.cap_footer, hm((it + 59) / 60)) },
            )
            else -> TimeLead(view.secondsLeft, view.secondsSet, state.nowMillis) { onChange(PlanField.END, 5) }
        }
        ChangeRow(timed = auto == null, smoke = view.smoke == true, enabled = state.canControl && state.command !is CommandStatus.Busy, onChange = onChange)
        val others = probes.filter { it.tempC != null && (it.key != lead?.key || warming) }
        if (others.isNotEmpty()) ProbeTiles(others, state, onSensors)
        CurveCard(state, probes)
    }
}

/** Warming up: the grill's climb to its target, when it gets there, and the way to skip it. */
@Composable
private fun WarmLead(state: UiState, view: GrillView, lead: ProbeEntry?, onSkip: () -> Unit) {
    val f = state.unitsF
    val igniting = view.phase == CookPhase.IGNITION
    val warming = igniting || view.phase == CookPhase.PREHEAT
    val target = setpointC(view)
    val hot = view.prompt == Prompt.ADD_FOOD
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hot) stringResource(R.string.at_heat) else if (igniting) stringResource(R.string.igniting) else target?.let { stringResource(R.string.heating_to, temp(it.toDouble(), f, withUnit = false)) } ?: stringResource(R.string.preheat_title),
                style = MaterialTheme.typography.titleSmall, color = G.text, modifier = Modifier.weight(1f),
            )
            state.preheatEtaSec?.takeIf { !hot && it > 0 }?.let { Pill(stringResource(R.string.eta_short, etaText(it)), G.primaryContainer, G.onPrimaryContainer, icon = R.drawable.ic_timer) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RollingNumber(temp(view.grillC, f, withUnit = false), view.grillC?.toInt(), LiveNumeral, G.heat)
            Spacer(Modifier.weight(1f))
            if (warming && !hot) GlassButton(stringResource(if (igniting) R.string.skip_ignition else R.string.skip_preheat), R.drawable.ic_skip, onSkip, enabled = state.canControl && state.command !is CommandStatus.Busy)
        }
        VSpace(6)
        val now = view.grillC
        if (!igniting && now != null && target != null) {
            val from = state.preheatFromC?.coerceAtMost(now) ?: 20.0
            Bar(((now - from) / (target - from).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f), G.heatFill)
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape), color = G.heatFill, trackColor = G.track)
        }
        VSpace(10)
        val end = when {
            state.autoStop != null && lead != null -> stringResource(
                R.string.then_until, lead.label, temp(state.autoStop.pullC.toDouble(), f, false), temp(state.autoStop.targetC.toDouble(), f, false),
            )
            (view.secondsSet ?: 0) > 0 -> stringResource(R.string.then_for, hm(((view.secondsSet ?: 0) + 59) / 60))
            else -> null
        }
        if (end != null) Text(end, style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary)
    }
}

/** What can be changed mid-cook, one tap each. Nothing here moves by itself. */
@Composable
private fun ChangeRow(timed: Boolean, smoke: Boolean, enabled: Boolean, onChange: (PlanField, Int) -> Unit) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(R.drawable.ic_flame, R.string.cell_heat, PlanField.HEAT),
            if (timed) Triple(R.drawable.ic_timer, R.string.time_title, PlanField.END) else Triple(R.drawable.ic_thermo, R.string.target_word, PlanField.END),
            Triple(R.drawable.ic_mode_smoke, R.string.change_smoke, PlanField.OPTIONS),
            Triple(R.drawable.ic_mode_grill, R.string.change_program, PlanField.MODE),
        ).forEach { (icon, label, field) ->
            val press = remember { MutableInteractionSource() }
            val lit = field == PlanField.OPTIONS && smoke
            Column(
                Modifier.weight(1f).height(66.dp).control(RoundedCornerShape(18.dp), false, press, enabled)
                    .clickable(interactionSource = press, indication = ripple(), enabled = enabled, role = Role.Button) { view.haptic(Haptic.Tap); onChange(field, 0) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = if (lit) G.heat else if (enabled) G.primary else G.textMuted, modifier = Modifier.size(22.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (enabled) G.text else G.textMuted, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
            }
        }
    }
}

/** A raised button that sits inside a card. */
@Composable
fun GlassButton(label: String, @DrawableRes icon: Int, onClick: () -> Unit, enabled: Boolean = true) {
    val press = remember { MutableInteractionSource() }
    val view = LocalView.current
    val fg = if (enabled) G.primary else G.textMuted
    Row(
        Modifier.heightIn(min = 48.dp).control(RoundedCornerShape(16.dp), false, press, enabled)
            .clickable(interactionSource = press, indication = ripple(), enabled = enabled, role = Role.Button) { view.haptic(Haptic.Tap); onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

// ------------------------------------------------------------------ before and after

/** Seconds without a word from the grill before the starting card says what to check. */
private const val SLOW_START_S = 15

/**
 * Between the press and the grill's first report: what was sent, how long it has been, and, once
 * the grill is slow to answer, what to check and a way out instead of an endless spinner.
 */
@Composable
fun StartingPanel(state: UiState, summary: String, onCancel: () -> Unit) {
    val sent = state.command is CommandStatus.Done
    val elapsed = ((state.nowMillis - (state.startingSince ?: state.nowMillis)) / 1000).toInt().coerceAtLeast(0)
    val slow = elapsed >= SLOW_START_S && !state.waitingForLid
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JourneyRail(state)
        MomentBanner(state, emptyList())
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (sent || slow) R.string.starting_waiting else R.string.starting_sending), style = MaterialTheme.typography.titleMedium, color = G.text, modifier = Modifier.weight(1f))
                Text(countdown(elapsed), style = MaterialTheme.typography.titleMedium.merge(Numeric), color = G.textSecondary)
            }
            VSpace(4)
            Text(summary, style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary)
            VSpace(12)
            LinearProgressIndicator(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape), color = G.heatFill, trackColor = G.track)
            AnimatedVisibility(slow) {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = G.heat, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.starting_slow), style = MaterialTheme.typography.bodyMedium, color = G.text, modifier = Modifier.weight(1f))
                }
            }
            if (slow || state.waitingForLid) {
                TextButton(onClick = onCancel, enabled = state.command !is CommandStatus.Busy, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.starting_cancel), color = G.primary) }
            }
        }
    }
}

/**
 * The end of a cook stays on screen until closed or the next start: how it ended, and, when a
 * thermometer ended it, the meat's climb to its target while it rests.
 */
@Composable
fun FinishedPanel(c: CookSummary, state: UiState, probes: List<ProbeEntry>, onCarryover: (Int) -> Unit, onClose: () -> Unit) {
    val f = state.unitsF
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(c.endedAt))
    val probe = probes.firstOrNull { it.key == c.probeKey }
    val now = probe?.tempC
    val resting = c.reason == EndReason.AUTO_STOP && c.targetC != null && now != null
    val reached = resting && (now >= c.targetC!! || (c.peakC ?: 0.0) >= c.targetC)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(G.ok), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = G.surface, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (reached) R.string.rest_done else if (resting) R.string.rest_now else R.string.prompt_done),
                    style = MaterialTheme.typography.titleLarge, color = G.text,
                )
                Text(
                    when (c.reason) {
                        EndReason.AUTO_STOP -> stringResource(R.string.finished_auto, temp(c.pullC?.toDouble(), f, withUnit = false), ltr(clock))
                        EndReason.MANUAL -> stringResource(R.string.finished_manual, ltr(clock))
                        EndReason.FINISHED -> stringResource(R.string.finished_done, ltr(clock))
                    },
                    style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary,
                )
            }
        }
        if (resting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RollingNumber(temp(now, f, withUnit = false), now.toInt(), LiveNumeral, if (reached) G.ok else G.text)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    c.probeAtEndC?.let {
                        val rise = now - it
                        Text(stringResource(if (rise >= 0) R.string.rose_resting else R.string.fell_resting, ltr((if (rise >= 0) "+" else "") + delta(rise, f))), style = MaterialTheme.typography.titleSmall.merge(Numeric), color = G.text)
                    }
                    c.peakC?.let { Text(stringResource(R.string.rest_peak, temp(it, f, false)), style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary) }
                }
            }
            val from = c.probeAtEndC ?: (c.pullC ?: 0).toDouble()
            Bar(((now - from) / (c.targetC!! - from).coerceAtLeast(0.5)).toFloat().coerceIn(0f, 1f), G.ok)
            VSpace(8)
            Text(
                stringResource(if (reached) R.string.rest_serve else R.string.rest_wait, temp(c.targetC.toDouble(), f, false)),
                style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary,
            )
        }
        // The owner's own meat, measured: once it peaked, offer its real climb for the next cook.
        val measured = if (c.peakC != null && c.probeAtEndC != null) (c.peakC - c.probeAtEndC).roundToInt() else null
        val settled = now != null && c.peakC != null && now <= c.peakC - 0.4
        if (resting && settled && measured != null && measured in 1..10 && measured != state.carryoverC) {
            VSpace(10)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.carryover_learned, ltr("+" + delta(measured.toDouble(), f)), ltr("+" + delta(state.carryoverC.toDouble(), f))),
                    style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.text, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                GlassButton(stringResource(R.string.carryover_use), R.drawable.ic_check, { onCarryover(measured) })
            }
        }
        VSpace(10)
        Row(verticalAlignment = Alignment.CenterVertically) {
            c.startedAt?.let { start ->
                Text(
                    stringResource(R.string.notif_took, hm(((c.endedAt - start) / 60_000).toInt())),
                    style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary, modifier = Modifier.weight(1f),
                )
            } ?: Spacer(Modifier.weight(1f))
            // The big button below does this too, while the grill can be reached.
            if (!state.canControl) GlassButton(stringResource(R.string.close), R.drawable.ic_check, onClose)
        }
    }
}

/** Two centred lines under the grill: what it is doing, and the one number or hint that goes with it. */
@Composable
fun Headline(state: UiState, modifier: Modifier = Modifier) {
    val (title, sub, hot) = headline(state)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = if (hot) G.heat else G.text, maxLines = 1, textAlign = TextAlign.Center)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodyLarge.merge(Numeric), color = G.textSecondary, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun headline(state: UiState): Triple<String, String?, Boolean> {
    val v = state.view
    val f = state.unitsF
    val program = v?.mode?.let { m ->
        val heat = if (m == com.example.mygrill.core.CookMode.GRILL) com.example.mygrill.core.CookSpecs.grillLevel(v.setpoint)?.let { stringResource(levelName(it)) } else v.setpoint?.let { temp(it.toDouble(), f, false) }
        listOfNotNull(stringResource(m.label()), heat, stringResource(R.string.woodfire).takeIf { v.smoke == true }).joinToString(" · ")
    }
    val since = state.cookStartedAt?.let { stringResource(R.string.for_time, hm(((state.nowMillis - it) / 60_000).toInt())) }
    val line = listOfNotNull(program, since).joinToString(" · ").ifEmpty { null }
    return when {
        v == null -> Triple(stringResource(R.string.phase_searching), stringResource(R.string.phase_searching_hint), false)
        state.waitingForLid -> Triple(stringResource(R.string.head_lid), line, true)
        state.startingSince != null -> Triple(stringResource(R.string.head_starting), null, false)
        v.prompt == Prompt.ADD_FOOD -> Triple(stringResource(R.string.head_food), line, false)
        v.phase == CookPhase.OFF -> Triple(stringResource(R.string.grill_off_title), stringResource(if (state.canWake) R.string.head_off_wake else R.string.head_off), false)
        v.phase == CookPhase.IGNITION -> Triple(stringResource(R.string.igniting), line, false)
        v.phase == CookPhase.PREHEAT -> Triple(stringResource(R.string.head_warming), line, false)
        v.phase == CookPhase.COOKING -> Triple(stringResource(if (v.lidOpen == true) R.string.lid_open_title else R.string.head_cooking), line, v.lidOpen == true)
        v.phase == CookPhase.RESTING || v.phase == CookPhase.DONE -> Triple(stringResource(R.string.prompt_done), line, false)
        state.lastCook != null -> Triple(stringResource(R.string.head_after), stringResource(R.string.head_hot).takeIf { (v.grillC ?: 0.0) > 60 }, false)
        v.phase == CookPhase.IDLE -> Triple(
            stringResource(R.string.head_ready),
            if (v.lidOpen == true) stringResource(R.string.head_ready_lid) else if ((v.grillC ?: 0.0) > 60) stringResource(R.string.head_hot) else null, false,
        )
        else -> Triple(stringResource(v.phase.label()), line, false)
    }
}
