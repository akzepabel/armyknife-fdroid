package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chapter 4 and the appendix of Pub. 102 are in the code book, and the appendix's groups decode. */
class CodeBookChapter4Test {
    private val book = SignalCodeBook.parse(File("src/main/assets/lookup/signal_code.tsv").readText())
    private fun kind(k: String) = book.entries.filter { it.kind == k }

    @Test fun distressSignalsAreAllThere() {
        assertEquals((1..14).map(Int::toString), kind("distress").map { it.code }.filter { it.isNotEmpty() && it.all(Char::isDigit) })
        assertTrue(kind("distress").first { it.code == "5" }.text.contains("MAYDAY"))
    }

    @Test fun spellingTableHasLettersAndFigures() {
        val codes = kind("spelling").map { it.code }
        assertTrue(('A'..'Z').all { it.toString() in codes } && ('0'..'9').all { it.toString() in codes })
        assertEquals("NOVENINE · NO-VAY-NINER", kind("spelling").first { it.code == "9" }.text)
    }

    @Test fun radioHasTheSafetyWordsAndTable3() {
        val codes = kind("radio").map { it.code }
        assertTrue("MAYDAY (Distress)" in codes && "SECURITE (Safety)" in codes && "HW" in codes && "CB6" in codes)
    }

    @Test fun appendixGroupsDecode() {
        assertTrue(book.decode("SNG").any { it.entry.kind == "appendix" && "Russian borders" in it.entry.text })
        assertTrue(book.decode("UY12").any { it.entry.kind == "appendix" })
        // prose and headings in the appendix aren't groups
        assertTrue(book.decode("").isEmpty())
    }
}
