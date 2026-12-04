package de.akzepabel.armyknife.tools.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpressionEvaluatorTest {
    private fun eval(s: String) = ExpressionEvaluator.evaluate(s)

    @Test fun precedence() {
        assertEquals(15415.0, eval("1284×12+7"), 0.0)
        assertEquals(14.0, eval("2+3×4"), 0.0)
        assertEquals(2.5, eval("10÷4"), 0.0)
        assertEquals(-4.0, eval("−2×2"), 0.0)
    }

    @Test fun percentWorksLikeAShopCalculator() {
        assertEquals(170.0, eval("200−15%"), 1e-9)
        assertEquals(238.0, eval("200+19%"), 1e-9)
        assertEquals(30.0, eval("200×15%"), 1e-9)
        assertEquals(400.0, eval("100÷25%"), 1e-9)
        assertEquals(0.15, eval("15%"), 1e-12)
        // Only a lone percentage is taken of what came before: here it's 2 × 0.05.
        assertEquals(10.1, eval("10+2×5%"), 1e-9)
        // And of everything before it, not just the last number.
        assertEquals(198.0, eval("100+80+10%"), 1e-9)
    }

    @Test fun invalidInputHasNoPreview() {
        assertNull(ExpressionEvaluator.tryEvaluate("3+"))
        assertNull(ExpressionEvaluator.tryEvaluate("×3"))
        assertNull(ExpressionEvaluator.tryEvaluate(""))
        assertNull(ExpressionEvaluator.tryEvaluate("sin(30)")) // functions are keys of their own, not letters
    }
}
