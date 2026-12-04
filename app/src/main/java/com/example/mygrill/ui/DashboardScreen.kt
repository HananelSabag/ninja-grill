package com.example.mygrill.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.mygrill.R
import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookPhase
import com.example.mygrill.core.Source
import com.example.mygrill.data.BeaconScanner
import com.example.mygrill.data.BleProblem
import com.example.mygrill.data.Channel
import com.example.mygrill.data.CommandKind
import com.example.mygrill.data.CommandStatus
import com.example.mygrill.data.GrillRepository
import com.example.mygrill.data.Notifier
import com.example.mygrill.data.UiState
import com.example.mygrill.ui.theme.G
import com.example.mygrill.ui.theme.Numeric

private enum class Stage { NONE, READY, FINISHED, STARTING, COOKING }

/**
 * One screen, and the grill is its centre: it stays in place on its stage while everything under it
 * changes with the moment (plan, start, cook, rest). Connection lives in a pill up top; the one big
 * action is always at the bottom; lighting is held, stopping asks once.
 */
@Composable
fun DashboardScreen(state: UiState, repo: GrillRepository, open: String?, onOpened: () -> Unit, onLogin: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { repo.restart() }
    val enableBt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { repo.restart() }
    var alertsAllowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { alertsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val alertSettings = {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    // Alerts need Android's yes (13+). Asked once, on first open; after that the banner leads to the phone's settings.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        repo.markNotificationsAsked()
        alertsAllowed = ok
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && repo.shouldAskNotifications()) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val view = state.view
    val cooking = running(view?.phase)
    val stage = when {
        cooking -> Stage.COOKING
        // A start in flight: show it starting instead of the planner snapping back for a few seconds.
        state.startingSince != null -> Stage.STARTING
        view != null && state.lastCook != null -> Stage.FINISHED
        view != null -> Stage.READY
        else -> Stage.NONE
    }
    val probes = probeEntries(state)
    val planner = remember { PlannerState(state.lastPlan?.request, null, editing = false, targetC = state.lastPlan?.targetC) }
    var change by remember { mutableStateOf<PlannerState?>(null) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) } // "ignite" | "sensors" | "stop"
    LaunchedEffect(cooking) { if (!cooking) change = null }
    fun openChange(field: PlanField, more: Int) {
        change = PlannerState(repo.currentRequest(), state.autoStop, editing = true).also {
            it.focus = field
            if (more > 0 && !it.blind) it.mins += more
        }
    }
    // A notification's button lands here: stop asks, the others open the change on the right number.
    LaunchedEffect(open, cooking) {
        when (open) {
            Notifier.OPEN_STOP -> { sheet = "stop"; onOpened() }
            Notifier.OPEN_CHANGE -> if (cooking) { openChange(PlanField.HEAT, 0); onOpened() }
            Notifier.OPEN_TIME -> if (cooking) { openChange(PlanField.END, 5); onOpened() }
        }
    }

    CommandFeedback(state.command, snackbar)
    val autoStopped = stringResource(R.string.auto_stopped)
    LaunchedEffect(state.lastAutoStop) { if (state.lastAutoStop != null) snackbar.showSnackbar(autoStopped) }
    val unconfirmed = stringResource(R.string.start_unconfirmed)
    LaunchedEffect(state.startUnconfirmedAt) { if (state.startUnconfirmedAt != null) snackbar.showSnackbar(unconfirmed) }

    val plan = planner.request(probes)
    val planStop = planner.autoStop(probes, state.carryoverC)
    val planLine = planLine(plan, planStop, probes, state.unitsF)
    val panel = PanelPlan(
        mode = plan.mode,
        heat = if (plan.mode == CookMode.GRILL) listOf("LO", "MED", "HI")[(plan.temp - 1).coerceIn(0, 2)] else "${plan.temp}",
        time = clockDigits((plan.seconds + 59) / 60),
        smoke = plan.smoke,
    )

    Sky(skyMood(state)) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(snackbar) { Snackbar(it, shape = RoundedCornerShape(18.dp), containerColor = G.lcd, contentColor = G.lcdInk) }
            },
            bottomBar = { ActionBar(state, repo, stage, planLine, onIgnite = { sheet = "ignite" }, onStop = { sheet = "stop" }) },
        ) { inner ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                // Planning needs the room; a cook gives it back to the grill.
                val stageHeight by animateDpAsState((maxHeight * (if (stage == Stage.READY) 0.335f else 0.36f)).coerceIn(210.dp, 330.dp), tween(420), label = "stage")
                // The grill stays put while what's under it scrolls; on a short screen it all scrolls together.
                val pinned = maxHeight >= 620.dp
                val scroll = rememberScrollState()
                val scene: @Composable () -> Unit = {
                    TopBar(state, repo, onSettings, onStop = { sheet = "stop" })
                    GrillStage(state, plan = panel.takeIf { stage == Stage.READY || stage == Stage.STARTING }, probes, modifier = Modifier.height(stageHeight), onSensors = { sheet = "sensors" })
                    Headline(state, Modifier.padding(horizontal = 20.dp).padding(top = 2.dp, bottom = 8.dp))
                }
                Column(if (pinned) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(scroll)) {
                    scene()
                    Column(
                        (if (pinned) Modifier.weight(1f).fadingEdges(scroll).verticalScroll(scroll) else Modifier)
                            .padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Problems(
                            state, alertsAllowed,
                            onGrant = { permissions.launch(BeaconScanner.permissions()) },
                            onEnableBluetooth = { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                            onLogin = onLogin, onSettings = onSettings, onAlerts = alertSettings,
                        )
                        AnimatedContent(
                            targetState = stage,
                            transitionSpec = {
                                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 12 }) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
                            },
                            label = "stage",
                        ) { s ->
                            when (s) {
                                Stage.COOKING -> if (view != null) CookingPanel(state, view, probes, onSkip = repo::skipPreheat, onChange = ::openChange, onSensors = { sheet = "sensors" })
                                Stage.STARTING -> StartingPanel(state, planLine, onCancel = repo::cancelStart)
                                Stage.FINISHED -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    state.lastCook?.let { FinishedPanel(it, state, probes, onCarryover = repo::setCarryover, onClose = repo::dismissLastCook) }
                                    CurveCard(state, probes)
                                }
                                Stage.READY -> CookPlanner(planner, probes, state.unitsF, state.carryoverC)
                                Stage.NONE -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    val edit = change
    when {
        edit != null -> ChangeSheet(
            edit, state, probes,
            onUpdate = {
                haptics.haptic(Haptic.Confirm)
                repo.updateCook(edit.request(probes, repo.currentRequest()?.seconds), edit.autoStop(probes, state.carryoverC))
                change = null
            },
            onDismiss = { change = null },
        )
        sheet == "ignite" -> IgniteSheet(
            state, plan, planStop, probes, alertsOn = alertsAllowed && state.notify,
            onFixAlerts = { if (!state.notify) repo.setNotify(true); if (!alertsAllowed) alertSettings() },
            onIgnite = { sheet = null; repo.startCook(plan, planStop) },
            onDismiss = { sheet = null },
        )
        sheet == "sensors" -> SensorsSheet(state, probes) { sheet = null }
        sheet == "stop" -> StopDialog(onStop = { sheet = null; haptics.haptic(Haptic.Confirm); repo.stopByOwner() }, onDismiss = { sheet = null })
    }
}

/** What scrolls under the grill fades out at its edges instead of being cut. */
fun Modifier.fadingEdges(scroll: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val top = minOf(scroll.value.toFloat(), 18.dp.toPx())
        val bottom = minOf((scroll.maxValue - scroll.value).toFloat(), 22.dp.toPx())
        if (top > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, top), blendMode = BlendMode.DstIn)
        if (bottom > 0f) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - bottom, size.height), blendMode = BlendMode.DstIn)
    }

