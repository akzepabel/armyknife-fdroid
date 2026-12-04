package de.akzepabel.armyknife.tools.lookup

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns keying into code: each signal's length (a mark) becomes · or −, and silence ends a letter
 * or a word. The speed isn't set but learnt from the marks themselves: with short and long ones
 * among the last few, the short ones are dots and the long ones dashes (three units). Until it has
 * seen both, it holds the start back and then reads it at the speed learnt (or at its guess, once
 * a long silence comes).
 */
class MorseKeyer(wpm: Int = 12) {
    /** Milliseconds of one unit as learnt so far. */
    var unitMs = Morse.unitMs(wpm).toDouble()
        private set

    /** The dots and dashes not given out yet: the letter being keyed (or, at the start, all of it). */
    var pending = ""
        private set

    val wpm: Int get() = (1200 / unitMs).roundToInt()

    private val recent = ArrayDeque<Long>()

    // what the silence since the last mark has ended: 0 nothing yet, 1 the letter, 2 the word too
    private var ended = 2

    // until the speed is known: the marks (positive) and gaps (negative) so far
    private var learnt = false
    private val start = ArrayList<Long>()
    private var quietMs = 0L

    /** A mark of [ms] has ended: the code that is certain now, if any. */
    fun mark(ms: Long): String? {
        if (ms < MIN_MARK_MS) return null
        recent.addLast(ms)
        if (recent.size > 16) recent.removeFirst()
        learn(ms)
        ended = 0
        if (learnt) {
            pending += symbol(ms)
            return null
        }
        if (start.isNotEmpty()) start += -quietMs
        start += ms
        quietMs = 0
        if (recent.max() >= 2 * recent.min()) return release()
        pending = start.filter { it > 0 }.joinToString("") { symbol(it).toString() }
        return null
    }

    /**
     * After [ms] of silence since the last mark: the code to add, if the silence ends something now.
     * Three units between letters, seven between words; the cut lies between, at two and five.
     */
    fun silence(ms: Long): String? {
        if (!learnt && start.isNotEmpty()) {
            quietMs = ms
            return if (ms >= 7 * unitMs) release() + silence(ms).orEmpty() else null
        }
        return when {
            ended == 0 && ms >= 2 * unitMs -> pending.also { pending = ""; ended = 1 } + " "
            ended == 1 && ms >= 5 * unitMs -> "/ ".also { ended = 2 }
            else -> null
        }
    }

    /** Forgets the letter being keyed (the speed stays). */
    fun clear() {
        pending = ""
        ended = 2
        start.clear()
    }

    private fun symbol(ms: Long) = if (ms > 2 * unitMs) '−' else '·'

    // the start read at the speed known now: all but its last letter, which stays pending
    private fun release(): String {
        learnt = true
        val out = StringBuilder()
        for (t in start) when {
            t > 0 -> out.append(symbol(t))
            -t >= 5 * unitMs -> out.append(" / ")
            -t >= 2 * unitMs -> out.append(' ')
        }
        start.clear()
        val i = out.lastIndexOf(" ")
        pending = out.substring(i + 1)
        return out.substring(0, i + 1)
    }

    private fun learn(ms: Long) {
        val lo = recent.min()
        val hi = recent.max()
        unitMs = if (hi >= 2 * lo) {
            val cut = sqrt(lo.toDouble() * hi)
            val (dahs, dits) = recent.partition { it >= cut }
            (dits.sum() + dahs.sum() / 3.0) / recent.size
        } else {
            0.7 * unitMs + 0.3 * (if (ms > 2 * unitMs) ms / 3.0 else ms.toDouble())
        }.coerceIn(30.0, 400.0)
    }

    companion object {
        /** Shorter than this is a bounce or a crackle, not a mark. */
        const val MIN_MARK_MS = 20L
    }
}

/** One 10 ms step of listening: whether the tone is on, its strength on the meter (0–1), its pitch once one is heard. */
data class ToneFrame(val on: Boolean, val level: Float, val pitchHz: Int?)

/**
 * Hears a Morse tone in microphone samples, 10 ms at a time. The pitch is the frequency between
 * 300 and 1500 Hz that has been strongest over the last second or so; the tone is on while that
 * frequency stands well above its quiet level (the average while off): half way up to the loudest
 * level of the last seconds, with a little hysteresis, and two steps in a row before it changes,
 * so a click doesn't count.
 */
