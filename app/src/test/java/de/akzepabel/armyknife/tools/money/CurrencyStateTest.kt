package de.akzepabel.armyknife.tools.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CurrencyStateTest {
    private val rates = Rates(LocalDate.of(2026, 10, 15), mapOf("USD" to 1.0823, "JPY" to 171.25))

    @Test fun convertsThroughTheEuro() {
        assertEquals(108.23, CurrencyState("100", "EUR", "USD").converted(rates)!!, 1e-9)
        assertEquals(171.25 / 1.0823, CurrencyState("1", "USD", "JPY").converted(rates)!!, 1e-9)
    }

    @Test fun unknownCurrencyHasNoResult() = assertNull(CurrencyState("1", "EUR", "XYZ").converted(rates))

    @Test fun equalsTurnsASumIntoItsAmount() {
        val s = CurrencyState("120+35.5").press('=')
        assertEquals("155.5", s.input)
        assertEquals(s, s.press('='))
    }

    @Test fun swapCarriesTheResultAcrossInWholeCents() {
        val s = CurrencyState("100", "EUR", "USD").swapped(rates)
        assertEquals("USD", s.from)
        assertEquals("EUR", s.to)
        assertEquals("108.23", s.input)
    }

    @Test fun yenHaveNoCents() = assertEquals("17125", CurrencyState("100", "EUR", "JPY").swapped(rates).input)

    @Test fun halfCentsRoundUp() {
        assertEquals("1.01", CurrencyState.toInput(1.005, "EUR"))
        assertEquals("2.68", CurrencyState.toInput(2.675, "USD"))
    }

    @Test fun pickingTheOtherSidesCurrencySwaps() {
        val s = CurrencyState("100", "EUR", "USD").withFrom("USD", rates)
        assertEquals("USD" to "EUR", s.from to s.to)
    }
}
