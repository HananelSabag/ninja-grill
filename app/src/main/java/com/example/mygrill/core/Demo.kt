package com.example.mygrill.core

import kotlin.math.exp
import kotlin.math.sin

/**
 * Made-up grills for looking at every screen without lighting the real one (debug builds only):
 * adb shell am start -n com.example.mygrill/.MainActivity --es demo preheat
 * The repository refuses every command while one of these is on.
 */
object Demo {
    class Scene(
        val view: GrillView,
        val external: ExternalReading? = null,
        /** A thermometer ends this cook. */
        val armed: Boolean = false,
        val curve: Boolean = false,
        val resting: Boolean = false,
    )

    val names = listOf(
        "idle", "wired", "off", "starting", "lid", "ignition", "preheat", "food", "cooking", "smoker", "timer", "flip",
        "lidcook", "waitlid", "resting", "done", "error",
    )

    fun scene(name: String): Scene? {
        val thermo = { black: Double?, white: Double? ->
            ExternalReading(
                atMillis = 0, probesC = listOf(black, white), handlesC = listOf(black?.let { 168 }, white?.let { 171 }),
                docked = listOf(black == null, white == null), probeBatteryPct = listOf(86, 9), baseBatteryPct = 72,
            )
        }
        val cooking = v(CookPhase.COOKING, grill = 262.0, air = 241.0, smoke = 58.0, set = 3600, left = 2280)
        return when (name) {
            "idle" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 31.0), thermo(16.0, 17.0))
            "wired" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 31.0).copy(probes = listOf(ProbeView(16.0, null, null, Source.BLE), NONE)))
            "off" -> Scene(v(CookPhase.OFF, setpoint = null, grill = 22.0).copy(sources = setOf(Source.CLOUD)))
            // A start that the grill hasn't answered yet, and one held by an open lid.
            "starting" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 31.0), thermo(16.0, null), armed = true)
            "lid" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 31.0).copy(lidOpen = true), thermo(16.0, null), armed = true)
            "waitlid" -> Scene(v(CookPhase.WAITING_LID, grill = 40.0, set = 3600).copy(lidOpen = true), thermo(16.0, null), armed = true)
            "ignition" -> Scene(v(CookPhase.IGNITION, mode = CookMode.SMOKER, setpoint = 120, grill = 44.0, air = 40.0, smoke = 82.0, set = 4 * 3600, smokeOn = true), thermo(16.0, 17.0), armed = true, curve = true)
            "preheat" -> Scene(v(CookPhase.PREHEAT, grill = 134.0, air = 118.0, smoke = 31.0, set = 3600), thermo(18.0, 18.0), armed = true, curve = true)
            "food" -> Scene(v(CookPhase.PREHEAT, grill = 265.0, air = 230.0, smoke = 44.0, set = 3600).copy(prompt = Prompt.ADD_FOOD), thermo(18.0, null), armed = true, curve = true)
            "cooking" -> Scene(cooking, thermo(48.0, 41.0), armed = true, curve = true)
            "smoker" -> Scene(v(CookPhase.COOKING, mode = CookMode.SMOKER, setpoint = 120, grill = 118.0, air = 121.0, smoke = 176.0, set = 6 * 3600, left = 4 * 3600 + 720, smokeOn = true), thermo(51.0, 47.0), armed = true, curve = true)
            "timer" -> Scene(v(CookPhase.COOKING, mode = CookMode.ROAST, setpoint = 180, grill = 179.0, air = 182.0, smoke = 40.0, set = 1500, left = 1100), curve = true)
            "flip" -> Scene(cooking.copy(prompt = Prompt.FLIP_FOOD), thermo(39.0, 35.0), armed = true, curve = true)
            "lidcook" -> Scene(cooking.copy(lidOpen = true, grillC = 214.0, airC = 121.0), thermo(48.0, 41.0), armed = true, curve = true)
            "resting" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 188.0), thermo(55.0, null), curve = true, resting = true)
            "done" -> Scene(v(CookPhase.IDLE, setpoint = null, grill = 161.0), curve = true)
            "error" -> Scene(cooking.copy(error = 4), thermo(48.0, 41.0), armed = true, curve = true)
            else -> null
        }
    }

    /**
     * A whole cook in about a minute and a half, for trying the real machinery (events, alerts, the
     * thermometer's stop) without a grill: it answers start and stop, holds for an open lid, warms
     * up, asks for food and a flip, cooks until something stops it, and the meat rests upward.
     */
    class Sim {
        private var startedAt: Long? = null
        private var stoppedAt: Long? = null
        private var request: CookRequest? = null

        fun start(r: CookRequest, now: Long) {
            if (startedAt == null || stoppedAt != null) {
                startedAt = now
                stoppedAt = null
            }
            request = r
        }

        fun stop(now: Long) {
            if (startedAt != null && stoppedAt == null) stoppedAt = now
        }

        fun view(now: Long): GrillView {
            val s = startedAt ?: return v(CookPhase.IDLE, setpoint = null, grill = 31.0).copy(lidOpen = true)
            val t = (now - s) / 1000.0
            val r = request
            val end = stoppedAt
            if (end != null) return v(CookPhase.IDLE, setpoint = null, grill = maxOf(60.0, 262 - (now - end) / 1000.0 * 2))
            val set = r?.seconds ?: 600
            fun heat(phase: CookPhase, c: Double, left: Int? = null) =
                v(phase, mode = r?.mode, setpoint = r?.temp, grill = c, air = c * 0.9, set = set, left = left, smokeOn = r?.smoke == true)
            return when {
                t < 3 -> v(CookPhase.IDLE, setpoint = null, grill = 31.0).copy(lidOpen = true)
                t < 9 -> heat(CookPhase.WAITING_LID, 31.0).copy(lidOpen = true)
                t < 25 -> heat(CookPhase.PREHEAT, 31 + (t - 9) * 14.6)
                t < 33 -> heat(CookPhase.PREHEAT, 265.0).copy(prompt = Prompt.ADD_FOOD, lidOpen = t in 27.0..31.0)
                else -> heat(CookPhase.COOKING, 262.0, left = (set - (t - 33) * 20).toInt().coerceAtLeast(0)).let {
                    if (t in 45.0..50.0) it.copy(prompt = Prompt.FLIP_FOOD) else if (it.secondsLeft == 0) it.copy(phase = CookPhase.DONE) else it
                }
            }
        }

        fun external(now: Long): ExternalReading {
            val s = startedAt
            val cooked = if (s == null) 0.0 else (((stoppedAt ?: now) - s) / 1000.0 - 33).coerceAtLeast(0.0)
            val rest = stoppedAt?.let { minOf(6.0, (now - it) / 1000.0 * 0.15) } ?: 0.0
            return ExternalReading(now, listOf(16 + cooked * 1.2 + rest, null), listOf(160, null), listOf(false, true), listOf(86, 90), 72)
        }
    }

    /** Twenty-six minutes of a steak: the grill climbs and holds, the meat follows, the lid opens once. */
    fun curve(now: Long, resting: Boolean): List<CookHistory.Sample> {
        val total = if (resting) 43 * 60 else 26 * 60
        val off = 36 * 60
        val h = CookHistory(stepMs = 10_000)
        for (s in 0..total step 10) {
            val heat = minOf(s, off)
            val grill = 30 + 234 * (1 - exp(-heat / 200.0)) - (if (s in 560..640) 46.0 else 0.0) + 3 * sin(s / 40.0) - (if (s > off) (s - off) * 0.11 else 0.0)
            val meat = { rate: Double -> 16 + maxOf(0.0, (heat - 320) / 60.0) * rate + (if (s > off) 2.8 * (1 - exp(-(s - off) / 200.0)) else 0.0) }
            h.add(now - (total - s) * 1000L) { k ->
                when (CookHistory.KEYS[k]) {
                    "grill" -> grill
                    "air" -> grill * 0.92 - 6
                    "ext0" -> meat(if (resting) 1.18 else 1.55)
                    "ext1" -> if (resting) null else meat(1.22)
                    else -> null
                }
            }
        }
        return h.snapshot()
    }

    private val NONE = ProbeView(null, null, null, null)

    private fun v(
        phase: CookPhase, mode: CookMode? = CookMode.GRILL, setpoint: Int? = 265, grill: Double? = null, air: Double? = null,
        smoke: Double? = null, set: Int? = null, left: Int? = null, smokeOn: Boolean = false,
    ) = GrillView(
        phase = phase, prompt = null, lidOpen = false, mode = mode, setpoint = setpoint, secondsSet = set, secondsLeft = left,
        smoke = smokeOn, grillC = grill, grillApprox = false, airC = air, smokeC = smoke,
        probes = listOf(NONE, NONE),
        sources = setOf(Source.BLE, Source.CLOUD), beaconAgeMs = 1_000, cloudUpdatedAgeMs = 6_000, cloudConnected = true,
        rssi = -61, model = "OG900-EU", serial = null,
    )
}
