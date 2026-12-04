package de.akzepabel.armyknife.tools.dates

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.Locale

class TimeCountsTest {
    @Test fun julianDateAtJ2000() {
        // J2000.0 = JD 2451545.0 = 1 Jan 2000 12:00 TT; UTC is near enough for this check.
        assertEquals(2_451_545.0, TimeCount.julianDate(Instant.parse("2000-01-01T12:00:00Z")), 1e-9)
        assertEquals(2_440_587.5, TimeCount.julianDate(Instant.EPOCH), 1e-9)
    }

    @Test fun stardateMatchesTng() {
        assertEquals(41_000.0, TimeCount.stardate(Instant.parse("2364-01-01T00:00:00Z")), 1e-9)
        assertEquals(-297_000.0, TimeCount.stardate(Instant.parse("2026-01-01T00:00:00Z")), 1e-9)
        assertEquals(-296_500.0, TimeCount.stardate(Instant.parse("2026-07-02T12:00:00Z")), 1e-9)
    }

    @Test fun formats() {
        val t = Instant.parse("2026-11-06T12:00:00Z")
        assertEquals("1793966400", TimeCount.Unix.format(t, Locale.GERMAN))
        assertEquals("2461351,00000", TimeCount.JulianDate.format(t, Locale.GERMAN))
    }
}
