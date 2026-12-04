package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.ui.components.NEXT_KEY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class TipStateTest {
    private fun bd(s: String) = BigDecimal(s)

    @Test fun tenPercentOnABillSplitTwoWays() {
        val t = TipState(bill = "48.60", percent = "10", people = "2")
        assertEquals(bd("53.46"), t.total)
        assertEquals(bd("4.86"), t.tip)
        assertEquals(bd("26.73"), t.perPerson)
    }

    @Test fun sharesRoundUpToTheCentSoNobodyFallsShort() {
        // 10.00 / 3 = 3.333… → 3.34 each.
        val t = TipState(bill = "10", percent = "0", people = "3")
        assertEquals(bd("3.34"), t.perPerson)
        assertEquals(bd("10.00"), t.total)
    }

    @Test fun roundingUpMakesEachShareWhole() {
        val t = TipState(bill = "48.60", percent = "10", people = "2", roundUp = true)
        assertEquals(bd("27"), t.perPerson)
        assertEquals(bd("54"), t.total.stripTrailingZeros())
        assertEquals(bd("5.40"), t.tip)
    }

    @Test fun fieldsTakeSumsAndNextMovesOn() {
        var t = TipState()
        "48.6+12.3".forEach { t = t.press(it) }
        t = t.press(NEXT_KEY)
        "C12.5".forEach { t = t.press(it) }
        t = t.press(NEXT_KEY)
        "C4".forEach { t = t.press(it) }
        assertEquals(bd("60.90"), t.billAmount)
        assertEquals(bd("12.5"), t.percentValue)
        assertEquals(4, t.peopleCount)
        assertEquals(TipField.People, t.active)
        assertEquals(TipField.Bill, t.press(NEXT_KEY).active)
    }

    @Test fun aDiscountOnTheBillWorksToo() {
        assertEquals(bd("45.00"), TipState(bill = "50−10%").billAmount)
    }

    @Test fun percentAndPeopleAreClamped() {
        assertEquals(bd("0"), TipState(percent = "5−9").percentValue)
        assertEquals(bd("100"), TipState(percent = "250").percentValue)
        assertEquals(1, TipState(people = "0").peopleCount)
        assertEquals(TipState.MAX_PEOPLE, TipState(people = "500").peopleCount)
        assertEquals(TipState.MAX_PEOPLE, TipState(people = "4294967296").peopleCount)
    }

    @Test fun quickChoiceHighlightsOnlyAPlainMatch() {
        assertTrue(TipState(percent = "10").isPercent(10))
        assertFalse(TipState(percent = "5+5").isPercent(10))
    }
}
