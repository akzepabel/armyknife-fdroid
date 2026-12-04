package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.CalcOutcome
import de.akzepabel.armyknife.tools.lookup.school.SchoolEngines
import org.junit.Assert.*
import org.junit.Test

class PolynomialEnginesTest {
    private fun solve(id: String, f: String, german: Boolean = false) = SchoolEngines.byId.getValue(id).solve(mapOf("f" to f), german)
    private fun done(id: String, f: String, german: Boolean = false) = solve(id, f, german) as CalcOutcome.Done

    @Test fun derivativeHandCases() {
        val default = done("derive", "x^3 - 3x^2 + 2")
        assertEquals("Derivative", default.headline)
        assertEquals(listOf("f'(x) = 3x^2 − 6x"), default.results)
        assertEquals("f(x) = x^3 − 3x^2 + 2", default.steps[0].lines[0])
        assertTrue(default.steps[0].lines.contains("(−3x^2)' = −3\\cdot2x = −6x"))
        assertTrue(default.steps[0].lines.contains("(2)' = 0"))
        assertEquals("f'(x) = 16x^3", done("derive", "4x⁴").results.single())
        assertEquals("f'(x) = 0", done("derive", "7").results.single())
        assertEquals("f'(x) = x + 1", done("derive", "½x²+x").results.single())
        assertEquals("f'(x) = −3x^2 + 2", done("derive", "−x³+2x−5").results.single())
    }

    @Test fun parserFormatsAndErrors() {
        assertEquals("f'(x) = 3x^2 − 6x", done("derive", "x³−3*x²+2", true).results.single())
        assertEquals("f'(x) = x + 1", done("derive", "1/2·x^2+x").results.single())
        val german = done("derive", "0,5x²+x", true)
        assertEquals("f'(x) = x + 1", german.results.single())
        assertEquals("f(x) = 0{,}5x^2 + x", german.steps.first().lines.first())
        assertTrue(done("derive", "−1/3x²").steps.first().lines.any { it.contains("\\left(−\\frac{1}{3}\\right)") })
        assertEquals("f'(x) = 2x + 1", done("derive", "x²+x+2x−2x").results.single())
        assertEquals("f'(x) = 0", done("derive", "x^0").results.single())
        for (id in listOf("derive", "curve")) {
            assertEquals(CalcOutcome.Empty, solve(id, ""))
            for (f in listOf("x^5", "sin(x)", "x^-2", "x2", "x+", "1/0x", "x*x"))
                assertEquals(f, CalcOutcome.Invalid(setOf("f"), "Only polynomials up to degree 4"), solve(id, f))
            assertEquals(CalcOutcome.Invalid(setOf("f"), "Nur Polynome bis Grad 4"), solve(id, "x^5", true))
        }
    }

    @Test fun cubicCurve() {
        val result = done("curve", "x³−3x", true)
        assertEquals("Kurvendiskussion", result.headline)
        assertTrue(result.steps[0].lines.contains("f''(x) = 6x"))
        assertTrue(result.steps[1].lines.contains("f(−x) = −f(x)"))
        assertTrue(result.results.any { it.startsWith("N(−\\sqrt{3}") })
        assertTrue(result.results.any { it == "N(0\\,|\\,0)" })
        assertTrue(result.results.any { it.startsWith("N(\\sqrt{3}") })
        assertTrue(result.results.contains("H(−1\\,|\\,2)"))
        assertTrue(result.results.contains("T(1\\,|\\,−2)"))
        assertTrue(result.results.contains("W(0\\,|\\,0)"))
        assertTrue(result.steps[2].lines.any { it.contains("\\cdot") })
    }

    @Test fun quarticAndSaddle() {
        val quartic = done("curve", "x⁴−2x²")
        assertTrue(quartic.steps[1].lines.contains("f(−x) = f(x)"))
        assertTrue(quartic.results.contains("T(−1, −1)"))
        assertTrue(quartic.results.contains("T(1, −1)"))
        assertTrue(quartic.results.contains("H(0, 0)"))
        assertTrue(quartic.results.any { it.startsWith("W(−\\frac{1}{\\sqrt{3}}") })
        assertTrue(quartic.results.any { it.startsWith("W(\\frac{1}{\\sqrt{3}}") })
        val saddle = done("curve", "x³")
        assertTrue(saddle.results.contains("S(0, 0)"))
        assertTrue(saddle.results.contains("W(0, 0)"))
        assertTrue(saddle.steps[3].lines.contains("\\text{f'' test fails}"))
    }

    @Test fun doubleNumericLinearAndConstant() {
        assertEquals(1, done("curve", "x²−2x+1").results.count { it.startsWith("N(") })
        val numeric = done("curve", "x³−x−1")
        assertTrue(numeric.results.any { it.startsWith("N(≈ 1.325") })
        val linear = done("curve", "2x+1")
        assertTrue(linear.results.contains("N(−0.5, 0)"))
        assertFalse(linear.results.any { it.startsWith("H(") || it.startsWith("T(") || it.startsWith("W(") })
        val constant = done("curve", "5")
        assertTrue(constant.results.isEmpty())
        assertEquals("f'(x) = 0", constant.steps[0].lines[1])
    }
}
