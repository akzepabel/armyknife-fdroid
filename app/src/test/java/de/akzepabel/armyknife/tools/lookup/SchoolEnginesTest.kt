package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.CalcOutcome
import de.akzepabel.armyknife.tools.lookup.school.SchoolEngines
import org.junit.Assert.*
import org.junit.Test

class SchoolEnginesTest {
    private fun solve(id: String, a: String, b: String, c: String, german: Boolean = false) =
        SchoolEngines.byId.getValue(id).solve(mapOf("a" to a, "b" to b, "c" to c), german)
    private fun done(id: String, a: String, b: String, c: String, german: Boolean = false) =
        solve(id, a, b, c, german) as CalcOutcome.Done

    @Test fun abcMatchesExistingHeadlinesAndSteps() {
        val result = done("abc", "1", "−1", "−2")
        assertEquals("2 solutions", result.headline)
        assertEquals(listOf("x_1 = −1", "x_2 = 2"), result.results)
        assertEquals("Discriminant", result.steps.first().label)
    }

    @Test fun biquadFourAndThreeSolutions() {
        val four = done("biquad", "1", "−5", "4")
        assertEquals("4 solutions", four.headline)
        assertEquals(listOf("x_1 = −2", "x_2 = −1", "x_3 = 1", "x_4 = 2"), four.results)
        assertTrue(four.steps[0].lines.contains("z = x^2"))
        assertTrue(four.steps[1].lines.any { it.startsWith("D = b^2") })
        assertTrue(four.steps[2].lines.any { it.contains("x^2 = z_1 = 4") || it.contains("x^2 = z_2 = 4") })
        val three = done("biquad", "1", "−4", "0")
        assertEquals("3 solutions", three.headline)
        assertEquals(listOf("x_1 = −2", "x_2 = 0", "x_3 = 2"), three.results)
    }

    @Test fun biquadIrrationalAndNoRealRoots() {
        val irrational = done("biquad", "1", "1", "−6", true)
        assertEquals("2 Lösungen", irrational.headline)
        assertTrue(irrational.results.first().contains("\\sqrt{2}"))
        assertTrue(irrational.results.first().contains("≈ −1{,}414"))
        assertTrue(irrational.steps.last().lines.any { it.contains("< 0") })
        assertEquals("Keine reelle Lösung", done("biquad", "1", "3", "2", true).headline)
        val noLinearTerm = done("biquad", "2", "0", "−8")
        assertEquals(2, noLinearTerm.results.size)
        assertTrue(noLinearTerm.results.all { it.contains("\\sqrt{2}") && it.contains("≈") })
    }

    @Test fun biquadZeroAAndEmpty() {
        assertEquals(CalcOutcome.Invalid(setOf("a"), "a must not be 0"), solve("biquad", "0", "1", "1"))
        assertEquals(CalcOutcome.Empty, solve("biquad", "1", "bad", "1"))
    }

    @Test fun vertexCases() {
        val first = done("vertex", "2", "−8", "5", true)
        assertEquals("Scheitelpunkt", first.headline)
        assertEquals(listOf("S(2\\,|\\,−3)", "f(x) = 2(x − 2)^2 − 3"), first.results)
        assertTrue(first.steps.first().lines.first().contains("−\\frac{(−8)}{2\\cdot2} = 2"))
        assertEquals("y_s = f(x_s) = 2\\cdot2^2 − 8\\cdot2 + 5 = −3", first.steps.first().lines[1])
        assertEquals(listOf("(−1, −1)", "f(x) = (x + 1)^2 − 1"), done("vertex", "1", "2", "0").results)
        assertEquals(listOf("(0, 4)", "f(x) = −x^2 + 4"), done("vertex", "−1", "0", "4").results)
        assertEquals(listOf("(1, 0.5)", "f(x) = 0.5(x − 1)^2 + 0.5"), done("vertex", "0.5", "−1", "1").results)
        assertEquals("(−\\frac{1}{3}, \\frac{2}{3})", done("vertex", "3", "2", "1").results.first())
    }

    @Test fun vertexInputErrorsAndGermanDecimals() {
        assertEquals(CalcOutcome.Invalid(setOf("a"), "a darf nicht 0 sein"), solve("vertex", "0", "1", "1", true))
        assertEquals(CalcOutcome.Empty, solve("vertex", "1", "?", "0"))
        assertTrue(done("vertex", "0,5", "−1", "1", true).results.last().contains("0{,}5"))
    }
    @Test fun substitutionReadsLikeATextbook() {
        val done = SchoolEngines.byId.getValue("biquad").solve(mapOf("a" to "1", "b" to "−5", "c" to "4"), true) as CalcOutcome.Done
        assertEquals("z^{2} − 5z + 4 = 0", done.steps[0].lines[1])
    }
}
