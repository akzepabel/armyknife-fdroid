package de.akzepabel.armyknife.tools.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberFormatTest {
    @Test fun groupsThousandsAndTrimsZeros() {
        assertEquals("15 415", formatNumber(15415.0))
        assertEquals("1 234 567.5", formatNumber(1234567.5))
        assertEquals("0.1", formatNumber(0.1 + 0.0)) // no 0.1000000000000000055
        assertEquals("0.3", formatNumber(0.1 + 0.2))
    }

    @Test fun negativeUsesMinusSign() = assertEquals("−42", formatNumber(-42.0))

    @Test fun scientificForExtremes() {
        assertEquals("1.5 × 10¹³", formatNumber(1.5e13))
        assertEquals("2 × 10⁻⁹", formatNumber(2e-9))
        assertEquals("−1.219326 × 10¹⁴", formatNumber(-121932631112635.0))
    }

    @Test fun nonFiniteIsNull() {
        assertNull(formatNumber(Double.POSITIVE_INFINITY))
        assertNull(formatNumber(Double.NaN))
    }
}