// ------------------------------------------------------------------ top bar

@Composable
private fun TopBar(state: UiState, repo: GrillRepository, onSettings: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark(Modifier.weight(1f))
        Dock(state, repo, onSettings, onStop)
    }
}

/**
 * The top's controls as one piece of glass, like the grill's own strip of keys: how the app hears
 * the grill (tap for the details), settings, and the power button, which wears the grill's state.
 */
@Composable
private fun Dock(state: UiState, repo: GrillRepository, onSettings: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.height(46.dp).glass(CircleShape), verticalAlignment = Alignment.CenterVertically) {
        LinkSegment(state, onRefresh = repo::refreshNow)
        DockDivider()
        DockButton(R.drawable.ic_settings, stringResource(R.string.settings), G.textSecondary, onClick = onSettings)
        DockDivider()
        PowerButton(state, repo, onStop)
    }
}

@Composable
private fun DockDivider() = Box(Modifier.width(1.dp).height(22.dp).background(G.track))

@Composable
private fun DockButton(icon: Int, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxHeight().width(50.dp).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), contentDescription = description, tint = tint, modifier = Modifier.size(21.dp)) }
}

/** "Ninja" heavy, "Grill" light: a wordmark rather than a label. */
@Composable
fun Wordmark(modifier: Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineSmall) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp)) { append("Ninja") }
            withStyle(SpanStyle(fontWeight = FontWeight.Light)) { append(" Grill") }
        },
        style = style, color = G.text,
        modifier = modifier,
        maxLines = 1,
    )
}

