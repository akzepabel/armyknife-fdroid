package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.Quadratic
import de.akzepabel.armyknife.tools.lookup.school.QuadraticResult
import org.junit.Assert.*
import org.junit.Test

class QuadraticTest {
    private fun solved(a: String, b: String, c: String, german: Boolean = false) = Quadratic.solve(a, b, c, german) as QuadraticResult.Solved

    @Test fun twoIntegerRoots() { assertEquals(listOf("−1", "2"), solved("1", "−1", "−2").roots) }
    @Test fun fractionRoot() { assertEquals(listOf("−\\frac{1}{3}", "1"), solved("3", "−2", "−1").roots) }
    @Test fun repeatedRoot() { assertEquals(listOf("2"), solved("1", "−4", "4").roots) }
    @Test fun negativeDiscriminantStops() {
        val result = solved("1", "2", "5")
        assertEquals(0, result.count)
        assertEquals(1, result.steps.size)
    }
    @Test fun irrationalRoots() { assertEquals(listOf("−1.781", "0.281"), solved("2", "3", "−1").roots) }
    @Test fun exactDecimals() { assertEquals(listOf("−4", "1"), solved("0.5", "1.5", "−2").roots) }
    @Test fun rejectsZeroAndBadInput() {
        assertEquals(QuadraticResult.AZero, Quadratic.solve("0", "1", "2", false))
        assertEquals(QuadraticResult.Empty, Quadratic.solve("", "1", "2", false))
        assertEquals(QuadraticResult.Empty, Quadratic.solve("nonsense", "1", "2", false))
    }
    @Test fun languageNumbers() {
        assertTrue(solved("0,5", "1,5", "−2", true).steps[0].lines[1].contains("{,}"))
        assertTrue(solved("0.5", "1.5", "-2").steps[0].lines[1].contains("."))
    }
}
