package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnicodeTest {
    private val index by lazy {
        UnicodeIndex.parse(
            File("src/main/assets/lookup/unicode.tsv").readLines().asSequence(),
            File("src/main/assets/lookup/unicode_blocks.tsv").readLines().asSequence(),
        )
    }

    @Test
    fun namesAndRuns() {
        assertEquals("EURO SIGN", index[0x20AC]?.name)
        assertEquals("Euro", index[0x20AC]?.deName)
        assertEquals("&euro;", index[0x20AC]?.entity)
        assertEquals("LINE FEED", index[0x0A]?.name)
        assertEquals("NBSP", index[0xA0]?.abbr)
        assertEquals("CJK UNIFIED IDEOGRAPH-4E00", index[0x4E00]?.name)
        assertEquals("HANGUL SYLLABLE GA", index[0xAC00]?.name)
        assertEquals("HANGUL SYLLABLE HIH", index[0xD7A3]?.name)
        assertEquals("KHITAN SMALL SCRIPT CHARACTER-18B00", index[0x18B00]?.name)
        assertNull(index[0xE000])
        assertEquals("Co", index.describe(0xE000).category)
        assertEquals("Basic Latin", index.block(0x41)?.name)
        assertTrue(index.size > 159_000)
    }

    @Test
    fun germanNamesFromWikipedia() {
        // German Wikipedia's names say how German uses the quotes; CLDR's called “ "öffnend"
        assertEquals("doppeltes linkes Anführungszeichen (dt.: schließend; engl.: öffnend)", index[0x201C]?.shortName(true))
        assertEquals("einfaches nach rechts zeigendes spitzes Anführungszeichen", index[0x203A]?.shortName(true))
        // where Wikipedia has none, CLDR's stays; English stays CLDR's
        assertEquals("ungleich", index[0x2260]?.shortName(true))
        assertEquals("euro", index[0x20AC]?.shortName(false))
        // both names are found
        assertTrue(index.search("Anführungszeichen unten").take(3).any { it.cp == 0x201E })
        assertTrue(index.search("Malkreuz").any { it.cp == 0xD7 })
        // a name Wikipedia lost to "?" is left out
        assertEquals("", index[0x2713]?.deWiki?.let { if ('?' in it) it else "" })
    }

    @Test
    fun notations() {
        assertEquals(0x20AC, Uni.notation("U+20AC"))
        assertEquals(0x1F600, Uni.notation("u+1f600"))
        assertEquals(0x20AC, Uni.notation("&#8364;"))
        assertEquals(0x20AC, Uni.notation("&#x20ac;"))
        assertEquals(0x20AC, Uni.notation("\\u20AC"))
        assertEquals(0x20AC, Uni.notation("20AC"))
        assertNull(Uni.notation("face"))
        assertEquals("E2 82 AC", Uni.utf8(0x20AC))
        assertEquals("D83D DE00", Uni.utf16(0x1F600))
        assertEquals("\\uD83D\\uDE00", Uni.escape(0x1F600))
    }

    @Test
    fun search() {
        assertEquals(0x20AC, index.search("&euro;").first().cp)
        assertEquals(0xC4, index.search("&Auml;").first().cp)
        assertEquals(0xE4, index.search("&auml;").first().cp)
        assertEquals(listOf(0x2192, 0x2190), index.search("→←").map { it.cp })
        assertEquals(0x1F600, index.search("😀").single().cp)
        assertEquals(0xDF, index.search("ß").single().cp)
        assertEquals(0x20AC, index.search("euro").first().cp)
        assertTrue(0x2192 in index.search("arrow right").take(5).map { it.cp })
        assertTrue(0x2192 in index.search("Pfeil rechts").take(5).map { it.cp })
        assertEquals(0x2192, index.exact("nach rechts weisender Pfeil")?.cp)
        // a word no name has: its letters
        assertEquals(6, index.search("Привет").size)
    }

    @Test
    fun typoSearchOnFullIndex() {
        index.warm()
        val start = System.nanoTime()
        assertTrue(0x20AC in index.search("euroo", 20).map { it.cp })
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        println("Unicode typo search on full index: ${elapsedMs} ms")
    }
}
