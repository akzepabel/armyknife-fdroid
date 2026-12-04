package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.ui.components.NEXT_KEY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitPriceTest {
    private val shelf = UnitPrice(listOf(Offer("500", "g", "2.49"), Offer("1.2", "kg", "5.29")))

    @Test fun pricePerKilogram() {
        assertEquals(4.98, shelf.offers[0].perBase!!, 1e-9)
        assertEquals(4.408333, shelf.offers[1].perBase!!, 1e-6)
    }

    @Test fun theBigPackIsCheaperByAboutEleven() {
        assertEquals(1, shelf.cheapest)
        assertEquals(11, shelf.saving)
    }

    @Test fun noVerdictUntilTwoPacksArePriced() {
        val half = shelf.copy(offers = listOf(shelf.offers[0], Offer()))
        assertNull(half.cheapest)
        assertNull(half.saving)
    }

    @Test fun equalPricesHaveNoWinner() {
        assertNull(UnitPrice(listOf(Offer("1", "kg", "3"), Offer("500", "g", "1.5"))).cheapest)
    }

    @Test fun pricesCompareAcrossUnitsOfTheSameKind() {
        val p = UnitPrice(listOf(Offer("1", "lb", "4"), Offer("500", "g", "4")))
        assertEquals(1, p.cheapest)
    }

    @Test fun theFirstPackCarriesTheOthersToItsKind() {
        val litres = shelf.withUnit(0, "ml")
        assertEquals(listOf("ml", "ml"), litres.offers.map { it.unitId })
        // Within a kind the others keep their own unit.
        assertEquals("kg", shelf.withUnit(0, "lb").offers[1].unitId)
        // The second pack can't leave the first one's kind.
        assertEquals(shelf, shelf.withUnit(1, "l"))
    }

    @Test fun nextGoesAmountPriceThenTheNextPack() {
        var p = UnitPrice()
        listOf('5', '0', '0', NEXT_KEY, '2', '.', '4', '9', NEXT_KEY, '1').forEach { p = p.press(it) }
        assertEquals(Offer("500", "g", "2.49"), p.offers[0])
        assertEquals("1", p.offers[1].amount)
    }

    @Test fun twoToThreePacks() {
        val three = shelf.addOffer()
        assertEquals(3, three.offers.size)
        assertEquals(three, three.addOffer())
        assertEquals(2, three.removeOffer(2).offers.size)
        assertEquals(shelf, shelf.removeOffer(0))
    }

    @Test fun aPackOfSeveralIsASum() {
        assertEquals(4.386667, Offer("3×250", "g", "3.29").perBase!!, 1e-6)
        assertNull(Offer("", "g", "3.29").perBase)
    }

    @Test fun piecesComparePerPiece() {
        val eggs = UnitPrice(listOf(Offer("6", "pc", "2.10"), Offer("10", "pc", "3.20")))
        assertEquals(0.35, eggs.offers[0].perBase!!, 1e-9)
        assertEquals(1, eggs.cheapest)
    }

    @Test fun tinyPricesGetTheDecimalsTheyNeed() {
        assertEquals(2, shelf.decimals)
        assertEquals(2, UnitPrice().decimals)
        assertEquals(2, UnitPrice(listOf(Offer("6", "pc", "2.10"), Offer("10", "pc", "1"))).decimals)
        // 0.001576 and 0.000833 per sheet: 0.00158 and 0.00083
        assertEquals(5, UnitPrice(listOf(Offer("1650", "pc", "2.60"), Offer("1800", "pc", "1.50"))).decimals)
        assertEquals(3, UnitPrice(listOf(Offer("100", "pc", "8.5"), Offer("10", "pc", "3.20"))).decimals)
        // rounding to two digits never drops below 0.1's place: 0.0999 shows as 0.100
        assertEquals(3, UnitPrice(listOf(Offer("10000", "pc", "999"), Offer())).decimals)
    }

    @Test fun pickerListsPiecesThenMetricThenImperial() {
        assertEquals(listOf("pc", "g", "kg", "ml", "l", "oz", "lb", "floz", "pt", "gal"), PriceKind.pickerUnits().map { it.id })
        // The second pack keeps to the first one's kind, in the same order.
        assertEquals(listOf("ml", "l", "floz", "pt", "gal"), PriceKind.pickerUnits(PriceKind.Volume).map { it.id })
        assertEquals(listOf(null, de.akzepabel.armyknife.tools.converter.UnitGroup.Metric), PriceKind.pickerUnits().take(2).map { it.group })
    }
}
