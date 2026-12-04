package de.akzepabel.armyknife.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.WorldClockStore
import de.akzepabel.armyknife.tools.worldclock.hereName
import de.akzepabel.armyknife.tools.worldclock.isWorkingHours
import de.akzepabel.armyknife.tools.worldclock.zoneShort
import java.time.Instant
import java.time.ZoneId

/**
 * Cities and their time. The clocks are TextClocks, so they tick on the home screen without the
 * app waking up; the badges (day, working hours, night) and the summer-time sun are redrawn at the
 * next half hour, when they can next change.
 */
class WorldClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
        scheduleNext(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        manager.updateAppWidget(id, build(context, manager, id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_LOCALE_CHANGED -> refresh(context)
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(broadcast(context, WorldClockWidget::class.java, ACTION_TICK, 0))
    }

    companion object {
        /** From this size (dp) on, the large layout. */
        private val SIZE = 250f to 100f
        private const val ACTION_TICK = "de.akzepabel.armyknife.widget.WORLD_CLOCK_TICK"
        private val Rows = listOf(
            RowIds(R.id.row0, R.id.row0_badge, R.id.row0_icon, R.id.row0_name, R.id.row0_dst, R.id.row0_sub, R.id.row0_clock),
            RowIds(R.id.row1, R.id.row1_badge, R.id.row1_icon, R.id.row1_name, R.id.row1_dst, R.id.row1_sub, R.id.row1_clock),
            RowIds(R.id.row2, R.id.row2_badge, R.id.row2_icon, R.id.row2_name, R.id.row2_dst, R.id.row2_sub, R.id.row2_clock),
        )

        private data class RowIds(val row: Int, val badge: Int, val icon: Int, val name: Int, val dst: Int, val sub: Int, val clock: Int)

        fun refresh(context: Context) {
            if (refreshWidgets(context, WorldClockWidget::class.java, ::build)) scheduleNext(context)
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            val (small, large) = views(context)
            return responsive(manager, id, SIZE.first, SIZE.second, small, large)
        }

        /** The small and the large layout, each built when asked for. */
        internal fun views(context: Context): Pair<() -> RemoteViews, () -> RemoteViews> {
            val res = localized(context)
            val locale = res.resources.configuration.locales[0]
            val now = Instant.now()
            val here = ZoneId.systemDefault()
            val cities = WorldClockStore.cities.value
            val open = openTool(context, "worldclock")

            fun large() = RemoteViews(context.packageName, R.layout.widget_worldclock).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                // No cities: the one row shows here.
                val shown = cities.take(3).map { it.name(locale) to ZoneId.of(it.zone) }.ifEmpty { listOf(hereName(here, locale) to here) }
                Rows.forEachIndexed { i, ids ->
                    val (name, zone) = shown.getOrNull(i) ?: run { setViewVisibility(ids.row, View.GONE); return@forEachIndexed }
                    setViewVisibility(ids.row, View.VISIBLE)
                    val hour = now.atZone(zone).hour
                    val day = hour in 6 until 20
                    val working = isWorkingHours(now, zone)
                    setInt(ids.badge, "setBackgroundResource", if (day) R.drawable.widget_badge_day else R.drawable.widget_badge_night)
                    setImageViewResource(ids.icon, if (working) R.drawable.ic_widget_desk else if (day) R.drawable.ic_widget_sun else R.drawable.ic_widget_moon)
                    setContentDescription(ids.icon, res.getString(if (working) R.string.worldclock_day_working else if (day) R.string.worldclock_day else R.string.worldclock_night))
                    setTextViewText(ids.name, name)
                    val summer = zone.rules.isDaylightSavings(now)
                    setViewVisibility(ids.dst, if (summer) View.VISIBLE else View.GONE)
                    setContentDescription(ids.dst, res.getString(R.string.worldclock_on_summer_time))
                    setTextViewText(ids.sub, zoneShort(zone, now, locale))
                    setString(ids.clock, "setTimeZone", zone.id)
                }
            }

            fun small() = RemoteViews(context.packageName, R.layout.widget_worldclock_small).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.here_name, hereName(here, locale))
                listOf(R.id.small0 to (R.id.small0_name to R.id.small0_clock), R.id.small1 to (R.id.small1_name to R.id.small1_clock)).forEachIndexed { i, (row, v) ->
                    val city = cities.getOrNull(i)
                    setViewVisibility(row, if (city == null) View.GONE else View.VISIBLE)
                    if (city != null) {
                        setTextViewText(v.first, city.name(locale))
                        setString(v.second, "setTimeZone", city.zone)
                    }
                }
            }

            return ::small to ::large
        }

        /** The next half hour: when a city's day, night or working hours can begin or end. */
        private fun scheduleNext(context: Context) {
            val now = System.currentTimeMillis()
            val half = 30 * 60_000L
            val next = (now / half + 1) * half + 5_000
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, next, 60_000, broadcast(context, WorldClockWidget::class.java, ACTION_TICK, 0))
        }
    }
}
