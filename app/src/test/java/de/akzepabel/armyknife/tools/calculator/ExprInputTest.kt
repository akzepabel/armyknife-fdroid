package de.akzepabel.armyknife.tools.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExprInputTest {
    private fun type(keys: String, from: String = "") = keys.fold(from) { t, k -> ExprInput.press(t, k) }

    @Test fun aSumInAField() {
        val bill = type("48.6+12.3")
        assertEquals("48.6+12.3", bill)
        assertEquals(60.9, ExprInput.value(bill)!!, 1e-9)
        assertTrue(ExprInput.isSum(bill))
        assertFalse(ExprInput.isSum("48.6"))
    }

    @Test fun emptyIsZeroAndATrailingOperatorWaits() {
        assertEquals(0.0, ExprInput.value("")!!, 0.0)
        assertEquals(5.0, ExprInput.value("5+")!!, 0.0)
        assertNull(ExprInput.value("5÷0"))
    }

    @Test fun operatorsReplaceEachOtherAndNeedANumberFirst() {
        assertEquals("", type("+"))
        assertEquals("5×", type("5+×"))
    }

    @Test fun pointsAndZeros() {
        assertEquals("0.", type("."))
        assertEquals("1.5", type("1.5."))
        assertEquals("5+0.", type("5+."))
        assertEquals("7", type("07"))
        assertEquals("5+7", type("5+07"))
    }

    @Test fun percentOnlyAfterANumberAndEndsIt() {
        assertEquals("", type("%"))
        assertEquals("200−15%", type("200−15%%3."))
        assertEquals(170.0, ExprInput.value("200−15%")!!, 1e-9)
    }

    @Test fun clearDeleteAndLength() {
        assertEquals("", type("123C"))
        assertEquals("12", type("123<"))
        assertEquals(ExprInput.MAX_LENGTH, type("1".repeat(40)).length)
    }

    @Test fun prettySpacesOperators() {
        assertEquals("200 − 15 %", ExprInput.pretty("200−15%"))
    }
}
