package de.akzepabel.armyknife.tools.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import de.akzepabel.armyknife.tools.calculator.math.MathKey
import de.akzepabel.armyknife.tools.calculator.math.Tok

class CalculatorStateTest {
    private fun CalculatorState.type(s: String): CalculatorState = s.fold(this) { st, c ->
        st.press(
            when (c) {
                in '0'..'9' -> CalcKey.Digit(c)
                '.' -> CalcKey.Dot
                '=' -> CalcKey.Equals
                '%' -> CalcKey.Percent
                '<' -> CalcKey.Delete
                else -> CalcKey.Op(c)
            },
        )
    }

    @Test fun previewWhileTyping() {
        val s = CalculatorState().type("1284×12+7")
        assertEquals("= 15 415".replace(" 4", " 4").removePrefix("= "), s.preview)
    }

    @Test fun equalsShowsResultAndRecordsHistory() {
        val s = CalculatorState().type("2+3=")
        assertTrue(s.done)
        assertEquals("5", s.shownResult)
        assertEquals(HistoryEntry("2+3", "5", "5", id = 1), s.history.first())
    }

    @Test fun operatorAfterEqualsContinuesDigitStartsOver() {
        val done = CalculatorState().type("2+3=")
        assertEquals("5×", done.press(CalcKey.Op('×')).expr)
        assertEquals("7", done.press(CalcKey.Digit('7')).expr)
    }

    @Test fun operatorsReplaceEachOtherButAllowNegative() {
        assertEquals("3+", CalculatorState().type("3×+").expr)
        assertEquals("3×−", CalculatorState().type("3×−").expr)
    }

    @Test fun dotIsNotRepeatedWithinANumber() {
        assertEquals("1.5", CalculatorState().type("1.5.").expr)
        assertEquals("0.", CalculatorState().press(CalcKey.Dot).expr)
    }

    @Test fun percentTakesOffAShare() {
        val s = CalculatorState().type("200−15").press(CalcKey.Percent)
        assertEquals("170", s.preview)
        assertEquals("170", s.press(CalcKey.Equals).shownResult)
    }

    @Test fun aPlainNumberHasNoPreviewAndEqualsDoesNothing() {
        val s = CalculatorState().type("42")
        assertNull(s.preview)
        assertEquals(s, s.press(CalcKey.Equals))
    }

    @Test fun divisionAlsoShowsTheShare() {
        assertEquals(46.666, CalculatorState().type("56÷120").share!!, 1e-3)
        assertNull(CalculatorState().type("56÷120+1").share)
        assertNull(CalculatorState().type("56÷0").share)
    }

    @Test fun tapeResultContinuesASumOrStartsOne() {
        val withTape = CalculatorState().type("2+3=")
        val entry = withTape.history.first()
        assertEquals("5", withTape.use(entry).expr)
        assertEquals("10+5", withTape.type("10+").use(entry).expr)
        assertEquals("5", withTape.type("10").use(entry).expr)
    }

    @Test fun divisionByZeroIsAnError() {
        val s = CalculatorState().type("1÷0=")
        assertEquals(CalculatorState.ERROR, s.shownResult)
    }

    /** Three pizzas, drinks, a tip, split four ways: each line carries the one above on. */
    private fun dinner() = CalculatorState().type("12.5×3=+18.4=+10%=÷4")

    @Test fun carryingOnFromAResultLinksIt() {
        val s = dinner()
        val (tip, drinks, pizzas) = s.history
        assertEquals(listOf(Link(0, 4, pizzas.id)), drinks.links)
        assertEquals(listOf(Link(0, 4, drinks.id)), tip.links)
        assertEquals("61.49÷4", s.expr)
        assertEquals(listOf(Link(0, 5, tip.id)), s.links)
        // a digit after "=" starts afresh: nothing carried
        assertEquals(emptyList<Link>(), CalculatorState().type("2+3=7").links)
    }

    @Test fun changingATapeNumberWorksTheLaterLinesOutAgain() {
        val s = dinner()
        val pizzas = s.history.last()
        val editing = s.startEdit(pizzas.id, 0, 4).type("<<<<13.9")
        assertEquals("13.9", editing.editing?.text)
        // live while typing: the tape keeps its old numbers until "="
        assertEquals("37.5", editing.history.last().result)
        assertEquals(listOf("66.11", "60.1", "41.7"), editing.live.history.map { it.result })
        assertEquals("66.11÷4", editing.live.expr)
        val kept = editing.press(CalcKey.Equals)
        assertNull(kept.editing)
        assertEquals("13.9×3", kept.history.last().expression)
        assertEquals("41.7+18.4", kept.history[1].expression)
        assertEquals(3, kept.changed.size)
        assertEquals("66.11÷4", kept.expr)
        // AC puts it back
        assertEquals(s.history, editing.press(CalcKey.Clear).history)
    }

