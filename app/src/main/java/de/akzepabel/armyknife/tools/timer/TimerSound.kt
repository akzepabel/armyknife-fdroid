package de.akzepabel.armyknife.tools.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import de.akzepabel.armyknife.R

/**
 * What a finished timer rings with: the phone's alarm sound, or one of the app's own
 * (res/raw, made by data/sounds/make_sounds.py). One choice for all timers, kept in "timer_ui".
 */
enum class TimerSound(val key: String, val label: Int, private val raw: Int?) {
    PHONE("phone", R.string.timer_sound_phone, null),
    ROOSTER("rooster", R.string.timer_sound_rooster, R.raw.timer_rooster),
    SIREN("siren", R.string.timer_sound_siren, R.raw.timer_siren),
    BEEPS("beeps", R.string.timer_sound_beeps, R.raw.timer_beeps);

    fun uri(context: Context): Uri? = raw?.let { "android.resource://${context.packageName}/$it".toUri() }
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("timer_ui", Context.MODE_PRIVATE)

        fun get(context: Context): TimerSound = prefs(context).getString("sound", null).let { k -> entries.firstOrNull { it.key == k } } ?: PHONE

        fun set(context: Context, sound: TimerSound) = prefs(context).edit { putString("sound", sound.key) }

        /** A player for [sound] on the alarm volume, started; null when it can't play. */
        fun play(context: Context, sound: TimerSound, loop: Boolean): MediaPlayer? {
            val uri = sound.uri(context) ?: return null
            return runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(context, uri)
                    isLooping = loop
                    prepare()
                    start()
                }
            }.onFailure { Log.w("TimerSound", "Could not play $sound", it) }.getOrNull()
        }
    }
}

/** Plays a few seconds of a sound to choose by; a new one, or [stop], ends the last. */
class TimerSoundPreview(private val context: Context) {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val end = Runnable { stop() }

    fun play(sound: TimerSound) {
        stop()
        // looped, so the short beeps and the rooster's pause come round once more; the phone's own sound may be long
        player = TimerSound.play(context, sound, loop = true)
        handler.postDelayed(end, PREVIEW_MS)
    }

    fun stop() {
        handler.removeCallbacks(end)
        player?.runCatching { stop(); release() }
        player = null
    }

    private companion object {
        const val PREVIEW_MS = 4_000L
    }
}
