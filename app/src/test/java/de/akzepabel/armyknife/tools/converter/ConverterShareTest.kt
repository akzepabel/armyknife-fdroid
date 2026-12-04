package de.akzepabel.armyknife.tools.converter

import org.junit.Assert.assertEquals
import org.junit.Test

class ConverterShareTest {
    private val l = Units.Length

    @Test fun oneLineWithUnits() {
        val s = ConverterState(l, l.unit("km")!!, l.unit("mi")!!, "42.195")
        assertEquals("42.195 km = 26.218757 mi", converterShareText(s, all = false, sep = '.') { it.id })
        assertEquals("42,195 km = 26,218757 mi", converterShareText(s, all = false, sep = ',') { it.id })
    }

    @Test fun unitsInPartsCarryTheirOwnNames() {
        val s = ConverterState(l, l.unit("cm")!!, l.unit("ftin")!!, "188")
        assertEquals("188 cm = 6 ft 2 in", converterShareText(s, all = false, sep = '.') { it.id })
    }

    @Test fun everyUnitOnItsOwnLine() {
        val a = Units.Angle
        val s = ConverterState(a, a.unit("deg")!!, a.unit("rad")!!, "90")
        val lines = converterShareText(s, all = true, sep = '.') { it.id }.lines()
        assertEquals("90 ° (deg)", lines[0])
        assertEquals(a.units.size, lines.size)
        assertEquals("= 100 gon (grad)", lines.first { it.endsWith("(grad)") })
    }
}