/**
 * The grill's own power button, in the corner like on any device: asleep, it wakes the panel;
 * cooking, it stops the cook; idle, it explains (a remote "sleep" exists in the firmware but its
 * command isn't known yet, and the panel sleeps by itself after ~10 idle minutes).
 */
@Composable
private fun PowerButton(state: UiState, repo: GrillRepository, onStop: () -> Unit) {
    val view = LocalView.current
    var dialog by remember { mutableStateOf<String?>(null) }
    val phase = state.view?.phase
    val tint = when {
        state.view == null || phase == CookPhase.OFF -> G.textMuted
        running(phase) -> G.danger
        else -> G.ok
    }
    DockButton(R.drawable.ic_power, stringResource(R.string.power), tint) {
        view.haptic(Haptic.Tap)
        if (running(phase)) onStop() else dialog = when {
            state.canWake -> "wake"
            else -> "sleep"
        }
    }
    when (dialog) {
        "wake" -> WakeDialog(onWake = { dialog = null; view.haptic(Haptic.Confirm); repo.wake() }, onDismiss = { dialog = null })
        "sleep" -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = G.surface,
            icon = { Icon(painterResource(R.drawable.ic_power), contentDescription = null, tint = G.primary) },
            title = { Text(stringResource(R.string.sleep_title), color = G.text) },
            text = { Text(stringResource(R.string.sleep_hint), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.got_it)) } },
        )
    }
}

/**
 * Connection at a glance: the two channels, lit when live and breathing while the grill is still
 * being looked for (the power button beside it says on or off). A tap opens the details.
 */
@Composable
private fun LinkSegment(state: UiState, onRefresh: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val v = state.view
    val bleLive = v != null && Source.BLE in v.sources && state.channel != Channel.CLOUD
    val cloudLive = v?.cloudConnected == true && state.channel != Channel.BLE
    val breath by rememberInfiniteTransition(label = "link").animateFloat(
        1f, if (v == null) 0.35f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "linkBreath",
    )
    Box {
        Row(
            Modifier.fillMaxHeight().background(if (open) G.primaryContainer else Color.Transparent)
                .clickable(onClickLabel = stringResource(R.string.conn_card_title)) { open = true }
                .padding(start = 15.dp, end = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_bluetooth), contentDescription = stringResource(R.string.source_ble),
                tint = if (bleLive) G.ble else G.textMuted, modifier = Modifier.size(19.dp).graphicsLayer { alpha = breath },
            )
            Spacer(Modifier.width(5.dp))
            Icon(
                painterResource(R.drawable.ic_cloud), contentDescription = stringResource(R.string.source_cloud),
                tint = if (cloudLive) G.cloud else G.textMuted, modifier = Modifier.size(19.dp).graphicsLayer { alpha = breath },
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = G.surface,
        ) {
            ConnectionDetails(state, onRefresh = { onRefresh(); open = false })
        }
    }
}

