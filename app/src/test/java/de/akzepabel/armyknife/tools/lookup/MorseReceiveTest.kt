package de.akzepabel.armyknife.tools.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class MorseReceiveTest {
    private fun text(code: String) = Morse.read(code).joinToString("") { (c, _) -> (c ?: '?').toString() }

    @Test fun readsTypedAndPastedCode() {
        assertEquals("SOS", text("··· −−− ···"))
        assertEquals("SOS", text("... --- ..."))
        assertEquals("HI DU", text("···· ·· / −·· ··−"))
        assertEquals("HI DU", text(".... ..  -.. ..-"))
        assertEquals("HI DU", text("···· ··|−·· ··−"))
        assertEquals("Ä?", text("·−·− ·−·−·−·−"))
        assertEquals("", text("  "))
        assertEquals(listOf<Pair<Char?, String>>('E' to "·", ' ' to "/", 'T' to "−"), Morse.read("· / − / "))
    }

    @Test fun everyCharacterReadsBack() {
        Morse.letters.forEach { (c, code) -> assertEquals(c, Morse.charOf(code)) }
        assertEquals('ß', Morse.charOf("···−−··"))
        assertNull(Morse.charOf("········"))
    }

    /** Keys [text] at [unit] ms (with [jitter] of each length random), as the keyer would get it. */
    private fun key(keyer: MorseKeyer, text: String, unit: Long, jitter: Double = 0.0, seed: Int = 1): String {
        val r = Random(seed)
        fun len(units: Int) = (units * unit * (1 + jitter * (2 * r.nextDouble() - 1))).toLong()
        val out = StringBuilder()
        fun quiet(ms: Long) {
            var t = 0L
            while (t < ms) { t = minOf(ms, t + 10); keyer.silence(t)?.let(out::append) }
        }
        for ((on, units, _) in Morse.steps(text)) if (on) keyer.mark(len(units))?.let(out::append) else quiet(len(units))
        quiet(len(10))
        return out.toString()
    }

    @Test fun keyerLearnsTheSpeed() {
        for (wpm in listOf(5, 12, 20, 30)) {
            val k = MorseKeyer()
            val code = key(k, "PARIS PARIS", Morse.unitMs(wpm))
            assertEquals("at $wpm wpm", "PARIS PARIS", text(code))
            assertTrue("at $wpm wpm: ${k.wpm}", abs(k.wpm - wpm) <= 1)
        }
    }

    @Test fun keyerCopesWithAHand() {
        val k = MorseKeyer()
        assertEquals("CQ CQ DE DL", text(key(k, "CQ CQ DE DL", 110, jitter = 0.25, seed = 7)))
    }

    @Test fun keyerIgnoresBouncesAndStartsWordsOnce() {
        val k = MorseKeyer()
        k.mark(5)
        assertEquals("", k.pending)
        assertNull(k.silence(5000))
        assertNull(k.mark(100))
        // one mark alone: held back until a long silence, read at the guessed speed
        assertNull(k.silence(250))
        assertEquals("· ", k.silence(800))
        assertEquals("/ ", k.silence(900))
        assertNull(k.silence(5000))
    }

    /** [text] at [wpm] as a [hz] tone with [noise] of white noise, cut into the detector's steps. */
    private fun heard(text: String, wpm: Int, hz: Double, noise: Double, rate: Int = 48_000): String {
        val d = ToneDetector(rate)
        val k = MorseKeyer()
        val unit = Morse.unitMs(wpm)
        val r = Random(3)
        val samples = ArrayList<Short>()
        fun add(on: Boolean, ms: Long) = repeat((ms * rate / 1000).toInt()) {
            val v = (if (on) 0.3 * sin(2 * PI * hz * samples.size / rate) else 0.0) + noise * (2 * r.nextDouble() - 1)
            samples += (v.coerceIn(-1.0, 1.0) * 32767).toInt().toShort()
        }
        add(false, 500)
        for ((on, units, _) in Morse.steps(text)) add(on, units * unit)
        add(false, 1500)
        val out = StringBuilder()
        var onMs = 0L
        var offMs = 0L
        var pitch: Int? = null
        samples.chunked(d.hop).filter { it.size == d.hop }.forEach { block ->
            val f = d.frame(block.toShortArray())
            if (f.pitchHz != null) pitch = f.pitchHz
            if (f.on) { onMs += 10; offMs = 0 } else {
                if (onMs > 0) { k.mark(onMs)?.let(out::append); onMs = 0 }
                offMs += 10
                k.silence(offMs)?.let(out::append)
            }
        }
        assertTrue("pitch $pitch for $hz", pitch != null && abs(pitch!! - hz) <= ToneDetector.STEP_HZ)
        return text(out.toString())
    }

    @Test fun hearsATone() {
        assertEquals("SOS SOS", heard("SOS SOS", 12, 700.0, 0.01))
        assertEquals("PARIS PARIS", heard("PARIS PARIS", 20, 600.0, 0.05))
        assertEquals("CQ DE DL1ABC", heard("CQ DE DL1ABC", 15, 880.0, 0.1))
    }

    @Test fun noiseIsNoTone() {
        val d = ToneDetector(48_000)
        val r = Random(5)
        repeat(500) {
            val f = d.frame(ShortArray(d.hop) { (0.3 * (2 * r.nextDouble() - 1) * 32767).toInt().toShort() })
            assertTrue("on at step $it", !f.on && f.pitchHz == null)
        }
    }
}
