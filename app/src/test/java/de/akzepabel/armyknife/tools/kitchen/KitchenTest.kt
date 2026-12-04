package de.akzepabel.armyknife.tools.kitchen

import de.akzepabel.armyknife.tools.calculator.SWAP_KEY
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KitchenTest {
    private fun ServingsState.type(keys: String) = keys.fold(this) { s, k -> s.press(if (k == 'N') NEXT_KEY else k) }

    @Test fun kitchenNumbers() {
        assertEquals("4½", kitchenNumber(4.5))
        assertEquals("¾", kitchenNumber(0.75))
        assertEquals("1⅓", kitchenNumber(4.0 / 3))
        assertEquals("2", kitchenNumber(1.999))
        assertEquals("375", kitchenNumber(375.0))
        assertEquals("12½", kitchenNumber(12.5))
        assertEquals("25.5", kitchenNumber(25.5))
        assertEquals("1.83", kitchenNumber(1.83))
        assertEquals("—", kitchenNumber(Double.NaN))
    }

    @Test fun servingsScaleEveryAmount() {
        // 4 → 6 servings, then 250, 3 and 0.5 typed one after another
        val s = ServingsState(from = "", to = "", active = ServingsField.From).type("4N6N250N3N0.5N")
        assertEquals(1.5, s.factor!!, 1e-12)
        assertEquals(listOf("250", "3", "0.5"), s.amounts.map { it.text })
        assertEquals(375.0, s.scaled("250")!!, 1e-9)
        assertEquals("4½", kitchenNumber(s.scaled("3")!!))
        assertEquals("¾", kitchenNumber(s.scaled("0.5")!!))
        // Next on an empty amount adds nothing; sums are amounts too
        assertEquals(3, s.press(NEXT_KEY).amounts.size)
        assertEquals(450.0, s.copy(input = "200+100").scaled("200+100")!!, 1e-9)
    }

    @Test fun noServingsNoFactor() {
        assertNull(ServingsState(from = "0", to = "6").factor)
        assertNull(ServingsState(from = "", to = "6").factor)
        assertEquals(0.0, ServingsState(from = "4", to = "0").factor!!, 0.0)
    }

    @Test fun namingAndRemovingAmounts() {
        val s = ServingsState(amounts = listOf(Amount("250"), Amount("3")))
        assertEquals("Flour", s.rename(0, "  Flour ").amounts[0].name)
        assertEquals(listOf("3"), s.remove(0).amounts.map { it.text })
    }

    @Test fun bakingTinByArea() {
        val t = TinState(Tin(TinShape.Round, "26"), Tin(TinShape.Round, "20"))
        assertEquals(400.0 / 676, t.factor!!, 1e-12)
        // a 24 cm round tin's batter in a 20 × 30 tray
        val tray = TinState(Tin(TinShape.Round, "24"), Tin(TinShape.Rect, "20", "30"))
        assertEquals(600 / (Math.PI * 144), tray.factor!!, 1e-12)
        // the tin's factor carries into the servings
        assertEquals(t.factor!!, ServingsState().withFactor(t.factor!!).factor!!, 1e-3)
    }

    @Test fun tinNextWalksThroughTheSides() {
        var t = TinState(Tin(TinShape.Rect, "20", "30"), Tin(TinShape.Round, "20"), yoursActive = false)
        t = t.press(NEXT_KEY)
        assertEquals(false to 'b', t.yoursActive to t.part)
        t = t.press(NEXT_KEY)
        assertEquals(true to 'a', t.yoursActive to t.part)
        t = t.press('C').press('2').press('4')
        assertEquals("24", t.yours.a)
    }

    @Test fun cupsAndGrams() {
        val c = CupsState(Ingredient.Flour, Measure.Cup, "1.5")
        assertEquals(180.0, c.result!!, 1e-9)
        assertEquals(7.5, CupsState(Ingredient.Flour, Measure.Tbsp, "1").result!!, 1e-9)
        assertEquals(2.5, CupsState(Ingredient.Flour, Measure.Tsp, "1").result!!, 1e-9)
        // and back: 180 g of flour are 1½ cups
        val back = c.press(SWAP_KEY)
        assertEquals(Measure.Grams, back.measure)
        assertEquals("180", back.input)
        assertEquals(1.5, back.result!!, 1e-9)
        assertEquals("1.5", back.press(SWAP_KEY).input)
    }

    @Test fun everyIngredientRoundTrips() {
        for (i in Ingredient.entries) {
            val g = CupsState(i, Measure.Cup, "2").result!!
            assertEquals(i.name, 2.0, CupsState(i, Measure.Grams, g.toString()).result!!, 1e-9)
        }
    }

    @Test fun oven() {
        val o = OvenState("180")
        assertEquals(356, o.other)
        assertEquals(4, o.gasMark)
        assertEquals(160, o.fan)
        val f = o.press(SWAP_KEY)
        assertEquals(true, f.fahrenheit)
        assertEquals("356", f.input)
        assertEquals(4, f.gasMark)
        assertEquals(177, OvenState("350", fahrenheit = true).other)
        assertNull(OvenState("100").gasMark)
    }
}
