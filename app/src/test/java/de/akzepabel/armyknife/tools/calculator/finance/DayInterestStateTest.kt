package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class DayInterestStateTest {
    @Test fun germanCommercialYear() {
        val s = DayInterestState(texts = listOf("5000", "4", "90"))
        assertEquals(BigDecimal("50.00"), ExactFormat.cents(s.interest!!))
        assertEquals(BigDecimal("5050.00"), ExactFormat.cents(s.total!!))
    }

    @Test fun fullYear() {
        val s = DayInterestState(basis = 365, texts = listOf("5000", "4", "90"))
        assertEquals(BigDecimal("49.32"), ExactFormat.cents(s.interest!!))
        assertEquals(BigDecimal("5049.32"), ExactFormat.cents(s.total!!))
    }

    @Test fun aFullYearOfDays() =
        assertEquals(BigDecimal("200.00"), ExactFormat.cents(DayInterestState(texts = listOf("5000", "4", "360")).interest!!))

    @Test fun missingValuesHaveNoAnswer() {
        assertNull(DayInterestState().interest)
        assertNull(DayInterestState(texts = listOf("5000", "", "90")).interest)
        assertNull(DayInterestState(texts = listOf("", "4", "90")).interest)
        assertNull(DayInterestState(texts = listOf("5000", "4", "")).interest)
    }
}
