package de.akzepabel.armyknife.tools.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyAmountFormatTest {
    @Test fun rupeesUseLakhAndCrore() {
        assertNull(compactCurrencyAmount(99_999.0, "INR"))
        assertEquals(CompactCurrencyAmount("12.35", CurrencyScale.Lakh), compactCurrencyAmount(1_234_567.0, "INR"))
        assertEquals(CompactCurrencyAmount("1.23", CurrencyScale.Crore), compactCurrencyAmount(12_345_678.9, "INR"))
        assertEquals(CompactCurrencyAmount("1", CurrencyScale.Crore), compactCurrencyAmount(9_999_999.0, "INR"))
        assertEquals("1 23 45 678.90", exactCurrencyAmount(12_345_678.9, "INR"))
    }

    @Test fun otherCurrenciesUseMillionAndBillion() {
        assertNull(compactCurrencyAmount(999_999.0, "USD"))
        assertEquals(CompactCurrencyAmount("12.35", CurrencyScale.Million), compactCurrencyAmount(12_345_678.9, "USD"))
        assertEquals(CompactCurrencyAmount("1.2", CurrencyScale.Billion), compactCurrencyAmount(1_200_000_000.0, "USD"))
        assertEquals(CompactCurrencyAmount("1", CurrencyScale.Billion), compactCurrencyAmount(999_999_999.0, "USD"))
        assertEquals("12 345 678.90", exactCurrencyAmount(12_345_678.9, "USD"))
    }

    @Test fun fractionDigitsFollowCurrency() {
        assertEquals("12 34 567.00", exactCurrencyAmount(1_234_567.0, "INR"))
        assertEquals("1 234 567", exactCurrencyAmount(1_234_567.0, "JPY"))
    }
}
