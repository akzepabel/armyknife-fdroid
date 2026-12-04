package de.akzepabel.armyknife.tools.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class SoundMathTest {
    private fun sine(hz: Double, amplitude: Double, n: Int = SoundMath.RATE) = DoubleArray(n) { amplitude * sin(2 * PI * hz * it / SoundMath.RATE) }

    /** The A-weighted level of a steady tone, after the filter has settled. */
    private fun weightedDb(hz: Double, amplitude: Double): Double {
        val filter = SoundMath.AWeighting()
        val out = sine(hz, amplitude).map(filter::next).drop(SoundMath.RATE / 2)
        return SoundMath.splDb(sqrt(out.sumOf { it * it } / out.size))
    }

    @Test fun cddReferenceReadsNinetyDb() {
        // RMS 2500 of 32768 at 1 kHz is 90 dB SPL; a sine's RMS is its amplitude / √2
        assertEquals(90.0, weightedDb(1000.0, 2500.0 / 32768.0 * sqrt(2.0)), 0.2)
    }

    @Test fun aWeightingFollowsTheStandardCurve() {
        assertEquals(-19.1, SoundMath.aWeightDb(100.0), 0.1)
        assertEquals(0.0, SoundMath.aWeightDb(1000.0), 0.05)
        // the filter follows the curve within 0.5 dB up to 4 kHz; at 8 kHz the bilinear transform
        // squeezes the 12 kHz pole towards Nyquist (within 1 dB, inside a class 2 meter's tolerance)
        val loud = weightedDb(1000.0, 0.5)
        for (hz in listOf(50.0, 100.0, 250.0, 500.0, 2000.0, 4000.0)) {
            assertEquals("at $hz Hz", SoundMath.aWeightDb(hz), weightedDb(hz, 0.5) - loud, 0.5)
        }
        assertEquals(SoundMath.aWeightDb(8000.0), weightedDb(8000.0, 0.5) - loud, 1.0)
    }

    @Test fun energyAverageIsNotTheAverageOfNumbers() {
        // 60 and 80 dB average to 77 dB, not 70
        assertEquals(77.0, SoundMath.energyAverage(listOf(60.0, 80.0)), 0.1)
    }

    @Test fun findsTheTone() {
        val tone = SoundMath.strongestTone(sine(440.0, 0.3, 4096))!!
        assertEquals(440.0, tone, 1.0)
        assertEquals("A4", SoundMath.noteName(tone))
        assertEquals("C4", SoundMath.noteName(261.6))
        assertEquals("E2", SoundMath.noteName(82.4))
    }

    @Test fun noToneInNoise() {
        val rnd = java.util.Random(1)
        assertNull(SoundMath.strongestTone(DoubleArray(4096) { rnd.nextGaussian() * 0.1 }))
    }

    @Test fun silenceIsNotMinusInfinity() {
        assertEquals(0.0, SoundMath.splDb(0.0), 0.0)
        assertEquals(SoundMath.FULL_SCALE_DB, SoundMath.splDb(1.0), 1e-9)
        assertEquals(112.35, SoundMath.FULL_SCALE_DB, 0.01)
        assertEquals(-22.35, 20 * log10(2500.0 / 32768.0), 0.01)
    }
}
