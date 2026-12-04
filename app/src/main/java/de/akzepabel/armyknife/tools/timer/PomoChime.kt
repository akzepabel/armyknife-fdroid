package de.akzepabel.armyknife.tools.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import de.akzepabel.armyknife.R

/** Two bell tones between Pomodoro phases, once, on the alarm volume (the notification sound may be off). */
object PomoChime {
    fun play(context: Context, done: () -> Unit = {}) {
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        fun finish(player: MediaPlayer?) {
            if (finished) return
            finished = true
            player?.runCatching { release() }
            done()
        }
        val player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                context.resources.openRawResourceFd(R.raw.timer_chime).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                prepare()
            }
        }.onFailure { Log.w("PomoChime", "Could not play the chime", it) }.getOrNull()
        if (player == null) return done()
        player.setOnCompletionListener { finish(it) }
        player.start()
        // In case completion never comes, the broadcast must still end.
        handler.postDelayed({ finish(player) }, 5_000)
    }
}
