package com.example.mygrill.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.mygrill.BuildConfig
import com.example.mygrill.R
import com.example.mygrill.core.CookPhase
import com.example.mygrill.core.Source
import com.example.mygrill.data.Channel
import com.example.mygrill.data.GrillRepository
import com.example.mygrill.data.ThemeMode
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.DarkGrill
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.GrillColors
import com.example.mygrill.ui.theme.LightGrill
import com.example.mygrill.ui.theme.Numeric
import com.example.mygrill.ui.theme.SkyMood
import kotlin.math.roundToInt

/**
 * Settings under the same sky as the grill, starting with the two devices themselves: the grill
 * (its picture, what it's doing, how the app reaches it) and the thermometer (its two probes, live).
 * Then the cook's own settings, then the look and the account. Short choices are made on the spot;
 * the few longer ones open the same bottom sheet as the rest of the app.
 */
@Composable
fun SettingsScreen(state: UiState, repo: GrillRepository, onBack: () -> Unit, onLogin: () -> Unit, onFindThermometer: () -> Unit) {
    BackHandler(onBack = onBack)
    var panel by rememberSaveable { mutableStateOf<String?>(null) } // "channel" | "key" | "account"
    Sky(skyMood(state)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            ScreenBar(stringResource(R.string.settings), onBack)
            val scroll = rememberScrollState()
            Column(
                Modifier.fillMaxSize().fadingEdges(scroll).verticalScroll(scroll).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GrillDevice(state, onChannel = { panel = "channel" }, onKey = { panel = "key" })
                ThermoDevice(state, repo, onFind = onFindThermometer)

                Group(stringResource(R.string.section_cooking)) {
                    SettingRow(R.drawable.ic_bell, stringResource(R.string.settings_notify), stringResource(R.string.settings_notify_hint)) {
                        Switch(
                            checked = state.notify, onCheckedChange = repo::setNotify,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = G.primary, checkedThumbColor = G.onPrimary, checkedBorderColor = G.primary,
                                uncheckedTrackColor = G.surfaceAlt, uncheckedThumbColor = G.textMuted, uncheckedBorderColor = G.textMuted,
                            ),
                        )
                    }
                    if (state.notify) {
                        RowDivider()
                        SettingRow(R.drawable.ic_play, stringResource(R.string.settings_test), stringResource(R.string.settings_test_hint)) {
                            SmallControl(stringResource(R.string.settings_test_send), R.drawable.ic_play, onClick = repo::testAlert)
                        }
                    }
                    RowDivider()
                    SettingRow(R.drawable.ic_thermo, stringResource(R.string.carryover_title), stringResource(R.string.carryover_hint)) {
                        LcdStepper(
                            value = if (state.unitsF) (state.carryoverC * 9 / 5.0).roundToInt() else state.carryoverC,
                            spoken = "+" + delta(state.carryoverC.toDouble(), state.unitsF),
                            onMinus = { repo.setCarryover(state.carryoverC - 1) },
                            onPlus = { repo.setCarryover(state.carryoverC + 1) },
                        )
                    }
                    RowDivider()
                    SettingRow(R.drawable.ic_ruler, stringResource(R.string.settings_units), null) {
                        MiniSegmented(listOf(false to ltr("°C"), true to ltr("°F")), state.unitsF, repo::setUnitsF)
                    }
                }

                Group(stringResource(R.string.section_general)) {
                    Text(
                        stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge, color = G.text,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeTile(ThemeMode.LIGHT, stringResource(R.string.theme_light), state.themeMode, repo::setThemeMode)
                        ThemeTile(ThemeMode.DARK, stringResource(R.string.theme_dark), state.themeMode, repo::setThemeMode)
                        ThemeTile(ThemeMode.SYSTEM, stringResource(R.string.theme_system), state.themeMode, repo::setThemeMode)
                    }
                    RowDivider()
                    SettingRow(
                        R.drawable.ic_user, stringResource(R.string.settings_account),
                        if (state.loggedIn) state.email else stringResource(R.string.account_hint),
                        onClick = { panel = "account" },
                    ) {
                        StatusPill(stringResource(if (state.loggedIn) R.string.account_connected else R.string.account_signed_out), ok = state.loggedIn)
                    }
                }

                Text(
                    "Ninja Grill · " + stringResource(R.string.version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium, color = G.textMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                )
            }
        }
    }

    panel?.let { which ->
        GrillSheet(onDismiss = { panel = null }) {
            Column(Modifier.fillMaxWidth().imePadding().padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (which) {
                    "channel" -> ChannelPanel(state, repo)
                    "key" -> KeyPanel(state, repo, onDone = { panel = null })
                    "account" -> AccountPanel(state, repo, onLogin = { panel = null; onLogin() })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ the devices

/** The grill as a device: its picture (grey while it sleeps), what it's doing, and its two links. */
@Composable
private fun GrillDevice(state: UiState, onChannel: () -> Unit, onKey: () -> Unit) {
    val v = state.view
    val asleep = v == null || v.phase == CookPhase.OFF
    val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val dark = G.dark
    Card(padding = 0) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp, 96.dp).drawBehind { stageDisc(dark) }, contentAlignment = Alignment.TopCenter) {
                Image(
                    painterResource(R.drawable.grill_closed), contentDescription = null, contentScale = ContentScale.Fit,
                    colorFilter = if (asleep) grey else null, alpha = if (asleep) 0.7f else 1f,
                    modifier = Modifier.size(96.dp, 90.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(ltr(stringResource(R.string.device_grill)), style = MaterialTheme.typography.titleMedium, color = G.text, maxLines = 1)
                Text(
                    listOfNotNull(
                        if (v == null) stringResource(R.string.phase_searching) else stringResource(v.phase.label()),
                        v?.model?.let { ltr(it) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = G.textSecondary, maxLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinkChip(R.drawable.ic_bluetooth, stringResource(R.string.source_ble), v != null && Source.BLE in v.sources && state.channel != Channel.CLOUD, G.ble)
                    LinkChip(R.drawable.ic_cloud, stringResource(R.string.source_cloud), v?.cloudConnected == true && state.channel != Channel.BLE, G.cloud)
                }
            }
        }
        RowDivider()
        SettingRow(R.drawable.ic_bluetooth, stringResource(R.string.settings_channel), stringResource(R.string.channel_hint), onClick = onChannel) {
            Value(channelName(state.channel))
        }
        RowDivider()
        SettingRow(R.drawable.ic_key, stringResource(R.string.settings_ble_key), null, onClick = onKey) {
            StatusPill(stringResource(if (state.keyLoaded) R.string.key_ok else R.string.key_missing), ok = state.keyLoaded)
        }
    }
}

/** The disc the grill stands on at home, small. */
private fun DrawScope.stageDisc(dark: Boolean) {
    val c = Offset(size.width / 2, size.height * 0.93f)
    val rx = size.width * 0.5f
    val ry = rx * 0.16f
    drawOval(
        Brush.radialGradient(listOf((if (dark) Color(0xFF000000) else Color(0xFF06203C)).copy(alpha = 0.28f), Color.Transparent), c, rx),
        Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2),
    )
}

/** The thermometer base as a device: its two probes as they read now, and what can be done with it. */
@Composable
private fun ThermoDevice(state: UiState, repo: GrillRepository, onFind: () -> Unit) {
    val ext = state.external
    Card(padding = 0) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Brush.verticalGradient(listOf(G.lcdHi, G.lcd))),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_thermo), contentDescription = null, tint = G.lcdAccent, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (ext == null) stringResource(R.string.settings_external) else ltr(ext.name ?: stringResource(R.string.ext_title)),
                    style = MaterialTheme.typography.titleMedium, color = G.text, maxLines = 1,
                )
                val r = ext?.reading?.takeIf { ext.connected }
                Text(
                    when {
                        ext == null -> stringResource(R.string.ext_none)
                        !ext.connected -> stringResource(R.string.ext_searching)
                        r?.baseBatteryPct != null -> stringResource(R.string.ext_connected) + " · " + stringResource(R.string.ext_base_battery, r.baseBatteryPct)
                        else -> stringResource(R.string.ext_connected)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = G.textSecondary, maxLines = 2,
                )
            }
            if (ext == null) SmallControl(stringResource(R.string.ext_add), R.drawable.ic_plus, primary = true, onClick = onFind)
            else Dot(if (ext.connected) G.ok else G.textMuted, 9, pulsing = !ext.connected)
        }
        if (ext != null) {
            val r = ext.reading?.takeIf { ext.connected }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..1).forEach { i ->
                    ProbeCell(
                        key = "ext$i", name = externalName(state, i), state = state,
                        reading = when {
                            r == null -> "—"
                            r.docked.getOrNull(i) == true -> stringResource(R.string.ext_in_base)
                            else -> temp(r.probesC.getOrNull(i), state.unitsF)
                        },
                        battery = r?.probeBatteryPct?.getOrNull(i),
                    )
                }
            }
            if (r == null && ext.connected) {
                Text(
                    stringResource(R.string.ext_not_heard), style = MaterialTheme.typography.bodySmall, color = G.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            // The base's slots aren't colour-coded: the owner says which colour sits in slot 1.
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmallControl(stringResource(R.string.ext_swap_short), R.drawable.ic_refresh, onClick = repo::swapExternalColours)
                SmallControl(stringResource(R.string.ext_find), R.drawable.ic_thermo, onClick = onFind)
                Spacer(Modifier.weight(1f))
                SmallControl(stringResource(R.string.ext_remove), null, quiet = true, onClick = repo::clearExternal)
            }
        }
    }
}

