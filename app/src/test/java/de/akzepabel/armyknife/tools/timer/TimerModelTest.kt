package de.akzepabel.armyknife.tools.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerModelTest {
    @Test fun countsDownAndRings() {
        val t = TimerItem.started(1, 300_000, now = 0)
        assertEquals(28_000, t.remaining(272_000))
        assertFalse(t.ringing(299_999))
        assertTrue(t.ringing(300_000))
        assertEquals(0, t.remaining(400_000))
    }

    @Test fun pauseAndResumeKeepRemaining() {
        val paused = TimerItem.started(1, 60_000, now = 0).pause(20_000)
        assertFalse(paused.running)
        assertEquals(40_000, paused.remaining(999_999))
        val resumed = paused.resume(100_000)
        assertEquals(140_000L, resumed.endsAt)
    }

    @Test fun addMinuteGrowsTotalWhenNeeded() {
        val t = TimerItem.started(1, 60_000, now = 0).addMinute(30_000)
        assertEquals(90_000, t.remaining(30_000))
        assertEquals(90_000, t.totalMs)
        val big = TimerItem.started(1, 600_000, now = 0).addMinute(0)
        assertEquals(660_000, big.totalMs)
    }

    @Test fun mainAndExtrasHaveDistinctIds() {
        val s = TimersState().startMain(300_000, 0).addExtra(60_000, "Tea", 0).addExtra(120_000, "", 0)
        assertEquals(listOf(TimersState.MAIN_ID, 102L, 101L), s.all.map { it.id })
        assertEquals("Tea", s.find(101)!!.name)
        assertNull(s.remove(TimersState.MAIN_ID).main)
        assertEquals(1, s.remove(101).extras.size)
    }

    @Test fun presetsStaySortedWithoutDuplicates() {
        val s = TimersState(presets = listOf(60_000L, 300_000L)).addPreset(8 * 60_000L).addPreset(5 * 60_000L)
        assertEquals(listOf(60_000L, 300_000L, 480_000L), s.presets)
    }

    @Test fun atMostSixPresets() {
        // The defaults fill all six places; a seventh would never show, so it is refused.
        val full = TimersState()
        assertEquals(TimersState.MAX_PRESETS, full.presets.size)
        assertEquals(full, full.addPreset(45 * 60_000L))
        val freed = full.copy(presets = full.presets - 30 * 60_000L)
        assertEquals(45 * 60_000L, freed.addPreset(45 * 60_000L).presets.last())
    }

    @Test fun formats() {
        assertEquals("4:32", formatCountdown(271_001))
        assertEquals("1:02:03", formatCountdown(3_723_000))
        assertEquals("1 h 30 min", formatDuration(5_400_000))
        assertEquals("8 min 30 s", formatDuration(510_000))
    }

    @Test fun moreTimersPageOrder() {
        // 101: 60 s, paused at 20 s left · 102: 120 s, running · 103: 30 s, rings at 30 s · 104: 300 s, running
        val s = TimersState()
            .addExtra(60_000, "a", 0).addExtra(120_000, "b", 0).addExtra(30_000, "c", 0).addExtra(300_000, "d", 0)
            .update(101) { it.pause(40_000) }
        assertEquals(listOf(103L, 102L, 104L, 101L), s.sortedExtras(now = 40_000).map { it.id })
    }

    @Test fun restartRunsTheFullLengthAgain() {
        val s = TimersState().addExtra(60_000, "Tea", 0).restart(101, now = 90_000)
        val t = s.find(101)!!
        assertEquals("Tea", t.name)
        assertEquals(60_000, t.remaining(90_000))
        assertTrue(t.running)
    }
}
