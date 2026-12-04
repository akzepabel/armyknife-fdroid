package de.akzepabel.armyknife.tools.converter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitsTest {
    private fun c(v: Double, cat: UnitCategory, from: String, to: String) = convert(v, cat.unit(from)!!, cat.unit(to)!!)

    @Test fun marathon() = assertEquals(26.21876, c(42.195, Units.Length, "km", "mi"), 1e-5)

    @Test fun temperatureOffsets() {
        assertEquals(212.0, c(100.0, Units.Temperature, "c", "f"), 1e-9)
        assertEquals(-40.0, c(-40.0, Units.Temperature, "f", "c"), 1e-9)
        assertEquals(0.0, c(-273.15, Units.Temperature, "c", "k"), 1e-9)
    }

    @Test fun everyUnitRoundTrips() {
        for (cat in Units.all) for (a in cat.units) for (b in cat.units) {
            val back = convert(convert(123.456, a, b), b, a)
            assertEquals("${cat.id}: ${a.id}→${b.id}", 123.456, back, 1e-9)
        }
    }

    @Test fun defaultsExist() {
        for (cat in Units.all) {
            assertNotNull(cat.id, cat.unit(cat.defaultFrom))
            assertNotNull(cat.id, cat.unit(cat.defaultTo))
        }
    }

    @Test fun someKnownValues() {
        assertEquals(2.20462262, c(1.0, Units.Mass, "kg", "lb"), 1e-8)
        assertEquals(0.931322575, c(1.0, Units.Data, "gb", "gib"), 1e-9)
        assertEquals(14.5037738, c(1.0, Units.Pressure, "bar", "psi"), 1e-6)
    }

    @Test fun thePressYardsticks() {
        assertEquals(7140.0, c(1.0, Units.Area, "pitch", "m2"), 1e-9)
        assertEquals(2570.0, c(1.0, Units.Area, "saarland", "km2"), 1e-9)
        assertEquals(359_944.0, c(1.0, Units.Area, "saarland", "pitch"), 1.0)
    }

    @Test fun relationLineSaysSomethingForEveryPair() {
        for (cat in Units.all) for (a in cat.units) for (b in cat.units) {
            val line = relation(a, b)
            println("${cat.id}: ${a.id}→${b.id}  $line")
            if (a === b && a.compound == null) { assertEquals("", line); continue }
            assertTrue("${a.id}→${b.id}: $line", line.isNotEmpty())
            val sides = line.split(" = ")
            assertTrue("${a.id}→${b.id} repeats itself: $line", sides.size == 2 && sides[0].replace(" ", "") != sides[1].replace(" ", ""))
            assertTrue("${a.id}→${b.id} rounds to nothing: $line", !Regex("^0 [a-z]").containsMatchIn(sides[1]))
        }
    }

    @Test fun relationLines() {
        val t = Units.Temperature
        assertEquals("°C = (°F − 32) × 5/9", relation(t.unit("f")!!, t.unit("c")!!))
        val l = Units.Length
        assertEquals("1 ft = 12 in", relation(l.unit("ft")!!, l.unit("ftin")!!))
        assertEquals("1 ft = 12 in", relation(l.unit("in")!!, l.unit("ftin")!!))
        val m = Units.Mass
        assertEquals("1 st = 14 lb", relation(m.unit("lb")!!, m.unit("stlb")!!))
    }

    @Test fun smallUnitsAndWholeNumbersReadRight() {
        val l = Units.Length
        assertEquals("1 mm = 0.039370079 in", relation(l.unit("mm")!!, l.unit("ftin")!!))
        val m = Units.Mass
        assertEquals("1 g = 0.035273962 oz", relation(m.unit("g")!!, m.unit("lboz")!!))
        val d = Units.Data
        assertEquals("1 GiB = 1 073 741 824 B", relation(d.unit("gib")!!, d.unit("b")!!).replace('\u2009', ' '))
    }

    @Test fun britishAndHistoricUnits() {
        assertEquals(201.168, c(1.0, Units.Length, "fur", "m"), 1e-9)
        assertEquals(8.0, c(1.0, Units.Length, "mi", "fur"), 1e-9)
        assertEquals(0.66694, c(1.0, Units.Length, "elle", "m"), 1e-5)
        assertEquals(1.88312, c(1.0, Units.Length, "klafter", "m"), 1e-5)
        assertEquals(7532.48, c(1.0, Units.Length, "meile", "m"), 1e-2)
        assertEquals(20.0, c(1.0, Units.Volume, "ukpt", "ukfloz"), 1e-9)
        assertEquals(1.20095, c(1.0, Units.Volume, "ukpt", "pt"), 1e-5)
        assertEquals(54.96, c(1.0, Units.Volume, "scheffel", "l"), 1e-2)
        assertEquals(2553.2, c(1.0, Units.Area, "morgen", "m2"), 0.1)
        assertEquals(112.0, c(1.0, Units.Mass, "cwt", "lb"), 1e-9)
        assertEquals(2240.0, c(1.0, Units.Mass, "lt", "lb"), 1e-9)
        assertEquals(31.1034768, c(1.0, Units.Mass, "ozt", "g"), 1e-9)
        assertEquals(100.0, c(1.0, Units.Mass, "ztr", "pfund"), 1e-9)
        assertEquals(0.98632, c(1.0, Units.Power, "ps", "hp"), 1e-5)
        assertEquals(1.0, c(1.0, Units.Pressure, "mmhg", "torr"), 1e-6)
    }

    @Test fun oldTemperatureScales() {
        val t = Units.Temperature
        assertEquals(100.0, c(80.0, t, "re", "c"), 1e-9)
        assertEquals(491.67, c(0.0, t, "c", "r"), 1e-9)
        assertEquals(212.0, c(80.0, t, "re", "f"), 1e-9)
        assertEquals("°C = °Ré × 5/4", relation(t.unit("re")!!, t.unit("c")!!))
        assertEquals("1 K = 1.8 °R", relation(t.unit("k")!!, t.unit("r")!!))
    }

    @Test fun groupsStayTogether() {
        for (cat in Units.all) {
            val runs = cat.units.map { it.group }.fold(listOf<UnitGroup?>()) { acc, g -> if (acc.lastOrNull() == g && acc.isNotEmpty()) acc else acc + g }
            assertEquals("${cat.id}: $runs", runs.size, runs.toSet().size)
        }
    }

    @Test fun britishKitchenMeasures() {
        val v = Units.Volume
        assertEquals(3.0, c(1.0, v, "uktbsp", "uktsp"), 1e-9)
        assertEquals(10.0, c(1.0, v, "ukcup", "ukfloz"), 1e-9)
        assertEquals(UnitGroup.UK, v.units.first { it.group != UnitGroup.Metric }.group) // right after the metric units
    }

    @Test fun historicUnitsComeLast() {
        for (cat in Units.all) {
            val firstHistoric = cat.units.indexOfFirst { it.historic }
            if (firstHistoric < 0) continue
            assertTrue(cat.id, cat.units.drop(firstHistoric).all { it.historic })
        }
    }

    @Test fun unitIdsAreUnique() {
        for (cat in Units.all) assertEquals(cat.id, cat.units.size, cat.units.map { it.id }.toSet().size)
        assertEquals(Units.all.size, Units.all.map { it.id }.toSet().size)
    }

    @Test fun fuelConsumptionIsUpsideDown() {
        val f = Units.Fuel
        assertEquals(5.88, c(40.0, f, "mpg", "l100km"), 0.005)
        assertEquals(40.0, c(5.880365, f, "l100km", "mpg"), 1e-4)
        assertEquals(1.20095, c(1.0, f, "mpg", "mpguk"), 1e-5)
        assertEquals(20.0, c(5.0, f, "l100km", "kml"), 1e-9)
        // nothing per 100 km has no mpg; the card shows a dash
        assertEquals("—", formatValue(c(0.0, f, "l100km", "mpg"), f.unit("mpg")!!))
        assertEquals("mpg = 235.215 ÷ l/100 km", relation(f.unit("l100km")!!, f.unit("mpg")!!).replace('\u00A0', ' '))
        assertEquals("1 mpg = 1.2009499 mpg UK", relation(f.unit("mpg")!!, f.unit("mpguk")!!))
    }

    @Test fun runningPace() {
        val s = Units.Speed
        assertEquals(10.909091, c(5.5, s, "pacekm", "kmh"), 1e-6)
        assertEquals(5.0, c(12.0, s, "kmh", "pacekm"), 1e-9)
        assertEquals("5 min 30 s/km", s.unit("pacekm")!!.compound!!.format(c(10.909091, s, "kmh", "pacekm")))
        assertEquals("min/km = 60 ÷ km/h", relation(s.unit("kmh")!!, s.unit("pacekm")!!).replace('\u00A0', ' '))
        assertEquals("1 min = 60 s/km", relation(s.unit("pacekm")!!, s.unit("pacekm")!!))
    }

    @Test fun torqueAndSmallUnits() {
        assertEquals(73.756215, c(100.0, Units.Torque, "nm", "lbft"), 1e-6)
        assertEquals(33.0, c(0.33, Units.Volume, "l", "cl"), 1e-9)
        assertEquals(125.0, c(125.0, Units.Volume, "cm3", "ml"), 1e-9)
        assertEquals(2.5, c(2.5e-6, Units.Area, "m2", "mm2"), 1e-9)
        assertEquals(1000.0, c(1.0, Units.Mass, "mg", "ug"), 1e-9)
    }

    @Test fun angles() {
        val a = Units.Angle
        assertEquals(Math.PI, c(180.0, a, "deg", "rad"), 1e-12)
        assertEquals(100.0, c(90.0, a, "deg", "grad"), 1e-9)
        assertEquals(1600.0, c(90.0, a, "deg", "mil"), 1e-9)
        assertEquals("48° 51′ 23.76″", a.unit("dms")!!.compound!!.format(48.8566))
        assertEquals("90°", a.unit("dms")!!.compound!!.format(89.999999999))
        assertEquals("1° = 60′", relation(a.unit("deg")!!, a.unit("dms")!!))
        assertEquals("1 rad = 57° 17′ 44.81″", relation(a.unit("rad")!!, a.unit("dms")!!))
        assertEquals("1° = 60′", relation(a.unit("deg")!!, a.unit("arcmin")!!))
    }
}
