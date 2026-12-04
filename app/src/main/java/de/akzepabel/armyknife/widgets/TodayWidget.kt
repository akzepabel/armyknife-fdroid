package de.akzepabel.armyknife.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.dates.DatesStore
import de.akzepabel.armyknife.tools.dates.SchoolHolidays
import de.akzepabel.armyknife.tools.dates.TodayFacts
import de.akzepabel.armyknife.tools.dates.schoolPeriodTitle
import de.akzepabel.armyknife.tools.dates.schoolStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Today, as on the Dates tool's Today tab: the date and calendar week; in one wide row, also the
 * next public holiday; large, also the day of the year with a bar and, when a state is chosen in
 * Dates, the next school holidays there. Redrawn just after midnight, when the state changes and when the clock, the
 * zone or the language does.
 */
class TodayWidget : AppWidgetProvider() {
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
        context.getSystemService(AlarmManager::class.java).cancel(broadcast(context, TodayWidget::class.java, ACTION_TICK, 0))
    }

    companion object {
        private const val ACTION_TICK = "de.akzepabel.armyknife.widget.TODAY_TICK"

        fun refresh(context: Context) {
            if (refreshWidgets(context, TodayWidget::class.java, ::build)) scheduleNext(context)
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            val (small, wide, medium, large) = views(context)
            return responsive(
                manager, id,
                listOf(SizeF(40f, 40f) to small, SizeF(250f, 40f) to wide, SizeF(100f, 150f) to medium, SizeF(250f, 100f) to large),
            )
        }

        /** The 2×1, 4×1, 2×2 and 4×2 layouts, each built when asked for. */
        internal fun views(context: Context): Layouts {
            val res = localized(context)
            val locale = res.resources.configuration.locales[0]
            fun format(skeleton: String) = DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            val today = LocalDate.now()
            val state = DatesStore.state.value
            val short = format("EEEdMMM")
            // In the rows, dates without the weekday, so the names keep their room.
            val rowDate = format("dMMM")
            val facts = TodayFacts(state, today, res.resources, rowDate::format)
            val a = facts.a
            val week = res.getString(R.string.dates_week, a.isoWeek)
            val open = openTool(context, "dates?open=today")

            fun small() = RemoteViews(context.packageName, R.layout.widget_today_small).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.date, short.format(today))
                setTextViewText(R.id.week, week)
            }

            fun RemoteViews.holiday() {
                setTextViewText(R.id.holiday_name, facts.holiday.first)
                setTextViewText(R.id.holiday_when, facts.holiday.second)
                setContentDescription(R.id.holiday_icon, facts.holidayLabel)
            }

            fun wide() = RemoteViews(context.packageName, R.layout.widget_today_wide).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.date, format("EEEEdMMMM").format(today))
                setTextViewText(R.id.week, week)
                holiday()
            }

            fun medium() = RemoteViews(context.packageName, R.layout.widget_today_medium).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.weekday, format("EEEE").format(today))
                setTextViewText(R.id.day, format("d").format(today))
                setTextViewText(R.id.month, today.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale))
                setTextViewText(R.id.week, week)
            }

            fun large() = RemoteViews(context.packageName, R.layout.widget_today).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.date, format("EEEEdMMMMyyyy").format(today))
                setTextViewText(R.id.week, week)
                setTextViewText(R.id.day_of_year, facts.year)
                setTextViewText(R.id.year_percent, facts.percent(a.dayOfYear, a.daysInYear))
                setProgressBar(R.id.year_bar, a.daysInYear, a.dayOfYear, false)
                holiday()
                val region = state.state
                val period = region?.let { SchoolHolidays.load(context).next(it, today) }
                setViewVisibility(R.id.school_row, if (region != null) View.VISIBLE else View.GONE)
                if (region != null) {
                    setTextViewText(
                        R.id.school_name,
                        period?.let { schoolPeriodTitle(it, res.resources) } ?: res.getString(R.string.dates_school_no_region_data),
                    )
                    setTextViewText(R.id.school_when, period?.let { schoolStatus(it, today, res.resources, rowDate::format) }.orEmpty())
                    setContentDescription(R.id.school_icon, res.getString(R.string.dates_school_title))
                }
            }

            return Layouts(::small, ::wide, ::medium, ::large)
        }

        internal data class Layouts(
            val small: () -> RemoteViews,
            val wide: () -> RemoteViews,
            val medium: () -> RemoteViews,
            val large: () -> RemoteViews,
        )

        /** Just after midnight, for the new day. Not a wake-up alarm: it redraws when the screen is on. */
        private fun scheduleNext(context: Context) {
            val zone = ZoneId.systemDefault()
            val midnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, midnight, 60_000, broadcast(context, TodayWidget::class.java, ACTION_TICK, 0))
        }
    }
}
