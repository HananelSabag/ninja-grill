package com.example.mygrill.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mygrill.R
import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookRequest
import com.example.mygrill.core.CookSpecs
import com.example.mygrill.core.ModeSpec
import com.example.mygrill.core.SmokeRule
import com.example.mygrill.data.AutoStop
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.Numeric

/** The numbers of a cook the readout shows: heat, what ends it (a probe's target or a timer), and the cap. */
enum class PlanField { HEAT, END, CAP, OPTIONS, MODE }

/**
 * A cook being planned, held above the screen so the bottom bar's button can send it. Each mode
 * remembers its own heat, timer and cap while the owner flips between modes. What ends the cook
 * follows the probes until the owner picks: the first probe that reads, else the timer.
 */
@Stable
class PlannerState(initial: CookRequest?, initialAutoStop: AutoStop?, val editing: Boolean, targetC: Int? = null) {
    /** What the cook was when the change began, to say what an update will really change. */
    private val before: CookRequest? = initial.takeIf { editing }
    private val beforeTarget: Int? = initialAutoStop?.targetC
    /** Mid-cook with no idea what the grill is cooking: everything must be chosen, nothing assumed. */
    val blind = editing && initial == null
    var mode by mutableStateOf(initial?.mode ?: CookMode.GRILL)
    private val temps = mutableStateMapOf<CookMode, Int>()
    private val minutes = mutableStateMapOf<CookMode, Int>()
    private val caps = mutableStateMapOf<CookMode, Int>()
    private var smokeOn by mutableStateOf(initial?.smoke ?: false)
    private var skip by mutableStateOf(false)
    /** "time", a probe key, or null: automatic. */
    private var sourceChoice by mutableStateOf(initialAutoStop?.probeKey ?: if (editing) "time" else null)
    private var targetC by mutableIntStateOf(initialAutoStop?.targetC ?: targetC ?: 56)
    /** The cell that owns the control; null = the natural one (the target when a probe ends the cook). */
    var focus by mutableStateOf<PlanField?>(null)
    /** What the owner changed. Mid-cook only these make an update worth sending. */
    val touched = mutableStateListOf<PlanField>()

    init {
        initial?.let {
            temps[it.mode] = it.temp
            // Rounded up, like the grill's own clock.
            val m = ((it.seconds + 59) / 60).coerceAtLeast(1)
            if (initialAutoStop != null || (!editing && targetC != null)) caps[it.mode] = m else minutes[it.mode] = m
        }
    }

    private fun touch(f: PlanField) {
        if (f !in touched) touched += f
    }

    val spec: ModeSpec get() = CookSpecs.of(mode) ?: CookSpecs.all.first()
    private val minMinutes get() = if (editing) 1 else spec.minutesMin
    val minutesRange get() = minMinutes..spec.minutesMax

    var heat: Int
        get() = temps[mode]?.coerceIn(spec.tempMin, spec.tempMax) ?: spec.tempDefault
        set(v) { temps[mode] = v.coerceIn(spec.tempMin, spec.tempMax); touch(PlanField.HEAT) }

    /** Timer length when the timer ends the cook. */
    var mins: Int
        get() = minutes[mode]?.coerceIn(minutesRange) ?: spec.minutesDefault.coerceIn(minutesRange)
        set(v) { minutes[mode] = v.coerceIn(minutesRange); touch(PlanField.END) }

    /** Upper bound on a thermometer cook; the mode's maximum unless the owner dials it down. */
    var cap: Int
        get() = caps[mode]?.coerceIn(minutesRange) ?: spec.minutesMax
        set(v) { caps[mode] = v.coerceIn(minutesRange); touch(PlanField.CAP) }

    var target: Int
        get() = targetC
        set(v) { targetC = v.coerceIn(CookSpecs.PROBE_MIN, CookSpecs.PROBE_MAX); touch(PlanField.END) }

    var smoke: Boolean
        get() = when (spec.smoke) {
            SmokeRule.NEVER -> false
            SmokeRule.REQUIRED -> true
            SmokeRule.OPTIONAL -> smokeOn
        }
        set(v) { smokeOn = v; touch(PlanField.OPTIONS) }

