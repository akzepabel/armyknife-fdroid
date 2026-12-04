package de.akzepabel.armyknife.home

import de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator
import de.akzepabel.armyknife.tools.converter.convert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeSearchTest {
    @Test fun coloursFromCodeHexRgbAndNames() {
        val path = listOf(java.io.File("src/main/assets/lookup/colours.tsv"), java.io.File("app/src/main/assets/lookup/colours.tsv")).first { it.exists() }
        val names = path.bufferedReader().useLines(de.akzepabel.armyknife.tools.colour.ColourNames::parse)
        for (query in listOf("RAL 3020", "ral3020", "#bb1e10", "rgb(187,30,16)")) {
            assertEquals("#BB1E10", HomeSearch.colour(query, names)?.hex)
        }
        assertEquals("#383E42", HomeSearch.colour("RAL 7016", names)?.hex)
        assertNull(HomeSearch.colour("rgb(300,30,16)", names))
        // Everyday words answer as colours only once nothing else has, so they aren't "unmistakable".
        for (query in listOf("Orange", "tan", "Verkehrsrot")) assertNull(HomeSearch.colour(query, names))
        assertEquals("#BB1E10", names.named("Verkehrsrot")?.rgb?.hex)
        assertEquals("#BB1E10", names.named("Traffic red")?.rgb?.hex)
    }

    private fun sum(q: String, comma: Boolean = false) = HomeSearch.sum(q, comma)
    private fun conv(q: String, comma: Boolean = false) = HomeSearch.conversion(q, comma)

    @Test fun sumsBecomeCalculatorText() {
        assertEquals("12×3.5", sum("12 * 3.5"))
        assertEquals("12×3.5", sum("12x3.5"))
        assertEquals("12×3.5", sum("12 × 3,5", comma = true))
        assertEquals("1000+5", sum("1,000 + 5"))
        assertEquals("(2+3)÷4", sum("(2+3)/4"))
        assertEquals("200−15%", sum("200 - 15%"))
        assertEquals(42.0, ExpressionEvaluator.evaluate(sum("12*3.5")!!), 1e-12)
    }

    @Test fun numbersAloneAreNoSums() {
        assertNull(sum("+43"))
        assertNull(sum("-5"))
        assertNull(sum("112"))
        assertNull(sum("089 19240"))
        assertNull(sum("HSK"))
        assertNull(sum("5 ft"))
    }

    @Test fun conversionWithATarget() {
        val c = conv("5 ft in cm")!!
        assertEquals("ft", c.from.id)
        assertEquals(listOf("cm", "m"), c.targets.map { it.id })
        assertEquals(152.4, convert(c.value, c.from, c.targets[0]), 1e-9)
        assertEquals(listOf("c"), conv("350 °F to °C")!!.targets.map { it.id })
        assertEquals(listOf("m", "cm"), conv("5 ft in m")!!.targets.map { it.id })
        assertEquals(listOf("kg"), conv("180 lbs nach kg")!!.targets.map { it.id })
    }

    @Test fun footballPitchesAndSaarland() {
        val c = conv("3 fußballfelder in m2")!!
        assertEquals("pitch", c.from.id)
        assertEquals("m2", c.targets.first().id)
        assertEquals("km2", conv("2 saarland")!!.targets.first().id)
    }

    @Test fun conversionWithoutATargetOffersTheCommonOnes() {
        assertEquals(listOf("cm", "m"), conv("5 ft")!!.targets.map { it.id })
        assertEquals(listOf("kg"), conv("180 lb")!!.targets.map { it.id })
        assertEquals(listOf("c"), conv("350 °F")!!.targets.map { it.id })
        assertEquals(listOf("f"), conv("20 c")!!.targets.map { it.id })
        assertEquals(listOf("mi"), conv("10 km")!!.targets.map { it.id })
        assertEquals(1.5, conv("1,5 kg", comma = true)!!.value, 0.0)
    }

    @Test fun aTargetStillBeingTypedShowsTheConversionSoFar() {
        assertEquals(listOf("cm", "m"), conv("5 ft in")!!.targets.map { it.id })
        assertEquals(listOf("cm", "m"), conv("5 ft nach k")!!.targets.map { it.id })
        assertEquals("in", conv("5 in")!!.from.id)
    }

    @Test fun everydayUnitsWinOverPrintersAndHistoricOnes() {
        // "pt" is the US pint before the printers' point, "c" Celsius before the cicero
        assertEquals("pt", conv("2 pt in l")!!.from.id)
        assertEquals("c", conv("20 c")!!.from.id)
    }

    @Test fun unitNamesFromBothLanguages() {
        val names = { u: de.akzepabel.armyknife.tools.converter.MeasureUnit -> if (u.id == "in") listOf("inch", "zoll") else emptyList() }
        assertEquals("in", HomeSearch.conversion("3 zoll in cm", true, names)!!.from.id)
    }

    @Test fun notConversions() {
        assertNull(conv("112"))
        assertNull(conv("Tokyo"))
        assertNull(conv("3 apples"))
    }

    private val codes = setOf("EUR", "USD", "GBP", "CHF", "JPY", "PLN")
    private fun cur(q: String, comma: Boolean = false, home: String = "EUR") = HomeSearch.currency(q, comma, codes, home)

    @Test fun currencies() {
        assertEquals(TypedCurrency(100.0, "USD", listOf("EUR", "GBP", "CHF")), cur("100 USD"))
        assertEquals(TypedCurrency(100.0, "USD", listOf("GBP", "EUR", "CHF")), cur("100 usd in gbp"))
        assertEquals(TypedCurrency(50.0, "EUR", listOf("CHF", "USD", "GBP")), cur("€ 50 nach Fr."))
        assertEquals(TypedCurrency(12.5, "GBP", listOf("EUR", "USD", "CHF")), cur("12,5 £", comma = true))
        assertEquals("USD", cur("100$")!!.from)
        assertEquals("EUR", cur("20 euro")!!.from)
        // a target still being typed
        assertEquals(listOf("EUR", "GBP", "CHF"), cur("100 USD in E")!!.targets)
        // at home in the US, euros come first
        assertEquals(listOf("EUR", "GBP", "CHF"), cur("100 USD", home = "USD")!!.targets)
    }

    @Test fun notCurrencies() {
        assertNull(cur("100"))
        assertNull(cur("5 ft"))
        assertNull(cur("100 XYZ"))
        assertNull(cur("100 USD in xyz"))
        assertNull(cur("HSK"))
    }

    @Test fun wordStarts() {
        assert(matchesWord("Core temperatures", "temp"))
        assert(matchesWord("Tip & split", "split"))
        assert(matchesWord("Kühlschrank", "kuhl"))
        assert(matchesWord("Stopwatch", "watch"))
    }

    @Test fun tolerantNamesAndRanking() {
        assertEquals(2, SearchMatch.rank("Währung", "waehrung"))
        assertEquals(1, SearchMatch.rank("Währungen", "währung"))
        assertEquals(2, SearchMatch.rank("Farbe", "farben"))
        assertEquals(4, SearchMatch.rank("Converter", "convertr"))
        assertEquals(2, SearchMatch.rank("Paper sizes", "paper-sizes"))
        assertEquals(0, SearchMatch.rank("Converter", "converter"))
        assert(SearchMatch.rank("Converter", "converter") < SearchMatch.rank("Converter", "convertr"))
    }

    @Test fun shortTokensDoNotFuzzyMatch() {
        assertEquals(SearchMatch.MISS, SearchMatch.rank("Coin", "con"))
        assertEquals(SearchMatch.MISS, SearchMatch.rank("Welt", "wer"))
    }
}
