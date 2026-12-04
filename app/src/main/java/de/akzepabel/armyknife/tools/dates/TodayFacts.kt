package de.akzepabel.armyknife.tools.dates

import android.content.res.Resources
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.sun.SunCalc
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** [date] in [calendar], the Chinese one written from its numbers; blank if ICU can't. */
internal fun otherDate(calendar: OtherCalendar, date: LocalDate, res: Resources): String = runCatching {
    calendar.format(date, res.configuration.locales[0]) { month, leap, day, year ->
        res.getString(if (leap) R.string.calendar_chinese_date_leap else R.string.calendar_chinese_date, day, month, year)
    }
}.getOrDefault("")

/** Today's facts in words, for the page and for sharing it. */
internal class TodayFacts(state: DatesState, val today: LocalDate, private val res: Resources, date: (LocalDate) -> String) {
    val locale: Locale = res.configuration.locales[0]
    val a = DateMath.almanac(today)
    private val percentFormat = java.text.NumberFormat.getPercentInstance(locale)
    private fun num(n: Int) = formatNumber(n.toDouble()) ?: "$n"
    private fun dayOf(n: Int, of: Int) = res.getString(R.string.dates_day_of, num(n), num(of))
    private fun inDays(n: Int) = if (n == 0) res.getString(R.string.dates_today_result) else res.getQuantityString(R.plurals.dates_in_days, n, num(n))

    fun percent(n: Int, of: Int): String = percentFormat.format(n.toDouble() / of)
    val headline = date(today)
    val year = dayOf(a.dayOfYear, a.daysInYear)
    val daysLeft = (a.daysInYear - a.dayOfYear).let { res.getQuantityString(R.plurals.dates_days_left, it, num(it)) }
    val quarter = "Q${a.quarter} · " + dayOf(a.dayOfQuarter, a.daysInQuarter)
    val month = today.month.getDisplayName(TextStyle.FULL_STANDALONE, locale) + " · " + dayOf(a.dayOfMonth, a.daysInMonth)
    val weekName = res.getString(R.string.dates_week_of, a.isoWeek, a.weeksInIsoYear)
    val week = dayOf(a.dayOfWeek, 7)
    val holidayLabel = res.getString(R.string.dates_next_holiday) + " · " + (state.state?.short ?: res.getString(R.string.dates_nationwide))
    val holiday: Pair<String, String> = Holidays.next(today, state.state)?.let { (d, h) ->
        (h.name(res, locale) + (state.state?.let { land -> h.noteIn(land)?.let { " · ${res.getString(it)}" } } ?: "")) to
            (date(d) + " · " + inDays(java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt()))
    } ?: (res.getString(R.string.dates_holidays_no_data) to "")
    val season: Pair<String, String> = SunCalc.nextSeason(today.atStartOfDay(ZoneId.systemDefault())).let { s ->
        val d = s.at.toLocalDate()
        res.getStringArray(R.array.sun_seasons_north)[s.quarter] to date(d) + " · " + inDays(java.time.temporal.ChronoUnit.DAYS.between(today, d).toInt())
    }
    val calendars: List<Pair<OtherCalendar, String>> =
        OtherCalendar.entries.filter { it.primary || state.calendarsOpen }.map { it to otherDate(it, today, res) }

    fun text(): String = listOf(
        headline,
        "$year (${percent(a.dayOfYear, a.daysInYear)}) · $daysLeft",
        res.getString(R.string.dates_quarter) + ": " + quarter,
        res.getString(R.string.dates_month) + ": " + month,
        "$weekName · $week",
        holidayLabel + ": " + holiday.first + ", " + holiday.second,
        res.getString(R.string.dates_next_season) + ": " + season.first + ", " + season.second,
    ).plus(calendars.map { (c, d) -> res.getString(c.title) + ": " + d })
        .plus(Instant.now().let { now -> TimeCount.entries.map { res.getString(it.title) + ": " + it.format(now, locale) } })
        .joinToString("\n")
}
