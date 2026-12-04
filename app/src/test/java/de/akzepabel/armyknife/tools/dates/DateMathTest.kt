package de.akzepabel.armyknife.tools.dates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DateMathTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun seventyDaysToChristmasEve() {
        val s = DateMath.between(d("2026-10-15"), d("2026-12-24"))
        assertEquals(70, s.days)
        assertEquals(10, s.weeks)
        assertEquals(0, s.weekRestDays)
        assertEquals(Triple(0, 2, 9), Triple(s.years, s.months, s.monthRestDays))
        assertEquals(50, s.workingDays)
    }

    @Test fun backwardsIsNegativeButCountsTheSame() {
        val fwd = DateMath.between(d("2026-10-15"), d("2026-12-24"))
        val back = DateMath.between(d("2026-12-24"), d("2026-10-15"))
        assertEquals(-70, back.days)
        assertEquals(fwd.copy(days = -70), back)
    }

    @Test fun workingDaysSkipWeekends() {
        // Friday to Monday: only the Monday counts.
        assertEquals(1, DateMath.workingDays(d("2026-10-16"), d("2026-10-19")))
        // Saturday to Sunday: none.
        assertEquals(0, DateMath.workingDays(d("2026-10-17"), d("2026-10-18")))
        assertEquals(0, DateMath.workingDays(d("2026-10-15"), d("2026-10-15")))
        // A whole year from a Thursday: 52 weeks and a day, that day a Friday.
        assertEquals(261, DateMath.workingDays(d("2026-01-01"), d("2027-01-01")))
    }

    @Test fun leapDaysCount() {
        assertEquals(29, DateMath.between(d("2028-02-01"), d("2028-03-01")).days)
        assertEquals(366, DateMath.between(d("2028-01-01"), d("2029-01-01")).days)
    }

    @Test fun monthsKeepTheDayOrTakeTheLastOne() {
        assertEquals(d("2027-02-28"), DateMath.add(d("2027-01-31"), 1, DateUnit.Months))
        assertEquals(d("2028-02-29"), DateMath.add(d("2028-01-31"), 1, DateUnit.Months))
        assertEquals(d("2026-09-30"), DateMath.add(d("2026-10-31"), -1, DateUnit.Months))
    }

    @Test fun addingDaysAndWeeks() {
        assertEquals(d("2027-01-13"), DateMath.add(d("2026-10-15"), 90, DateUnit.Days))
        assertEquals(d("2026-10-01"), DateMath.add(d("2026-10-15"), -2, DateUnit.Weeks))
    }

    @Test fun isoWeeksAroundNewYear() {
        assertEquals(42, DateMath.isoWeek(d("2026-10-15")))
        // 1 January 2027 is a Friday, so it still belongs to 2026's week 53.
        assertEquals(53, DateMath.isoWeek(d("2027-01-01")))
        assertEquals(1, DateMath.isoWeek(d("2027-01-04")))
        // 29 December 2025 is a Monday in week 1 of 2026.
        assertEquals(1, DateMath.isoWeek(d("2025-12-29")))
    }

    @Test fun pickingTodayFollowsTodayAgain() {
        val today = d("2026-10-15")
        assertNull(DatesState.stored(today, today))
        assertEquals(d("2026-10-16"), DatesState.stored(d("2026-10-16"), today))
    }

    @Test fun resultFromTodayOrAStartDate() {
        val today = d("2026-10-15")
        assertEquals(d("2027-01-13"), DatesState(amount = 90).result(today))
        assertEquals(d("2026-07-17"), DatesState(amount = 90, earlier = true).result(today))
        assertEquals(d("2027-01-15"), DatesState(start = d("2026-12-15"), amount = 1, unit = DateUnit.Months).result(today))
    }

    @Test fun almanacOfAnAutumnDay() {
        val a = DateMath.almanac(d("2026-11-03"))
        assertEquals(307, a.dayOfYear)
        assertEquals(365, a.daysInYear)
        assertEquals(4, a.quarter)
        assertEquals(34, a.dayOfQuarter)
        assertEquals(92, a.daysInQuarter)
        assertEquals(3, a.dayOfMonth)
        assertEquals(30, a.daysInMonth)
        assertEquals(45, a.isoWeek)
        assertEquals(53, a.weeksInIsoYear)
        assertEquals(2, a.dayOfWeek) // Tuesday
        assertEquals(false, a.leapYear)
    }

    @Test fun almanacInALeapYear() {
        val a = DateMath.almanac(d("2028-02-29"))
        assertEquals(60, a.dayOfYear)
        assertEquals(366, a.daysInYear)
        assertEquals(60, a.dayOfQuarter)
        assertEquals(91, a.daysInQuarter)
        assertEquals(true, a.leapYear)
    }

    @Test fun almanacWeeksAroundNewYear() {
        // 1 January 2027 is a Friday: still week 53 of 2026's week-based year.
        assertEquals(53, DateMath.almanac(d("2026-12-31")).isoWeek)
        assertEquals(53, DateMath.almanac(d("2027-01-01")).isoWeek)
        assertEquals(53, DateMath.almanac(d("2027-01-01")).weeksInIsoYear)
        assertEquals(1, DateMath.almanac(d("2027-01-04")).isoWeek)
        assertEquals(52, DateMath.almanac(d("2027-01-04")).weeksInIsoYear)
    }
}
