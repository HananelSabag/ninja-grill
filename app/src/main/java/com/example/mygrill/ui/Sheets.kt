package com.example.mygrill.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mygrill.R
import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookRequest
import com.example.mygrill.core.CookSpecs
import com.example.mygrill.core.Source
import com.example.mygrill.data.AutoStop
import com.example.mygrill.data.Channel
import com.example.mygrill.data.CommandStatus
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.Numeric
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrillSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = G.surfaceAlt,
        scrimColor = Color(0x66061A30),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            content = content,
        )
    }
}

// ------------------------------------------------------------------ before the fire

/**
 * Asked before any heat: what is about to happen, and the grill as it is this second (lid, link,
 * thermometer, pellets, alerts), each with a tick or with what to do. The button is held, not
 * tapped, so a pocket never lights a grill.
 */
@Composable
fun IgniteSheet(state: UiState, request: CookRequest, autoStop: AutoStop?, probes: List<ProbeEntry>, alertsOn: Boolean, onFixAlerts: () -> Unit, onIgnite: () -> Unit, onDismiss: () -> Unit) {
    val v = state.view
    val f = state.unitsF
    GrillSheet(onDismiss) {
        Text(stringResource(R.string.ignite_title), style = MaterialTheme.typography.headlineSmall, color = G.text)
        VSpace(14)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(G.heatContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(request.mode.icon()), contentDescription = null, tint = G.heat, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(heatSummary(request, f), style = MaterialTheme.typography.titleLarge.merge(Numeric), color = G.text)
                Text(finishSummary(request, autoStop, probes, f), style = MaterialTheme.typography.bodyLarge.merge(Numeric), color = G.textSecondary)
            }
        }
        VSpace(14)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(G.surface).padding(horizontal = 14.dp, vertical = 6.dp)) {
            val lid = v?.lidOpen
            Check(
                R.drawable.ic_lid,
                stringResource(if (lid == true) R.string.check_lid_open else if (lid == false) R.string.check_lid_ok else R.string.check_lid_unknown),
                stringResource(R.string.check_lid_open_hint).takeIf { lid == true }, ok = lid == false, warn = lid == true,
            )
            val ble = v != null && Source.BLE in v.sources && state.channel != Channel.CLOUD
            Check(R.drawable.ic_bluetooth, stringResource(if (ble) R.string.check_link_ble else R.string.check_link_cloud), null, ok = true)
            if (autoStop != null) {
                val p = probes.firstOrNull { it.key == autoStop.probeKey }
                Check(
                    R.drawable.ic_thermo,
                    if (p?.tempC != null) stringResource(R.string.check_probe_ok, p.label, temp(p.tempC, f, false)) else stringResource(R.string.probe_not_reading),
                    stringResource(R.string.ext_battery, p?.battery ?: 0).takeIf { p?.battery != null && p.battery in 1..15 },
                    ok = p?.tempC != null, warn = p?.tempC == null || (p.battery ?: 100) <= 15,
                )
            }
            if (request.smoke) Check(R.drawable.ic_mode_smoke, stringResource(R.string.check_pellets), null, ok = false)
            Check(
                R.drawable.ic_bell, stringResource(if (alertsOn) R.string.check_alerts_ok else R.string.check_alerts_off), null, ok = alertsOn, warn = !alertsOn,
                action = stringResource(R.string.grant).takeIf { !alertsOn }, onAction = onFixAlerts,
            )
            Check(R.drawable.ic_warning, stringResource(R.string.check_clear), null, ok = false)
        }
        VSpace(16)
        HoldButton(stringResource(R.string.hold_to_ignite), stringResource(R.string.hold_hint), enabled = state.command !is CommandStatus.Busy, onHeld = onIgnite)
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) { Text(stringResource(R.string.cancel), color = G.textSecondary) }
    }
}

@Composable
private fun Check(@DrawableRes icon: Int, text: String, hint: String?, ok: Boolean, warn: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = if (warn) G.heat else G.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = if (warn) G.heat else G.text)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = G.textSecondary)
        }
        when {
            action != null -> TextButton(onClick = onAction) { Text(action, color = G.primary) }
            ok -> Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = G.ok, modifier = Modifier.size(20.dp))
        }
    }
}

