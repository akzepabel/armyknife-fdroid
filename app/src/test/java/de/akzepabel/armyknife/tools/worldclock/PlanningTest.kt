package de.akzepabel.armyknife.tools.worldclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class PlanningTest {
    private val now = Instant.parse("2026-10-16T08:00:00Z")
    private fun zone(id: String) = ZoneId.of(id)
    private fun day(c: ClockChange, z: String) = c.at.atZone(zone(z)).toLocalDate()

    @Test fun berlinGoesBackThenForward() {
        val c = clockChanges(zone("Europe/Berlin"), now)
        assertEquals(listOf(LocalDate.of(2026, 10, 25), LocalDate.of(2027, 3, 28)), c.map { day(it, "Europe/Berlin") })
        assertEquals(listOf(false, true), c.map { it.forward })
        assertEquals(listOf(60, 60), c.map { it.minutes })
    }

    @Test fun newYorkChangesOnOtherDays() {
        // A week after Europe: for those weeks New York is 5 hours behind Berlin, not 6.
        val c = clockChanges(zone("America/New_York"), now)
        assertEquals(LocalDate.of(2026, 11, 1), day(c[0], "America/New_York"))
        assertEquals(LocalDate.of(2027, 3, 14), day(c[1], "America/New_York"))
    }

    @Test fun southernSummerIsTheOtherWayRound() {
        val c = clockChanges(zone("Australia/Sydney"), now)
        assertEquals(listOf(false, true), c.map { it.forward })
        assertEquals(LocalDate.of(2027, 4, 4), day(c[0], "Australia/Sydney"))
    }

    @Test fun lordHoweChangesByHalfAnHour() = assertEquals(30, clockChanges(zone("Australia/Lord_Howe"), now)[0].minutes)

    @Test fun noChangesInTokyo() = assertTrue(clockChanges(zone("Asia/Tokyo"), now).isEmpty())

    @Test fun planForAnotherCitysTime() {
        // 15:00 in New York on 16 October 2026 (EDT, UTC−4) is 19:00 UTC.
        assertEquals(Instant.parse("2026-10-16T19:00:00Z"), planFor(now, zone("America/New_York"), LocalTime.of(15, 0)))
    }

    @Test fun workingHours() {
        assertTrue(isWorkingHours(now, zone("Europe/Berlin"))) // Friday 10:00
        assertFalse(isWorkingHours(now, zone("America/New_York"))) // Friday 4:00
        assertFalse(isWorkingHours(Instant.parse("2026-10-17T10:00:00Z"), zone("Europe/Berlin"))) // Saturday
    }
}
