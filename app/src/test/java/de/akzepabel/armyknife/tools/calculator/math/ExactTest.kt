package de.akzepabel.armyknife.tools.calculator.math

import de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExactTest {
    private val F = Tok.FRAC
    private val O = Tok.OVER
    private val E = Tok.END
    private val R = Tok.ROOT

    private fun eval(s: String, degrees: Boolean = true) = ExpressionEvaluator.evaluateExact(s, degrees).value
    private fun tokens(s: String, degrees: Boolean = true) = ExactFormat.tokens(eval(s, degrees))
    private fun forms(s: String) = ExactFormat.forms(eval(s)).map { it.kind to it.shown }

    @Test fun noRoundingErrors() {
        assertEquals("1", tokens("1÷3×3"))
        assertEquals("${F}3${O}10$E", tokens("0.1+0.2"))
        assertEquals(FormKind.Decimal to "0.3", forms("0.1+0.2")[1])
        assertEquals("1", tokens("${F}1${O}3$E+${F}2${O}3$E"))
    }

    @Test fun fractionsHaveAllTheirForms() {
        assertEquals(
            listOf(FormKind.Fraction to "${F}3${O}4$E", FormKind.Decimal to "0.75", FormKind.Percent to "75%"),
            forms("3÷4"),
        )
        assertEquals(
            listOf(FormKind.Fraction to "${F}19${O}8$E", FormKind.Mixed to "2${Tok.MIXED}${F}3${O}8$E", FormKind.Decimal to "2.375", FormKind.Percent to "237.5%"),
            forms("${F}5${O}8$E+${F}7${O}8$E×2"),
        )
        // A repeating decimal is marked as rounded and has no percent form.
        assertEquals(listOf(FormKind.Fraction to "${F}1${O}3$E", FormKind.Decimal to "≈0.333333333333"), forms("1÷3"))
    }

    @Test fun rootsStayExact() {
        assertEquals("2${R}2$E", tokens("${R}8$E"))
        assertEquals("2${R}3$E", tokens("${R}12$E"))
        assertEquals("${R}22$E", tokens("${R}2$E×${R}11$E"))
        assertEquals("${F}3${O}4$E+12${R}2$E", tokens("${F}3${O}4$E+2${Tok.POW}2$E×${R}18$E"))
        assertEquals("3+2${R}2$E", tokens("(1+${R}2$E)${Tok.POW}2$E"))
        assertEquals("2", tokens("${Tok.NROOT}3${Tok.RAD}8$E"))
        assertEquals("−2", tokens("${Tok.NROOT}3${Tok.RAD}−8$E"))
        assertEquals("3", tokens("${Tok.NROOT}2${Tok.RAD}9$E"))
        // A negative index is one over the root (it used to crash on BigInteger.pow).
        assertEquals("${F}1${O}2$E", tokens("${Tok.NROOT}−2${Tok.RAD}4$E"))
        assertEquals("−${F}1${O}3$E", tokens("${Tok.NROOT}−3${Tok.RAD}−27$E"))
        val f =ExactFormat.forms(eval("${R}2$E"))
        assertEquals(FormKind.Exact, f[0].kind)
        assertEquals("≈1.41421356237", f[1].shown)
    }

    @Test fun anglesInDegreesAreExactWhereSchoolExpectsIt() {
        assertEquals("${F}1${O}2$E", tokens("${Tok.SIN}30)"))
        assertEquals("${F}1${O}2$E", tokens("${Tok.COS}60)"))
        assertEquals("1", tokens("${Tok.TAN}45)"))
        assertEquals("30", tokens("${Tok.ASIN}0.5)"))
        assertEquals("${F}${R}3$E${O}2$E", tokens("${Tok.SIN}60)"))
        assertEquals("${F}1${O}2$E", tokens("${Tok.SIN}${F}${Tok.PI}${O}6$E)", degrees = false))
    }

    @Test fun logsPowersAndCounting() {
        assertEquals("3", tokens("${Tok.LOG}1000)"))
        assertEquals("1024", tokens("2${Tok.POW}10$E"))
        assertEquals("${F}1${O}2$E", tokens("2${Tok.POW}−1$E"))
        assertEquals("120", tokens("5!"))
        assertEquals("10", tokens("5${Tok.CHOOSE}2"))
        assertEquals("2${Tok.PI}", tokens("2${Tok.PI}"))
        assertEquals("${F}19${O}8$E", tokens("2${Tok.MIXED}${F}3${O}8$E"))
    }

    @Test fun sumsWithoutAnAnswer() {
        for (s in listOf("1÷0", "${R}−1$E", "${Tok.LN}0)", "0.5!", "${Tok.TAN}90)", "${Tok.ASIN}2)", "(−8)${Tok.POW}${F}1${O}2$E$E")) {
            assertNull(s, ExpressionEvaluator.tryExact(s))
        }
    }

    @Test fun shopPercentStillWorks() {
        assertEquals("170", tokens("200−15%"))
        assertEquals("30", tokens("200×15%"))
        assertEquals("${F}3${O}20$E", tokens("15%"))
    }

    @Test fun financeSumsKeepTheirInvoice() {
        val vat = ExpressionEvaluator.evaluateExact("100${Tok.VAT_ADD}19$E")
        assertEquals("119", ExactFormat.tokens(vat.value))
        assertEquals(1, vat.steps.size)
        assertEquals("19", ExactFormat.tokens(vat.steps[0].amount))
        assertEquals("100", ExactFormat.tokens(vat.start!!))

        assertEquals("100", tokens("119${Tok.VAT_OFF}19$E"))
        val chain = ExpressionEvaluator.evaluateExact("1250${Tok.DISCOUNT}10$E${Tok.SKONTO}2$E")
        assertEquals("1102.5", ExactFormat.plain(ExactFormat.cents(chain.value)))
        assertEquals(listOf("−125", "−22.5"), chain.steps.map { ExactFormat.plain(ExactFormat.cents(it.amount)) })
        // An open slot counts as closed: 1 250, Discount, 10, =.
        assertEquals("1125", tokens("1250${Tok.DISCOUNT}10"))
        assertEquals("0.12", ExactFormat.cents(eval("0.10${Tok.VAT_ADD}19$E")).toPlainString())

        val change = ExpressionEvaluator.evaluateExact("80${Tok.CHANGE}92")
        assertTrue(change.change)
        assertEquals("15", ExactFormat.tokens(change.value))
    }

    @Test fun approximateValuesAreMarked() {
        val f = ExactFormat.forms(eval("${Tok.SIN}1)", degrees = false))
        assertEquals(1, f.size)
        assertTrue(f[0].approx)
        assertFalse(ExactFormat.forms(eval("2+3"))[0].approx)
    }

    @Test fun moreDigitsOnDemand() {
        assertEquals("1.41421356237309504880", eval("${R}2$E").decimals(20).toPlainString())
    }
}
