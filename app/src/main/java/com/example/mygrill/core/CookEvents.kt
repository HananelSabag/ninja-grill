package com.example.mygrill.core

/** Moments of a cook worth telling the owner about, even with the phone in a pocket. */
enum class CookEvent {
    /** The grill lit: ignition or preheat began. */
    STARTED,
    /** A start (or a running cook) is held until the lid is shut. */
    LID_HOLD,
    /** The lid has been open for a while with the heat on. */
    LID_OPEN,
    /** Hot: the food can go in. */
    PREHEAT_DONE,
    FLIP,
    /** A timed cook is in its last minutes. */
    ENDING_SOON,
    PULL_SOON,
    PULL_NOW,
    /** The cook ended by itself (timer, the grill's own probe program). */
    DONE,
    /** Someone stopped it: the app, or Start/Stop on the grill. */
    STOPPED,
    /** Resting after the pull, the meat climbed to its target. */
    RESTED,
    TURNED_OFF,
    STOP_FAILED,
    START_FAILED,
    /** A cook runs and neither channel hears the grill. */
    LINK_LOST,
    /** The cook waits on a thermometer that stopped reading. */
    PROBE_LOST,
    PROBE_BATTERY,
    GRILL_ERROR,
}

enum class EndReason { AUTO_STOP, MANUAL, FINISHED }

/**
 * Follows one grill through its cooks and says what just happened. Pure (time and readings come
 * in), so every rule below is unit-tested: it decides what reaches the owner's lock screen.
 *
 * A cook begins when the grill heats (or holds for its lid) and ends when it reports an end or has
 * been quiet for [END_MS]: a phase can flicker for a second between Bluetooth and the cloud. Each
 * moment is told once per cook; the ones that can come back (lid, flip, lost link) re-arm when the
 * condition passes, and are reported in [Output.cleared] so a stale alert can be taken down.
 */
class CookWatch {
    data class Input(
        val now: Long,
        val view: GrillView?,
        /** A start was sent and the grill hasn't taken it up yet. */
        val starting: Boolean = false,
        /** A thermometer ends this cook, and what it reads now. */
        val armed: Boolean = false,
        val armedProbeC: Double? = null,
        val ownerStopped: Boolean = false,
        val autoStopped: Boolean = false,
        /** After a pull: the target the meat climbs to, and its reading. */
        val restTargetC: Int? = null,
        val restC: Double? = null,
        val lowBattery: Boolean = false,
    )

    data class Ended(val startedAt: Long?, val endedAt: Long, val reason: EndReason)

    data class Output(val events: List<CookEvent>, val cleared: List<CookEvent>, val ended: Ended? = null)

    var running = false
        private set
    var startedAt: Long? = null
        private set

    private var prev: GrillView? = null
    private var heated = false
    private var warmed = false
    private var lastLeft: Int? = null
    private var endSince: Long? = null
    private var lidSince: Long? = null
    private var unheardSince: Long? = null
    private var linkToldAt: Long? = null
    private var probeLostSince: Long? = null
    private var endedAt: Long? = null
    private var restored = false
    private val fired = mutableSetOf<CookEvent>()
    private val events = mutableListOf<CookEvent>()
    private val cleared = mutableListOf<CookEvent>()

    /** A cook that was under way when the app's process died: carry on, don't announce it again. */
    fun restore(startedAt: Long?) {
        running = true
        heated = true
        restored = true
        this.startedAt = startedAt
        fired += CookEvent.STARTED
    }

    fun update(i: Input): Output {
        events.clear()
        cleared.clear()
        val ended = step(i)
        return Output(events.toList(), cleared.toList(), ended)
    }

    private fun step(i: Input): Ended? {
        val v = i.view
        // No channel hears it: an offline view says "off", but mid-cook that is silence, not news.
        if (v == null || v.sources.isEmpty()) return unheard(i, v)
        unheardSince = null
        rearm(CookEvent.LINK_LOST)

        val before = prev
        prev = v
        val live = v.phase.heating || v.phase == CookPhase.WAITING_LID
        val finished = v.finished
        // It ended while nobody was watching: nothing to announce now.
        if (restored) {
            restored = false
            if (!live || finished) running = false else warmed = v.phase == CookPhase.COOKING
        }

        // The app just opened onto a cook already running: watch it, announce nothing that passed.
        if (before == null && live && !finished && !running) {
            begin(startedAt = null)
            heated = true
            warmed = v.phase == CookPhase.COOKING
            fired += CookEvent.STARTED
        } else if (!running && live && !finished) {
            begin(startedAt = i.now)
        }

        val hold = v.phase == CookPhase.WAITING_LID || (i.starting && v.lidOpen == true)
        if (hold) fire(CookEvent.LID_HOLD) else rearm(CookEvent.LID_HOLD)

        if (running && live) {
            endSince = null
            if (v.phase.heating && !heated) {
                heated = true
                fire(CookEvent.STARTED)
            }
            val wasWarming = before?.phase == CookPhase.PREHEAT || before?.phase == CookPhase.IGNITION
            val askedForFood = v.prompt == Prompt.ADD_FOOD && before != null && before.prompt != Prompt.ADD_FOOD
            if (!warmed && !finished && ((wasWarming && v.phase == CookPhase.COOKING) || askedForFood)) {
                warmed = true
                fire(CookEvent.PREHEAT_DONE)
            }
            if (v.prompt == Prompt.FLIP_FOOD) {
                if (before?.prompt != Prompt.FLIP_FOOD) fire(CookEvent.FLIP)
            } else rearm(CookEvent.FLIP)

            if (v.lidOpen == true && v.phase.heating) {
                val since = lidSince ?: i.now.also { lidSince = it }
                if (i.now - since >= LID_OPEN_MS) fire(CookEvent.LID_OPEN)
            } else {
                lidSince = null
                rearm(CookEvent.LID_OPEN)
            }

            if (v.phase == CookPhase.COOKING) {
                v.secondsLeft?.let { left ->
                    if (!i.armed && endingSoon(left, v.secondsSet)) fire(CookEvent.ENDING_SOON)
                    lastLeft = left
                }
            }
            // While it warms up the probe may still be on the counter, so only its silence counts.
            if (i.armed && i.armedProbeC == null && v.phase.heating) {
                val since = probeLostSince ?: i.now.also { probeLostSince = it }
                if (i.now - since >= PROBE_LOST_MS) fire(CookEvent.PROBE_LOST)
            } else {
                probeLostSince = null
                rearm(CookEvent.PROBE_LOST)
            }
            if (i.lowBattery) fire(CookEvent.PROBE_BATTERY)
        }
        if ((v.error ?: 0) > 0) fire(CookEvent.GRILL_ERROR)

        var ended: Ended? = null
        if (running && finished) {
            ended = end(i, i.now)
        } else if (running && !live) {
            val since = endSince ?: i.now.also { endSince = it }
            if (v.phase == CookPhase.OFF || i.now - since >= END_MS) ended = end(i, since)
        }

        if (!running) {
            if (before != null && before.phase != CookPhase.OFF && v.phase == CookPhase.OFF) fire(CookEvent.TURNED_OFF)
            else if (v.phase != CookPhase.OFF) fired -= CookEvent.TURNED_OFF
            rest(i)
        }
        return ended
    }