/** One wireless probe: its colour, its name, what it reads (or that it's in the base), its battery. */
@Composable
private fun RowScope.ProbeCell(key: String, name: String, state: UiState, reading: String, battery: Int?) {
    Row(
        Modifier.weight(1f).heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).background(G.glassSoft)
            .border(1.dp, G.glassEdge.copy(alpha = G.glassEdge.alpha * 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProbeDot(key, state, 14)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelMedium, color = G.textSecondary, maxLines = 1)
            Text(reading, style = MaterialTheme.typography.titleMedium.merge(Numeric), color = G.text, maxLines = 1)
        }
        if (battery != null) Text(ltr("$battery%"), style = MaterialTheme.typography.labelSmall.merge(Numeric), color = if (battery <= 15) G.heat else G.textMuted)
    }
}

/** A channel's light: lit in its own colour when the grill is heard on it, grey when not. */
@Composable
private fun LinkChip(@DrawableRes icon: Int, label: String, live: Boolean, tint: Color) {
    Row(
        Modifier.clip(CircleShape).background(if (live) tint.copy(alpha = 0.14f) else G.track.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = if (live) tint else G.textMuted, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (live) G.text else G.textMuted, maxLines = 1)
    }
}

// ------------------------------------------------------------------ panels

@Composable
private fun ChannelPanel(state: UiState, repo: GrillRepository) {
    PanelTitle(stringResource(R.string.settings_channel))
    Segmented(
        listOf(
            Channel.AUTO to stringResource(R.string.channel_auto),
            Channel.BLE to stringResource(R.string.channel_ble),
            Channel.CLOUD to stringResource(R.string.channel_cloud),
        ),
        state.channel, repo::setChannel,
    )
    Text(
        stringResource(
            when (state.channel) {
                Channel.AUTO -> R.string.channel_auto_hint
                Channel.BLE -> R.string.channel_ble_hint
                Channel.CLOUD -> R.string.channel_cloud_hint
            },
        ),
        style = MaterialTheme.typography.bodyMedium, color = G.textSecondary,
    )
}

