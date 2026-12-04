package de.akzepabel.armyknife.tools.converter

import org.junit.Assert.assertEquals
import org.junit.Test

class CompoundTest {
    private val ftin = Units.Length.unit("ftin")!!
    private val cm = Units.Length.unit("cm")!!
    private val lboz = Units.Mass.unit("lboz")!!
    private val stlb = Units.Mass.unit("stlb")!!
    private val kg = Units.Mass.unit("kg")!!

    private fun fmt(v: Double, from: MeasureUnit, to: MeasureUnit) = to.compound!!.format(convert(v, from, to))

    @Test fun heightsReadAsFeetAndInches() {
        assertEquals("6 ft 2 in", fmt(188.0, cm, ftin))
        assertEquals("5 ft 9 in", fmt(175.3, cm, ftin))
        assertEquals("5 ft 10.5 in", fmt(179.07, cm, ftin))
    }

    @Test fun roundingCarriesIntoTheNextFoot() {
        assertEquals("6 ft", ftin.compound!!.format(5 + 11.97 / 12))
        assertEquals("11 in", ftin.compound!!.format(11.0 / 12))
    }

    @Test fun massReadsAsPoundsOuncesAndStone() {
        assertEquals("8 lb 13.1 oz", fmt(4.0, kg, lboz))
        assertEquals("11 st 0.3 lb", fmt(70.0, kg, stlb))
    }

    @Test fun typingFeetThenInches() {
        var s = ConverterState(Units.Length, ftin, cm, "0")
        for (k in listOf('6', 'U', '2')) s = s.press(k)
        assertEquals("6|2", s.input)
        assertEquals("6 ft 2" to " in", s.inputDisplay)
        assertEquals(187.96, s.output, 1e-9)
        s = s.press('<').press('<')
        assertEquals("6", s.input)
    }

    @Test fun swapCarriesTheResultAcross() {
        val s = ConverterState(Units.Length, cm, ftin, "188").swapped()
        assertEquals(ftin, s.from)
        assertEquals("6|2", s.input)
        // Swapping back returns the exact original, not the rounded 6 ft 2 in (187.96 cm).
        assertEquals("188", s.swapped().input)
    }

    @Test fun swappingPlainUnitsBackAndForthStaysClean() {
        val km = Units.Length.unit("km")!!
        val mi = Units.Length.unit("mi")!!
        val there = ConverterState(Units.Length, km, mi, "188").swapped()
        assertEquals(188.0, there.swapped().inputValue, 1e-6)
        assertEquals("188", there.swapped().input)
    }

    @Test fun switchingToACompoundUnitKeepsTheQuantity() {
        val s = ConverterState(Units.Length, cm, Units.Length.unit("m")!!, "188").withFrom(ftin)
        assertEquals("6|2", s.input)
    }

    @Test fun typingDegreesMinutesSeconds() {
        val a = Units.Angle
        var s = ConverterState(a, a.unit("dms")!!, a.unit("deg")!!, "0")
        assertEquals("′", s.nextPart)
        for (k in listOf('4', '8', 'U', '5', '1', 'U', '2', '4')) s = s.press(k)
        assertEquals("48|51|24", s.input)
        assertEquals(null, s.nextPart)
        assertEquals("48° 51′ 24" to "″", s.inputDisplay)
        assertEquals(48.856667, s.output, 1e-6)
        // a third unit key does nothing
        assertEquals("48|51|24", s.press('U').input)
        // and back: swapped, the decimal degrees carry across as parts
        assertEquals("48|51|24", ConverterState(a, a.unit("deg")!!, a.unit("dms")!!, "48.8566667").swapped().input)
    }

    @Test fun typingAPace() {
        val sp = Units.Speed
        var s = ConverterState(sp, sp.unit("pacekm")!!, sp.unit("kmh")!!, "0")
        for (k in listOf('5', 'U', '3', '0')) s = s.press(k)
        assertEquals("5 min 30" to " s/km", s.inputDisplay)
        assertEquals(10.909091, s.output, 1e-6)
    }
}