@Composable
private fun ConnectionDetails(state: UiState, onRefresh: () -> Unit) {
    val v = state.view
    Column(Modifier.width(300.dp).padding(horizontal = 14.dp, vertical = 2.dp)) {
        val heard = v != null && Source.BLE in v.sources
        ConnLine(
            R.drawable.ic_bluetooth, G.ble, stringResource(R.string.source_ble),
            when {
                state.channel == Channel.CLOUD -> stringResource(R.string.conn_disabled)
                state.bleProblem == BleProblem.BLUETOOTH_OFF -> stringResource(R.string.ble_phone_off)
                heard -> stringResource(R.string.ble_heard, ago(v?.beaconAgeMs))
                else -> stringResource(R.string.ble_not_heard)
            },
            live = heard && state.channel != Channel.CLOUD,
        )
        HorizontalDivider(color = G.surfaceAlt)
        ConnLine(
            R.drawable.ic_cloud, G.cloud, stringResource(R.string.source_cloud),
            when {
                state.channel == Channel.BLE -> stringResource(R.string.conn_disabled)
                !state.loggedIn -> stringResource(R.string.cloud_no_account)
                v?.cloudConnected == true -> stringResource(R.string.cloud_connected_ago, ago(v.cloudUpdatedAgeMs))
                v?.cloudConnected == false -> stringResource(R.string.cloud_offline)
                else -> "—"
            },
            live = v?.cloudConnected == true && state.channel != Channel.BLE,
        )
        HorizontalDivider(color = G.surfaceAlt)
        ConnLine(
            R.drawable.ic_flame, G.textSecondary, v?.model?.let { ltr(it) } ?: stringResource(R.string.detail_model),
            stringResource(
                when (state.channel) {
                    Channel.AUTO -> R.string.conn_commands_auto
                    Channel.BLE -> R.string.conn_commands_ble
                    Channel.CLOUD -> R.string.conn_commands_cloud
                },
            ),
            live = null,
        )
        TextButton(onClick = onRefresh, modifier = Modifier.align(Alignment.End)) {
            Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.conn_refresh))
        }
    }
}

@Composable
private fun ConnLine(icon: Int, tint: Color, title: String, subtitle: String, live: Boolean?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (live != null) {
                    Dot(if (live) G.ok else G.textMuted, 7)
                    Spacer(Modifier.width(6.dp))
                }
                Text(title, style = MaterialTheme.typography.bodyLarge, color = G.text)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = G.textSecondary)
        }
    }
}

// ------------------------------------------------------------------ setup problems

/**
 * Only what actually blocks something. Bluetooth switched off on the phone is just a note while
 * the cloud carries everything (the owner woke and ran the grill that way); without the cloud it
 * is the one real problem, and says so.
 */
