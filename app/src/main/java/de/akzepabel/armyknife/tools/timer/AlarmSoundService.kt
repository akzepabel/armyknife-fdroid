package de.akzepabel.armyknife.tools.timer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Plays the chosen [TimerSound] (looping, on the alarm volume) and vibrates while a timer is ringing.
 * The app rings itself rather than relying on a notification sound, which is silent when
 * notifications are off, the channel is muted, or a phone maker mutes notification audio.
 * Stops when no timer is ringing any more, or by itself after [MAX_RING_MS].
 */
class AlarmSoundService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    // After the time limit, go quiet but leave the "Time's up" notification (and its Stop) showing.
    private val timeout = Runnable {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(TimerReceiver.EXTRA_ID, -1) ?: -1
        val timer = TimerRepository.state.value.find(id) ?: TimerRepository.state.value.all.firstOrNull()
        val notification = TimerScheduler.ringingNotificationFor(this, timer)
        ServiceCompat.startForeground(
            this,
            TimerScheduler.notificationId(timer?.id ?: id),
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        if (player == null) startRinging()
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, MAX_RING_MS)
        return START_NOT_STICKY
    }

    private fun startRinging() {
        player = TimerSound.play(this, TimerSound.get(this), loop = true) ?: TimerSound.play(this, TimerSound.PHONE, loop = true)

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        val pattern = longArrayOf(0, 600, 400, 600, 1200)
        vibrator?.vibrate(
            VibrationEffect.createWaveform(pattern, 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        player?.runCatching { stop(); release() }
        player = null
        vibrator?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmSound"
        private const val MAX_RING_MS = 3 * 60_000L

        fun start(context: Context, id: Long) {
            val intent = Intent(context, AlarmSoundService::class.java).putExtra(TimerReceiver.EXTRA_ID, id)
            // Allowed from the alarm broadcast (exact alarms are exempt) and from the app itself.
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { Log.w(TAG, "Could not start alarm sound", it) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmSoundService::class.java))
        }
    }
}