@Composable
private fun KeyPanel(state: UiState, repo: GrillRepository, onDone: () -> Unit) {
    var bundle by remember { mutableStateOf("") }
    var address by remember { mutableStateOf(state.grillAddress.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val view = LocalView.current
    PanelTitle(stringResource(R.string.settings_ble_key))
    Text(
        if (state.keyLoaded) stringResource(R.string.key_loaded, state.grillAddress ?: "—") else stringResource(R.string.key_missing),
        style = MaterialTheme.typography.bodyLarge, color = if (state.keyLoaded) G.ok else G.heat,
    )
    Field(bundle, { bundle = it }, stringResource(R.string.key_paste_hint), singleLine = false)
    Field(address, { address = it }, stringResource(R.string.grill_address_hint), singleLine = true, caps = true)
    error?.let { Text(stringResource(R.string.key_invalid, it), style = MaterialTheme.typography.bodySmall, color = G.danger) }
    Button(
        onClick = {
            error = repo.importKey(bundle, address.ifBlank { null })
            view.haptic(if (error == null) Haptic.Confirm else Haptic.Reject)
            if (error == null) onDone()
        },
        enabled = bundle.isNotBlank(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) { Text(stringResource(R.string.save)) }
}

@Composable
private fun AccountPanel(state: UiState, repo: GrillRepository, onLogin: () -> Unit) {
    PanelTitle(stringResource(R.string.settings_account))
    Text(
        if (state.loggedIn) stringResource(R.string.account_signed_in, state.email.orEmpty()) else stringResource(R.string.account_signed_out),
        style = MaterialTheme.typography.bodyLarge, color = G.text,
    )
    Text(stringResource(R.string.account_hint), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary)
    if (state.loggedIn) {
        FilledTonalButton(onClick = repo::logout, shape = RoundedCornerShape(16.dp), modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.logout)) }
    } else {
        Button(onClick = onLogin, shape = RoundedCornerShape(16.dp), modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.login_now)) }
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = G.text)
}

