package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log

/** Plays the IPA letters' recordings (assets/ipa, credited in assets/licenses/ipa-audio.txt); a new one, or [stop], ends the last. */
class IpaSound(private val context: Context) {
    private var player: MediaPlayer? = null

    fun play(symbol: String) {
        stop()
        player = runCatching {
            context.assets.openFd(Ipa.soundAsset(symbol)).use { file ->
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                    setOnCompletionListener { stop() }
                    prepare()
                    start()
                }
            }
        }.onFailure { Log.w("IpaSound", "Could not play $symbol", it) }.getOrNull()
    }

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
    }
}
