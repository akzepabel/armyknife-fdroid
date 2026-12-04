package de.akzepabel.armyknife.tools.decide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FingerChooserTest {
    private val five = listOf(3L, 7L, 8L, 12L, 20L)

    @Test fun pickChoosesThatManyFromTheFingers() {
        val r = Random(1)
        repeat(200) {
            val res = FingerChooser.choose(five, FingerMode.Pick, 2, r) as FingerResult.Picked
            assertEquals(2, res.winners.size)
            assertTrue(five.containsAll(res.winners))
        }
    }

    @Test fun pickAlwaysLeavesSomeoneOut() {
        val res = FingerChooser.choose(listOf(1L, 2L), FingerMode.Pick, 3, Random(4)) as FingerResult.Picked
        assertEquals(1, res.winners.size)
    }

    @Test fun everyFingerGetsPickedSometimes() {
        val r = Random(9)
        val seen = mutableSetOf<Long>()
        repeat(200) { seen += (FingerChooser.choose(five, FingerMode.Pick, 1, r) as FingerResult.Picked).winners }
        assertEquals(five.toSet(), seen)
    }

    @Test fun teamsAreBalanced() {
        val r = Random(2)
        repeat(100) {
            val res = FingerChooser.choose(five, FingerMode.Teams, 2, r) as FingerResult.Teams
            assertEquals(five.toSet(), res.teamOf.keys)
            val sizes = res.teamOf.values.groupingBy { it }.eachCount().values.sorted()
            assertEquals(listOf(2, 3), sizes)
        }
    }

    @Test fun orderNumbersEveryoneOnce() {
        val res = FingerChooser.choose(five, FingerMode.Order, 1, Random(3)) as FingerResult.Order
        assertEquals((1..5).toSet(), res.placeOf.values.toSet())
        assertEquals(five.toSet(), res.placeOf.keys)
    }

    @Test fun enoughFingersBeforeCounting() {
        assertEquals(2, FingerMode.Pick.minFingers(1))
        assertEquals(4, FingerMode.Pick.minFingers(3))
        assertEquals(3, FingerMode.Teams.minFingers(3))
        assertEquals(2, FingerMode.Order.minFingers(1))
    }

    @Test fun countStaysWithinTheMode() {
        val s = DecideState().withFingers(FingerMode.Teams, 9)
        assertEquals(4, s.fingerCount)
        assertEquals(1, s.withFingers(FingerMode.Pick, 0).fingerCount)
    }

    @Test fun fingersModeIgnoresTheButton() {
        val s = DecideState(mode = DecideMode.Fingers)
        assertEquals(s, s.go(Random(1)))
    }
}
