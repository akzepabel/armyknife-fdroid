package de.akzepabel.armyknife.tools.decide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DecideStateTest {
    @Test fun coinIsFairEnough() {
        var s = DecideState()
        val r = Random(42)
        var heads = 0
        repeat(10_000) { s = s.go(r); if (s.heads) heads++ }
        assertTrue("heads=$heads", heads in 4_800..5_200)
    }

    @Test fun diceStayInRangeAndTotalUp() {
        var s = DecideState(mode = DecideMode.Dice).withDiceCount(3)
        val r = Random(7)
        repeat(1_000) {
            s = s.go(r)
            assertEquals(3, s.dice.size)
            assertTrue(s.dice.all { it in 1..6 })
        }
        assertTrue(s.history.first().endsWith("= ${s.diceTotal}"))
    }

    @Test fun numbersStayWithinTheRangeIncludingBothEnds() {
        var s = DecideState(mode = DecideMode.Number).withRange(1, 3)
        val seen = mutableSetOf<Int>()
        val r = Random(1)
        repeat(500) { s = s.go(r); seen += s.number!! }
        assertEquals(setOf(1, 2, 3), seen)
    }

    @Test fun rangeAndDiceCountAreClamped() {
        val s = DecideState().withRange(50, 10)
        assertEquals(50, s.min)
        assertEquals(51, s.max)
        assertEquals(10, DecideState().withDiceCount(11).diceCount)
        assertEquals(1, DecideState().withDiceCount(0).dice.size)
    }

    @Test fun historyKeepsTheLastSixAndResetsOnModeChange() {
        var s = DecideState()
        repeat(10) { s = s.go(Random(it)) }
        assertEquals(6, s.history.size)
        assertEquals(0, s.withMode(DecideMode.Dice).history.size)
    }

    @Test fun keptDiceStayPutWhileTheOthersRoll() {
        var s = DecideState(mode = DecideMode.Dice).withDiceCount(10).go(Random(3))
        val kept = s.dice
        s = s.toggleHold(0).toggleHold(9)
        val r = Random(5)
        var othersChanged = false
        repeat(50) {
            s = s.go(r)
            assertEquals(kept[0], s.dice[0])
            assertEquals(kept[9], s.dice[9])
            if (s.dice.subList(1, 9) != kept.subList(1, 9)) othersChanged = true
        }
        assertTrue(othersChanged)
        assertEquals("10${DecideState.MANY_DICE}${s.diceTotal}", s.history.first())
    }

    @Test fun holdsFollowTheDiceCount() {
        val s = DecideState(mode = DecideMode.Dice).withDiceCount(5).toggleHold(1).toggleHold(4)
        assertEquals(setOf(1), s.withDiceCount(3).held)
        assertEquals(setOf(4), s.toggleHold(1).held)
        assertEquals(emptySet<Int>(), s.releaseAll().held)
        assertEquals(s, s.toggleHold(7))
    }

    @Test fun numbersWithoutRepeatsComeUpOnceEach() {
        var s = DecideState(mode = DecideMode.Number).withRange(1, 10).withNoRepeat(true)
        val r = kotlin.random.Random(7)
        val seen = (1..10).map { s = s.go(r); s.number!! }
        assertEquals((1..10).toList(), seen.sorted())
        assertTrue(s.allDrawn)
        // The next draw starts over.
        s = s.go(r)
        assertEquals(10, s.numbersLeft)
    }

    @Test fun aNewRangeIsANewDraw() {
        val s = DecideState(mode = DecideMode.Number).withNoRepeat(true).go(kotlin.random.Random(1))
        assertEquals(1, s.drawn.size)
        assertEquals(0, s.withRange(1, 50).drawn.size)
    }

    @Test fun diceOfOtherKinds() {
        val r = kotlin.random.Random(3)
        var s = DecideState(mode = DecideMode.Dice).withSides(20).withDiceCount(3)
        repeat(50) { s = s.go(r); assertTrue(s.dice.all { it in 1..20 }) }
        assertEquals(6, DecideState().withSides(7).sides) // not a die
    }

    @Test fun listsDrawEachOptionOnce() {
        var s = DecideState(mode = DecideMode.List)
            .addItem("Pizza", "List 1").addItem("Thai", "List 1").addItem("Sushi", "List 1").addItem("Thai", "List 1")
        assertEquals(listOf("Pizza", "Thai", "Sushi"), s.currentList!!.items) // no duplicates
        val r = kotlin.random.Random(5)
        val picks = (1..3).map { s = s.go(r); s.listResult!! }
        assertEquals(setOf("Pizza", "Thai", "Sushi"), picks.toSet())
        assertTrue(s.allDrawn)
        assertTrue(s.go(r).listDrawn.isEmpty())
    }

    @Test fun orderShufflesTheWholeList() {
        val s = DecideState(mode = DecideMode.List).addItem("A", "L").addItem("B", "L").addItem("C", "L").shuffle(kotlin.random.Random(2))
        assertEquals(setOf("A", "B", "C"), s.listOrder!!.toSet())
    }

    @Test fun listsCanBeRenamedAndDeleted() {
        val s = DecideState().addList("Dinner").addList("Chores").renameList(0, "Lunch")
        assertEquals(listOf("Lunch", "Chores"), s.lists.map { it.name })
        assertEquals(1, s.listIndex)
        assertEquals(listOf("Lunch"), s.deleteList(1).lists.map { it.name })
        assertEquals(0, s.deleteList(1).listIndex)
    }
}
