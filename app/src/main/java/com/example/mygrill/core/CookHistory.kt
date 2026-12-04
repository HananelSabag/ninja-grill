package com.example.mygrill.core

/**
 * The readings of one cook, for its curve and for time-to-pull estimates: every sensor the app can
 * hear, sampled every few seconds. When the list fills up every other sample is dropped and the
 * pace halves, so a ten-minute sear and a twelve-hour smoke cost the same.
 */
class CookHistory(private val capacity: Int = 720, private var stepMs: Long = 5_000L) {
    class Sample(val at: Long, private val c: DoubleArray) {
        operator fun get(sensor: Int): Double? = c[sensor].takeIf { !it.isNaN() }
    }

    private val firstStep = stepMs
    private val samples = ArrayList<Sample>()
    val size get() = samples.size

    fun clear() {
        samples.clear()
        stepMs = firstStep
    }

    /** [read] gives each sensor's value by its index in [KEYS]. True when a sample was taken. */
    fun add(now: Long, read: (Int) -> Double?): Boolean {
        if (samples.isNotEmpty() && now - samples.last().at < stepMs) return false
        samples += Sample(now, DoubleArray(KEYS.size) { read(it) ?: Double.NaN })
        if (samples.size > capacity) {
            val kept = samples.filterIndexed { i, _ -> i % 2 == 0 }
            samples.clear()
            samples += kept
            stepMs *= 2
        }
        return true
    }

    fun snapshot(): List<Sample> = samples.toList()

    /** °C per minute over the last minutes, by least squares; null without enough readings to tell. */
    fun ratePerMin(key: String, windowMs: Long = WINDOW_MS, minWindowMs: Long = 2 * 60_000L): Double? =
        line(key, windowMs, minWindowMs)?.let { it.first * 60 }

    /**
     * Seconds until [key] reaches [target]. Nothing from a short, flat or falling line (under
     * 0.1° a minute): a guess from that would be worse than no number.
     */
    fun etaSec(key: String, target: Double, minWindowMs: Long = 3 * 60_000L): Int? {
        val (slope, last) = line(key, WINDOW_MS, minWindowMs) ?: return null
        val remaining = target - last
        if (remaining <= 0) return 0
        if (slope * 60 < 0.1) return null
        return (remaining / slope).toInt()
    }

    /** Slope (°C per second) and the last reading. */
    private fun line(key: String, windowMs: Long, minWindowMs: Long): Pair<Double, Double>? {
        val k = KEYS.indexOf(key).takeIf { it >= 0 } ?: return null
        val end = samples.lastOrNull()?.at ?: return null
        val pts = ArrayList<Pair<Double, Double>>()
        for (n in samples.indices.reversed()) {
            val s = samples[n]
            if (end - s.at > windowMs) break
            s[k]?.let { pts += s.at.toDouble() to it }
        }
        if (pts.size < 4) return null
        // Newest first: the span is from the last point back to the oldest one that read.
        val t0 = pts.last().first
        if (pts.first().first - t0 < minWindowMs || end - pts.first().first > 60_000) return null
        val xs = pts.map { (it.first - t0) / 1000 }
        val ys = pts.map { it.second }
        val mx = xs.average()
        val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx == 0.0) return null
        val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx
        return slope to ys.first()
    }

    companion object {
        val KEYS = listOf("grill", "air", "smoke", "ninja0", "ninja1", "ext0", "ext1")
        private const val WINDOW_MS = 10 * 60_000L
    }
}