/** Fills while it's held and fires when it's full; letting go early takes it back. */
@Composable
fun HoldButton(label: String, hint: String, enabled: Boolean, onHeld: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    var early by remember { mutableStateOf(false) }
    val held by rememberUpdatedState(onHeld)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(22.dp)
    val top = G.igniteTop
    val bottom = G.igniteBottom
    Box(
        Modifier.fillMaxWidth().height(66.dp)
            .graphicsLayer { val k = 1f - fill.value * 0.02f; scaleX = k; scaleY = k }
            .shadow(8.dp, shape, ambientColor = bottom.copy(alpha = 0.4f), spotColor = bottom.copy(alpha = 0.5f))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind {
                val w = size.width * fill.value
                drawRect(Color(0xFF7A1F00).copy(alpha = 0.45f), Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height))
            }
            .semantics(mergeDescendants = true) { role = Role.Button; onClick(label) { held(); true } }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    var done = false
                    view.haptic(Haptic.Tap)
                    val job = scope.launch {
                        fill.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        done = true
                        view.haptic(Haptic.Confirm)
                        held()
                    }
                    tryAwaitRelease()
                    if (!done) {
                        job.cancel()
                        early = true
                        scope.launch { fill.animateTo(0f, tween(220)) }
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_flame), contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(label, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }
            if (early) Text(hint, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

private const val HOLD_MS = 800

// ------------------------------------------------------------------ changing a running cook

/**
 * One sheet for every change mid-cook: the same panel as the plan, opened on the number that was
 * tapped, what will change spelled out above the button, and the button off until something did.
 */
@Composable
fun ChangeSheet(p: PlannerState, state: UiState, probes: List<ProbeEntry>, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val changes = p.changes(probes)
    GrillSheet(onDismiss) {
        Text(
            if (p.blind) stringResource(R.string.change_blind_title) else stringResource(R.string.change_title, stringResource(p.mode.label())),
            style = MaterialTheme.typography.headlineSmall, color = G.text,
        )
        if (p.blind) Text(stringResource(R.string.change_blind), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary, modifier = Modifier.padding(top = 4.dp))
        VSpace(12)
        CookPlanner(p, probes, state.unitsF, state.carryoverC, rail = p.blind || p.focus == PlanField.MODE || PlanField.MODE in p.touched)
        VSpace(14)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(G.surface).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (changes.isEmpty()) Text(stringResource(R.string.change_none), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary)
            changes.forEach { c -> ChangeLine(c, state.unitsF, state.carryoverC) }
        }
        VSpace(12)
        Button(
            onClick = onUpdate,
            enabled = changes.isNotEmpty() && state.canControl && state.command !is CommandStatus.Busy,
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = G.primary, contentColor = G.onPrimary),
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) { Text(stringResource(R.string.update_grill), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.cancel), color = G.textSecondary) }
    }
}

@Composable
private fun ChangeLine(c: PlannerState.Change, unitsF: Boolean, carryoverC: Int) {
    @Composable fun heat(mode: CookMode, t: Int) = if (mode == CookMode.GRILL) stringResource(levelName(t)) + " " + temp(CookSpecs.GRILL_LEVEL_C[t - 1].toDouble(), unitsF, false) else temp(t.toDouble(), unitsF, false)
    val (label, value) = when (c) {
        is PlannerState.Change.Mode -> stringResource(R.string.change_program) to stringResource(c.mode.label())
        is PlannerState.Change.Heat -> stringResource(R.string.cell_heat) to (if (c.from != null) heat(c.mode, c.from) + " ← " else "") + heat(c.mode, c.to)
        is PlannerState.Change.Target -> stringResource(R.string.target_word) to
            (if (c.from != null) temp(c.from.toDouble(), unitsF, false) + " ← " else "") + temp(c.to.toDouble(), unitsF, false) + " · " + stringResource(R.string.pull_at) + temp((c.to - carryoverC).toDouble(), unitsF, false)
        is PlannerState.Change.Minutes -> stringResource(R.string.time_left_title) to hm(c.to)
        is PlannerState.Change.Cap -> stringResource(R.string.cell_cap) to hm(c.to)
        is PlannerState.Change.Smoke -> stringResource(R.string.woodfire) to stringResource(if (c.on) R.string.sum_on else R.string.sum_off)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = G.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium.merge(Numeric), color = G.text)
    }
}

// ------------------------------------------------------------------ everything the app can feel

