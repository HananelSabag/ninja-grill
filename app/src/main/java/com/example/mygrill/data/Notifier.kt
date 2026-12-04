package com.example.mygrill.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.mygrill.MainActivity
import com.example.mygrill.R
import com.example.mygrill.core.CookEvent
import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookPhase
import com.example.mygrill.core.CookSpecs
import com.example.mygrill.core.EndReason
import com.example.mygrill.core.GrillView
import com.example.mygrill.core.Prompt
import com.example.mygrill.ui.hm
import com.example.mygrill.ui.label
import com.example.mygrill.ui.ltr
import com.example.mygrill.ui.temp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Three kinds of notification: moments of a cook (heads-up, sound), the few that must be heard
 * wherever the phone is (time to pull, a stop that failed, a thermometer gone quiet: the alarm
 * volume), and the ongoing card, a live update on Android 16+, while a cook is watched.
 * An alert whose moment has passed (the lid was shut, the link is back) takes itself down.
 */
class Notifier(private val context: Context) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_CRITICAL, str(R.string.notif_channel_critical), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = str(R.string.notif_channel_critical_hint)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 900)
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                },
                NotificationChannel(CH_ALERTS, str(R.string.notif_channel_alerts), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = str(R.string.notif_channel_alerts_hint)
                    enableVibration(true)
                },
                NotificationChannel(CH_LIVE, str(R.string.notif_channel_live), NotificationManager.IMPORTANCE_LOW).apply {
                    description = str(R.string.notif_channel_live_hint)
                    setShowBadge(false)
                },
            ),
        )
    }

    fun canPost(): Boolean = (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && nm.areNotificationsEnabled()

    // ------------------------------------------------------------------ moments

    fun alert(event: CookEvent, state: UiState, appInFront: Boolean) {
        if (!canPost()) return
        // The screen already says these to whoever just pressed the button.
        if (appInFront && (event == CookEvent.START_FAILED || (event == CookEvent.STOPPED && state.lastCook?.reason == EndReason.MANUAL))) return
        ensureChannels()
        val (title, text) = words(event, state)
        // A lost link is only urgent when a thermometer's stop depends on it.
        val critical = event in CRITICAL && (event != CookEvent.LINK_LOST || state.autoStop != null)
        val b = NotificationCompat.Builder(context, if (critical) CH_CRITICAL else CH_ALERTS)
            .setSmallIcon(icon(event))
            .setLargeIcon(picture(open = event == CookEvent.LID_HOLD || event == CookEvent.LID_OPEN || event == CookEvent.PREHEAT_DONE))
            .setColor(colour(event))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(if (critical) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setContentIntent(openApp())
        when (event) {
            CookEvent.STARTED -> b.addAction(0, str(R.string.action_stop), openApp(OPEN_STOP)).setTimeoutAfter(15 * 60_000L)
            CookEvent.ENDING_SOON -> b.addAction(0, str(R.string.action_more_time), openApp(OPEN_TIME))
                .addAction(0, str(R.string.action_stop), openApp(OPEN_STOP)).setTimeoutAfter(5 * 60_000L)
            CookEvent.STOP_FAILED, CookEvent.PROBE_LOST, CookEvent.LID_OPEN -> b.addAction(0, str(R.string.action_stop), openApp(OPEN_STOP))
            else -> Unit
        }
        // A later moment makes the earlier ones old news.
        PASSED[event]?.forEach(::cancel)
        nm.notify(ID_ALERT + event.ordinal, b.build())
    }

    fun cancel(event: CookEvent) = nm.cancel(ID_ALERT + event.ordinal)

    fun cancelAll() = CookEvent.entries.forEach(::cancel)

    fun test() {
        ensureChannels()
        nm.notify(
            ID_TEST,
            NotificationCompat.Builder(context, CH_ALERTS).setSmallIcon(R.drawable.ic_flame).setLargeIcon(picture(false)).setColor(HEAT)
                .setContentTitle(str(R.string.notif_test_title)).setContentText(str(R.string.notif_test_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(openApp()).build(),
        )
    }

    private fun words(event: CookEvent, s: UiState): Pair<String, String> {
        val v = s.view
        val f = s.unitsF
        val stop = s.autoStop ?: s.lastAutoStop
        val probe = stop?.let { probeName(s, it.probeKey) }.orEmpty()
        val probeNow = stop?.let { probeTemp(s, it.probeKey) }
        val pull = temp(stop?.pullC?.toDouble(), f, withUnit = false)
        return when (event) {
            CookEvent.STARTED -> str(R.string.notif_started) to listOfNotNull(
                (s.lastRequest?.let { heatLine(it.mode, it.temp, f) } ?: v?.let { heatLine(it.mode, it.setpoint, f) }).takeIf { !it.isNullOrEmpty() },
                endLine(s),
                str(R.string.notif_igniting).takeIf { v?.phase == CookPhase.IGNITION },
            ).joinToString(" · ")
            CookEvent.LID_HOLD -> str(R.string.notif_lid) to str(R.string.notif_lid_text)
            CookEvent.LID_OPEN -> str(R.string.notif_lid_long) to str(R.string.notif_lid_long_text)
            CookEvent.PREHEAT_DONE -> {
                // Skipped, not finished: the grill isn't hot, and saying so would burn someone's dinner.
                val cold = v?.prompt == null && v?.grillC != null && targetC(v)?.let { v.grillC < it - 60 } == true
                if (cold) str(R.string.notif_cooking) to str(R.string.notif_cooking_text, temp(v?.grillC, f))
                else str(R.string.notif_hot) to str(R.string.notif_hot_text, temp(v?.grillC, f))
            }
            CookEvent.FLIP -> str(R.string.prompt_flip_food) to str(R.string.notif_flip_text)
            CookEvent.ENDING_SOON -> str(R.string.notif_ending, minutes(v?.secondsLeft)) to
                str(R.string.notif_ending_text, clock(s.nowMillis + (v?.secondsLeft ?: 0) * 1000L))
            CookEvent.PULL_SOON -> str(R.string.notif_pull_soon) to str(R.string.notif_pull_soon_text, probe, temp(probeNow, f, false), pull)
            CookEvent.PULL_NOW -> str(R.string.notif_pull_now) to str(R.string.notif_pull_now_text, probe, pull, temp(stop?.targetC?.toDouble(), f, false))
            CookEvent.DONE -> str(R.string.prompt_done) to endText(s)
            CookEvent.STOPPED -> str(R.string.notif_stopped) to endText(s)
            CookEvent.RESTED -> str(R.string.notif_rested) to
                str(R.string.notif_rested_text, s.lastCook?.probeKey?.let { probeName(s, it) }.orEmpty(), temp(s.lastCook?.targetC?.toDouble(), f, false))
            CookEvent.TURNED_OFF -> str(R.string.notif_off) to str(R.string.notif_off_text)
            CookEvent.STOP_FAILED -> str(R.string.notif_stop_failed) to str(R.string.notif_stop_failed_text, probe)
            CookEvent.START_FAILED -> str(R.string.notif_start_failed) to str(R.string.notif_start_failed_text)
            CookEvent.LINK_LOST -> str(R.string.notif_link_lost) to
                str(if (s.autoStop != null) R.string.notif_link_lost_armed else R.string.notif_link_lost_text)
            CookEvent.PROBE_LOST -> str(R.string.notif_probe_lost, probe) to str(R.string.notif_probe_lost_text, pull)
            CookEvent.PROBE_BATTERY -> str(R.string.notif_battery, probe) to str(R.string.notif_battery_text)
            CookEvent.GRILL_ERROR -> str(R.string.notif_error) to str(R.string.notif_error_text, v?.error ?: 0)
        }
    }

    /** "until 56° on the black probe" or "0:25": what will end the cook. */
    private fun endLine(s: UiState): String? {
        val a = s.autoStop
        if (a != null) return str(R.string.notif_until, shortName(s, a.probeKey), temp(a.targetC.toDouble(), s.unitsF, false))
        val secs = s.lastRequest?.seconds ?: s.view?.secondsSet ?: return null
        return str(R.string.notif_for, hm((secs + 59) / 60))
    }

    private fun endText(s: UiState): String {
        val c = s.lastCook ?: return str(R.string.prompt_get_food)
        val took = c.startedAt?.let { str(R.string.notif_took, hm(((c.endedAt - it) / 60_000).toInt())) }
        val meat = c.probeKey?.let { k -> probeTemp(s, k)?.let { shortName(s, k) + " " + temp(it, s.unitsF, false) } }
        val lead = str(R.string.prompt_get_food).takeIf { c.reason == EndReason.FINISHED }
        return listOfNotNull(lead, took, meat).joinToString(" · ").ifEmpty { str(R.string.prompt_get_food) }
    }

    // ------------------------------------------------------------------ ongoing card

    /** What the ongoing card shows; it is re-posted only when this changes. */
    fun liveKey(s: UiState): String {
        val v = s.view
        val probes = KEYS.map { probeTemp(s, it)?.toInt() }
        return listOf(
            v?.phase, v?.prompt, v?.lidOpen, v?.mode, v?.setpoint, v?.grillC?.toInt(), v?.secondsLeft?.div(60), probes, s.unitsF, s.autoStop,
            s.waitingForLid, s.startingSince != null, s.lastCook?.endedAt, s.pullEtaSec?.div(60), s.preheatEtaSec?.div(60), s.cookActive,
        ).joinToString("|")
    }

    fun live(s: UiState): Notification {
        val v = s.view
        val f = s.unitsF
        val warming = v?.phase == CookPhase.PREHEAT || v?.phase == CookPhase.IGNITION
        val cooking = v?.phase == CookPhase.COOKING
        val a = s.autoStop
        val meat = a?.let { probeTemp(s, it.probeKey) }
        val heat = v?.let { heatLine(it.mode, it.setpoint, f) }?.takeIf { it.isNotEmpty() }
        val rest = s.lastCook
        val title = when {
            s.waitingForLid -> str(R.string.notif_lid)
            v == null || v.sources.isEmpty() -> str(R.string.phase_searching)
            v.prompt == Prompt.ADD_FOOD || v.prompt == Prompt.FLIP_FOOD -> str(v.prompt.label())
            v.phase == CookPhase.IGNITION -> str(R.string.igniting)
            v.phase == CookPhase.PREHEAT -> listOfNotNull(
                str(R.string.notif_live_warming, temp(v.grillC, f, false), temp(targetC(v)?.toDouble(), f, false)),
                s.preheatEtaSec?.let { str(R.string.eta_short, minutes(it)) },
            ).joinToString(" · ")
            cooking && a != null && meat != null -> listOfNotNull(
                str(R.string.notif_live_meat, shortName(s, a.probeKey), temp(meat, f, false), temp(a.pullC.toDouble(), f, false)),
                s.pullEtaSec?.let { str(R.string.eta_short, minutes(it)) },
            ).joinToString(" · ")
            cooking && v.secondsLeft != null -> str(R.string.notif_live_left, hm((v.secondsLeft + 59) / 60), clock(s.nowMillis + v.secondsLeft * 1000L))
            s.startingSince != null -> str(R.string.starting_waiting)
            v.phase == CookPhase.IDLE && s.cookStartedAt != null -> str(R.string.notif_stopped)
            rest != null && rest.reason == EndReason.AUTO_STOP -> str(
                R.string.notif_live_resting, temp(rest.probeKey?.let { probeTemp(s, it) }, f, false), temp(rest.targetC?.toDouble(), f, false),
            )
            else -> listOfNotNull(str(v.phase.label()), heat).joinToString(" · ")
        }
        val parts = buildList {
            heat?.takeIf { warming || cooking }?.let { add(it) }
            v?.grillC?.let { add(str(R.string.notif_live_grill, temp(it, f, false))) }
            if (cooking) v.airC?.let { add(str(R.string.notif_live_air, temp(it, f, false))) }
            for (key in KEYS) {
                if (key == a?.probeKey && cooking) continue
                val t = probeTemp(s, key) ?: continue
                add(shortName(s, key) + " " + temp(t, f, false))
            }
        }
        val text = parts.joinToString(" · ")
        val b = NotificationCompat.Builder(context, CH_LIVE)
            .setSmallIcon(R.drawable.ic_flame)
            .setColor(HEAT)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp())
        if (warming || cooking || s.startingSince != null) b.addAction(0, str(R.string.action_stop), openApp(OPEN_STOP))
        if (warming && s.canControl) b.addAction(0, str(if (v.phase == CookPhase.IGNITION) R.string.skip_ignition else R.string.skip_preheat), skipIntent())
        if (cooking) b.addAction(0, str(R.string.action_change), openApp(OPEN_CHANGE))

        val done = progress(s)
        if (Build.VERSION.SDK_INT >= 36) {
            // Android 16's live update: the cook as one line (heat up, then cook) and a chip by the clock.
            b.setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgressSegments(
                        listOf(
                            NotificationCompat.ProgressStyle.Segment(WARM_PART).setColor(HEAT),
                            NotificationCompat.ProgressStyle.Segment(COOK_PART).setColor(if (done >= WARM_PART + COOK_PART) OK else BLUE),
                        ),
                    )
                    .setProgress(done)
                    .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_flame)),
            )
            b.setRequestPromotedOngoing(true)
            val chip = when {
                s.waitingForLid -> str(R.string.chip_lid)
                cooking && meat != null -> temp(meat, f, false)
                cooking && v.secondsLeft != null -> hm((v.secondsLeft + 59) / 60)
                v?.grillC != null -> temp(v.grillC, f, false)
                else -> null
            }
            if (chip != null) b.setShortCriticalText(chip)
        } else {
            b.setStyle(NotificationCompat.BigTextStyle().bigText(text))
            if (warming || cooking) b.setProgress(WARM_PART + COOK_PART, done, false)
        }
        val left = v?.secondsLeft?.takeIf { it > 0 && cooking && a == null }
        if (left != null) {
            b.setWhen(System.currentTimeMillis() + left * 1000L).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
        } else {
            b.setShowWhen(false)
        }
        return b.build()
    }

    /** Where the cook stands on the card's line: the warm-up first, then the meat or the clock. */
    private fun progress(s: UiState): Int {
        val v = s.view ?: return 0
        fun part(f: Double, n: Int) = (f.coerceIn(0.0, 1.0) * n).toInt()
        return when (v.phase) {
            CookPhase.PREHEAT -> {
                val target = targetC(v) ?: return 0
                val from = s.preheatFromC ?: 20.0
                part(((v.grillC ?: from) - from) / (target - from).coerceAtLeast(1.0), WARM_PART)
            }
            CookPhase.COOKING -> {
                val a = s.autoStop
                val meat = a?.let { probeTemp(s, it.probeKey) }
                val left = v.secondsLeft
                val set = v.secondsSet
                WARM_PART + when {
                    a != null && meat != null -> part((meat - MEAT_FROM_C) / (a.pullC - MEAT_FROM_C), COOK_PART)
                    left != null && set != null && set > 0 -> part(1 - left / set.toDouble(), COOK_PART)
                    else -> 0
                }
            }
            CookPhase.DONE, CookPhase.RESTING -> WARM_PART + COOK_PART
            else -> if (s.lastCook != null) WARM_PART + COOK_PART else 0
        }
    }

    fun updateLive(s: UiState) {
        if (canPost()) nm.notify(ID_LIVE, live(s))
    }

    // ------------------------------------------------------------------ words and parts

    private fun targetC(v: GrillView): Int? = v.setpoint?.let { if (v.mode == CookMode.GRILL && it in 1..3) CookSpecs.GRILL_LEVEL_C[it - 1] else it }

    private fun heatLine(mode: CookMode?, setpoint: Int?, unitsF: Boolean): String {
        mode ?: return ""
        val heat = when {
            mode == CookMode.GRILL -> CookSpecs.grillLevel(setpoint)?.let { str(listOf(R.string.heat_lo, R.string.heat_med, R.string.heat_hi)[it - 1]) }
            setpoint != null -> temp(setpoint.toDouble(), unitsF, withUnit = false)
            else -> null
        }
        return listOfNotNull(str(mode.label()), heat).joinToString(" ")
    }

    private fun probeName(s: UiState, key: String): String {
        val i = key.takeLast(1).toInt()
        return if (key.startsWith("ext")) str(if ((i == 0) == s.extWhiteFirst) R.string.probe_white_full else R.string.probe_black_full)
        else str(R.string.probe_n_full, i + 1)
    }

    private fun shortName(s: UiState, key: String): String {
        val i = key.takeLast(1).toInt()
        return if (key.startsWith("ext")) str(if ((i == 0) == s.extWhiteFirst) R.string.probe_white else R.string.probe_black) else str(R.string.probe_n, i + 1)
    }

    private fun probeTemp(s: UiState, key: String): Double? {
        val i = key.takeLast(1).toInt()
        return if (key.startsWith("ext")) s.external?.takeIf { it.connected }?.reading?.probesC?.getOrNull(i)
        else s.view?.probes?.getOrNull(i)?.tempC
    }

    private fun minutes(seconds: Int?): String {
        val m = ((seconds ?: 0) + 59) / 60
        return if (m < 60) str(R.string.minutes_short, m) else hm(m)
    }

    private fun clock(at: Long): String = ltr(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at)))

    private fun icon(e: CookEvent): Int = when (e) {
        CookEvent.LID_HOLD, CookEvent.LID_OPEN -> R.drawable.ic_lid
        CookEvent.DONE, CookEvent.RESTED -> R.drawable.ic_check
        CookEvent.ENDING_SOON -> R.drawable.ic_timer
        CookEvent.PULL_SOON, CookEvent.PULL_NOW, CookEvent.PROBE_LOST, CookEvent.PROBE_BATTERY -> R.drawable.ic_thermo
        CookEvent.STOP_FAILED, CookEvent.START_FAILED, CookEvent.GRILL_ERROR, CookEvent.LINK_LOST -> R.drawable.ic_warning
        CookEvent.TURNED_OFF -> R.drawable.ic_power
        CookEvent.STOPPED -> R.drawable.ic_stop
        else -> R.drawable.ic_flame
    }

    private fun colour(e: CookEvent): Int = when (e) {
        CookEvent.DONE, CookEvent.RESTED -> OK
        CookEvent.STOP_FAILED, CookEvent.START_FAILED, CookEvent.GRILL_ERROR, CookEvent.PROBE_LOST, CookEvent.LINK_LOST -> RED
        CookEvent.TURNED_OFF, CookEvent.STOPPED, CookEvent.ENDING_SOON -> BLUE
        else -> HEAT
    }

    /** The grill itself beside the words: lid up when the words are about the lid or the food. */
    private fun picture(open: Boolean): Bitmap? = runCatching {
        val d = context.getDrawable(if (open) R.drawable.grill_open else R.drawable.grill_closed)!!
        val size = (96 * context.resources.displayMetrics.density).toInt()
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(it))
        }
    }.getOrNull()

    private fun str(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun openApp(what: String? = null): PendingIntent = PendingIntent.getActivity(
        context, what?.hashCode() ?: 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (what != null) putExtra(EXTRA_OPEN, what).setAction("open.$what") },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun skipIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent(context, CookActionReceiver::class.java).setAction(CookActionReceiver.SKIP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CH_CRITICAL = "cook_critical"
        const val CH_ALERTS = "cook_alerts"
        const val CH_LIVE = "cook_live"
        const val ID_LIVE = 1
        private const val ID_TEST = 2
        private const val ID_ALERT = 100
        const val EXTRA_OPEN = "open"
        const val OPEN_STOP = "stop"
        const val OPEN_CHANGE = "change"
        const val OPEN_TIME = "time"
        private const val WARM_PART = 35
        private const val COOK_PART = 65
        /** Meat out of the fridge or off the counter: where its part of the line begins. */
        private const val MEAT_FROM_C = 10.0
        private val KEYS = listOf("ext0", "ext1", "ninja0", "ninja1")
        private val CRITICAL = setOf(CookEvent.PULL_NOW, CookEvent.STOP_FAILED, CookEvent.PROBE_LOST, CookEvent.LINK_LOST)
        private val PASSED = mapOf(
            CookEvent.STARTED to listOf(CookEvent.LID_HOLD, CookEvent.START_FAILED, CookEvent.TURNED_OFF),
            CookEvent.PREHEAT_DONE to listOf(CookEvent.STARTED),
            CookEvent.FLIP to listOf(CookEvent.STARTED, CookEvent.PREHEAT_DONE),
            CookEvent.ENDING_SOON to listOf(CookEvent.STARTED, CookEvent.PREHEAT_DONE, CookEvent.FLIP),
            CookEvent.PULL_SOON to listOf(CookEvent.STARTED, CookEvent.PREHEAT_DONE, CookEvent.FLIP),
            CookEvent.PULL_NOW to listOf(CookEvent.STARTED, CookEvent.PREHEAT_DONE, CookEvent.FLIP, CookEvent.PULL_SOON),
            CookEvent.RESTED to listOf(CookEvent.PULL_NOW),
        )
        private val HEAT = 0xFFE8641E.toInt()
        private val BLUE = 0xFF1F7AD1.toInt()
        private val OK = 0xFF0B8A4E.toInt()
        private val RED = 0xFFE5372B.toInt()
    }
}
