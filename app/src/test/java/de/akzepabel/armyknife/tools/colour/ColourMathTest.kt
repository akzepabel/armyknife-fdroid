package de.akzepabel.armyknife.tools.colour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class ColourMathTest {
    @Test fun conversionsRoundTrip() {
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
            val rgb = Rgb(r, g, b)
            for (back in listOf(Rgb.fromHsv(rgb.hsv()), Rgb.fromHsl(rgb.hsl()), Rgb.fromCmyk(rgb.cmyk()), Rgb.fromLab(rgb.lab()))) {
                assertTrue("${rgb.hex} -> ${back.hex}", abs(r-back.r) <= 1 && abs(g-back.g) <= 1 && abs(b-back.b) <= 1)
            }
        }
    }

    private fun linear(n: Int): Double { val v = n / 255.0; return if (v <= .04045) v / 12.92 else Math.pow((v + .055) / 1.055, 2.4) }
    private fun encoded(t: Double) = Math.round(255 * (if (t <= .0031308) 12.92 * t else 1.055 * Math.pow(t, 1 / 2.4) - .055)).toInt().coerceIn(0, 255)
    private fun warmLight(c: Rgb) = Rgb(encoded(linear(c.r) * 1.3), encoded(linear(c.g)), encoded(linear(c.b) * .6))

    @Test fun whiteBalanceMakesTheReferenceNeutral() {
        for (reference in listOf(warmLight(Rgb(128, 128, 128)), Rgb(200, 170, 120), Rgb(120, 140, 190))) {
            val out = WhiteBalance.from(reference)!!.apply(reference)
            assertTrue("${reference.hex} -> ${out.hex}", out.r == out.g && out.g == out.b)
            assertTrue("brightness stays: ${reference.hex} -> ${out.hex}", abs(reference.lab().l - out.lab().l) < 1)
        }
    }

    @Test fun whiteBalanceUndoesAColouredLight() {
        val balance = WhiteBalance.from(warmLight(Rgb(128, 128, 128)))!!
        // The whole picture stays a little brighter or darker by one factor, so colours are compared by hue and saturation.
        for (colour in listOf(Rgb(171, 21, 25), Rgb(49, 114, 173), Rgb(104, 154, 69), Rgb(90, 90, 90))) {
            val delta = ciede2000(colour.lab(), balance.apply(warmLight(colour)).lab())
            assertTrue("${colour.hex}: ΔE $delta", delta < 4)
        }
    }

    @Test fun whiteBalanceOfANeutralChangesNothing() {
        val balance = WhiteBalance.from(Rgb(128, 128, 128))!!
        for (value in listOf(Rgb(171, 21, 25), Rgb(0, 0, 0), Rgb(255, 255, 255))) assertEquals(value, balance.apply(value))
    }

    @Test fun whiteBalanceCorrectsPixelsAndKeepsAlpha() {
        val balance = WhiteBalance.from(Rgb(200, 170, 120))!!
        val colour = Rgb(90, 120, 150)
        val pixels = intArrayOf(0x40000000 or (colour.r shl 16) or (colour.g shl 8) or colour.b)
        balance.apply(pixels)
        val out = balance.apply(colour)
        assertEquals(0x40000000 or (out.r shl 16) or (out.g shl 8) or out.b, pixels[0])
    }

    @Test fun whiteBalanceScreenGainsComeCloseToTheExactCorrection() {
        val reference = warmLight(Rgb(128, 128, 128))
        val balance = WhiteBalance.from(reference)!!
        val (r, g, b) = balance.screenGains
        for (colour in listOf(reference, warmLight(Rgb(171, 21, 25)), warmLight(Rgb(49, 114, 173)), warmLight(Rgb(200, 200, 200)))) {
            val exact = balance.apply(colour)
            val screen = Rgb((colour.r * r).toInt().coerceIn(0, 255), (colour.g * g).toInt().coerceIn(0, 255), (colour.b * b).toInt().coerceIn(0, 255))
            val delta = ciede2000(exact.lab(), screen.lab())
            assertTrue("${colour.hex}: ΔE $delta", delta < 4)
        }
    }

    @Test fun whiteBalanceRefusesDarkOrColourfulReferences() {
        for (reference in listOf(Rgb(0, 0, 0), Rgb(8, 8, 8), Rgb(255, 0, 0), Rgb(200, 10, 10), Rgb(10, 10, 200), Rgb(230, 120, 40)))
            assertNull(reference.hex, WhiteBalance.from(reference))
    }

    @Test fun sharmaPairs() {
        val pairs = listOf(
            Triple(Lab(50.0, 2.6772, -79.7751) to Lab(50.0, 0.0, -82.7485), 2.0425, "blue"),
            Triple(Lab(50.0, 2.5, 0.0) to Lab(73.0, 25.0, -18.0), 27.1492, "red"),
            Triple(Lab(2.0776, 0.0795, -1.135) to Lab(0.9033, -0.0636, -0.5514), 0.9082, "dark"),
        )
        pairs.forEach { (lab, expected, label) -> assertEquals(label, expected, ciede2000(lab.first, lab.second), 0.0001) }
    }

    @Test fun typedValuesRejectInvalidInput() {
        assertEquals(Rgb(187, 30, 16), Rgb.fromHex("#BB1E10"))
        assertEquals(Rgb(187, 30, 16), Rgb.parseSearch("rgb(187,30,16)"))
        assertEquals(Rgb(170, 187, 204), Rgb.fromHex("#abc"))
        assertNull(Rgb.parseSearch("rgb(256,30,16)"))
        assertNull(Rgb.parseTyped("RGB", listOf("1", "2.5", "3")))
        assertNull(Rgb.parseTyped("HSL", listOf("361", "50", "50")))
        assertNull(Rgb.parseTyped("CMYK", listOf("0", "0", "0", "101")))
    }

    private fun index(): ColourNames {
        val path = listOf(File("src/main/assets/lookup/colours.tsv"), File("app/src/main/assets/lookup/colours.tsv")).first { it.exists() }
        return path.bufferedReader().useLines(ColourNames::parse)
    }

    @Test fun everySourceRowParsesAndMatchesItself() {
        val index = index()
        assertEquals(mapOf("ral" to 216, "css" to 148, "xkcd" to 949), index.all.groupingBy { it.system }.eachCount())
        index.all.forEach { row ->
            val match = index.nearest(row.rgb, row.system)!!
            assertEquals(row.rgb.hex, match.name.rgb.hex)
            assertEquals(0.0, match.delta, 0.000001)
        }
    }

    @Test fun knownRalColours() {
        val index = index()
        assertEquals("3020", index.nearest(Rgb.fromHex("#BB1E10")!!, "ral")!!.name.code)
        assertEquals("7016", index.nearest(Rgb.fromHex("#383E42")!!, "ral")!!.name.code)
        assertEquals("5015", index.nearest(Rgb.fromHex("#2F6DA8")!!, "ral")!!.name.code)
        assertEquals("#BB1E10", index.ral("RAL 3020")!!.rgb.hex)
        assertEquals("#383E42", index.named("Anthrazitgrau")!!.rgb.hex)
        assertEquals("every row can be browsed", 1313, index.search("").size)
        assertEquals("the survey's rude names stay", "#A5A502", index.named("puke")!!.rgb.hex)
        assertTrue(index.search("grunbeige").any { it.code == "1000" })
        assertTrue("RAL writes Blaßgrün", index.search("blassgrun").any { it.code == "6021" })
    }
}
