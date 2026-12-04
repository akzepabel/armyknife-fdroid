package de.akzepabel.armyknife.ui.text

import de.akzepabel.armyknife.tools.calculator.formatNumber
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class DecimalTest {
    @Test fun germanUsesACommaAndKeepsThinSpaceGrouping() {
        assertEquals("1\u2009234,5", localizeDecimal(formatNumber(1234.5)!!, decimalSeparator(Locale.GERMAN)))
        assertEquals("1\u2009234.5", localizeDecimal(formatNumber(1234.5)!!, decimalSeparator(Locale.ENGLISH)))
    }

    @Test fun onlyThePointChanges() {
        assertEquals("°F = °C × 9/5 + 32", localizeDecimal("°F = °C × 9/5 + 32", ','))
        assertEquals("K = °C + 273,15", localizeDecimal("K = °C + 273.15", ','))
    }
}