/** Every sensor the app hears, in one list: the grill's own, the probes, the links. */
@Composable
fun SensorsSheet(state: UiState, probes: List<ProbeEntry>, onDismiss: () -> Unit) {
    val v = state.view
    val f = state.unitsF
    GrillSheet(onDismiss) {
        Text(stringResource(R.string.sensors_title), style = MaterialTheme.typography.headlineSmall, color = G.text)
        VSpace(12)
        Group {
            Line(R.drawable.ic_mode_grill, stringResource(R.string.temp_grill), temp(v?.grillC, f), v?.let { setpointC(it) }?.takeIf { running(v.phase) }?.let { stringResource(R.string.probe_target, temp(it.toDouble(), f, false)) }, state.rates["grill"])
            Line(R.drawable.ic_mode_air, stringResource(R.string.sensor_air), temp(v?.airC, f), stringResource(R.string.sensor_cloud_only).takeIf { v?.airC == null }, state.rates["air"])
            Line(R.drawable.ic_mode_smoke, stringResource(R.string.temp_smoke), temp(v?.smokeC, f), stringResource(R.string.sensor_cloud_only).takeIf { v?.smokeC == null }, state.rates["smoke"])
            Line(
                R.drawable.ic_lid, stringResource(R.string.sensor_lid),
                stringResource(if (v?.lidOpen == true) R.string.lid_state_open else if (v?.lidOpen == false) R.string.lid_state_closed else R.string.phase_unknown), null, null,
                color = if (v?.lidOpen == true) G.heat else G.text, divider = false,
            )
        }
        VSpace(12)
        Group {
            probes.forEachIndexed { i, p ->
                val docked = p.key.startsWith("ext") && state.external?.reading?.docked?.getOrNull(p.key.takeLast(1).toInt()) == true
                Line(
                    R.drawable.ic_thermo, stringResource(if (p.key.startsWith("ext")) R.string.sensor_probe_ext else R.string.sensor_probe_wired, p.label),
                    when {
                        p.tempC != null -> temp(p.tempC, f)
                        docked -> stringResource(R.string.ext_in_base)
                        else -> stringResource(R.string.probe_unplugged)
                    },
                    listOfNotNull(
                        p.ambientC?.let { stringResource(R.string.around, temp(it.toDouble(), f, false)) },
                        p.battery?.let { stringResource(R.string.ext_battery, it) },
                        p.targetC?.let { stringResource(R.string.probe_target, temp(it.toDouble(), f, false)) },
                    ).joinToString(" · ").ifEmpty { null },
                    state.rates[p.key], color = if (p.tempC != null) G.text else G.textMuted, divider = i < probes.lastIndex || state.external?.reading?.baseBatteryPct != null,
                )
            }
            state.external?.reading?.baseBatteryPct?.let { Line(R.drawable.ic_thermo, stringResource(R.string.sensor_base), ltr("$it%"), null, null, divider = false) }
        }
        VSpace(12)
        Group {
            Line(R.drawable.ic_bluetooth, stringResource(R.string.source_ble), if (v != null && Source.BLE in v.sources) ago(v.beaconAgeMs) else stringResource(R.string.ble_not_heard), null, null)
            Line(
                R.drawable.ic_cloud, stringResource(R.string.source_cloud), if (v?.cloudConnected == true) ago(v.cloudUpdatedAgeMs) else stringResource(R.string.cloud_offline),
                v?.rssi?.let { stringResource(R.string.sensor_wifi, ltr("$it dBm")) }, null, divider = false,
            )
        }
        VSpace(12)
        CurveCard(state, probes)
        VSpace(8)
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(G.surface).padding(horizontal = 14.dp, vertical = 4.dp), content = content)

@Composable
private fun Line(@DrawableRes icon: Int, label: String, value: String, note: String?, rate: Double?, color: Color = G.text, divider: Boolean = true) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = G.textSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = G.text)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = G.textSecondary)
        }
        if (rate != null) Text(stringResource(R.string.per_minute, ltr("%+.1f°".format(rate))), style = MaterialTheme.typography.labelMedium.merge(Numeric), color = G.textSecondary, modifier = Modifier.padding(end = 10.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.merge(Numeric), color = color, maxLines = 1)
    }
    if (divider) HorizontalDivider(color = G.surfaceAlt)
}

/** A round dot used by the top bar's connection button. */
@Composable
fun LiveDot(color: Color, pulsing: Boolean = false) = Box(Modifier.clip(CircleShape)) { Dot(color, 9, pulsing) }
