package de.akzepabel.armyknife.tools.sound

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Sound levels from microphone samples: A-weighting (IEC 61672) as three biquads, RMS to dB SPL,
 * and the strongest tone by FFT. Phone microphones aren't calibrated; the level uses the Android
 * CDD's reference (90 dB SPL at 1 kHz reads about RMS 2500 of 32767), so it's roughly ±5 dB.
 */
object SoundMath {
    const val RATE = 48_000

    /** dB SPL for full scale (RMS 1.0): 90 dB at 20·log10(2500/32768). */
    val FULL_SCALE_DB = 90.0 - 20 * log10(2500.0 / 32768.0)

    /** The A-weighting's analog poles (Hz). */
    private const val F1 = 20.598997
    private const val F2 = 107.65265
    private const val F3 = 737.86223
    private const val F4 = 12194.217

    /** The A-weighting curve in dB at [hz] (0 dB at 1 kHz). */
    fun aWeightDb(hz: Double): Double {
        val f2 = hz * hz
        val r = F4 * F4 * f2 * f2 / ((f2 + F1 * F1) * sqrt((f2 + F2 * F2) * (f2 + F3 * F3)) * (f2 + F4 * F4))
        return 20 * log10(r) + 2.0
    }

    /** One second-order section, direct form II transposed. */
    class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
        private var z1 = 0.0
        private var z2 = 0.0
        fun next(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        /** |H| at [hz]. */
        fun gain(hz: Double, rate: Int): Double {
            val w = 2 * PI * hz / rate
            fun re(c0: Double, c1: Double, c2: Double) = c0 + c1 * cos(w) + c2 * cos(2 * w)
            fun im(c1: Double, c2: Double) = -(c1 * sin(w) + c2 * sin(2 * w))
            return hypot(re(b0, b1, b2), im(b1, b2)) / hypot(re(1.0, a1, a2), im(a1, a2))
        }
    }

    /**
     * A filter that A-weights samples at [rate]: the analog curve split into two high-passes and one
     * low-pass, each through the bilinear transform with its poles prewarped, scaled to 0 dB at 1 kHz.
     */
    class AWeighting(rate: Int = RATE) {
        private val sections: List<Biquad>
        private val scale: Double

        init {
            val c = 2.0 * rate
            fun w(hz: Double) = c * tan(PI * hz / rate)
            // H(s) = (n2 s² + n1 s + n0) / (s² + d1 s + d0) → z
            fun section(n2: Double, n1: Double, n0: Double, d1: Double, d0: Double): Biquad {
                val a0 = c * c + d1 * c + d0
                return Biquad(
                    (n2 * c * c + n1 * c + n0) / a0, (2 * n0 - 2 * n2 * c * c) / a0, (n2 * c * c - n1 * c + n0) / a0,
                    (2 * d0 - 2 * c * c) / a0, (c * c - d1 * c + d0) / a0,
                )
            }
            val w1 = w(F1)
            val w2 = w(F2)
            val w3 = w(F3)
            val w4 = w(F4)
            sections = listOf(
                section(1.0, 0.0, 0.0, 2 * w1, w1 * w1),
                section(1.0, 0.0, 0.0, w2 + w3, w2 * w3),
                section(0.0, 0.0, 1.0, 2 * w4, w4 * w4),
            )
            scale = 1 / sections.fold(1.0) { g, s -> g * s.gain(1000.0, rate) }
        }

        fun next(x: Double): Double = sections.fold(x) { v, s -> s.next(v) } * scale
    }

    /** dB SPL for an RMS of samples scaled to ±1. */
    fun splDb(rms: Double): Double = if (rms <= 1e-9) 0.0 else 20 * log10(rms) + FULL_SCALE_DB

    /** The energy average of levels in dB (what a sound meter calls Leq), not the average of the numbers. */
    fun energyAverage(levels: List<Double>): Double =
        if (levels.isEmpty()) 0.0 else 10 * log10(levels.sumOf { 10.0.pow(it / 10) } / levels.size)

    /** In-place radix-2 FFT; [re] and [im] have a power-of-two length. */
    fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            for (start in 0 until n step len) {
                for (k in 0 until len / 2) {
                    val wr = cos(ang * k)
                    val wi = sin(ang * k)
                    val a = start + k
                    val b = a + len / 2
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
            }
            len = len shl 1
        }
    }

    /**
     * The strongest tone in [samples] (power-of-two length, ±1) between 50 Hz and 5 kHz, or null when
     * nothing stands out: its peak must carry [clearness] times the band's average power.
     */
    fun strongestTone(samples: DoubleArray, rate: Int = RATE, clearness: Double = 40.0): Double? {
        val n = samples.size
        val re = DoubleArray(n) { samples[it] * (0.5 - 0.5 * cos(2 * PI * it / (n - 1))) }
        val im = DoubleArray(n)
        fft(re, im)
        val lo = (50.0 * n / rate).toInt().coerceAtLeast(1)
        val hi = (5000.0 * n / rate).toInt().coerceAtMost(n / 2 - 2)
        val power = DoubleArray(hi + 2) { if (it == 0) 0.0 else re[it] * re[it] + im[it] * im[it] }
        var peak = lo
        for (k in lo..hi) if (power[k] > power[peak]) peak = k
        val mean = (lo..hi).sumOf { power[it] } / (hi - lo + 1)
        if (mean <= 0 || power[peak] < clearness * mean) return null
        // the peak between bins, from a parabola through the log powers around it
        val a = ln(power[peak - 1] + 1e-30)
        val b = ln(power[peak] + 1e-30)
        val c = ln(power[peak + 1] + 1e-30)
        val shift = (0.5 * (a - c) / (a - 2 * b + c)).coerceIn(-0.5, 0.5)
        return (peak + shift) * rate / n
    }

    private val NoteNames = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

    /** The nearest note to [hz] in scientific pitch (A4 = 440 Hz), e.g. "A4". */
    fun noteName(hz: Double): String {
        val midi = (69 + 12 * ln(hz / 440.0) / ln(2.0)).roundToInt()
        return NoteNames[Math.floorMod(midi, 12)] + (Math.floorDiv(midi, 12) - 1)
    }
}
