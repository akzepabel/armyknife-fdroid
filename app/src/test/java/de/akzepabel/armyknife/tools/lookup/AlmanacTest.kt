package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** The countries' facts and how their sizes are compared. */
class AlmanacTest {
    private fun asset(name: String) = File("src/main/assets/lookup/$name").readLines().asSequence()
    private val almanac by lazy { Almanac.parse(asset("countries.tsv")) }

    private fun area(iso: String, locale: Locale = Locale.ENGLISH) = Almanac.compare(almanac[iso]!!.km2!!, almanac.refs, { it.km2 }, locale)!!
    private fun people(iso: String) = Almanac.compare(almanac[iso]!!.population!!.toDouble(), almanac.refs, { it.population.toDouble() }, Locale.ENGLISH)!!

    @Test fun everyCountryHasARowAndTheReferencesAreThere() {
        val codes = CountryCodeIndex.parse(asset("country_codes.tsv")).all.map { it.iso }
        assertEquals(codes.toSet(), almanac.facts.keys)
        assertEquals(listOf("berlin", "saarland", "bavaria", "germany", "eu"), almanac.refs.map { it.key })
        // all but a few uninhabited places have a capital, inhabitants and an area
        assertTrue(almanac.facts.values.count { it.capitalEn.isEmpty() } < 15)
        assertTrue(almanac.facts.values.all { it.km2 != null || it.iso in setOf("AQ", "BV", "HM") })
    }

    @Test fun factsAreParsed() {
        val jp = almanac["JP"]!!
        assertEquals("Tokyo", jp.capital(Locale.ENGLISH))
        assertEquals("Tokio", jp.capital(Locale.GERMAN))
        assertEquals("Asia/Tokyo", jp.zone)
        assertEquals(listOf("JPY"), jp.currencies)
        assertEquals('L', jp.drive)
        assertEquals('R', almanac["DE"]!!.drive)
        assertEquals("Sucre · La Paz", almanac["BO"]!!.capitalEn)
        assertEquals(listOf("Luxemburgisch", "Französisch", "Deutsch"), almanac["LU"]!!.languagesDe)
        // the Netherlands themselves, not the kingdom with the Caribbean islands
        assertEquals(listOf("EUR"), almanac["NL"]!!.currencies)
    }

    @Test fun areasAgainstTheNearestReference() {
        assertEquals(Comparison(almanac.refs[3], Ratio.About), area("JP"))
        assertEquals(Comparison(almanac.refs[1], Ratio.About), area("LU"))
        assertEquals(Comparison(almanac.refs[0], Ratio.OneIn("1,800")), area("VA"))
        assertEquals(Comparison(almanac.refs[0], Ratio.OneIn("1.800")), area("VA", Locale.GERMAN))
        assertEquals(Comparison(almanac.refs[4], Ratio.Times("4")), area("RU"))
        assertEquals(Comparison(almanac.refs[4], Ratio.Times("2")), area("BR"))
        assertEquals(Comparison(almanac.refs[2], Ratio.Times("0.6")), area("CH"))
        assertEquals(Comparison(almanac.refs[2], Ratio.Times("0,6")), area("CH", Locale.GERMAN))
    }

    @Test fun inhabitantsToo() {
        assertEquals(Comparison(almanac.refs[3], Ratio.Times("1.5")), people("JP"))
        assertEquals(Comparison(almanac.refs[1], Ratio.Part("⅔")), people("LU"))
        assertEquals(Comparison(almanac.refs[2], Ratio.Part("⅔")), people("CH"))
        assertEquals(Comparison(almanac.refs[4], Ratio.Part("½")), people("BR"))
    }

    @Test fun roundedToThreeDigits() {
        assertEquals("124 million", people(123_802_000.0, Locale.ENGLISH) { "$it million" })
        assertEquals("17,1 Mio.", people(17_125_191.0, Locale.GERMAN) { "$it Mio." })
        assertEquals("691,000", people(690_959.0, Locale.ENGLISH) { "$it million" })
        assertEquals("882", people(882.0, Locale.ENGLISH) { "$it million" })
        assertEquals("0.49", people(0.49, Locale.ENGLISH) { "$it million" })
    }

    @Test fun capitalsFindTheirCountry() {
        val fold = { s: String -> s.lowercase() }
        assertEquals(listOf("JP"), almanac.byCapital("Tokio", fold).map { it.iso })
        assertEquals(listOf("BO"), almanac.byCapital("La Paz", fold).map { it.iso })
        assertNotNull(almanac.byCapital("Berlin", fold).singleOrNull { it.iso == "DE" })
    }
}
