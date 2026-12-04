package de.akzepabel.armyknife.tools.stopwatch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import de.akzepabel.armyknife.MainActivity
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.TOOL_URI

/**
 * While the stopwatch runs, an ongoing notification counts along (the system's chronometer, so
 * nothing in the app has to tick) and offers Lap and Stop, also on the lock screen.
 */
object StopwatchNotifier {
    private const val CHANNEL = "stopwatch_running"
    private const val ID = 900

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.stopwatch_channel), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.stopwatch_channel_desc)
                setShowBadge(false)
            },
        )
    }

    fun update(context: Context, s: StopwatchState, now: Long) {
        val nm = NotificationManagerCompat.from(context)
        if (!s.running) return nm.cancel(ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        // The chronometer counts from a wall-clock start: now minus what has run so far.
        val startedWall = System.currentTimeMillis() - s.elapsed(now)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_stopwatch)
            .setColor(0xFF5865F2.toInt())
            .setContentTitle(context.getString(R.string.tool_stopwatch))
            .setContentText(context.getString(R.string.stopwatch_lap, s.laps.size + 1))
            .setWhen(startedWall)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0,
                    Intent(Intent.ACTION_VIEW, (TOOL_URI + "stopwatch").toUri(), context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .addAction(0, context.getString(R.string.action_lap), action(context, StopwatchReceiver.ACTION_LAP))
            .addAction(0, context.getString(R.string.action_stop), action(context, StopwatchReceiver.ACTION_STOP))
            .build()
        nm.notify(ID, n)
    }

    private fun action(context: Context, action: String) = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, StopwatchReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** The notification's Lap and Stop. */
class StopwatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_LAP -> StopwatchStore.lap()
            ACTION_STOP -> if (StopwatchStore.state.value.running) StopwatchStore.toggle()
        }
    }

    companion object {
        const val ACTION_LAP = "de.akzepabel.armyknife.stopwatch.LAP"
        const val ACTION_STOP = "de.akzepabel.armyknife.stopwatch.STOP"
    }
}