    var skipPreheat: Boolean
        get() = skip
        set(v) { skip = v; touch(PlanField.OPTIONS) }

    fun source(probes: List<ProbeEntry>): String {
        val reading = probes.filter { it.tempC != null }.map { it.key }
        return when {
            !spec.probes -> "time"
            // A chosen probe that was unplugged no longer ends anything: fall back like a fresh plan.
            sourceChoice != null && (sourceChoice == "time" || sourceChoice in reading) -> sourceChoice!!
            else -> reading.firstOrNull() ?: "time"
        }
    }

    fun switchMode(m: CookMode) {
        if (m == mode) return
        mode = m
        focus = PlanField.HEAT
        if (editing) touch(PlanField.MODE)
    }

    fun pickSource(key: String) {
        sourceChoice = key
        touch(PlanField.END)
    }

    fun thermometer(probes: List<ProbeEntry>): Boolean = source(probes) != "time"

    fun probeKey(probes: List<ProbeEntry>): String = source(probes).takeIf { it != "time" } ?: "ninja0"

    fun focused(probes: List<ProbeEntry>): PlanField {
        val f = focus ?: if (thermometer(probes)) PlanField.END else PlanField.HEAT
        return if (f == PlanField.CAP && !thermometer(probes)) PlanField.END else f
    }

    /** [secondsLeft]: the running cook's time now, so a change of heat doesn't also round the clock. */
    fun request(probes: List<ProbeEntry>, secondsLeft: Int? = null): CookRequest {
        val byProbe = thermometer(probes)
        val port = probeKey(probes).removePrefix("ninja").toIntOrNull()
        val timeTouched = PlanField.END in touched || PlanField.CAP in touched || PlanField.MODE in touched
        val chosen = (if (byProbe) cap else mins) * 60
        return CookRequest(
            mode = mode,
            temp = heat,
            seconds = if (editing && !timeTouched && secondsLeft != null) secondsLeft.coerceIn(60, spec.minutesMax * 60) else chosen,
            smoke = smoke,
            // Ignored by the grill at start; the repository re-sends it once preheat begins.
            skipPreheat = !editing && skipPreheat,
            // The grill's own probe gets the target too, so the grill ends the cook even with the app gone.
            probeTargetsC = List(2) { i -> target.takeIf { byProbe && port == i } },
        )
    }

    /** What an update would change, as "from → to" lines. */
    fun changes(probes: List<ProbeEntry>): List<Change> {
        val b = before
        val r = request(probes)
        return buildList {
            if (b == null || b.mode != r.mode) add(Change.Mode(r.mode))
            if (b == null || b.mode != r.mode || b.temp != r.temp) add(Change.Heat(b?.temp.takeIf { b?.mode == r.mode }, r.temp, r.mode))
            if (PlanField.END in touched) {
                if (thermometer(probes)) { if (beforeTarget != target || b?.mode != r.mode) add(Change.Target(beforeTarget, target)) } else add(Change.Minutes(mins))
            }
            if (PlanField.CAP in touched && thermometer(probes)) add(Change.Cap(cap))
            if (b != null && b.smoke != r.smoke) add(Change.Smoke(r.smoke))
        }
    }

    sealed interface Change {
        data class Mode(val mode: CookMode) : Change
        data class Heat(val from: Int?, val to: Int, val mode: CookMode) : Change
        data class Target(val from: Int?, val to: Int) : Change
        data class Minutes(val to: Int) : Change
        data class Cap(val to: Int) : Change
        data class Smoke(val on: Boolean) : Change
    }

    fun autoStop(probes: List<ProbeEntry>, carryoverC: Int): AutoStop? =
        if (thermometer(probes)) AutoStop(probeKey(probes), target, target - carryoverC) else null
}

/**
 * The grill's own panel, enlarged: the programs, the display with the cook's numbers (tap one, like
 * TEMP and TIME on the grill), and the one control that turns the selected number.
 */
