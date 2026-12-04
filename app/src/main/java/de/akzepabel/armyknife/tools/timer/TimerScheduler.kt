package de.akzepabel.armyknife.tools.timer

import de.akzepabel.armyknife.widgets.TimerWidget
import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.net.toUri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import de.akzepabel.armyknife.MainActivity
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.TOOL_URI

/**
 * Mirrors [TimersState] into the system: one exact alarm-clock alarm and one countdown
 * notification per running timer, a "Time's up" notification per ringing timer, nothing for
 * paused or removed ones. Idempotent, so it simply runs after every change. The ringing sound
 * itself comes from [AlarmSoundService], started when an alarm fires.
 */
object TimerScheduler {
    private const val CHANNEL_RUNNING = "timer_running"
    // Silent: AlarmSoundService makes the sound. ("timer_alarm" was the old channel that rang itself.)
    private const val CHANNEL_ALARM = "timer_ringing"
    private const val OLD_CHANNEL_ALARM = "timer_alarm"
    private const val KNOWN_IDS = "known_ids"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, context.getString(R.string.timer_channel_running), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.timer_channel_running_desc)
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, context.getString(R.string.timer_channel_finished), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.timer_channel_finished_desc)
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.deleteNotificationChannel(OLD_CHANNEL_ALARM)
    }

    fun sync(context: Context, state: TimersState, now: Long) {
        val prefs = context.getSharedPreferences("timer_scheduler", Context.MODE_PRIVATE)
        val previous = prefs.getStringSet(KNOWN_IDS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        val current = state.all.map { it.id }.toSet()

        for (id in previous - current) {
            cancelAlarm(context, id)
            NotificationManagerCompat.from(context).cancel(notificationId(id))
        }
        for (t in state.all) {
            when {
                t.ringing(now) -> notify(context, t, ringingNotification(context, t))
                t.running -> {
                    // A talk timer wakes at its warnings and its end; past the end nothing is left to arm.
                    val at = if (t.talk != null) t.nextTalkSignal(now) else t.endsAt
                    if (at != null) scheduleAlarm(context, t.id, at) else cancelAlarm(context, t.id)
                    notify(context, t, runningNotification(context, t, now))
                }
                else -> {
                    cancelAlarm(context, t.id)
                    NotificationManagerCompat.from(context).cancel(notificationId(t.id))
                }
            }
        }
        prefs.edit { putStringSet(KNOWN_IDS, current.map { it.toString() }.toSet()) }
        if (state.all.none { it.ringing(now) }) AlarmSoundService.stop(context)
    }

    /** Called by the alarm: the timer just hit zero. Rings until stopped. */
    fun ring(context: Context, id: Long) {
        // A broadcast already in flight may arrive after Pause, Restart or +1 min.
        if (TimerRepository.state.value.find(id)?.ringing(TimerRepository.now()) != true) return
        AlarmSoundService.start(context, id)
        TimerWidget.refresh(context)
    }

    fun notificationId(id: Long) = 1000 + id.toInt()

    fun ringingNotificationFor(context: Context, t: TimerItem?): Notification =
        if (t != null) ringingNotification(context, t)
        else NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setContentTitle(context.getString(R.string.timer_times_up))
            .setContentIntent(openTimer(context))
            .build()

    /** A timer's name for notifications and the widget; a Pomodoro timer says its phase. */
    fun label(context: Context, t: TimerItem) = if (t.talk != null) context.getString(R.string.talk) else t.pomo?.let { context.getString(R.string.pomo_notification, context.getString(it.phase.label)) }
        ?: t.name.ifBlank { context.getString(R.string.timer_named, formatDuration(t.totalMs)) }

    private fun scheduleAlarm(context: Context, id: Long, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val fire = alarmIntent(context, id)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        } else {
            // An alarm clock is exact, survives Doze, and shows the clock icon in the status bar.
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openTimer(context)), fire)
        }
    }

    private fun cancelAlarm(context: Context, id: Long) =
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, id))

    private fun alarmIntent(context: Context, id: Long) = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_FIRE).putExtra(TimerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent(context: Context, id: Long) = PendingIntent.getBroadcast(
        context,
        10_000 + id.toInt(),
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_STOP).putExtra(TimerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun pauseIntent(context: Context, id: Long) = PendingIntent.getBroadcast(
        context,
        20_000 + id.toInt(),
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_PAUSE).putExtra(TimerReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openTimer(context: Context) = PendingIntent.getActivity(
        context,
        0,
        Intent(Intent.ACTION_VIEW, (TOOL_URI + "timer").toUri(), context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun runningNotification(context: Context, t: TimerItem, now: Long): Notification {
        // A talk over its time counts up from its end.
        val over = t.talk != null && now >= t.endsAt!!
        return NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setColor(0xFFC4502F.toInt())
            .setContentTitle(label(context, t))
            .setContentText(
                if (over) context.getString(R.string.talk_over)
                else context.getString(R.string.timer_ends_at, android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(t.endsAt!!))),
            )
            .setWhen(t.endsAt)
            .setUsesChronometer(true)
            .setChronometerCountDown(!over)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openTimer(context))
            .addAction(0, context.getString(R.string.action_pause), pauseIntent(context, t.id))
            .addAction(0, context.getString(R.string.timer_cancel), stopIntent(context, t.id))
            .build()
    }

    private fun ringingNotification(context: Context, t: TimerItem): Notification =
        NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification_timer)
            .setColor(0xFFC4502F.toInt())
            .setContentTitle(context.getString(R.string.timer_times_up))
            .setContentText(label(context, t))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(openTimer(context))
            .setDeleteIntent(stopIntent(context, t.id))
            .addAction(0, context.getString(R.string.action_stop), stopIntent(context, t.id))
            .build()

    private fun notify(context: Context, t: TimerItem, n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(context).notify(notificationId(t.id), n)
    }
}
