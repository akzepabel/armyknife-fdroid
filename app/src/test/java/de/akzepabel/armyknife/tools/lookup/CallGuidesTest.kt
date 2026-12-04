package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class CallGuidesTest {
    private val guides = File("src/main/assets/lookup/call_guides.tsv").useLines { CallGuides.parse(it) }

    @Test fun emergencyListStartsWithWhereAndEndsOnTheLine() {
        val g = guides.emergency!!
        assertEquals("Notruf 112", g.title)
        assertEquals(6, g.items.size)
        assertEquals("Sag, wo du bist", g.items.first().first)
        assertEquals("Bleib am Telefon", g.items.last().first)
    }

    @Test fun poisonListKeepsItsDetails() {
        val g = guides.poison!!
        assertEquals(7, g.items.size)
        assertEquals("Wer?" to "(Alter und ungefähres Gewicht)", g.items.first())
        assertEquals("", g.items.first { it.first == "Wie viel?" }.second)
    }

    @Test fun mainzNameNamesSaarland() {
        assertEquals(true, guides.mainzName!!.endsWith("sowie für das Saarland"))
    }
}