@Composable
fun CookPlanner(p: PlannerState, probes: List<ProbeEntry>, unitsF: Boolean, carryoverC: Int, rail: Boolean = true) {
    val view = LocalView.current
    Column(Modifier.animateContentSize(tween(220)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rail) {
            ProgramRail(p.mode) { view.haptic(Haptic.Tap); p.switchMode(it) }
            if (p.editing && PlanField.MODE in p.touched) {
                Text(stringResource(R.string.mode_switch_note), style = MaterialTheme.typography.bodyMedium, color = G.heat, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        PanelDisplay(p, probes, unitsF)
        PanelControl(p, probes, unitsF, carryoverC)
        PanelOptions(p)
    }
}

/** All seven programs at once, in the grill's own order of use; nothing hides behind a scroll. */
@Composable
fun ProgramRail(selected: CookMode, onPick: (CookMode) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            CookSpecs.all.forEach { s ->
                val on = s.mode == selected
                val press = remember { MutableInteractionSource() }
                val fg by animateColorAsState(if (on) G.onPrimary else G.text, tween(180), label = "tileFg")
                val name = stringResource(s.mode.label())
                Column(
                    Modifier
                        .weight(1f)
                        .height(64.dp)
                        .control(RoundedCornerShape(17.dp), on, press)
                        .clickable(interactionSource = press, indication = ripple(), role = Role.RadioButton, onClickLabel = name) { onPick(s.mode) }
                        .semantics { this.selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(painterResource(s.mode.icon()), contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(s.mode.shortLabel()), style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, softWrap = false)
                }
            }
        }
        AnimatedContent(selected, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(100)) }, label = "hint") { m ->
            Text(
                stringResource(R.string.mode_and_hint, stringResource(m.label()), stringResource(m.hint())),
                style = MaterialTheme.typography.bodyMedium, color = G.text, maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp),
            )
        }
    }
}

/** The display: dark glass, lit digits; the selected field is the one the control below turns. */
@Composable
private fun PanelDisplay(p: PlannerState, probes: List<ProbeEntry>, unitsF: Boolean) {
    val spec = p.spec
    val byProbe = p.thermometer(probes)
    val probe = probes.firstOrNull { it.key == p.probeKey(probes) }
    val focus = p.focused(probes)
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(G.lcdHi, G.lcd)))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .drawBehind { drawGlassSheen(size) }
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val heatC = if (spec.isLevel) CookSpecs.GRILL_LEVEL_C[p.heat - 1] else p.heat
        DisplayField(
            stringResource(R.string.cell_heat), degrees(heatC.toDouble(), unitsF),
            if (spec.isLevel) stringResource(levelName(p.heat)) else stringResource(R.string.cell_range, degrees(spec.tempMin.toDouble(), unitsF), degrees(spec.tempMax.toDouble(), unitsF)),
            focus == PlanField.HEAT, p.editing && PlanField.HEAT in p.touched, G.lcdHeat,
        ) { p.focus = PlanField.HEAT }
        if (byProbe) {
            DisplayField(
                probe?.label ?: stringResource(R.string.finish_probe), degrees(p.target.toDouble(), unitsF),
                donenessName(p.target) ?: stringResource(R.string.target_word),
                focus == PlanField.END, p.editing && PlanField.END in p.touched, G.lcdInk,
            ) { p.focus = PlanField.END }
            DisplayField(
                stringResource(R.string.cell_cap), clockDigits(p.cap),
                stringResource(if (p.cap >= spec.minutesMax) R.string.cap_max else R.string.cap_limit),
                focus == PlanField.CAP, p.editing && PlanField.CAP in p.touched, G.lcdInk,
            ) { p.focus = PlanField.CAP }
        } else {
            DisplayField(
                stringResource(if (p.editing) R.string.cell_time_left else R.string.time_title), clockDigits(p.mins),
                stringResource(R.string.cell_hm),
                focus == PlanField.END, p.editing && PlanField.END in p.touched, G.lcdInk,
            ) { p.focus = PlanField.END }
        }
    }
}

fun clockDigits(minutes: Int): String = "%d:%02d".format(minutes / 60, minutes % 60)

