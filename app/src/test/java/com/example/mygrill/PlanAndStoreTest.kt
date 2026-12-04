package com.example.mygrill

import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookRequest
import com.example.mygrill.data.AutoStop
import com.example.mygrill.data.CookStore
import com.example.mygrill.data.SavedCook
import com.example.mygrill.data.SavedPlan
import com.example.mygrill.ui.PlanField
import com.example.mygrill.ui.PlannerState
import com.example.mygrill.ui.ProbeEntry
import com.example.mygrill.core.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanAndStoreTest {
    private val black = ProbeEntry("ext0", "black", 16.0, null, Source.BLE)
    private val none = emptyList<ProbeEntry>()
    private val roast = CookRequest(CookMode.ROAST, 180, 1100, smoke = false, skipPreheat = false)

    @Test
    fun changingOnlyTheHeatLeavesTheRunningClockAlone() {
        val p = PlannerState(roast, null, editing = true)
        p.heat = 200
        val r = p.request(none, secondsLeft = 1037)
        assertEquals(1037, r.seconds)
        assertEquals(200, r.temp)
        assertEquals(listOf(PlannerState.Change.Heat(180, 200, CookMode.ROAST)), p.changes(none))
    }

    @Test
    fun changingTheTimeSendsTheNewTime() {
        val p = PlannerState(roast, null, editing = true)
        assertEquals(19, p.mins)                       // 18:20 left reads 0:19, as on the grill
        p.mins += 5
        assertEquals(24 * 60, p.request(none, secondsLeft = 1037).seconds)
        assertTrue(p.changes(none).contains(PlannerState.Change.Minutes(24)))
    }

    @Test
    fun theLastSecondsStillMakeAValidCommand() {
        val p = PlannerState(roast, null, editing = true)
        p.heat = 190
        assertEquals(60, p.request(none, secondsLeft = 12).validate().seconds)
    }

    @Test
    fun anUntouchedChangeChangesNothingAndABlindOneSaysEverything() {
        assertEquals(emptyList<PlannerState.Change>(), PlannerState(roast, null, editing = true).changes(none))
        val blind = PlannerState(null, null, editing = true)
        assertTrue(blind.blind)
        assertTrue(blind.changes(none).isNotEmpty())
        assertFalse(PlannerState(null, null, editing = false).blind)
    }

    @Test
    fun aNewTargetMovesTheStop() {
        val p = PlannerState(roast.copy(seconds = 3600), AutoStop("ext0", 56, 52), editing = true)
        p.target = 60
        assertEquals(AutoStop("ext0", 60, 56), p.autoStop(listOf(black), carryoverC = 4))
        assertEquals(listOf(PlannerState.Change.Target(56, 60)), p.changes(listOf(black)))
        assertEquals(PlanField.END, p.focused(listOf(black)))
    }

    @Test
    fun theNextPlanStartsFromTheLastOne() {
        val p = PlannerState(roast.copy(seconds = 7200), null, editing = false, targetC = 65)
        assertEquals(CookMode.ROAST, p.mode)
        assertEquals(65, p.target)
        assertEquals(120, p.cap)
        assertEquals(25, p.mins)                       // a thermometer cook's cap is not a timer
    }

    @Test
    fun aCookSurvivesTheProcess() {
        val c = SavedCook(roast, AutoStop("ext1", 56, 52), 1_000L, "ext1", 2_000L)
        assertEquals(c, CookStore.cook(CookStore.toJson(c)))
        val bare = SavedCook(null, null, null, null, 2_000L)
        assertEquals(bare, CookStore.cook(CookStore.toJson(bare)))
        val plan = SavedPlan(roast.copy(probeTargetsC = listOf(56, null)), 56)
        assertEquals(plan, CookStore.plan(CookStore.toJson(plan)))
        assertNull(CookStore.cook("{}"))
        assertNull(CookStore.plan("not json"))
        assertNull(CookStore.plan(null))
    }
}
