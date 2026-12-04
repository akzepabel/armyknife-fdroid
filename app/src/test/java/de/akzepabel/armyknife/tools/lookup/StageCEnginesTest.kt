package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.CalcOutcome
import de.akzepabel.armyknife.tools.lookup.school.ChemistryElements
import de.akzepabel.armyknife.tools.lookup.school.SchoolEngines
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class StageCEnginesTest {
    @Before fun loadElements() {
        ChemistryElements.index = ElementIndex.parse(File("src/main/assets/lookup/elements.tsv").useLines { it.toList().asSequence() })
    }
    private fun solve(id: String, german: Boolean = false, vararg values: Pair<String, String>) =
        SchoolEngines.byId.getValue(id).solve(values.toMap(), german)
    private fun done(id: String, german: Boolean = false, vararg values: Pair<String, String>) =
        solve(id, german, *values) as CalcOutcome.Done
    private fun vector(vararg values: String) = listOf("a1", "a2", "a3", "b1", "b2", "b3").zip(values).toMap().toList().toTypedArray()

    @Test fun dotHandCases() {
        val example = done("dot", false, *vector("3", "−2", "", "−1", "−5", ""))
        assertEquals("Dot product", example.headline)
        assertEquals("\\vec a \\circ \\vec b = 7", example.results[0])
        assertEquals("\\varphi ≈ 67.6^\\circ", example.results[1])
        assertTrue(example.steps[0].lines[0].contains("3\\cdot(−1) + (−2)\\cdot(−5)"))
        assertTrue(example.steps[1].lines[0].contains("\\sqrt{13}"))
        assertTrue(example.steps[1].lines[1].contains("\\sqrt{26}"))
        assertTrue(example.steps[2].lines[0].contains("\\frac{7}{\\sqrt{13}\\cdot\\sqrt{26}}"))
        val german = done("dot", true, *vector("3", "−2", "", "−1", "−5", ""))
        assertEquals("\\varphi ≈ 67{,}6^\\circ", german.results[1])
        for (v in listOf(vector("1", "0", "0", "0", "1", "0"), vector("1", "2", "2", "2", "1", "−2"))) {
            val orthogonal = done("dot", false, *v)
            assertEquals("\\vec a \\circ \\vec b = 0", orthogonal.results[0])
            assertEquals("\\varphi = 90^\\circ", orthogonal.results[1])
            assertTrue(orthogonal.steps[2].lines.contains("\\text{orthogonal}"))
        }
        assertEquals("\\varphi = 0^\\circ", done("dot", false, *vector("1", "1", "", "2", "2", "")).results[1])
        assertEquals("\\vec a \\circ \\vec b = 3{,}5", done("dot", true, *vector("0,5", "1,5", "", "1", "2", "")).results[0])
    }

    @Test fun dotErrors() {
        assertEquals(CalcOutcome.Empty, solve("dot", false, *vector("", "1", "", "2", "1", "")))
        assertEquals(CalcOutcome.Invalid(setOf("b3"), null), solve("dot", false, *vector("1", "2", "3", "4", "5", "")))
        assertEquals(CalcOutcome.Invalid(setOf("a3"), null), solve("dot", false, *vector("1", "2", "", "4", "5", "6")))
        assertEquals(CalcOutcome.Invalid(setOf("a1", "a2"), "Zero vector: no angle"), solve("dot", false, *vector("0", "0", "", "1", "2", "")))
        assertEquals(CalcOutcome.Invalid(setOf("b1", "b2"), "Nullvektor: kein Winkel"), solve("dot", true, *vector("1", "2", "", "0", "0", "")))
    }

    @Test fun balancingHandCases() {
        val cases = listOf(
            "H2+O2->H2O" to listOf("2", "1", "2"),
            "Fe+O2→Fe2O3" to listOf("4", "3", "2"),
            "C3H8+O2→CO2+H2O" to listOf("1", "5", "3", "4"),
            "KMnO4+HCl→KCl+MnCl2+H2O+Cl2" to listOf("2", "16", "2", "2", "8", "5"),
            "Ca(OH)2+HCl→CaCl2+H2O" to listOf("1", "2", "1", "2"),
            "CuSO4·5H2O→CuSO4+H2O" to listOf("1", "1", "5"),
            "Na+Cl2→NaCl2" to listOf("1", "1", "1"),
        )
        for ((reaction, expected) in cases) {
            val result = done("balance", false, "reaction" to reaction)
            assertEquals(reaction, "Balanced", result.headline)
            val terms = result.results.single().split(" \\longrightarrow ").flatMap { it.split(" + ") }
            assertEquals(reaction, expected, terms.map { it.substringBefore("\\,").toIntOrNull()?.toString() ?: "1" })
            assertTrue(reaction, result.steps[0].lines.all { it.contains(" = ") })
            assertEquals(result.results, result.steps[1].lines)
        }
        val example = done("balance", true, "reaction" to "H2 + O2 -> H2O")
        assertEquals("2\\,\\mathrm{H_{2}} + \\mathrm{O_{2}} \\longrightarrow 2\\,\\mathrm{H_{2}O}", example.results[0])
        assertTrue(example.steps[0].lines.any { it.startsWith("\\mathrm{H}:\\ ") && it.contains("2\\cdot2 = 4 = 2\\cdot2") })
        assertEquals(example.results, done("balance", true, "reaction" to "8H2+O2=H2O").results)
        assertEquals(done("balance", false, "reaction" to "CuSO4·5H2O→CuSO4+H2O").results,
            done("balance", false, "reaction" to "CuSO4*5H2O⟶CuSO4+H2O").results)
    }

    @Test fun balancingErrors() {
        assertEquals(CalcOutcome.Empty, solve("balance", false, "reaction" to ""))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Cannot be balanced uniquely"), solve("balance", false, "reaction" to "H2+O2→H2O2+H2O"))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Cannot be balanced uniquely"), solve("balance", false, "reaction" to "H2→O2"))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Unknown element: Xy"), solve("balance", false, "reaction" to "Xy+O2->XyO"))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Unbekanntes Element: Xy"), solve("balance", true, "reaction" to "Xy+O2->XyO"))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Ions are not supported"), solve("balance", false, "reaction" to "H+ + OH- -> H2O"))
        assertEquals(CalcOutcome.Invalid(setOf("reaction"), "Ionen werden nicht unterstützt"), solve("balance", true, "reaction" to "H+ + OH- -> H2O"))
    }

    @Test fun molarHandCasesAndErrors() {
        val cases = listOf("H2SO4" to "98.08", "Ca(OH)2" to "74.09", "CuSO4·5H2O" to "249.69", "C6H12O6" to "180.16", "NaCl" to "58.44")
        for ((formula, expected) in cases) {
            val result = done("molar", false, "formula" to formula, "m" to "")
            assertEquals(formula, "Molar mass", result.headline)
            assertTrue(formula, result.results[0].contains("= $expected\\ \\mathrm{g/mol}"))
        }
        val acid = done("molar", true, "formula" to "H2SO4", "m" to "")
        assertTrue(acid.steps[0].lines[0].contains("2\\cdot1{,}008 + 32{,}07 + 4\\cdot15{,}999"))
        val salt = done("molar", false, "formula" to "NaCl", "m" to "58.44")
        assertEquals("n ≈ 1.000\\ \\mathrm{mol}", salt.results[1])
        assertTrue(salt.steps[1].lines[0].contains("\\frac{58.44\\ \\mathrm{g}}{58.44\\ \\mathrm{g/mol}}"))
        assertEquals(CalcOutcome.Empty, solve("molar", false, "formula" to "", "m" to ""))
        assertEquals(CalcOutcome.Empty, solve("molar", false, "formula" to "NaCl", "m" to "x"))
        assertEquals(CalcOutcome.Invalid(setOf("formula"), "Unknown element: Xy"), solve("molar", false, "formula" to "Xy", "m" to ""))
        assertEquals(CalcOutcome.Invalid(setOf("formula"), "Ions are not supported"), solve("molar", false, "formula" to "Na+", "m" to ""))
    }
}