@Composable
private fun RowScope.DisplayField(caption: String, value: String, sub: String, selected: Boolean, changed: Boolean, ink: Color, onClick: () -> Unit) {
    val view = LocalView.current
    val bg by animateColorAsState(if (selected) Color.White.copy(alpha = 0.09f) else Color.Transparent, tween(180), label = "field")
    val mark by animateColorAsState(if (selected) G.lcdAccent else Color.Transparent, tween(180), label = "mark")
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(bg)
            .clickable(role = Role.Tab) { view.haptic(Haptic.Tap); onClick() }
            .semantics { contentDescription = "$caption $value, $sub"; this.selected = selected }
            .drawBehind {
                val w = 30.dp.toPx()
                drawRoundRect(mark, Offset((size.width - w) / 2, size.height - 5.dp.toPx()), Size(w, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            .padding(top = 8.dp, bottom = 11.dp, start = 4.dp, end = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(caption, style = MaterialTheme.typography.labelMedium, color = if (selected) G.lcdAccent else G.lcdDim, maxLines = 1)
            if (changed) {
                Spacer(Modifier.width(5.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(G.lcdHeat))
            }
        }
        Spacer(Modifier.height(6.dp))
        SegText(value, 32.dp, if (selected) ink else ink.copy(alpha = 0.86f))
        Spacer(Modifier.height(6.dp))
        Text(sub, style = MaterialTheme.typography.labelMedium, color = G.lcdDim, maxLines = 1)
    }
}

/** Turns the display's selected number: the grill's three levels, or a wheel for everything else. */
@Composable
private fun PanelControl(p: PlannerState, probes: List<ProbeEntry>, unitsF: Boolean, carryoverC: Int) {
    val view = LocalView.current
    val spec = p.spec
    AnimatedContent(
        targetState = Triple(p.focused(probes), p.thermometer(probes), p.mode),
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false) },
        label = "control",
    ) { (f, thermo, _) ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (f) {
                PlanField.HEAT, PlanField.MODE, PlanField.OPTIONS -> HeatControl(p, unitsF)
                PlanField.END -> {
                    // The choice of what ends the cook exists only when a probe is actually plugged in.
                    val reading = probes.filter { it.tempC != null }
                    if (spec.probes && reading.isNotEmpty()) {
                        SourceChips(
                            reading.map { e -> e.key to e.label + " · " + temp(e.tempC, unitsF, withUnit = false) } + ("time" to stringResource(R.string.by_time)),
                            selected = p.source(probes),
                            onPick = { view.haptic(Haptic.Tap); p.pickSource(it) },
                            timerIcon = R.drawable.ic_timer, probeIcon = R.drawable.ic_thermo,
                        )
                    }
                    if (thermo) {
                        WheelPicker(
                            values = (CookSpecs.PROBE_MIN..CookSpecs.PROBE_MAX).toList(),
                            value = p.target,
                            text = { temp(it.toDouble(), unitsF, withUnit = false) },
                            note = { donenessName(it) },
                            onChange = { p.target = it },
                        )
                        DonenessRow(p.target, unitsF) { p.target = it }
                        PullLine(p.target - carryoverC, carryoverC, p.target, unitsF)
                    } else {
                        MinutesWheel(p.mins, p.minutesRange) { p.mins = it }
                        if (p.editing) TimeNudges(p.mins) { p.mins = it }
                    }
                }
                PlanField.CAP -> {
                    MinutesWheel(p.cap, p.minutesRange) { p.cap = it }
                    Text(stringResource(R.string.cap_hint, hm(spec.minutesMax)), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

/** Doneness by name: one tap, and the wheel rolls to its degree. */
@Composable
private fun DonenessRow(target: Int, unitsF: Boolean, onPick: (Int) -> Unit) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        DONENESS.forEach { (name, c) ->
            val on = c == target
            val press = remember { MutableInteractionSource() }
            val fg = if (on) G.onPrimary else G.text
            Column(
                Modifier.weight(1f).height(54.dp).control(RoundedCornerShape(14.dp), on, press)
                    .clickable(interactionSource = press, indication = ripple(), role = Role.RadioButton) { view.haptic(Haptic.Tap); onPick(c) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(temp(c.toDouble(), unitsF, withUnit = false), style = MaterialTheme.typography.titleSmall.merge(Numeric), color = fg, maxLines = 1)
                Text(stringResource(name), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp), color = fg, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A running timer is usually changed by a few minutes, not set anew. */
@Composable
private fun TimeNudges(mins: Int, onPick: (Int) -> Unit) {
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(-5, -1, 1, 5, 10).forEach { d ->
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f).height(44.dp).control(RoundedCornerShape(13.dp), false, press)
                    .clickable(interactionSource = press, indication = ripple(), role = Role.Button) { view.haptic(Haptic.Tap); onPick(mins + d) },
                contentAlignment = Alignment.Center,
            ) { Text(ltr(if (d > 0) "+$d" else "$d"), style = MaterialTheme.typography.titleSmall.merge(Numeric), color = G.text) }
        }
    }
}

@Composable
private fun PanelOptions(p: PlannerState) {
    val spec = p.spec
    val showSmoke = spec.smoke != SmokeRule.NEVER
    val showSkip = !p.editing
    if (!showSmoke && !showSkip) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showSmoke) {
            OptionTile(
                R.drawable.ic_mode_smoke, stringResource(R.string.woodfire),
                stringResource(
                    when {
                        spec.smoke == SmokeRule.REQUIRED -> R.string.woodfire_always
                        p.smoke -> R.string.woodfire_on
                        else -> R.string.opt_off
                    },
                ),
                on = p.smoke, enabled = spec.smoke == SmokeRule.OPTIONAL,
            ) { p.smoke = !p.smoke }
        }
        if (showSkip) {
            OptionTile(
                R.drawable.ic_skip, stringResource(R.string.skip_tile),
                stringResource(if (p.skipPreheat) R.string.skip_on else R.string.opt_off),
                on = p.skipPreheat, enabled = true,
            ) { p.skipPreheat = !p.skipPreheat }
        }
    }
}

@Composable
private fun HeatControl(p: PlannerState, unitsF: Boolean) {
    val spec = p.spec
    if (spec.isLevel) {
        LevelTrack(
            (1..3).map { Triple(it, stringResource(levelName(it)), temp(CookSpecs.GRILL_LEVEL_C[it - 1].toDouble(), unitsF, withUnit = false)) },
            p.heat,
        ) { p.heat = it }
    } else {
        WheelPicker(
            values = (spec.tempMin..spec.tempMax step spec.tempStep).toList(),
            value = p.heat,
            text = { temp(it.toDouble(), unitsF, withUnit = false) },
            note = { if (it == spec.tempDefault) stringResource(R.string.default_word) else null },
            onChange = { p.heat = it },
        )
    }
}

/** Time on a wheel: every minute up to half an hour, then 5-minute steps, 15 past two hours. */
@Composable
private fun MinutesWheel(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val values = remember(range, value) {
        val steps = buildList {
            var m = range.first
            while (m <= range.last) {
                add(m)
                m += when {
                    m < 30 -> 1
                    m < 120 -> 5
                    else -> 15
                }
            }
            if (last() != range.last) add(range.last)
        }
        // The current value always sits on the wheel, even off the steps (a cook's time left).
        (steps + value.coerceIn(range)).distinct().sorted()
    }
    WheelPicker(values = values, value = value, text = { hm(it) }, note = { null }, onChange = onChange)
}

/** "Pull at 52° · +4° resting · target 56°": the live card's own words, in its colours. */
@Composable
private fun PullLine(pullC: Int, carryoverC: Int, targetC: Int, unitsF: Boolean) {
    val heat = G.heat
    val ok = G.ok
    val text = buildAnnotatedString {
        append(stringResource(R.string.pull_at))
        withStyle(SpanStyle(color = heat)) { append(temp(pullC.toDouble(), unitsF, withUnit = false)) }
        append(" · ")
        append(ltr("+" + delta(carryoverC.toDouble(), unitsF)))
        append(" ")
        append(stringResource(R.string.resting))
        append(" · ")
        append(stringResource(R.string.target_word))
        append(" ")
        withStyle(SpanStyle(color = ok)) { append(temp(targetC.toDouble(), unitsF, withUnit = false)) }
    }
    Text(text, style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = G.textSecondary)
}

/** "Grill · High (265°)", "Roast · 180°". */
@Composable
fun heatSummary(r: CookRequest, unitsF: Boolean): String {
    val mode = stringResource(r.mode.label())
    return if (r.mode == CookMode.GRILL) {
        "$mode · ${stringResource(levelName(r.temp))} (${temp(CookSpecs.GRILL_LEVEL_C[r.temp - 1].toDouble(), unitsF, withUnit = false)})"
    } else {
        "$mode · ${temp(r.temp.toDouble(), unitsF)}"
    }
}

/** "Probe 1 · pull 52° · target 56°" or "0:25". */
@Composable
fun finishSummary(r: CookRequest, a: AutoStop?, probes: List<ProbeEntry>, unitsF: Boolean): String =
    if (a != null) {
        val name = probes.firstOrNull { it.key == a.probeKey }?.label.orEmpty()
        stringResource(R.string.sum_probe_pull, name, temp(a.pullC.toDouble(), unitsF, withUnit = false), temp(a.targetC.toDouble(), unitsF, withUnit = false))
    } else {
        hm(r.seconds / 60)
    }

/** Beef and lamb doneness as final temperatures after resting; the pull point follows from them. */
val DONENESS = listOf(
    R.string.doneness_rare to 52, R.string.doneness_medium_rare to 56, R.string.doneness_medium to 60,
    R.string.doneness_medium_well to 65, R.string.doneness_well to 70,
)

/** The whole plan in one short line: "Grill high · until 56° on black", "Roast 180° · 0:25". */
@Composable
fun planLine(r: CookRequest, a: AutoStop?, probes: List<ProbeEntry>, unitsF: Boolean): String {
    val heat = stringResource(r.mode.label()) + " " + if (r.mode == CookMode.GRILL) stringResource(levelName(r.temp)) else temp(r.temp.toDouble(), unitsF, withUnit = false)
    val end = if (a != null) stringResource(R.string.plan_until, probes.firstOrNull { it.key == a.probeKey }?.label.orEmpty(), temp(a.targetC.toDouble(), unitsF, withUnit = false)) else hm(r.seconds / 60)
    return listOfNotNull(heat, end, stringResource(R.string.plan_smoke).takeIf { r.smoke && r.mode != CookMode.SMOKER }).joinToString(" · ")
}

@androidx.annotation.StringRes
fun donenessRes(targetC: Int): Int? = DONENESS.firstOrNull { it.second == targetC }?.first

@Composable
fun donenessName(targetC: Int): String? = DONENESS.firstOrNull { it.second == targetC }?.let { stringResource(it.first) }

fun levelName(level: Int): Int = listOf(R.string.heat_lo, R.string.heat_med, R.string.heat_hi)[(level - 1).coerceIn(0, 2)]

/** Hours and minutes the way the grill writes them: 0:25, 4:00. Digits only, isolated left-to-right. */
fun hm(minutes: Int): String = ltr("%d:%02d".format(minutes / 60, minutes % 60))

/** "45 דק'" or "4:00 שעות": the digits isolated left-to-right, the Hebrew word left alone. */
@Composable
fun duration(minutes: Int): String =
    if (minutes < 60) stringResource(R.string.minutes_short, minutes)
    else stringResource(R.string.hours_minutes, hm(minutes))

@DrawableRes
fun CookMode.icon(): Int = when (this) {
    CookMode.GRILL -> R.drawable.ic_mode_grill
    CookMode.SMOKER -> R.drawable.ic_mode_smoke
    CookMode.AIR_CRISP -> R.drawable.ic_mode_air
    CookMode.BAKE -> R.drawable.ic_mode_bake
    CookMode.ROAST -> R.drawable.ic_mode_roast
    CookMode.DEHYDRATE -> R.drawable.ic_mode_dehydrate
    CookMode.REHEAT -> R.drawable.ic_mode_reheat
    else -> R.drawable.ic_flame
}