@Composable
private fun channelName(c: Channel): String = stringResource(
    when (c) {
        Channel.AUTO -> R.string.channel_auto
        Channel.BLE -> R.string.channel_ble
        Channel.CLOUD -> R.string.channel_cloud
    },
)

// ------------------------------------------------------------------ rows

/** A caption and one piece of glass under it. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = G.textSecondary, modifier = Modifier.padding(start = 8.dp))
        Card(padding = 0) { content() }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), thickness = 1.dp, color = G.track.copy(alpha = G.track.alpha * 0.6f))

/** One setting: icon, name (and a line under it), and its value or control at the end. */
@Composable
private fun SettingRow(@DrawableRes icon: Int, title: String, subtitle: String?, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 62.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(G.surfaceAlt.copy(alpha = if (G.dark) 0.7f else 0.9f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = G.textSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = G.text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = G.textSecondary, maxLines = 2)
        }
        Spacer(Modifier.width(10.dp))
        trailing()
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(painterResource(R.drawable.ic_chevron_end), contentDescription = null, tint = G.textMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Value(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = G.textSecondary, maxLines = 1)
}

/** Yes or no at a glance: green when it's in place, orange when it's missing. */
@Composable
private fun StatusPill(text: String, ok: Boolean) {
    Row(
        Modifier.clip(CircleShape).background(if (ok) G.okContainer else G.heatContainer).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(if (ok) G.ok else G.heat, 7)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (ok) G.onOkContainer else G.onHeatContainer, maxLines = 1)
    }
}