    private fun unheard(i: Input, v: GrillView?): Ended? {
        if (!running) {
            val before = prev
            if (v != null) {
                if (before != null && before.phase != CookPhase.OFF) fire(CookEvent.TURNED_OFF)
                prev = v
            }
            rest(i)
            return null
        }
        val since = unheardSince ?: i.now.also { unheardSince = it }
        // At the edge of Bluetooth range the link comes and goes: once in a while is enough.
        if (i.now - since >= LINK_LOST_MS && (linkToldAt?.let { i.now - it >= LINK_AGAIN_MS } != false) && fired.add(CookEvent.LINK_LOST)) {
            linkToldAt = i.now
            events += CookEvent.LINK_LOST
        }
        if (i.now - since < GIVE_UP_MS) return null
        running = false
        endedAt = since
        prev = v
        return Ended(startedAt, since, EndReason.FINISHED)
    }

    /** The meat keeps climbing off the heat: tell when it lands on the target, for a while. */
    private fun rest(i: Input) {
        val end = endedAt ?: return
        if (i.restTargetC != null && i.restC != null && i.now - end < REST_WATCH_MS && i.restC >= i.restTargetC) fire(CookEvent.RESTED)
    }

    private fun begin(startedAt: Long?) {
        running = true
        this.startedAt = startedAt
        heated = false
        warmed = false
        lastLeft = null
        endSince = null
        endedAt = null
        lidSince = null
        probeLostSince = null
        linkToldAt = null
        fired.clear()
    }

    private fun end(i: Input, at: Long): Ended {
        running = false
        endedAt = at
        endSince = null
        val byGrill = prev?.finished == true || (lastLeft ?: Int.MAX_VALUE) <= TIMER_END_S
        val reason = when {
            i.autoStopped -> EndReason.AUTO_STOP
            i.ownerStopped -> EndReason.MANUAL
            byGrill -> EndReason.FINISHED
            else -> EndReason.MANUAL
        }
        // The pull alert already said the thermometer's own stop.
        when (reason) {
            EndReason.FINISHED -> fire(CookEvent.DONE)
            EndReason.MANUAL -> fire(CookEvent.STOPPED)
            EndReason.AUTO_STOP -> Unit
        }
        listOf(CookEvent.LID_HOLD, CookEvent.LID_OPEN, CookEvent.PROBE_LOST, CookEvent.FLIP, CookEvent.ENDING_SOON, CookEvent.PREHEAT_DONE, CookEvent.STARTED)
            .forEach(::rearm)
        return Ended(startedAt, at, reason)
    }

    private fun fire(e: CookEvent) {
        if (fired.add(e)) events += e
    }

    private fun rearm(e: CookEvent) {
        if (fired.remove(e)) cleared += e
    }

    private val GrillView.finished
        get() = phase == CookPhase.DONE || phase == CookPhase.RESTING || prompt == Prompt.DONE || prompt == Prompt.GET_FOOD

    companion object {
        const val END_MS = 6_000L
        const val LID_OPEN_MS = 90_000L
        const val PROBE_LOST_MS = 60_000L
        const val LINK_LOST_MS = 90_000L
        const val LINK_AGAIN_MS = 10 * 60_000L
        const val GIVE_UP_MS = 30 * 60_000L
        const val REST_WATCH_MS = 45 * 60_000L
        private const val TIMER_END_S = 90

        /** Three minutes before the end of a longer cook, one minute before the end of a short one. */
        fun endingSoon(left: Int, set: Int?): Boolean = left > 0 && when {
            set == null || set >= 8 * 60 -> left <= 3 * 60
            set >= 150 -> left <= 60
            else -> false
        }
    }
}
