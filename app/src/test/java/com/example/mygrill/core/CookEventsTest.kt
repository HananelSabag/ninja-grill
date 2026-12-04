package com.example.mygrill.core

import com.example.mygrill.core.CookEvent.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookEventsTest {
    private fun view(
        phase: CookPhase, prompt: Prompt? = null, lid: Boolean = false, left: Int? = null, set: Int? = 600,
        error: Int? = 0, heard: Boolean = true,
    ) = GrillView(
        phase = phase, prompt = prompt, lidOpen = lid, mode = CookMode.GRILL, setpoint = 204,
        secondsSet = set, secondsLeft = left, smoke = false, grillC = 100.0, grillApprox = false,
        airC = null, smokeC = null, probes = emptyList(), sources = if (heard) setOf(Source.BLE) else emptySet(),
        beaconAgeMs = 0, cloudUpdatedAgeMs = null, cloudConnected = null, rssi = null, model = null, serial = null, error = error,
    )

    /** Feeds views in order, one second apart unless told otherwise, and collects what was said. */
    private class Run {
        val watch = CookWatch()
        var now = 1_000_000L
        val cleared = mutableListOf<CookEvent>()
        var ended: CookWatch.Ended? = null

        fun step(v: GrillView?, after: Long = 1_000, change: (CookWatch.Input) -> CookWatch.Input = { it }): List<CookEvent> {
            now += after
            val out = watch.update(change(CookWatch.Input(now, v)))
            cleared += out.cleared
            out.ended?.let { ended = it }
            return out.events
        }
    }

    private val none = emptyList<CookEvent>()

    @Test
    fun aWholeTimedCook() {
        val r = Run()
        assertEquals(none, r.step(view(CookPhase.IDLE)))
        assertEquals(listOf(STARTED), r.step(view(CookPhase.PREHEAT)))
        assertTrue(r.watch.running)
        assertEquals(none, r.step(view(CookPhase.PREHEAT)))
        assertEquals(listOf(PREHEAT_DONE), r.step(view(CookPhase.PREHEAT, Prompt.ADD_FOOD)))
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 600)))      // already told it's hot
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 200)))
        assertEquals(listOf(ENDING_SOON), r.step(view(CookPhase.COOKING, left = 178)))
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 60)))
        assertEquals(listOf(DONE), r.step(view(CookPhase.DONE)))
        assertEquals(EndReason.FINISHED, r.ended!!.reason)
        assertEquals(none, r.step(view(CookPhase.DONE)))
        assertEquals(none, r.step(view(CookPhase.IDLE)))
        assertEquals(listOf(TURNED_OFF), r.step(view(CookPhase.OFF)))
    }

    @Test
    fun startedIsToldEvenWhenTheLidHeldTheStart() {
        // The old rule saw "waiting for the lid" as already running and never said it lit.
        val r = Run()
        r.step(view(CookPhase.IDLE))
        assertEquals(listOf(LID_HOLD), r.step(view(CookPhase.WAITING_LID, lid = true)))
        assertEquals(none, r.step(view(CookPhase.WAITING_LID, lid = true)))
        assertEquals(listOf(STARTED), r.step(view(CookPhase.PREHEAT)))
        assertEquals(listOf(LID_HOLD), r.cleared)
    }

    @Test
    fun anOpenLidDuringAPendingStartIsTold() {
        val r = Run()
        r.step(view(CookPhase.IDLE))
        assertEquals(listOf(LID_HOLD), r.step(view(CookPhase.IDLE, lid = true)) { it.copy(starting = true) })
        assertFalse(r.watch.running)
    }

    @Test
    fun theTimerRunningOutIsAnEndEvenIfTheGrillJustGoesIdle() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        r.step(view(CookPhase.COOKING, left = 4))
        assertEquals(none, r.step(view(CookPhase.IDLE)))
        assertEquals(listOf(DONE), r.step(view(CookPhase.IDLE), after = CookWatch.END_MS))
        assertEquals(EndReason.FINISHED, r.ended!!.reason)
    }

    @Test
    fun stoppedAtTheGrillOrByTheOwner() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        r.step(view(CookPhase.IDLE))
        assertEquals(listOf(STOPPED), r.step(view(CookPhase.IDLE), after = CookWatch.END_MS))
        assertEquals(EndReason.MANUAL, r.ended!!.reason)
    }

    @Test
    fun theThermometersOwnStopIsNotToldTwiceAndRestIs() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        r.step(view(CookPhase.IDLE)) { it.copy(autoStopped = true) }
        assertEquals(none, r.step(view(CookPhase.IDLE), after = CookWatch.END_MS) { it.copy(autoStopped = true) })
        assertEquals(EndReason.AUTO_STOP, r.ended!!.reason)
        assertEquals(none, r.step(view(CookPhase.IDLE)) { it.copy(restTargetC = 56, restC = 54.0) })
        assertEquals(listOf(RESTED), r.step(view(CookPhase.IDLE)) { it.copy(restTargetC = 56, restC = 56.0) })
        assertEquals(none, r.step(view(CookPhase.IDLE)) { it.copy(restTargetC = 56, restC = 57.0) })
    }

    @Test
    fun aSecondOfIdleInTheMiddleIsNotAnEnd() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        assertEquals(none, r.step(view(CookPhase.IDLE)))
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 498)))
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 490), after = 10_000))
        assertTrue(r.watch.running)
        assertNull(r.ended)
    }

    @Test
    fun openingTheAppMidCookAnnouncesNothingThatPassed() {
        val r = Run()
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 500)))
        assertTrue(r.watch.running)
        assertEquals(listOf(FLIP), r.step(view(CookPhase.COOKING, Prompt.FLIP_FOOD, left = 400)))
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 390)))
        assertEquals(listOf(FLIP), r.step(view(CookPhase.COOKING, Prompt.FLIP_FOOD, left = 300)))  // a second flip
        assertEquals(listOf(DONE), r.step(view(CookPhase.COOKING, Prompt.GET_FOOD, left = 200)))
        assertEquals(none, r.step(view(CookPhase.COOKING, Prompt.GET_FOOD, left = 199)))           // no new cook
        assertFalse(r.watch.running)
    }

    @Test
    fun aLidLeftOpenIsToldOncePerOpening() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        r.step(view(CookPhase.COOKING, lid = true, left = 500))
        assertEquals(none, r.step(view(CookPhase.COOKING, lid = true, left = 500), after = 60_000))
        assertEquals(listOf(LID_OPEN), r.step(view(CookPhase.COOKING, lid = true, left = 500), after = 31_000))
        assertEquals(none, r.step(view(CookPhase.COOKING, lid = true, left = 500), after = 60_000))
        r.step(view(CookPhase.COOKING, left = 500))
        assertEquals(listOf(LID_OPEN), r.cleared)
        r.step(view(CookPhase.COOKING, lid = true, left = 500))
        assertEquals(listOf(LID_OPEN), r.step(view(CookPhase.COOKING, lid = true, left = 500), after = 91_000))
    }

    @Test
    fun silenceMidCookIsALostLinkNotAnEnd() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 5000))
        assertEquals(none, r.step(null))
        assertEquals(listOf(LINK_LOST), r.step(view(CookPhase.OFF, heard = false), after = CookWatch.LINK_LOST_MS))
        assertTrue(r.watch.running)
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 4000)))
        assertEquals(listOf(LINK_LOST), r.cleared)
        // Dropping again a minute later isn't news; much later it is.
        r.step(null)
        assertEquals(none, r.step(null, after = CookWatch.LINK_LOST_MS))
        assertEquals(listOf(LINK_LOST), r.step(null, after = CookWatch.LINK_AGAIN_MS))
        r.step(null, after = CookWatch.GIVE_UP_MS)
        assertFalse(r.watch.running)
    }

    @Test
    fun aThermometerThatGoesQuietWhileTheCookWaitsOnIt() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        fun armed(c: Double?) = { i: CookWatch.Input -> i.copy(armed = true, armedProbeC = c) }
        r.step(view(CookPhase.COOKING, left = 500), change = armed(40.0))
        r.step(view(CookPhase.COOKING, left = 500), change = armed(null))
        assertEquals(listOf(PROBE_LOST), r.step(view(CookPhase.COOKING, left = 500), CookWatch.PROBE_LOST_MS, armed(null)))
        r.step(view(CookPhase.COOKING, left = 500), change = armed(41.0))
        assertEquals(listOf(PROBE_LOST), r.cleared)
        // A thermometer cook's timer is only its cap: no "ending soon" from it.
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 100), change = armed(41.0)))
    }

    @Test
    fun faultsAreToldAndShortCooksGetALateWarning() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.COOKING, left = 500))
        assertEquals(listOf(GRILL_ERROR), r.step(view(CookPhase.COOKING, left = 500, error = 4)))
        assertTrue(CookWatch.endingSoon(170, 3600))
        assertFalse(CookWatch.endingSoon(170, 300))
        assertTrue(CookWatch.endingSoon(55, 300))
        assertFalse(CookWatch.endingSoon(55, 60))
        assertFalse(CookWatch.endingSoon(0, 3600))
    }

    @Test
    fun aRestoredCookIsNotAnnouncedAgainButItsEndIs() {
        val r = Run()
        r.watch.restore(startedAt = 5_000)
        assertEquals(none, r.step(view(CookPhase.COOKING, left = 500)))
        assertEquals(listOf(DONE), r.step(view(CookPhase.DONE)))
        assertEquals(5_000L, r.ended!!.startedAt)
    }

    @Test
    fun aRestoredCookThatEndedMeanwhileSaysNothing() {
        val r = Run()
        r.watch.restore(startedAt = 5_000)
        assertEquals(none, r.step(view(CookPhase.IDLE)))
        assertFalse(r.watch.running)
        assertEquals(none, r.step(view(CookPhase.IDLE), after = 60_000))
    }

    @Test
    fun aNewCookMayAlertAgain() {
        val r = Run()
        r.step(view(CookPhase.IDLE)); r.step(view(CookPhase.PREHEAT)); r.step(view(CookPhase.DONE)); r.step(view(CookPhase.IDLE))
        assertEquals(listOf(STARTED), r.step(view(CookPhase.PREHEAT)))
        assertEquals(listOf(PREHEAT_DONE), r.step(view(CookPhase.COOKING)))
    }
}
