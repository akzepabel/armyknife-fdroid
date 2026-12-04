package de.akzepabel.armyknife.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.timer.TimerItem
import de.akzepabel.armyknife.tools.timer.TimerRepository
import de.akzepabel.armyknife.tools.timer.formatDuration

/**
 * The running timer (a Chronometer counting down, so it ticks without the app) with pause/resume,
 * and the first presets to start one with a tap. Redrawn whenever a timer changes or rings.
 */
class TimerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        manager.updateAppWidget(id, build(context, manager, id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val now = TimerRepository.now()
        when (intent.action) {
            ACTION_START -> {
                val ms = intent.getLongExtra(EXTRA_MS, 0)
                if (ms <= 0) return
                // A busy main timer stays; the preset starts as an extra one beside it.
                val main = TimerRepository.state.value.main
                if (main != null && !main.ringing(now)) TimerRepository.addExtra(ms, "") else TimerRepository.startMain(ms)
            }
            ACTION_TOGGLE -> {
                val t = TimerRepository.state.value.find(intent.getLongExtra(EXTRA_ID, -1)) ?: return
                when {
                    t.ringing(now) -> TimerRepository.remove(t.id)
                    t.running -> TimerRepository.pause(t.id)
                    else -> TimerRepository.resume(t.id)
                }
            }
        }
    }

    companion object {
        /**
         * From these sizes (dp) on, the one-row and the large layout. The one row needs 64 dp of
         * height for its 44 dp pause/stop button and 10 dp padding; below that the small layout
         * (fits in 40 dp) is used, or the button would be cut off.
         */
        private val WIDE = SizeF(250f, 64f)
        private val LARGE = SizeF(250f, 100f)
        private const val ACTION_START = "de.akzepabel.armyknife.widget.TIMER_START"
        private const val ACTION_TOGGLE = "de.akzepabel.armyknife.widget.TIMER_TOGGLE"
        private const val EXTRA_MS = "ms"
        private const val EXTRA_ID = "id"

        fun refresh(context: Context) {
            refreshWidgets(context, TimerWidget::class.java, ::build)
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            val (small, wide, large) = views(context)
            return responsive(manager, id, listOf(SizeF(40f, 40f) to small, WIDE to wide, LARGE to large))
        }

        /** The small, the one-row and the large layout, each built when asked for. */
        internal fun views(context: Context): Triple<() -> RemoteViews, () -> RemoteViews, () -> RemoteViews> {
            val res = localized(context)
            val state = TimerRepository.state.value
            val now = TimerRepository.now()
            // The main timer, else the first extra one; ringing ones first, they need a tap.
            val shown: TimerItem? = state.all.firstOrNull { it.ringing(now) } ?: state.main ?: state.extras.firstOrNull()
            val open = openTool(context, "timer")
            fun label(t: TimerItem) = if (t.talk != null) res.getString(R.string.talk) else t.pomo?.let { res.getString(R.string.pomo_notification, res.getString(it.phase.label)) }
                ?: t.name.ifBlank { res.getString(R.string.timer_named, formatDuration(t.totalMs)) }
            fun RemoteViews.countdown(t: TimerItem) {
                setChronometer(R.id.timer_clock, SystemClock.elapsedRealtime() + t.remaining(now), null, t.running)
                setChronometerCountDown(R.id.timer_clock, true)
            }
            fun RemoteViews.preset(view: Int, index: Int) {
                val ms = state.presets.getOrNull(index)
                setViewVisibility(view, if (ms == null) View.GONE else View.VISIBLE)
                if (ms != null) {
                    setTextViewText(view, formatDuration(ms))
                    setOnClickPendingIntent(view, broadcast(context, TimerWidget::class.java, ACTION_START, index) { putExtra(EXTRA_MS, ms) })
                }
            }

            // The shown timer with its button: pause while it runs, resume when paused, stop when it rings.
            fun RemoteViews.timerRow() {
                setOnClickPendingIntent(R.id.timer_row, open)
                val ringing = shown?.ringing(now) == true
                setTextViewText(R.id.timer_name, shown?.let(::label) ?: res.getString(R.string.tool_timer))
                setViewVisibility(R.id.timer_clock, if (shown != null && !ringing) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.timer_status, if (shown == null || ringing) View.VISIBLE else View.GONE)
                setTextViewText(R.id.timer_status, res.getString(if (ringing) R.string.timer_times_up else R.string.home_ready))
                setViewVisibility(R.id.timer_toggle, if (shown == null) View.GONE else View.VISIBLE)
                if (shown != null) {
                    if (!ringing) countdown(shown)
                    setImageViewResource(R.id.timer_toggle, when {
                        ringing -> R.drawable.ic_widget_stop
                        shown.running -> R.drawable.ic_widget_pause
                        else -> R.drawable.ic_widget_play
                    })
                    setContentDescription(R.id.timer_toggle, res.getString(when {
                        ringing -> R.string.widget_stop
                        shown.running -> R.string.widget_pause
                        else -> R.string.widget_resume
                    }))
                    setOnClickPendingIntent(R.id.timer_toggle, broadcast(context, TimerWidget::class.java, ACTION_TOGGLE, 100) { putExtra(EXTRA_ID, shown.id) })
                }
            }
            val presets = listOf(R.id.preset0, R.id.preset1, R.id.preset2, R.id.preset3)

            fun large() = RemoteViews(context.packageName, R.layout.widget_timer).apply {
                timerRow()
                presets.forEachIndexed { i, v -> preset(v, i) }
            }

            // One row: the timer and two presets while one runs, the timer alone while it rings (its
            // stop button is what's wanted then), else all four presets.
            fun wide() = RemoteViews(context.packageName, R.layout.widget_timer_wide).apply {
                setViewVisibility(R.id.timer_row, if (shown != null) View.VISIBLE else View.GONE)
                if (shown != null) timerRow()
                val ringing = shown?.ringing(now) == true
                presets.forEachIndexed { i, v -> if (ringing || (shown != null && i >= 2)) setViewVisibility(v, View.GONE) else preset(v, i) }
            }

            // Small: the countdown while a timer runs, else two presets.
            fun small() = RemoteViews(context.packageName, R.layout.widget_timer_small).apply {
                val busy = shown != null
                setViewVisibility(R.id.timer_clock, if (busy) View.VISIBLE else View.GONE)
                if (shown != null) {
                    setOnClickPendingIntent(R.id.timer_clock, open)
                    if (shown.ringing(now)) setChronometer(R.id.timer_clock, SystemClock.elapsedRealtime(), null, false) else countdown(shown)
                    setViewVisibility(R.id.preset0, View.GONE)
                    setViewVisibility(R.id.preset1, View.GONE)
                } else {
                    preset(R.id.preset0, 0)
                    preset(R.id.preset1, 1)
                }
            }

            return Triple(::small, ::wide, ::large)
        }
    }
}
