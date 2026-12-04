package de.akzepabel.armyknife.ui.text

import org.junit.Assert.assertEquals
import org.junit.Test

class NumberInputTest {
    private fun type(keys: String, start: String = "0") = keys.fold(start) { text, k -> NumberInput.press(text, k) }

    @Test fun digitsReplaceTheLoneZero() {
        assertEquals("42", type("42"))
        assertEquals("−5", NumberInput.digit("−0", '5'))
    }

    @Test fun onePointOnly() {
        assertEquals("3.14", type("3.1.4"))
        assertEquals("0.5", type(".5", start = ""))
        assertEquals("0.5", type(".5"))
    }

    @Test fun twelveDigitsAtMost() {
        assertEquals("123456789012", type("1234567890123"))
        assertEquals("1234567.89012", type("1234567.890123"))
    }

    @Test fun deleteAndClearFallBackToZero() {
        assertEquals("1", type("12<"))
        assertEquals("0", type("1<"))
        assertEquals("0", NumberInput.delete("−5"))
        assertEquals("0", type("123C"))
    }

    @Test fun valueReadsTheTypedText() {
        assertEquals(-2.5, NumberInput.value("−2.5"), 0.0)
        assertEquals(0.0, NumberInput.value("0."), 0.0)
        assertEquals(0.0, NumberInput.value(""), 0.0)
    }
}
