package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReverseGeocoderTest {
    private fun f(vararg p: Pair<String, String>) = ReverseGeocoder.format(mapOf(*p))

    @Test fun streetNumberPostcodeTown() {
        assertEquals(
            StreetAddress("Kirrberger Straße 100", "66421 Homburg"),
            f("road" to "Kirrberger Straße", "house_number" to "100", "postcode" to "66421", "town" to "Homburg", "state" to "Saarland"),
        )
    }

    @Test fun villageInsideATownIsShownInBrackets() {
        assertEquals(StreetAddress("Dorfstraße", "66424 Homburg (Kirrberg)"), f("road" to "Dorfstraße", "village" to "Kirrberg", "town" to "Homburg", "postcode" to "66424"))
    }

    @Test fun pathWithoutNumberAndNoStreet() {
        assertEquals(StreetAddress("Waldweg", "Kirrberg"), f("track" to "Waldweg", "village" to "Kirrberg"))
        assertEquals(StreetAddress("", "Saarpfalz-Kreis"), f("county" to "Saarpfalz-Kreis"))
    }

    @Test fun nothingWithoutAPlace() {
        assertNull(f("road" to "A 6"))
    }
}