@Composable
private fun Problems(state: UiState, alertsAllowed: Boolean, onGrant: () -> Unit, onEnableBluetooth: () -> Unit, onLogin: () -> Unit, onSettings: () -> Unit, onAlerts: () -> Unit) {
    if (state.notify && !alertsAllowed) Banner(stringResource(R.string.alerts_blocked), stringResource(R.string.enable_bt), onAlerts)
    if (state.demo) return
    val cloudCarries = state.channel == Channel.AUTO && state.loggedIn && state.view?.cloudConnected == true
    if (state.channel != Channel.CLOUD) {
        when (state.bleProblem) {
            BleProblem.NO_PERMISSION -> Banner(stringResource(R.string.need_bt_permission), stringResource(R.string.grant), onGrant)
            BleProblem.BLUETOOTH_OFF ->
                if (cloudCarries) Banner(stringResource(R.string.bt_off_cloud), stringResource(R.string.enable_bt), onEnableBluetooth, info = true)
                else Banner(stringResource(R.string.bt_off_alone), stringResource(R.string.enable_bt), onEnableBluetooth)
            BleProblem.NO_KEY -> Banner(stringResource(R.string.no_key), stringResource(R.string.settings), onSettings)
            BleProblem.UNSUPPORTED, null -> Unit
        }
    }
    if (state.channel != Channel.BLE) {
        when {
            state.sessionExpired -> Banner(stringResource(R.string.session_expired), stringResource(R.string.login_now), onLogin)
            !state.loggedIn -> Banner(stringResource(R.string.not_logged_in), stringResource(R.string.login_now), onLogin)
            state.cloudError != null -> Banner(stringResource(R.string.cloud_error, state.cloudError), null, null, error = true)
        }
    }
}

@Composable
private fun Banner(text: String, action: String?, onAction: (() -> Unit)?, error: Boolean = false, info: Boolean = false) {
    val bg = when {
        error -> G.dangerContainer
        info -> G.glass
                else -> G.primaryContainer
    }
    val fg = when {
        error -> G.onDangerContainer
        info -> G.textSecondary
        else -> G.onPrimaryContainer
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (info) R.drawable.ic_bluetooth else R.drawable.ic_warning), contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = if (info) G.primary else fg) }
    }
}

// ------------------------------------------------------------------ actions

/**
 * The bottom bar, always under the thumb, one action at a time. Cooking (or a start the grill has
 * taken): Stop, asks once. Sending a start: a busy button. Ready: light the grill with the plan
 * above. Panel off: switch it on (asks once). Unheard: the reason, no button.
 */
@Composable
private fun ActionBar(state: UiState, repo: GrillRepository, stage: Stage, planLine: String, onIgnite: () -> Unit, onStop: () -> Unit) {
    val phase = state.view?.phase
    val busy = state.command is CommandStatus.Busy
    val view = LocalView.current
    var confirmWake by remember { mutableStateOf(false) }
    if (confirmWake) {
        WakeDialog(
            onWake = { confirmWake = false; view.haptic(Haptic.Confirm); repo.wake() },
            onDismiss = { confirmWake = false },
        )
    }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 10.dp)) {
        val startTaken = stage == Stage.STARTING && state.command !is CommandStatus.Busy
        when {
            stage == Stage.COOKING || startTaken -> Button(
                onClick = { view.haptic(Haptic.Tap); onStop() },
                enabled = state.canControl || startTaken,
                shape = shape,
                colors = ButtonDefaults.buttonColors(containerColor = G.danger, contentColor = G.onDanger),
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { BarLabel(R.drawable.ic_stop, stringResource(R.string.stop), busy) }
            stage == Stage.STARTING -> Button(
                onClick = {}, enabled = false, shape = shape, modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { BarLabel(R.drawable.ic_play, stringResource(R.string.starting_sending), busy = true) }
            stage == Stage.FINISHED && state.canControl -> Button(
                onClick = { view.haptic(Haptic.Tap); repo.dismissLastCook() }, shape = shape, modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = G.primary, contentColor = G.onPrimary),
            ) { BarLabel(R.drawable.ic_plus, stringResource(R.string.new_cook), busy = false) }
            state.canControl -> IgniteButton(planLine, busy) { view.haptic(Haptic.Tap); onIgnite() }
            // Panel switched itself off: switch it back on from here, no trip to the grill.
            state.canWake -> {
                val press = remember { MutableInteractionSource() }
                Row(
                    Modifier.fillMaxWidth().height(60.dp).control(shape, false, press, enabled = !busy)
                        .clickable(interactionSource = press, indication = ripple(), enabled = !busy) { view.haptic(Haptic.Tap); confirmWake = true },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = G.primary, strokeWidth = 2.5.dp)
                    else Icon(painterResource(R.drawable.ic_power), contentDescription = null, tint = G.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.wake), style = MaterialTheme.typography.titleMedium, color = G.primary)
                }
            }
            else -> Row(
                Modifier.fillMaxWidth().glass(shape).heightIn(min = 60.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = G.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (phase == CookPhase.OFF) R.string.action_off else R.string.action_unreachable),
                    style = MaterialTheme.typography.bodyLarge, color = G.text,
                )
            }
        }
    }
}

