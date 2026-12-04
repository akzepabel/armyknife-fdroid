package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.calculator.math.Exact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkupStateTest {
    @Test fun marginsFromCostAndPrice() {
        val s = MarkupState(texts = listOf("100", "125"))
        assertEquals(Exact.parse("25"), s.profit)
        assertEquals(Exact.parse("25"), s.markup)
        assertEquals(Exact.parse("20"), s.margin)
    }

    @Test fun solvesThePriceFromAMarkup() {
        val s = MarkupState(solve = MarkupSolve.Price, texts = listOf("100", "20"))
        assertEquals(Exact.parse("120"), s.solvedPrice)
        assertEquals(Exact.parse("120"), s.price)
        // Plugged back in, cost and price give the same markup.
        assertEquals(20.0, s.markup!!.toDouble(), 1e-9)
        assertEquals(50.0 / 3.0, s.margin!!.toDouble(), 1e-9)
    }

    @Test fun solvesThePriceFromAMargin() {
        val s = MarkupState(solve = MarkupSolve.Price, percentKind = MarkupPercent.Margin, texts = listOf("100", "20"))
        assertEquals(Exact.parse("125"), s.solvedPrice)
        assertEquals(25.0, s.markup!!.toDouble(), 1e-9)
        assertEquals(20.0, s.margin!!.toDouble(), 1e-9)
    }

    @Test fun solvesTheCostFromAMarkup() {
        val s = MarkupState(solve = MarkupSolve.Cost, texts = listOf("120", "20"))
        assertEquals(Exact.parse("100"), s.solvedCost)
        assertEquals(Exact.parse("100"), s.cost)
        assertEquals(20.0, s.markup!!.toDouble(), 1e-9)
    }

    @Test fun solvesTheCostFromAMargin() {
        val s = MarkupState(solve = MarkupSolve.Cost, percentKind = MarkupPercent.Margin, texts = listOf("100", "20"))
        assertEquals(Exact.parse("80"), s.solvedCost)
        // 80 becoming 100 is a 25 % markup and a 20 % margin.
        assertEquals(25.0, s.markup!!.toDouble(), 1e-9)
        assertEquals(20.0, s.margin!!.toDouble(), 1e-9)
    }

    @Test fun marginOfAHundredOrMoreHasNoAnswer() {
        assertNull(MarkupState(solve = MarkupSolve.Price, percentKind = MarkupPercent.Margin, texts = listOf("100", "100")).solvedPrice)
        assertNull(MarkupState(solve = MarkupSolve.Price, percentKind = MarkupPercent.Margin, texts = listOf("100", "150")).solvedPrice)
        assertNull(MarkupState(solve = MarkupSolve.Cost, percentKind = MarkupPercent.Margin, texts = listOf("100", "100")).solvedCost)
    }

    @Test fun missingValuesHaveNoAnswer() {
        assertNull(MarkupState(solve = MarkupSolve.Price, texts = listOf("", "20")).solvedPrice)
        assertNull(MarkupState(solve = MarkupSolve.Price, texts = listOf("100", "")).solvedPrice)
        assertNull(MarkupState(texts = listOf("100", "")).margin)
    }

    @Test fun switchingSolveKeepsWhatStillMeansTheSame() {
        val m = MarkupState(texts = listOf("100", "125"))
        assertEquals(listOf("100", ""), m.withSolve(MarkupSolve.Price).texts)
        assertEquals(listOf("125", ""), m.withSolve(MarkupSolve.Cost).texts)
        val p = MarkupState(MarkupSolve.Price, texts = listOf("100", "25"))
        assertEquals(listOf("", "25"), p.withSolve(MarkupSolve.Cost).texts)
        assertEquals(listOf("100", ""), p.withSolve(MarkupSolve.Margins).texts)
        assertEquals(listOf("", "125"), MarkupState(MarkupSolve.Cost, texts = listOf("125", "25")).withSolve(MarkupSolve.Margins).texts)
    }
}
