package de.akzepabel.armyknife.tools.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PomoTest {
    private val min = 60_000L
    private val plan = PomoPlan(25 * min, 5 * min, 15 * min, 4)

    @Test fun phasesGoWorkBreakThenLongAfterLastRound() {
        var p = Pomo(plan)
        val seen = mutableListOf<Pair<PomoPhase, Int>>()
        repeat(9) { seen += p.phase to p.round; p = p.next() }
        assertEquals(
            listOf(
                PomoPhase.Work to 1, PomoPhase.Break to 1, PomoPhase.Work to 2, PomoPhase.Break to 2,
                PomoPhase.Work to 3, PomoPhase.Break to 3, PomoPhase.Work to 4, PomoPhase.LongBreak to 4,
                PomoPhase.Work to 1,
            ),
            seen,
        )
    }

    @Test fun cycleLength() = assertEquals((4 * 25 + 3 * 5 + 15) * min, plan.cycleMs)

    @Test fun neverRings() {
        val t = TimersState().addPomo(plan, now = 0).extras.single()
        assertFalse(t.ringing(25 * min))
        assertTrue(t.pomoDue(25 * min))
    }

    @Test fun catchUpStartsEachPhaseWhenTheLastEnded() {
        val t = TimersState().addPomo(plan, now = 0).extras.single()
        // 25 work + 5 break + 25 work = 55 min; two minutes later the second break is under way
        val later = t.catchUp(57 * min)
        assertEquals(PomoPhase.Break, later.pomo!!.phase)
        assertEquals(2, later.pomo!!.round)
        assertEquals(60 * min, later.endsAt)
        assertEquals(3 * min, later.remaining(57 * min))
        assertFalse(later.pomoDue(57 * min))
    }

    @Test fun skipStartsNextPhaseNow() {
        val t = TimersState().addPomo(plan, now = 0).extras.single().skip(10 * min)
        assertEquals(PomoPhase.Break, t.pomo!!.phase)
        assertEquals(15 * min, t.endsAt)
    }

    @Test fun skipWhilePausedStaysPaused() {
        val t = TimersState().addPomo(plan, now = 0).extras.single().pause(10 * min).skip(12 * min)
        assertNull(t.endsAt)
        assertEquals(5 * min, t.remaining(99 * min))
        assertEquals(PomoPhase.Break, t.pomo!!.phase)
    }

    @Test fun pausedIsNotCaughtUp() {
        val t = TimersState().addPomo(plan, now = 0).extras.single().pause(10 * min)
        assertEquals(t, t.catchUp(99 * min))
    }
}
