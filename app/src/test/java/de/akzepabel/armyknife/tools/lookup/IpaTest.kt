package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IpaTest {
    @Test fun names() {
        assertEquals("Voiceless postalveolar fricative", Ipa.sign("ʃ")!!.en)
        assertEquals("Stimmloser postalveolarer Frikativ", Ipa.sign("ʃ")!!.de)
        assertEquals("Mid central vowel", Ipa.sign("ə")!!.name(false))
        assertEquals("Near-close near-front unrounded vowel", Ipa.sign("ɪ")!!.en)
        assertEquals("Voiced alveolar tap", Ipa.sign("ɾ")!!.en)
        assertEquals("Voiceless alveolar lateral fricative", Ipa.sign("ɬ")!!.en)
        assertEquals("Aspirated", Ipa.sign("ʰ")!!.en)
        assertEquals("postalv.", Ipa.sign("ʃ")!!.tag(false))
    }

    @Test fun everyKeyNamed() {
        // every letter a key types or offers, and every mark, has a name in both languages
        val typed = (Ipa.letterRows(false) + Ipa.letterRows(true)).flatten() + Ipa.variants.values.flatten() + Ipa.markRows.flatten() +
            Ipa.letterBottom.first + Ipa.letterBottom.second.filter { it != "/" }
        typed.forEach { s ->
            val sign = Ipa.sign(s)
            assertNotNull("no sign for $s", sign)
            assertTrue(s, sign!!.en.isNotBlank() && sign.de.isNotBlank())
        }
        // and every chart letter is on the keyboard somewhere
        val keys = (Ipa.letterRows(false).flatten() + Ipa.variants.values.flatten()).toSet()
        (Ipa.consonants.values.flatten() + Ipa.vowels.map { it.sign }).forEach { assertTrue("${it.symbol} not on a key", it.symbol in keys) }
    }

    @Test fun layouts() {
        assertEquals("qwertyuiop", Ipa.letterRows(false)[0].joinToString(""))
        assertEquals("qwertzuiop", Ipa.letterRows(true)[0].joinToString(""))
        assertEquals("yxcvbnm", Ipa.letterRows(true)[2].joinToString(""))
        assertEquals("ə", Ipa.letterRows(true)[1].last())
        assertEquals(10, Ipa.letterRows(false)[1].size)
    }

    @Test fun chart() {
        val symbols = Ipa.consonants.values.flatten().map { it.symbol } + Ipa.vowels.map { it.sign.symbol }
        assertEquals(symbols.size, symbols.toSet().size)
        assertEquals(28, Ipa.vowels.size)
        assertTrue(Ipa.sign("̃")!!.combining)
        assertEquals("◌̃", Ipa.sign("̃")!!.shown)
    }

    @Test fun deleteAndCodes() {
        assertDeleted("fə", 2, "fəˈ", TextRange(3))
        assertDeleted("a", 1, "a\u0303", TextRange(2))
        assertDeleted("", 0, "", TextRange(0))
        assertEquals("U+0283", Ipa.codeOf("ʃ"))
        assertEquals("U+0074 U+0361 U+0283", Ipa.codeOf("t͡ʃ"))
    }

    private fun assertTyped(text: String, cursor: Int, before: String, selection: TextRange) {
        val field = TextFieldState(before, selection)
        Ipa.type(field, "ʃ")
        assertEquals(text, field.text.toString())
        assertEquals(TextRange(cursor), field.selection)
    }

    private fun assertDeleted(text: String, cursor: Int, before: String, selection: TextRange) {
        val field = TextFieldState(before, selection)
        Ipa.delete(field)
        assertEquals(text, field.text.toString())
        assertEquals(TextRange(cursor), field.selection)
    }

    @Test fun editsAtTheCursor() {
        // typing: in the middle, at either end, over a selection, one dragged backwards too
        assertTyped("fʃa", 2, "fa", TextRange(1))
        assertTyped("ʃfa", 1, "fa", TextRange(0))
        assertTyped("faʃ", 3, "fa", TextRange(2))
        assertTyped("fʃi", 2, "fai", TextRange(1, 2))
        assertTyped("fʃi", 2, "fai", TextRange(2, 1))
        // deleting: before the cursor, nothing at the start, the selection whole
        assertDeleted("fi", 1, "fai", TextRange(2))
        assertDeleted("fa", 0, "fa", TextRange(0))
        assertDeleted("i", 0, "fai", TextRange(0, 2))
        assertDeleted("i", 0, "fai", TextRange(2, 0))
    }

    @Test fun everyLetterHasItsRecording() {
        assertTrue(Ipa.sign("ʃ")!!.symbol in Ipa.sounded)
        assertEquals("ipa/0283.webm", Ipa.soundAsset("ʃ"))
        for (s in Ipa.sounded) assertTrue(s, File("src/main/assets/" + Ipa.soundAsset(s)).isFile)
    }

    @Test fun search() {
        assertEquals("ʃ", Ipa.search("ʃ", false).single().symbol)
        assertEquals("ə", Ipa.search("Schwa", true).single().symbol)
        assertTrue(Ipa.search("postalveolar fricative", false).map { it.symbol }.containsAll(listOf("ʃ", "ʒ")))
        assertTrue(Ipa.search("postalveolarer Frikativ", true).any { it.symbol == "ʃ" })
        assertTrue(Ipa.search("ab", false).isEmpty())
    }
}
