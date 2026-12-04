package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Test

/** Russian in each system, checked against Wikipedia's "Romanization of Russian" table (revision 1357944195). */
class RomanizationTest {
    private fun ru(text: String, system: Romanization) = Alphabet.RUSSIAN.toLatin(text, german = false, system = system)

    @Test fun eachSystem() {
        assertEquals("Chruschtschow", ru("Хрущёв", Romanization.DUDEN))
        assertEquals("Khrushchyov", ru("Хрущёв", Romanization.BGN))
        assertEquals("Hruŝëv", ru("Хрущёв", Romanization.ISO9))
        assertEquals("Khrushchev", ru("Хрущёв", Romanization.ICAO))
        assertEquals("Moskwa", ru("Москва", Romanization.DUDEN))
        assertEquals("Moskva", ru("Москва", Romanization.ICAO))
    }

    @Test fun passportLetters() {
        assertEquals("Eltsin", ru("Ельцин", Romanization.ICAO))
        assertEquals("Iurii", ru("Юрий", Romanization.ICAO))
        assertEquals("obieiavlenie", ru("объявление", Romanization.ICAO))
        assertEquals("Ûrij", ru("Юрий", Romanization.ISO9))
        assertEquals("obʺâvlenie", ru("объявление", Romanization.ISO9))
    }

    @Test fun defaultsFollowTheAppLanguage() {
        assertEquals("Jelzin", Alphabet.RUSSIAN.toLatin("Ельцин", german = true))
        assertEquals("Yeltsin", Alphabet.RUSSIAN.toLatin("Ельцин", german = false))
        assertEquals(Romanization.DUDEN, Alphabet.RUSSIAN.defaultSystem(true))
        assertEquals(null, Alphabet.GREEK.defaultSystem(true))
    }

    @Test fun backFromEachSystem() {
        assertEquals("Хрущёв", Alphabet.RUSSIAN.fromLatin("Hruŝëv", german = false, system = Romanization.ISO9))
        assertEquals("Москва", Alphabet.RUSSIAN.fromLatin("Moskva", german = false, system = Romanization.ICAO))
        assertEquals("Москва", Alphabet.RUSSIAN.fromLatin("Moskwa", german = true, system = Romanization.DUDEN))
    }

    @Test fun tilesFollowTheSystem() {
        assertEquals("ŝ", Alphabet.RUSSIAN.latinOf("щ", german = true, system = Romanization.ISO9))
        assertEquals("schtsch", Alphabet.RUSSIAN.latinOf("щ", german = true, system = Romanization.DUDEN))
        assertEquals("ia", Alphabet.RUSSIAN.latinOf("я", german = false, system = Romanization.ICAO))
    }
}
