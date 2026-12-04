package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.converter.Units
import de.akzepabel.armyknife.tools.converter.convert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTest {
    private fun mm(v: Double, to: String) = convert(v, Units.Length.unit("mm")!!, Units.Length.unit(to)!!)

    @Test fun sizesByName() {
        assertEquals(210.0 to 297.0, paperSearch("a4").single().let { it.width to it.height })
        assertEquals("Letter", paperSearch("Letter").single().name)
        assertEquals("10 × 15", paperSearch("10x15").single().name)
        assertEquals("Executive", paperSearch("executive").single().name)
        assertTrue(paperSearch("A11").isEmpty())
        // every A size is the next one folded in half
        val a = PaperGroups.first().sizes
        a.zipWithNext().forEach { (big, small) -> assertEquals(big.width, small.height, 1.0) }
    }

    @Test fun printersUnits() {
        val a4 = paperSearch("A4").single()
        assertEquals(595, Math.round(mm(a4.width, "dtppt")).toInt())
        assertEquals(842, Math.round(mm(a4.height, "dtppt")).toInt())
        assertEquals(2480, Math.round(mm(a4.width, "px300")).toInt())
        assertEquals(3508, Math.round(mm(a4.height, "px300")).toInt())
        assertEquals(794, Math.round(mm(a4.width, "px")).toInt())
        assertEquals(49.6, mm(a4.width, "pica"), 0.05)
        assertEquals(8.5 * 72, mm(paperSearch("Letter").single().width, "dtppt"), 0.01)
        assertEquals(12.0, convert(1.0, Units.Length.unit("cicero")!!, Units.Length.unit("didot")!!), 1e-9)
    }

    @Test fun picksPerGroupRoundTrip() {
        val s = PaperState(group = 2).pick(3)
        assertEquals("Executive", s.size.name)
        assertEquals("A4", s.copy(group = 0).size.name)
        assertEquals(s.picks, PaperState.decode(PaperState.encode(s.picks)))
        // a stored pick past a group's end (a size since removed) falls back to the default
        assertEquals("A4", PaperState(picks = mapOf(0 to 99)).size.name)
    }

    @Test fun findsTheGroupOfASize() {
        val dl = paperSearch("DL").single()
        val s = PaperState().showing(dl)
        assertEquals(dl, s.size)
        assertEquals(1, s.group)
    }

    @Test fun bookFormats() {
        // typed with a comma or a point, the name shows with the language's decimal mark
        val b = paperSearch("13,5 x 21,5").single()
        assertEquals(135.0 to 215.0, b.width to b.height)
        assertEquals(b, paperSearch("13.5x21.5").single())
        assertEquals("13,5 × 21,5", b.label(java.util.Locale.GERMANY))
        assertEquals("13.5 × 21.5", b.label(java.util.Locale.UK))
        assertEquals("A4", paperSearch("A4").single().label(java.util.Locale.GERMANY))
        assertEquals(10, PaperGroups.last().sizes.size)
    }
}
