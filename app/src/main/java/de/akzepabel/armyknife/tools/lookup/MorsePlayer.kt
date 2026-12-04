package de.akzepabel.armyknife.tools.lookup

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import de.akzepabel.armyknife.tools.flashlight.TorchController
import de.akzepabel.armyknife.ui.components.Vibration
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

enum class MorseOut { LIGHT, SOUND, VIBRATE }

/**
 * Sends [text] once by [out] at [wpm], telling [onStep] whether the signal is on and which
 * character it is in (-1 when done). Cancel the coroutine to stop; the LED, tone and vibration
 * stop with it.
 */
suspend fun sendMorse(text: String, out: MorseOut, wpm: Int, onStep: (lit: Boolean, index: Int) -> Unit) {
    val steps = Morse.steps(text)
    val unit = Morse.unitMs(wpm)
    // Sound and vibration are handed over whole, so their timing is exact; the loop below follows along.
    val tone = if (out == MorseOut.SOUND) toneFor(steps.map { it.first to it.second * unit }).also { it.play() } else null
    if (out == MorseOut.VIBRATE) Vibration.signal(longArrayOf(0) + steps.map { it.second * unit }.toLongArray())
    try {
        for ((on, units, index) in steps) {
            onStep(on, index)
            if (out == MorseOut.LIGHT) TorchController.signal(on)
            delay(units * unit)
        }
    } finally {
        onStep(false, -1)
        TorchController.endSignal()
        tone?.runCatching { stop(); release() }
        if (out == MorseOut.VIBRATE) Vibration.stopSignal()
    }
}

private const val RATE = 22_050
private const val PITCH = 700.0

/**
 * Plays on/off [steps] (ms) once as a [pitch] Hz tone (a ship's sound signals); cancel the coroutine to stop.
 */
suspend fun playTones(steps: List<Pair<Boolean, Long>>, pitch: Double) {
    val tone = toneFor(steps, pitch).also { it.play() }
    try {
        delay(steps.sumOf { it.second })
    } finally {
        tone.runCatching { stop(); release() }
    }
}

/** The whole message as a [pitch] Hz tone, each beep faded in and out over 5 ms so it doesn't click. */
private fun toneFor(steps: List<Pair<Boolean, Long>>, pitch: Double = PITCH): AudioTrack {
    val total = steps.sumOf { it.second * RATE / 1000 }.toInt().coerceAtLeast(1)
    val pcm = ShortArray(total)
    val ramp = RATE * 5 / 1000
    var at = 0
    for ((on, ms) in steps) {
        val n = (ms * RATE / 1000).toInt()
        if (on) for (i in 0 until n) {
            val fade = min(1.0, min(i, n - 1 - i).toDouble() / ramp)
            pcm[min(at + i, total - 1)] = (sin(2 * PI * pitch * (at + i) / RATE) * fade * Short.MAX_VALUE * 0.6).toInt().toShort()
        }
        at += n
    }
    return AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(total * 2)
        .build()
        .apply { write(pcm, 0, total) }
}
