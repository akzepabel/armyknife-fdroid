package de.akzepabel.armyknife.ui.components

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Short vibrations for the tools' taps and ticks. By default they count as touch feedback, so
 * the phone's Touch vibration setting silences them. With [always] on they are sent as
 * physical emulation (a dial or knob being felt), which that setting leaves alone, for people
 * who want the tools felt but not the keyboard.
 */
@SuppressLint("InlinedApi") // EFFECT_* are inlined ints, only played on API 29+.
object Vibration {
    private lateinit var prefs: SharedPreferences
    private lateinit var resolver: ContentResolver
    private var vibrator: Vibrator? = null

    private val _always = MutableStateFlow(false)
    val always: StateFlow<Boolean> = _always.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("vibration", Context.MODE_PRIVATE)
        resolver = context.contentResolver
        _always.value = prefs.getBoolean("always", false)
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }

    fun setAlways(on: Boolean) {
        _always.value = on
        prefs.edit { putBoolean("always", on) }
    }

    /** A light tick: a value passing on a wheel, a single count, a key. */
    fun tick() = play(VibrationEffect.EFFECT_TICK, 12)

    /** A click: flipping a switch, a long press picking something up. */
    fun click() = play(VibrationEffect.EFFECT_CLICK, 20)

    /** A firm click: a scale mark on the dial, every tenth count, a result or a start. */
    fun heavy() = play(VibrationEffect.EFFECT_HEAVY_CLICK, 30)

    /** Three firm pulses: a goal reached, felt without looking (a counter's target). */
    fun long() = vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 90, 120, 90, 240), -1))

    /**
     * A signal people asked for (Morse by vibration): (off, on, off, on…) milliseconds, felt
     * whatever the touch-vibration setting says.
     */
    fun signal(timings: LongArray) {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        val effect = VibrationEffect.createWaveform(timings, -1)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        }
    }

    /** A pattern felt even with the phone on silent (the talk timer's warnings), as an alarm would be. */
    fun alarm(timings: LongArray) {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        val effect = VibrationEffect.createWaveform(timings, -1)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    fun stopSignal() = vibrator?.cancel()

    private fun play(effect: Int, fallbackMs: Long) = vibrate(
        if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(effect)
        else VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE),
    )

    private fun vibrate(vibration: VibrationEffect) {
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        val always = _always.value
        if (Build.VERSION.SDK_INT >= 33) {
            val usage = if (always) VibrationAttributes.USAGE_PHYSICAL_EMULATION else VibrationAttributes.USAGE_TOUCH
            v.vibrate(vibration, VibrationAttributes.createForUsage(usage))
        } else {
            // Before 13 the system applies Touch vibration only to views' own haptics, so check it here.
            if (!always && Settings.System.getInt(resolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
            @Suppress("DEPRECATION")
            v.vibrate(vibration, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
    }
}
