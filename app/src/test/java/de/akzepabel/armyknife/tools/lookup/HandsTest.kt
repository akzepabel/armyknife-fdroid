package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandsTest {
    @Test fun germanSignsSegmentSchAndUmlauts() {
        assertEquals(listOf("SCH", "Ö", "N", " ", "ß"), Hands.tokens("Schön ß", dgs = true))
        assertEquals(listOf("S", "C", "H", "ö", "N"), Hands.tokens("Schön", dgs = false))
        assertEquals(listOf("Ä", "ß", "Ü"), Hands.tokens("äẞü", dgs = true))
        assertEquals(null, Hands.drawableName("Ö", dgs = false))
        assertEquals("hand_dgs_sch", Hands.drawableName("SCH", dgs = true))
    }

    @Test fun sourceManifestAndPicturesCoverEverySign() {
        val rows = Hands.parseSources(File("../data/lookup/hands_sources.tsv").readLines().asSequence())
        assertEquals(57, rows.size)
        assertEquals(57, rows.toSet().size)
        assertEquals(Hands.dgsLetters.toSet(), rows.filter { it.first == "DGS" }.map { it.second }.toSet())
        assertEquals(Hands.aslLetters.toSet(), rows.filter { it.first == "ASL" }.map { it.second }.toSet())
        rows.forEach { (alphabet, letter) ->
            val filename = Hands.drawableName(letter, alphabet == "DGS") + ".webp"
            assertTrue(filename, File("src/main/res/drawable-nodpi/$filename").isFile)
        }
    }
}
