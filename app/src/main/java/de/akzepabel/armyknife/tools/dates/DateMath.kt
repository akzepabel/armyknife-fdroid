package de.akzepabel.armyknife.tools.dates

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import kotlin.math.abs

/**
 * Where a date stands in its year, quarter, month and ISO week: each as "day x of y".
 * Quarters are Q1 January–March … Q4 October–December.
 */
data class Almanac(
    val dayOfYear: Int,
    val daysInYear: Int,
    val quarter: Int,
    val dayOfQuarter: Int,
    val daysInQuarter: Int,
    val dayOfMonth: Int,
    val daysInMonth: Int,
    val isoWeek: Int,
    val weeksInIsoYear: Int,
    val dayOfWeek: Int,
    val leapYear: Boolean,
)

enum class DateUnit { Days, WorkingDays, Weeks, Months, Years }

/**
 * How far apart two dates are, in the ways people count: [days] (negative when the second date is
 * earlier), whole weeks and the days left over, years/months/days by the calendar, and working
 * days (Monday to Friday, or to Saturday) after the first date up to and including the second.
 */
data class Span(
    val days: Long,
    val weeks: Long,
    val weekRestDays: Long,
    val years: Int,
    val months: Int,
    val monthRestDays: Int,
    val workingDays: Long,
)

object DateMath {
    /**
     * The span from [a] to [b]. With [bothDays] the first day counts too (a holiday from Monday to
     * Friday is five days, not four). Working days leave out the public holidays of [state], and
     * take in Saturdays with [saturdays].
     */
    fun between(a: LocalDate, b: LocalDate, bothDays: Boolean = false, state: HolidayPlace? = null, saturdays: Boolean = false): Span {
        val days = ChronoUnit.DAYS.between(a, b)
        val extra = if (bothDays) 1 else 0
        val n = abs(days) + extra
        val p = Period.between(minOf(a, b), maxOf(a, b))
        return Span(if (days < 0) -n else n, n / 7, n % 7, p.years, p.months, p.days + extra, workingDays(a, b, bothDays, state, saturdays))
    }

    /**
     * Monday-to-Friday days (to Saturday with [saturdays]) after the earlier date (from it, with
     * [bothDays]), up to and including the later one, less the public holidays of [state] that fall on them.
     */
    fun workingDays(a: LocalDate, b: LocalDate, bothDays: Boolean = false, state: HolidayPlace? = null, saturdays: Boolean = false): Long {
        val first = minOf(a, b)
        val start = if (bothDays) first.minusDays(1) else first
        val n = abs(ChronoUnit.DAYS.between(start, maxOf(a, b)))
        // Whole weeks hold five (six) each; walk the few days left over.
        var count = n / 7 * (if (saturdays) 6 else 5)
        var d = start.plusDays(n / 7 * 7)
        repeat((n % 7).toInt()) {
            d = d.plusDays(1)
            if (isWorkday(d, saturdays)) count++
        }
        val holidays = Holidays.between(start.plusDays(1), maxOf(a, b), state).count { isWorkday(it.first, saturdays) }
        return count - holidays
    }

    fun isWorkday(d: LocalDate, saturdays: Boolean = false) =
        d.dayOfWeek != DayOfWeek.SUNDAY && (saturdays || d.dayOfWeek != DayOfWeek.SATURDAY)

    /**
     * [date] moved by [n] working days (back when negative), skipping Sundays, Saturdays unless
     * [saturdays], and the holidays of [state].
     */
    fun addWorkingDays(date: LocalDate, n: Long, state: HolidayPlace? = null, saturdays: Boolean = false): LocalDate {
        val step = if (n < 0) -1L else 1L
        var left = abs(n)
        var d = date
        var holidays = emptySet<LocalDate>()
        var holidayYear = Int.MIN_VALUE
        while (left > 0) {
            d = d.plusDays(step)
            if (state != null && d.year != holidayYear) {
                holidayYear = d.year
                holidays = Holidays.of(d.year, state).keys
            }
            if (isWorkday(d, saturdays) && d !in holidays) left--
        }
        return d
    }

    /**
     * [date] moved by [amount] [unit]s (back in time when negative). A month on keeps the day, or
     * takes the month's last one when it is shorter: 31 January + 1 month = 28 February.
     */
    fun add(date: LocalDate, amount: Long, unit: DateUnit, state: HolidayPlace? = null, saturdays: Boolean = false): LocalDate = when (unit) {
        DateUnit.Days -> date.plusDays(amount)
        DateUnit.WorkingDays -> addWorkingDays(date, amount, state, saturdays)
        DateUnit.Weeks -> date.plusWeeks(amount)
        DateUnit.Months -> date.plusMonths(amount)
        DateUnit.Years -> date.plusYears(amount)
    }

    fun almanac(date: LocalDate): Almanac {
        val quarter = (date.monthValue - 1) / 3 + 1
        val quarterStart = LocalDate.of(date.year, (quarter - 1) * 3 + 1, 1)
        return Almanac(
            dayOfYear = date.dayOfYear,
            daysInYear = date.lengthOfYear(),
            quarter = quarter,
            dayOfQuarter = ChronoUnit.DAYS.between(quarterStart, date).toInt() + 1,
            daysInQuarter = ChronoUnit.DAYS.between(quarterStart, quarterStart.plusMonths(3)).toInt(),
            dayOfMonth = date.dayOfMonth,
            daysInMonth = date.lengthOfMonth(),
            isoWeek = isoWeek(date),
            // The ISO week-based year the week belongs to, which differs from the calendar year around New Year.
            weeksInIsoYear = date.range(IsoFields.WEEK_OF_WEEK_BASED_YEAR).maximum.toInt(),
            dayOfWeek = date.dayOfWeek.value,
            leapYear = date.isLeapYear,
        )
    }

    /** The ISO week number (Kalenderwoche), as used in Germany: weeks start on Monday, week 1 holds the first Thursday. */
    fun isoWeek(date: LocalDate): Int = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
}
