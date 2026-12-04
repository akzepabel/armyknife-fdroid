package de.akzepabel.armyknife.tools.dates

import de.akzepabel.armyknife.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidaysTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun easterSundays() {
        assertEquals(d("2024-03-31"), Holidays.easter(2024))
        assertEquals(d("2025-04-20"), Holidays.easter(2025))
        assertEquals(d("2026-04-05"), Holidays.easter(2026))
        assertEquals(d("2027-03-28"), Holidays.easter(2027))
        assertEquals(d("2038-04-25"), Holidays.easter(2038)) // the latest possible
    }

    @Test fun movableFeastsFollowEaster() {
        val by = Holidays.of(2026, Bundesland.BY)
        assertEquals(Holiday.GoodFriday, by[d("2026-04-03")])
        assertEquals(Holiday.Ascension, by[d("2026-05-14")])
        assertEquals(Holiday.WhitMonday, by[d("2026-05-25")])
        assertEquals(Holiday.CorpusChristi, by[d("2026-06-04")])
    }

    @Test fun statesHaveTheirOwn() {
        assertTrue(d("2026-10-31") in Holidays.of(2026, Bundesland.SN))
        assertFalse(d("2026-10-31") in Holidays.of(2026, Bundesland.BY))
        assertTrue(d("2026-11-01") in Holidays.of(2026, Bundesland.BY))
        assertTrue(d("2026-03-08") in Holidays.of(2026, Bundesland.BE))
        assertEquals(Holiday.Repentance, Holidays.of(2026, Bundesland.SN)[d("2026-11-18")])
        assertEquals(Holiday.Repentance, Holidays.of(2027, Bundesland.SN)[d("2027-11-17")])
    }

    @Test fun localHolidaysAreListedButNotCounted() {
        val peace = d("2027-08-08")
        assertEquals(peace to Holiday.PeaceFestival, Holidays.listedBetween(peace, peace, Bundesland.BY).single { it.second == Holiday.PeaceFestival })
        assertEquals(R.string.holiday_local_peace_festival, Holiday.PeaceFestival.noteIn(Bundesland.BY))
        assertFalse(peace in Holidays.of(2027, Bundesland.BY))
        val corpus = Holidays.easter(2027).plusDays(60)
        for ((state, note) in listOf(Bundesland.SN to R.string.holiday_local_corpus_sn, Bundesland.TH to R.string.holiday_local_corpus_th)) {
            assertEquals(corpus to Holiday.CorpusChristi, Holidays.listedBetween(corpus, corpus, state).single())
            assertEquals(note, Holiday.CorpusChristi.noteIn(state))
            assertFalse(corpus in Holidays.of(2027, state))
            assertEquals(1, DateMath.workingDays(corpus.minusDays(1), corpus, state = state))
        }
        assertEquals(Holiday.Assumption, Holidays.of(2027, Bundesland.BY)[d("2027-08-15")])
        assertEquals(R.string.holiday_local_assumption_by, Holiday.Assumption.noteIn(Bundesland.BY))
        assertEquals(null, Holiday.Assumption.noteIn(Bundesland.SL))
    }

    @Test fun mayInBayernLosesThreeWorkingDays() {
        // 21 weekdays in May 2026, less Labour Day, Ascension and Whit Monday.
        assertEquals(21, DateMath.workingDays(d("2026-04-30"), d("2026-05-31")))
        assertEquals(18, DateMath.workingDays(d("2026-04-30"), d("2026-05-31"), state = Bundesland.BY))
    }

    @Test fun bothDaysCountsTheFirstOneToo() {
        // Monday to Friday: four days later, five days counting both.
        val s = DateMath.between(d("2026-10-19"), d("2026-10-23"), bothDays = true)
        assertEquals(5, s.days)
        assertEquals(5, s.workingDays)
        assertEquals(4, DateMath.between(d("2026-10-19"), d("2026-10-23")).workingDays)
    }

    @Test fun saturdaysCanBeWorkingDays() {
        // Monday to Saturday: four working days, five with Saturday.
        assertEquals(4, DateMath.workingDays(d("2026-10-19"), d("2026-10-24")))
        assertEquals(5, DateMath.workingDays(d("2026-10-19"), d("2026-10-24"), saturdays = true))
        // A year: every day but the 52 Sundays.
        assertEquals(313, DateMath.workingDays(d("2026-01-01"), d("2027-01-01"), saturdays = true))
        // May 2026 in Bayern: 26 days but Sundays, less its three holidays.
        assertEquals(23, DateMath.workingDays(d("2026-04-30"), d("2026-05-31"), state = Bundesland.BY, saturdays = true))
        // Friday plus one: Saturday; Monday minus one: Saturday.
        assertEquals(d("2026-10-17"), DateMath.addWorkingDays(d("2026-10-16"), 1, saturdays = true))
        assertEquals(d("2026-10-17"), DateMath.addWorkingDays(d("2026-10-19"), -1, saturdays = true))
    }

    @Test fun addingWorkingDaysSkipsHolidays() {
        assertEquals(d("2026-11-19"), DateMath.addWorkingDays(d("2026-10-15"), 25))
        assertEquals(d("2026-11-20"), DateMath.addWorkingDays(d("2026-10-15"), 25, Bundesland.SN))
        // Back in time: Monday minus one working day is Friday.
        assertEquals(d("2026-10-16"), DateMath.addWorkingDays(d("2026-10-19"), -1))
        // Over Christmas into the new year.
        // 24, 28, 29, 30 and 31 December; New Year is a holiday; then Monday 4 January.
        assertEquals(d("2027-01-04"), DateMath.addWorkingDays(d("2026-12-23"), 6, Bundesland.BE))
    }

    @Test fun yearsAndWorkingDaysAsUnits() {
        assertEquals(d("2029-02-28"), DateMath.add(d("2028-02-29"), 1, DateUnit.Years))
        assertEquals(d("2026-10-16"), DateMath.add(d("2026-10-15"), 1, DateUnit.WorkingDays))
    }

    @Test fun nextHoliday() {
        assertEquals(d("2027-01-01") to Holiday.NewYear, Holidays.next(d("2026-12-27"), null))
        assertEquals(d("2026-12-25") to Holiday.Christmas, Holidays.next(d("2026-12-25"), null))
        assertEquals(d("2027-01-06") to Holiday.Epiphany, Holidays.next(d("2027-01-02"), Bundesland.BY))
        // Nationwide only without a state: Epiphany is skipped for Good Friday.
        assertEquals(d("2027-03-26") to Holiday.GoodFriday, Holidays.next(d("2027-01-02"), null))
        assertEquals(d("2026-11-18") to Holiday.Repentance, Holidays.next(d("2026-11-03"), Bundesland.SN))
        assertEquals(d("2026-12-25") to Holiday.Christmas, Holidays.next(d("2026-11-03"), Bundesland.BY))
    }
}
