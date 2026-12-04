package com.example.mygrill.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookHistoryTest {
    private val ext0 = CookHistory.KEYS.indexOf("ext0")

    private fun warming(perMin: Double, minutes: Int, from: Double = 20.0) = CookHistory().apply {
        for (s in 0..minutes * 60 step 5) add(s * 1000L) { if (it == ext0) from + perMin * s / 60 else null }
    }

    @Test
    fun etaAndRateFollowASteadyClimb() {
        val h = warming(perMin = 2.0, minutes = 8)                 // 20° -> 36°
        assertEquals(2.0, h.ratePerMin("ext0")!!, 0.01)
        assertEquals(600.0, h.etaSec("ext0", 56.0)!!.toDouble(), 5.0)
        assertEquals(0, h.etaSec("ext0", 30.0))
    }

    @Test
    fun noEstimateFromTooLittleOrAFlatLine() {
        assertNull(warming(2.0, 2).etaSec("ext0", 56.0))
        assertNull(warming(0.0, 8).etaSec("ext0", 56.0))
        assertNull(warming(2.0, 8).etaSec("ninja0", 56.0))
    }

    @Test
    fun noEstimateFromAProbeThatStoppedReading() {
        val h = warming(2.0, 8)
        for (s in 485..600 step 5) h.add(s * 1000L) { null }
        assertNull(h.etaSec("ext0", 56.0))
    }

    @Test
    fun aLongCookStaysBoundedAndKeepsItsSpan() {
        val h = CookHistory(capacity = 100, stepMs = 1_000)
        for (s in 0..10_000) h.add(s * 1000L) { 1.0 }
        assertTrue(h.size <= 101)
        val all = h.snapshot()
        assertEquals(0L, all.first().at)
        assertTrue(all.last().at > 9_800_000L)
        h.clear()
        assertEquals(0, h.size)
    }

    @Test
    fun samplesKeepEachSensorApart() {
        val h = CookHistory()
        h.add(0) { if (it == 0) 200.0 else null }
        assertEquals(200.0, h.snapshot()[0][0]!!, 0.0)
        assertNull(h.snapshot()[0][1])
    }
}