/** A small raised button, the same kind as the rest of the app's controls. */
@Composable
private fun SmallControl(label: String, @DrawableRes icon: Int?, primary: Boolean = false, quiet: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(13.dp)
    val fg = when {
        primary -> G.onPrimary
        quiet -> G.textSecondary
        else -> G.text
    }
    Row(
        Modifier.heightIn(min = 40.dp)
            .then(if (quiet) Modifier.clip(shape) else Modifier.control(shape, primary, press))
            .clickable(interactionSource = press, indication = ripple(), role = Role.Button) { view.haptic(Haptic.Tap); onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = if (primary) fg else G.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

/** A small choice at the end of a row, in the same raised tiles as the programs. */
@Composable
private fun <T> MiniSegmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val view = LocalView.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            val press = remember { MutableInteractionSource() }
            val fg by animateColorAsState(if (on) G.onPrimary else G.textSecondary, tween(180), label = "miniFg")
            Box(
                Modifier.size(width = 48.dp, height = 40.dp).control(RoundedCornerShape(12.dp), on, press)
                    .clickable(interactionSource = press, indication = ripple(), role = Role.RadioButton) { view.haptic(Haptic.Tap); onSelect(value) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1) }
        }
    }
}

/**
 * A number the grill uses, on the grill's own display: lit seven-segment digits on dark glass,
 * with minus and plus on either side.
 */
@Composable
private fun LcdStepper(value: Int, spoken: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val view = LocalView.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.height(44.dp).clip(shape).background(Brush.verticalGradient(listOf(G.lcdHi, G.lcd)))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape).drawBehind { drawGlassSheen(size) }
            .semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp, 44.dp).clickable(role = Role.Button) { view.haptic(Haptic.Tap); onMinus() }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_minus), contentDescription = "-", tint = G.lcdDim, modifier = Modifier.size(16.dp))
        }
        SegText("$value°", 22.dp, G.lcdAccent)
        Box(Modifier.size(42.dp, 44.dp).clickable(role = Role.Button) { view.haptic(Haptic.Tap); onPlus() }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_plus), contentDescription = "+", tint = G.lcdDim, modifier = Modifier.size(16.dp))
        }
    }
}

/** A choice of look, shown as the look itself: a little sky with a display and a card on it. */
@Composable
private fun RowScope.ThemeTile(mode: ThemeMode, label: String, current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val view = LocalView.current
    val on = mode == current
    val shape = RoundedCornerShape(15.dp)
    val edge by animateColorAsState(if (on) G.primary else G.track, tween(180), label = "themeEdge")
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton) { view.haptic(Haptic.Tap); onPick(mode) }
            .semantics { selected = on }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(66.dp).clip(shape).drawBehind { miniSky(mode) }.border(if (on) 2.dp else 1.dp, edge, shape))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (on) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = G.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) G.primary else G.textSecondary, maxLines = 1)
        }
    }
}

private fun DrawScope.miniSky(mode: ThemeMode) {
    when (mode) {
        ThemeMode.LIGHT -> scene(LightGrill)
        ThemeMode.DARK -> scene(DarkGrill)
        ThemeMode.SYSTEM -> {
            scene(LightGrill)
            val half = Path().apply {
                moveTo(size.width * 0.62f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width * 0.38f, size.height); close()
            }
            clipPath(half) { scene(DarkGrill) }
        }
    }
}

private fun DrawScope.scene(c: GrillColors) {
    drawRect(Brush.verticalGradient(c.sky(SkyMood.DAY)))
    val pad = size.width * 0.16f
    val r = CornerRadius(size.height * 0.08f)
    drawRoundRect(c.lcd, Offset(pad, size.height * 0.20f), Size(size.width * 0.40f, size.height * 0.20f), r)
    drawRoundRect(c.glass, Offset(pad, size.height * 0.52f), Size(size.width - pad * 2, size.height * 0.28f), r)
    drawCircle(c.igniteTop, size.height * 0.07f, Offset(size.width - pad - size.height * 0.07f, size.height * 0.30f))
}

/** Filled text field without the Material underline or outline: a tonal well, nothing else. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, singleLine: Boolean, caps: Boolean = false) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 4,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None,
            autoCorrectEnabled = false,
        ),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = G.surface, unfocusedContainerColor = G.surface, disabledContainerColor = G.surface,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            focusedLabelColor = G.primary, unfocusedLabelColor = G.textSecondary, cursorColor = G.primary,
            focusedTextColor = G.text, unfocusedTextColor = G.text,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
