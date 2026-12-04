package de.akzepabel.armyknife.tools.calculator.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathInputTest {
    private val F = Tok.FRAC
    private val O = Tok.OVER
    private val E = Tok.END

    private fun type(vararg keys: MathKey, from: String = "") = keys.fold(from) { t, k -> MathInput.press(t, k) }
    private fun digits(s: String) = s.map { if (it == '.') MathKey.Dot else MathKey.Digit(it) }.toTypedArray()

    @Test fun theFractionKeyTakesTheNumberJustTyped() {
        assertEquals("${F}3$O", type(*digits("3"), MathKey.Fraction))
        assertEquals("${F}3${O}4", type(*digits("3"), MathKey.Fraction, *digits("4")))
        assertEquals("$F", type(MathKey.Fraction))
    }

    @Test fun closeMovesOnAndOut() {
        // Empty fraction: numerator, ")" to the denominator, ")" out again.
        assertEquals("${F}1${O}2$E+", type(MathKey.Fraction, *digits("1"), MathKey.Close, *digits("2"), MathKey.Close, MathKey.Op('+')))
        assertEquals("${Tok.ROOT}18$E", type(MathKey.Sqrt, *digits("18"), MathKey.Close))
        assertEquals("(2+3)", type(MathKey.Open, *digits("2"), MathKey.Op('+'), *digits("3"), MathKey.Close))
        assertEquals("${Tok.SIN}30)", type(MathKey.Func(Tok.SIN), *digits("30"), MathKey.Close))
    }

    @Test fun anOperatorAfterAPlainNumberLeavesTheSlot() {
        assertEquals("${F}3${O}4$E+", type(*digits("3"), MathKey.Fraction, *digits("4"), MathKey.Op('+')))
        assertEquals("2${Tok.POW}3$E×", type(*digits("2"), MathKey.Power, *digits("3"), MathKey.Op('×')))
        assertEquals("${Tok.ROOT}2$E+", type(MathKey.Sqrt, *digits("2"), MathKey.Op('+')))
        // A minus right at the start of a slot is a sign; a sum goes in with brackets.
        assertEquals("2${Tok.POW}−", type(*digits("2"), MathKey.Power, MathKey.Op('−')))
        assertEquals("${Tok.ROOT}(2+3)$E", type(MathKey.Sqrt, MathKey.Open, *digits("2"), MathKey.Op('+'), *digits("3"), MathKey.Close, MathKey.Close))
    }

    @Test fun ratesFollowEachOther() {
        val chain = type(*digits("1250"), MathKey.Discount, *digits("10"), MathKey.Skonto, *digits("2"))
        assertEquals("1250${Tok.DISCOUNT}10$E${Tok.SKONTO}2", chain)
        assertEquals("1250${Tok.DISCOUNT}10$E+", type(*digits("1250"), MathKey.Discount, *digits("10"), MathKey.Op('+')))
    }

    @Test fun aVatRateOfOnesOwn() {
        val typed = type(*digits("420"), MathKey.VatAdd(""), *digits("16"))
        assertEquals("420${Tok.VAT_ADD}16", typed)
        assertEquals("487.2", ExactFormat.plain(ExactFormat.cents(de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator.evaluateExact(typed).value)))
        assertEquals("420${Tok.VAT_ADD}19$E", type(*digits("420"), MathKey.VatAdd("19")))
    }

    @Test fun deleteStepsBackIntoASlot() {
        val closed = type(MathKey.Sqrt, *digits("18"), MathKey.Close)
        val back = MathInput.press(closed, MathKey.Delete)
        assertEquals("${Tok.ROOT}18", back)
        assertEquals(listOf(Tok.ROOT), MathInput.openStack(back))
        // A mixed number's fraction goes with its mark.
        assertEquals("2", MathInput.press("2${Tok.MIXED}$F", MathKey.Delete))
    }

    @Test fun powersAndConstantsFollowAnOperand() {
        assertEquals("2${Tok.POW}2$E", type(*digits("2"), MathKey.Square))
        assertEquals("", type(MathKey.Square))
        assertEquals("(1)×2", type(MathKey.Open, *digits("1"), MathKey.Close, *digits("2")))
        assertEquals("${Tok.NROOT}3${Tok.RAD}", type(*digits("3"), MathKey.NthRoot))
    }

    @Test fun closedClosesEverythingInOrder() {
        assertEquals("${F}1${O}${Tok.ROOT}2$E$E", MathInput.closed("${F}1${O}${Tok.ROOT}2"))
        assertEquals("${F}1$O$E", MathInput.closed("${F}1"))
    }

    @Test fun operatorsAsBefore() {
        assertEquals("3+", type(*digits("3"), MathKey.Op('×'), MathKey.Op('+')))
        assertEquals("3×−", type(*digits("3"), MathKey.Op('×'), MathKey.Op('−')))
        assertEquals("−", type(MathKey.Op('−')))
        assertEquals("${F}−", type(MathKey.Fraction, MathKey.Op('−')))
        assertTrue(MathInput.isSum("${Tok.PI}"))
    }

    @Test fun layoutShowsOpenSlotsAndTheCursor() {
        val row = MathLayout.of("${F}3${O}4$E+2${Tok.POW}2$E×${Tok.ROOT}18")
        val root = row.items.last() as MathNode.Root
        assertEquals(listOf(MathNode.Text("18", src = 12, srcLen = 2), MathNode.Cursor), root.radicand.items)
        assertTrue(row.items.first() is MathNode.Frac)
        val empty = MathLayout.of("$F").items.single() as MathNode.Frac
        assertEquals(listOf(MathNode.Slot), empty.den.items)
        assertEquals(listOf(MathNode.Cursor), empty.num.items)
        val mixed = MathLayout.of("2${Tok.MIXED}${F}3${O}8$E").items.single() as MathNode.Frac
        assertEquals(MathNode.Row(listOf(MathNode.Text("2", src = 0, srcLen = 1))), mixed.whole)
        assertEquals("15\u2009415", (MathLayout.of("15415", group = true).items.single() as MathNode.Text).text)
    }

    @Test fun layoutKnowsWhereEachPieceCameFrom() {
        val row = MathLayout.of("37.5+18.4", links = listOf(0 until 4), cursorAt = 7).items
        assertEquals(MathNode.Text("37.5", MathNode.Role.Linked, 0, 4), row[0])
        assertEquals(MathNode.Text("+", MathNode.Role.Operator, 4, 1), row[1])
        // the cursor splits the number it stands in
        assertEquals(listOf(MathNode.Text("18", src = 5, srcLen = 2), MathNode.Cursor, MathNode.Text(".4", src = 7, srcLen = 2)), row.drop(2))
        assertEquals(MathNode.Role.Marked, (MathLayout.of("12.5×3", mark = 0).items[0] as MathNode.Text).role)
    }
}
