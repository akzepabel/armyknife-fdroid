package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagsTest {
    @Test fun shippedTableParsesWithFortyDistinctFlags() {
        val entries = SignalFlags.parse(File("src/main/assets/lookup/flags.tsv").readText())
        assertEquals(40, entries.size)
        assertEquals(40, entries.map { it.key }.distinct().size)
        assertEquals("Alfa", entries.first().word)
        assertTrue(entries.first().english.contains("diver down"))
        assertTrue(entries.first().german.contains("Taucher"))
        assertFalse(entries.first { it.key == "R" }.english.isNotEmpty())
    }

    @Test fun signalEncodingKeepsDigitsAndWordGaps() {
        assertEquals(listOf("A", "1", " ", "B", "0"), SignalFlags.encode("a1, b0!"))
    }

    @Test fun semaphoreDigitsSwitchModeAndReturnToLetters() {
        assertEquals(listOf('#', 'A', 'K', 'J', 'A'), Semaphore.encode("10a"))
        assertEquals(listOf('A', ' ', 'B'), Semaphore.encode("a b"))
        assertEquals(26, Semaphore.positions.size)
        assertEquals(0 to 1, Semaphore.position('#'))
        assertEquals(setOf(4, 5), Semaphore.position('A')?.toList()?.toSet())
        assertEquals(setOf(2, 7), Semaphore.position('Y')?.toList()?.toSet())
    }
}
