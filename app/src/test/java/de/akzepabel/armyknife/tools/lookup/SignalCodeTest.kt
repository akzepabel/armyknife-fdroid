package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalCodeTest {
    private val book = SignalCodeBook.parse(File("src/main/assets/lookup/signal_code.tsv").readText())

    private fun first(group: String) = book.decode(group).first()

    @Test fun shippedBookHoldsGeneralAndMedicalGroups() {
        assertTrue(book.size > 1800)
        assertEquals("I am in distress and require immediate assistance.", first("NC").entry.text)
        assertEquals("I request urgent medical advice.", first("maa").entry.text)
        assertTrue(first("AE 1").entry.text.startsWith("I (or crew of vessel indicated) wish to abandon"))
    }

    @Test fun procedureAndGeneralMeaningsBothShow() {
        assertEquals(listOf("procedure", "general"), book.decode("AA").map { it.entry.kind })
    }

    @Test fun complementTablesPickTheRow() {
        val cd = first("CD5")
        assertEquals("CD", cd.entry.code)
        assertEquals("5" to "Medical assistance", cd.complement)
        assertEquals("3" to "Slight 0.5-1.2 m 1 2/3-4 ft", first("WY3").complement)
        assertEquals("3" to "Slight 0.5-1.2 m 1 2/3-4 ft", first("XB3").complement) // "as in the table above"
        assertEquals("UV4", first("UV41").entry.code)
        assertEquals("1" to "By exercising or practicing with weapons.", first("UV41").complement)
        assertEquals("31" to "Knee", first("MBF31").complement)
    }

    @Test fun singleLetterComplementsCheckTheNumeralCount() {
        assertTrue(first("A045").entry.text.contains("AZIMUTH"))
        assertEquals("045" to "", first("A045").complement)
        assertEquals("3" to "Morse signaling lamp", first("K3").complement)
        assertEquals(listOf("Z"), book.decode("Z1").map { it.entry.code })
        assertTrue(first("Z1").entry.text.contains("shore visual stations"))
        assertTrue(first("Z1200").entry.text.contains("GMT"))
        assertTrue(book.decode("A04").isEmpty())
        assertEquals(setOf(2, 4, 6), SignalCodeBook.numerals("D with two, four, or six numerals: DATE."))
    }

    @Test fun searchFindsEveryWord() {
        val hits = book.search("pilot board")
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { "pilot" in it.text.lowercase() && "board" in it.text.lowercase() })
    }

    @Test fun substitutesFollowPub102Examples() {
        assertEquals(listOf("V", "S1"), Substitutes.apply(listOf("V", "V")))
        assertEquals(listOf("1", "S1", "0", "S3"), Substitutes.apply("1100".map(Char::toString)))
        assertEquals(listOf("L", "2", "3", "S2", "0"), Substitutes.apply("L2330".map(Char::toString)))
        assertEquals("L2330".map(Char::toString), Substitutes.resolve(listOf("L", "2", "3", "S2", "0")))
        assertNull(Substitutes.resolve(listOf("S1")))
        // each substitute once per group: the third A needs a second set
        assertEquals(listOf("A", "S1", "B", "A"), Substitutes.apply("AABA".map(Char::toString)))
    }
}
