package de.akzepabel.armyknife.tools.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TalkTest {
    private val min = 60_000L
    private val talk = TimersState().addTalk(20 * min, Talk(5 * min, 2 * min), now = 0).extras.single()

    @Test fun phasesByTimeLeft() {
        assertEquals(TalkPhase.Main, talk.talkPhase(14 * min))
        assertEquals(TalkPhase.First, talk.talkPhase(15 * min))
        assertEquals(TalkPhase.First, talk.talkPhase(17 * min))
        assertEquals(TalkPhase.Last, talk.talkPhase(18 * min))
        assertEquals(TalkPhase.Over, talk.talkPhase(20 * min))
        assertEquals(TalkPhase.Over, talk.talkPhase(25 * min))
    }

    @Test fun neverRingsAndCountsOver() {
        assertFalse(talk.ringing(21 * min))
        assertEquals(83_000L, talk.overMs(20 * min + 83_000))
    }

    @Test fun signalsAtBothWarningsAndTheEnd() {
        assertEquals(15 * min, talk.nextTalkSignal(0))
        assertEquals(18 * min, talk.nextTalkSignal(15 * min))
        assertEquals(20 * min, talk.nextTalkSignal(18 * min))
        assertNull(talk.nextTalkSignal(20 * min))
    }

    @Test fun pausedKeepsItsPhaseAndHasNoSignal() {
        val paused = talk.pause(16 * min)
        assertEquals(TalkPhase.First, paused.talkPhase(99 * min))
        assertNull(paused.nextTalkSignal(99 * min))
    }

    @Test fun overTimeCannotBePaused() = assertEquals(talk, talk.pause(21 * min))
}