/** The way to the fire: what will be lit is written on it. */
@Composable
private fun IgniteButton(planLine: String, busy: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().height(64.dp)
            .shadow(8.dp, shape, ambientColor = G.igniteBottom.copy(alpha = 0.4f), spotColor = G.igniteBottom.copy(alpha = 0.5f))
            .clip(shape).background(Brush.verticalGradient(listOf(G.igniteTop, G.igniteBottom)))
            .clickable(interactionSource = press, indication = ripple(color = Color.White), enabled = !busy, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 2.5.dp)
        else Icon(painterResource(R.drawable.ic_flame), contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ignite), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
            Text(planLine, style = MaterialTheme.typography.bodyMedium.merge(Numeric), color = Color.White, maxLines = 1)
        }
        Icon(painterResource(R.drawable.ic_chevron_end), contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Waking asks once too: it reaches the grill from anywhere (Bluetooth or cloud), so no stray taps. */
@Composable
private fun WakeDialog(onWake: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = G.surface,
        icon = { Icon(painterResource(R.drawable.ic_power), contentDescription = null, tint = G.primary) },
        title = { Text(stringResource(R.string.confirm_wake_title), color = G.text) },
        text = { Text(stringResource(R.string.confirm_wake_hint), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary) },
        confirmButton = { Button(onClick = onWake) { Text(stringResource(R.string.wake_short)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Stopping asks once, so a pocket tap never ends a cook; the stop itself is the big red button. */
@Composable
private fun StopDialog(onStop: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = G.surface,
        icon = { Icon(painterResource(R.drawable.ic_stop), contentDescription = null, tint = G.danger) },
        title = { Text(stringResource(R.string.confirm_stop_title), color = G.text) },
        text = { Text(stringResource(R.string.confirm_stop_hint), style = MaterialTheme.typography.bodyMedium, color = G.textSecondary) },
        confirmButton = {
            Button(onClick = onStop, colors = ButtonDefaults.buttonColors(containerColor = G.danger, contentColor = G.onDanger)) {
                Text(stringResource(R.string.stop))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.keep_cooking)) } },
    )
}

@Composable
private fun BarLabel(icon: Int, label: String, busy: Boolean) {
    if (busy) {
        CircularProgressIndicator(Modifier.size(20.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
    } else {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
    }
    Spacer(Modifier.width(10.dp))
    Text(label, style = MaterialTheme.typography.titleMedium)
}

/** Results land as a snackbar: "Done via Bluetooth" or what went wrong. A start shows itself instead. */
@Composable
private fun CommandFeedback(command: CommandStatus?, host: SnackbarHostState) {
    val view = LocalView.current
    val done = (command as? CommandStatus.Done)?.takeIf { it.kind != CommandKind.START }?.let {
        stringResource(R.string.cmd_done_via, stringResource(if (it.via == Source.BLE) R.string.source_ble else R.string.source_cloud))
    }
    val failed = (command as? CommandStatus.Failed)?.let { stringResource(R.string.cmd_failed, it.message) }
    LaunchedEffect(command?.at, command?.javaClass) {
        when {
            done != null -> { view.haptic(Haptic.Confirm); host.showSnackbar(done) }
            failed != null -> { view.haptic(Haptic.Reject); host.showSnackbar(failed) }
        }
    }
}