    @Test fun aChangeReachesTheResultShownAfterEquals() {
        val s = CalculatorState().type("2×3=+1=")
        val changed = s.startEdit(s.history.last().id, 0, 1).type("<5").press(CalcKey.Equals)
        assertEquals("16", changed.shownResult)
        assertEquals("16", changed.expr)
    }

    @Test fun theFirstDigitReplacesTheNumberBeingChanged() {
        val s = CalculatorState().type("3570+100=")
        val id = s.history.last().id
        assertEquals("4000", s.startEdit(id, 0, 4).type("4000").editing?.text)
        assertEquals("0.5", s.startEdit(id, 0, 4).type(".5").editing?.text)
        assertEquals("3561", s.startEdit(id, 0, 4).type("<<61").editing?.text)
    }

    @Test fun aResultTakenFromTheTapeIsLinked() {
        val s = CalculatorState().type("2×3=").press(CalcKey.Clear).type("10−")
        val used = s.use(s.history.first())
        assertEquals("10−6", used.expr)
        assertEquals(listOf(Link(3, 4, s.history.first().id)), used.links)
        // typing a digit onto it makes it another number
        assertEquals(emptyList<Link>(), used.type("1").links)
        assertEquals(1, used.type("+").links.size)
    }

    @Test fun linksMoveWithTheTextAndDropWhenTheirNumberChanges() {
        val links = listOf(Link(4, 8, 1))
        assertEquals(listOf(Link(5, 9, 1)), CalculatorState.moveLinks("100+37.5", "1000+37.5", links))
        assertEquals(emptyList<Link>(), CalculatorState.moveLinks("100+37.5", "100+37.", links))
        assertEquals(links, CalculatorState.moveLinks("100+37.5", "100+37.5×", links))
    }

    @Test fun typingAtTheCursor() {
        var s = CalculatorState().type("1250+3870").withCursor(7)
        assertEquals(7, s.cursor)
        s = s.press(CalcKey.Delete)
        assertEquals("1250+370", s.expr)
        assertEquals(6, s.cursor)
        s = s.type("7")
        assertEquals("1250+3770", s.expr)
        assertEquals(7, s.cursor)
        // the cursor at the end is no cursor: typing goes on as usual
        assertNull(s.withCursor(9).cursor)
        val done = s.press(CalcKey.Equals)
        assertEquals("5020", done.expr)
        assertNull(done.cursor)
    }

    private fun CalculatorState.math(vararg keys: MathKey) = keys.fold(this) { s, k -> s.press(CalcKey.Math(k)) }

    @Test fun arrowsMoveTheCursorThroughAFraction() {
        // 3/4 typed: the cursor sits in the denominator
        var s = CalculatorState(page = CalcPage.School).type("3").math(MathKey.Fraction).type("4")
        assertEquals("${Tok.FRAC}3${Tok.OVER}4", s.expr)
        // ▶ at the end leaves the denominator, so + goes after the fraction
        s = s.press(CalcKey.Right).type("+1")
        assertEquals("${Tok.FRAC}3${Tok.OVER}4${Tok.END}+1", s.expr)
        // ◀ back into the numerator, after the 3: a digit goes there
        repeat(5) { s = s.press(CalcKey.Left) }
        assertEquals(2, s.cursor)
        s = s.type("5")
        assertEquals("${Tok.FRAC}35${Tok.OVER}4${Tok.END}+1", s.expr)
        // an operator there stays in the numerator instead of closing anything
        s = s.type("+2")
        assertEquals("${Tok.FRAC}35+2${Tok.OVER}4${Tok.END}+1", s.expr)
        // 37/4 + 1
        assertEquals(10.25, s.evaluation!!.value.toDouble(), 1e-12)
    }

    @Test fun deletingAtAFractionsMarkStepsOverIt() {
        val s = CalculatorState(page = CalcPage.School).type("3").math(MathKey.Fraction).type("4").press(CalcKey.Right).withCursor(2)
        val after = s.press(CalcKey.Delete)
        // "3" deleted from the numerator
        assertEquals("${Tok.FRAC}${Tok.OVER}4${Tok.END}", after.expr)
        // ⌫ again would delete the fraction's opening: the cursor steps left instead
        val again = after.press(CalcKey.Delete)
        assertEquals(after.expr, again.expr)
        assertEquals(0, again.cursor)
    }

    @Test fun arrowsStopAtTheEnds() {
        val s = CalculatorState().type("12")
        assertEquals(0, s.press(CalcKey.Left).press(CalcKey.Left).press(CalcKey.Left).cursor)
        assertNull(s.withCursor(1).press(CalcKey.Right).cursor)
        assertEquals("12", s.press(CalcKey.Right).expr)
    }
}
