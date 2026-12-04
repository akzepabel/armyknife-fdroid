package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The IPA file covers the app's letters; spot checks against the articles' tables. */
class AlphabetIpaTest {
    private val ipa = AlphabetIpa.parse(File("src/main/assets/lookup/alphabet_ipa.tsv").readText())

    @Test fun everyLetterOfTheSimpleAlphabetsHasSounds() {
        for (a in listOf(Alphabet.GREEK, Alphabet.UKRAINIAN, Alphabet.BELARUSIAN, Alphabet.BULGARIAN, Alphabet.SERBIAN, Alphabet.MACEDONIAN, Alphabet.HEBREW, Alphabet.ARABIC)) {
            val missing = a.letters.filter { it !in ipa[a].orEmpty() }
            assertTrue("$a lacks $missing", missing.isEmpty())
        }
    }

    @Test fun spotChecks() {
        assertEquals("ɣ, ʝ, ŋ, ɲ", ipa[Alphabet.GREEK]!!["γ"])
        assertEquals("t̪ʰ", ipa[Alphabet.ANCIENT_GREEK]!!["θ"])
        assertEquals("ʐ", ipa[Alphabet.RUSSIAN]!!["ж"])
        assertEquals("χ", ipa[Alphabet.HEBREW]!!["ח"])
        assertEquals("h", ipa[Alphabet.ARABIC]!!["ه"])
        assertEquals("ɕi", ipa[Alphabet.KATAKANA]!!["シ"])
        assertEquals("/a/, /aː/", AlphabetIpa.shown("a, aː").replace("\u2060", ""))
    }

    @Test fun brailleHasNone() {
        assertEquals(null, AlphabetIpa.page(Alphabet.BRAILLE_DE))
        assertTrue(ipa[Alphabet.BRAILLE_DE].isNullOrEmpty())
    }
}
