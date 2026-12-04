package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OutdoorsTest {
    private val english = File("src/main/assets/lookup/outdoors_en.tsv")
    private val germanAsset = File("src/main/assets/lookup/outdoors_de.tsv")
    private val germanSource = File("../data/lookup/outdoors_de.tsv")
    private val book = OutdoorsBook.parse(english.useLines { it.toList().asSequence().toList() }.asSequence(), germanAsset.useLines { it.toList().asSequence().toList() }.asSequence())

    @Test fun rowsAndFigures() {
        assertEquals(mapOf("knots" to 62, "clouds" to 36, "shelter" to 204, "water" to 117, "fire" to 137),
            book.rows.groupingBy { it.tool }.eachCount())
        val figures = book.rows.filter { it.kind == "fig" }
        assertEquals(64, figures.size)
        figures.forEach { assertTrue(it.figure, File("src/main/assets/lookup/outdoors/${it.figure}.webp").isFile) }
    }

    @Test fun germanCoverageAndAsset() {
        assertEquals(germanSource.readBytes().toList(), germanAsset.readBytes().toList())
        assertTrue(book.rows.filter { it.english.isNotEmpty() }.all { !it.german.isNullOrEmpty() })
        assertEquals("Anhang G", book.rows.first().text(true))
    }

    @Test fun sectionGroups() {
        assertEquals(listOf(3, 8, 5, 4, 5), book.chapters.map { it.pages.size })
        assertEquals(listOf("TERMINOLOGY", "BASIC KNOTS", "VARIOUS CONSTRUCTION LASHINGS"),
            book.chapters.first().pages.map { it.title.english })
        assertEquals("Cirrus clouds", book.chapters[1].pages.first().title.english)
        assertEquals("HOW TO LIGHT A FIRE", book.chapters.last().pages.last().title.english)
        assertEquals("Shelters", book.chapters[2].title.english)
    }

    @Test fun searchOpensOwningPage() {
        assertTrue(book.search("Achterknoten", true).any { it.page.tool == "knots" })
        assertTrue(book.search("Cumulonimbus", false).any { it.page.id == "clouds:4" && it.rowIndex == null })
        val heading = book.search("Metal Match", false).first { it.page.rows.getOrNull(it.rowIndex ?: -1)?.kind == "h3" }
        assertEquals("${heading.page.id}:${heading.rowIndex}", heading.route)
    }

    @Test fun leadTermsAndCaptionsOpenMatchingRows() {
        for ((query, label) in listOf("Halber Schlag" to "Halber Schlag", "Bucht" to "Bucht", "Lager" to "Lager")) {
            val hit = book.search(query, true).first { it.label == label }
            assertEquals("li", hit.page.rows[hit.rowIndex!!].kind)
            assertEquals("${hit.page.id}:${hit.rowIndex}", hit.route)
        }
        val bight = book.search("Bight", false).first { it.label == "Bight" }
        assertEquals("li", bight.page.rows[bight.rowIndex!!].kind)
        val prusik = book.search("Prusikknoten", true).first { it.label == "Prusikknoten" }
        assertEquals("li", prusik.page.rows[prusik.rowIndex!!].kind)
        val palstek = book.search("Palstek", true).first { it.rowIndex != null && it.page.rows[it.rowIndex].kind == "cap" }
        assertTrue(palstek.page.rows[palstek.rowIndex!!].text(true).contains("Palstek"))
        assertTrue(book.search("Bowline and bowline finished", false).none {
            it.rowIndex != null && it.page.rows[it.rowIndex].kind == "li"
        })
    }
}
