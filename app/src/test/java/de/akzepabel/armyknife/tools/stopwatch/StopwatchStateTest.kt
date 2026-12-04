package de.akzepabel.armyknife.tools.stopwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StopwatchStateTest {
    @Test fun runsStopsAndResumes() {
        var s = StopwatchState().start(1_000)
        assertEquals(500, s.elapsed(1_500))
        s = s.stop(2_000)
        assertFalse(s.running)
        assertEquals(1_000, s.elapsed(9_999))
        s = s.start(10_000)
        assertEquals(1_250, s.elapsed(10_250))
    }

    @Test fun lapsAndFastestSlowest() {
        var s = StopwatchState().start(0)
        s = s.lap(18_360).lap(18_360 + 19_840).lap(18_360 + 19_840 + 16_080)
        assertEquals(listOf(18_360L, 19_840L, 16_080L), s.laps)
        assertEquals(2, s.fastestLap)
        assertEquals(1, s.slowestLap)
        assertEquals(18_200, s.currentLap(72_480))
    }

    @Test fun noRankingWithOneLap() {
        val s = StopwatchState().start(0).lap(1_000)
        assertNull(s.fastestLap)
    }

    @Test fun runningStopwatchIsClearedAcrossBootsEvenWhenUptimeHasCaughtUp() {
        val running = StopwatchState().start(1_000).lap(2_000)
        assertEquals(StopwatchState(), running.restored(10_000, rebooted = true))
        assertEquals(running, running.restored(10_000, rebooted = false))
        assertEquals(StopwatchState(), running.restored(500, rebooted = false))
        val stopped = running.stop(3_000)
        assertEquals(stopped, stopped.restored(500, rebooted = true))
    }

    @Test fun format() {
        assertEquals("01:12.48", formatStopwatch(72_480))
        assertEquals("1:02:03.04", formatStopwatch(3_723_040))
    }
}
