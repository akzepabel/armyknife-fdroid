package de.akzepabel.armyknife.tools.counter

import org.junit.Assert.assertEquals
import org.junit.Test

class CounterStateTest {
    @Test fun countsUpAndNeverBelowZero() {
        val s = CounterState().add(1).add(1).add(1).add(-5)
        assertEquals(0, s.current.count)
        assertEquals(3, CounterState().add(1).add(1).add(1).current.count)
    }

    @Test fun eachCounterKeepsItsOwnCount() {
        var s = CounterState().add(1).add(1)
        s = s.newCounter().add(1)
        assertEquals("Counter 2", s.current.name)
        assertEquals(1, s.current.count)
        assertEquals(2, s.select(0).current.count)
    }

    @Test fun renameIgnoresBlankNames() {
        val s = CounterState().rename(0, "  Laps ").rename(0, "   ")
        assertEquals("Laps", s.current.name)
    }

    @Test fun deletingKeepsAValidSelectionAndAtLeastOneCounter() {
        var s = CounterState().newCounter().newCounter() // active = 2
        s = s.delete(2)
        assertEquals(1, s.active)
        assertEquals(2, s.counters.size)
        s = s.delete(0).delete(0)
        assertEquals(1, s.counters.size)
        assertEquals("Counter 1", s.current.name)
    }

    @Test fun newCounterNamesDoNotRepeat() {
        val s = CounterState().newCounter().newCounter().delete(1).newCounter()
        assertEquals(listOf("Counter 1", "Counter 3", "Counter 4"), s.counters.map { it.name })
    }

    @Test fun countingOnACounterMakesItActive() {
        var s = CounterState().newCounter().newCounter().select(0)
        s = s.add(1, 1).add(1, 1).add(2, 1)
        assertEquals(2, s.active)
        assertEquals(listOf(0, 2, 1), s.counters.map { it.count })
        s = s.reset(1)
        assertEquals(listOf(0, 0, 1), s.counters.map { it.count })
        assertEquals(2, s.active)
    }

    @Test fun newCountersTakeTheTranslatedName() {
        val german = { n: Int -> "Zähler $n" }
        val s = CounterState(listOf(Tally("Zähler 1"))).newCounter(german)
        assertEquals("Zähler 2", s.current.name)
        assertEquals(listOf("Zähler 1"), s.delete(1, german).delete(0, german).counters.map { it.name })
    }

    @Test fun countsInSteps() {
        val s = CounterState(listOf(Tally("Rows", step = 2))).add(1).add(1).add(-1)
        assertEquals(2, s.current.count)
    }

    @Test fun targetIsReached() {
        var s = CounterState(listOf(Tally("Laps"))).configure(0, step = 5, target = 20, negative = false)
        repeat(3) { s = s.add(1) }
        assertEquals(false, s.current.reached)
        s = s.add(1)
        assertEquals(true, s.current.reached)
    }

    @Test fun scoresMayGoNegative() {
        val plain = CounterState(listOf(Tally("A"))).add(-1)
        assertEquals(0, plain.current.count)
        val score = plain.configure(0, 1, 0, negative = true).add(-1).add(-1)
        assertEquals(-2, score.current.count)
        // Switching negatives off lifts the count back to zero.
        assertEquals(0, score.configure(0, 1, 0, negative = false).current.count)
    }

    @Test fun totalOfAllCounters() =
        assertEquals(47L + 12 - 3, CounterState(listOf(Tally("A", 47), Tally("B", 12), Tally("C", -3, negative = true))).total)
}
