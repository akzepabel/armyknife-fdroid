package de.akzepabel.armyknife.tools.sound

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
import kotlin.math.sqrt

/** One reading: the A-weighted level and the strongest tone, if one stands out. */
data class SoundReading(val db: Double, val toneHz: Double?)

/** Readings per second. */
const val READINGS_PER_SECOND = 8

/** Below this a "tone" is mostly the room's hum; the tone line stays empty. */
private const val TONE_MIN_DB = 35.0

/**
 * The microphone's level eight times a second while collected. The samples are only measured and
 * dropped: nothing is recorded, stored or sent. Uses the unprocessed source where the phone has
 * one (no automatic gain), else voice recognition, which Android keeps free of gain control too.
 * Ends at once (no readings) when the microphone can't be opened.
 */
@SuppressLint("MissingPermission") // the screen asks for RECORD_AUDIO before collecting
fun soundReadings(context: Context): Flow<SoundReading> = flow {
    val rate = SoundMath.RATE
    val audio = context.getSystemService(AudioManager::class.java)
    val source = if (audio?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true") {
        MediaRecorder.AudioSource.UNPROCESSED
    } else {
        MediaRecorder.AudioSource.VOICE_RECOGNITION
    }
    val block = ShortArray(rate / READINGS_PER_SECOND)
    val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val record = runCatching {
        AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, block.size * 4))
    }.getOrNull()
    if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
        record?.release()
        return@flow
    }
    val filter = SoundMath.AWeighting(rate)
    val recent = DoubleArray(4096)
    try {
        record.startRecording()
        var first = true
        while (currentCoroutineContext().isActive) {
            var read = 0
            while (read < block.size) {
                val n = record.read(block, read, block.size - read)
                if (n <= 0) return@flow
                read += n
            }
            var sum = 0.0
            for (s in block) {
                val y = filter.next(s / 32768.0)
                sum += y * y
            }
            // the filter settles during the first block
            if (first) { first = false; continue }
            for (i in recent.indices) recent[i] = block[block.size - recent.size + i] / 32768.0
            val db = SoundMath.splDb(sqrt(sum / block.size))
            emit(SoundReading(db, if (db >= TONE_MIN_DB) SoundMath.strongestTone(recent, rate) else null))
        }
    } finally {
        runCatching { record.stop() }
        record.release()
    }
}.flowOn(Dispatchers.IO)