class ToneDetector(private val rate: Int) {
    val hop = rate / 100
    private val window = DoubleArray(hop * 2)
    private val hann = DoubleArray(window.size) { 0.5 - 0.5 * cos(2 * PI * it / (window.size - 1)) }
    private val freqs = (LOW_HZ..HIGH_HZ step STEP_HZ).toList()
    private val coeffs = freqs.map { 2 * cos(2 * PI * it / rate) }
    private val average = DoubleArray(freqs.size)
    private var quietDb = Double.NaN
    private var peakDb = Double.NaN
    private var on = false
    private var against = 0
    private var frames = 0

    /** [block] is [hop] samples. */
    fun frame(block: ShortArray): ToneFrame {
        System.arraycopy(window, hop, window, 0, window.size - hop)
        for (i in 0 until hop) window[window.size - hop + i] = block[i] / 32768.0
        // the first window is half empty
        if (++frames < 2) return ToneFrame(false, 0f, null)
        val power = DoubleArray(freqs.size) { goertzel(coeffs[it]) }
        for (i in average.indices) average[i] = 0.99 * average[i] + 0.01 * power[i]
        val pitch = average.indices.maxBy { average[it] }
        val db = 10 * log10(maxOf(power[pitch], power.getOrElse(pitch - 1) { 0.0 }, power.getOrElse(pitch + 1) { 0.0 }) + 1e-12)
        if (quietDb.isNaN()) { quietDb = db; peakDb = db }
        if (!on) quietDb += 0.05 * (db - quietDb)
        peakDb = if (db > peakDb) db else maxOf(peakDb - 0.03, quietDb)
        val range = peakDb - quietDb
        val heard = range >= MIN_RANGE_DB
        val mid = quietDb + range / 2
        val now = heard && if (on) db > mid - 2 else db > mid + 2
        if (now != on) {
            if (++against >= 2) { on = now; against = 0 }
        } else against = 0
        val level = ((db - quietDb) / 40).coerceIn(0.0, 1.0).toFloat()
        return ToneFrame(on, level, if (heard) freqs[pitch] else null)
    }

    private fun goertzel(coeff: Double): Double {
        var s1 = 0.0
        var s2 = 0.0
        for (i in window.indices) {
            val s = window[i] * hann[i] + coeff * s1 - s2
            s2 = s1
            s1 = s
        }
        return (s1 * s1 + s2 * s2 - coeff * s1 * s2) / window.size
    }

    companion object {
        const val LOW_HZ = 300
        const val HIGH_HZ = 1500
        const val STEP_HZ = 25
        /** A tone at least this far above the quiet counts as heard (noise alone rarely peaks 8 dB over its average). */
        const val MIN_RANGE_DB = 15.0
    }
}

private const val RATE = 48_000

/**
 * The microphone, heard for a Morse tone every 10 ms while collected. The samples are only
 * measured and dropped: nothing is recorded, stored or sent. Uses the unprocessed source where the
 * phone has one, else voice recognition (neither has automatic gain). Ends at once when the
 * microphone can't be opened.
 */
@SuppressLint("MissingPermission") // the screen asks for RECORD_AUDIO before collecting
fun toneFrames(context: Context): Flow<ToneFrame> = flow {
    val audio = context.getSystemService(AudioManager::class.java)
    val source = if (audio?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") {
        MediaRecorder.AudioSource.UNPROCESSED
    } else {
        MediaRecorder.AudioSource.VOICE_RECOGNITION
    }
    val detector = ToneDetector(RATE)
    val block = ShortArray(detector.hop)
    val minBuffer = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val record = runCatching {
        AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, block.size * 8))
    }.getOrNull()
    if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
        record?.release()
        return@flow
    }
    try {
        record.startRecording()
        while (currentCoroutineContext().isActive) {
            var read = 0
            while (read < block.size) {
                val n = record.read(block, read, block.size - read)
                if (n <= 0) return@flow
                read += n
            }
            emit(detector.frame(block))
        }
    } finally {
        runCatching { record.stop() }
        record.release()
    }
}.flowOn(Dispatchers.IO)
