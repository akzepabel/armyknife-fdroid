package de.akzepabel.armyknife.tools.sun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shredzone.commons.suncalc.MoonPhase
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

class SunCalcTest {
    private fun near(expected: String, actual: ZonedDateTime?, minutes: Long = 3) {
        assertNotNull("expected $expected", actual)
        val diff = abs(ChronoUnit.MINUTES.between(LocalTime.parse(expected), actual!!.toLocalTime()))
        assertTrue("expected $expected, got ${actual.toLocalTime()}", diff <= minutes)
    }

    @Test fun berlinInOctober() {
        val d = SunCalc.day(LocalDate.of(2026, 10, 16), ZoneId.of("Europe/Berlin"), 52.52, 13.405)
        near("07:34", d.sun.up)
        near("18:12", d.sun.down)
        near("06:59", d.civil.up)
        near("18:46", d.civil.down)
        near("12:53", d.noon)
        assertEquals(29.0, d.noonAltitude, 1.0)
        assertEquals(638.0, d.dayLength.toMinutes().toDouble(), 4.0)
    }

    @Test fun sydneyInSpring() {
        val d = SunCalc.day(LocalDate.of(2026, 10, 16), ZoneId.of("Australia/Sydney"), -33.87, 151.21)
        near("06:14", d.sun.up)
        near("19:09", d.sun.down)
    }

    @Test fun midnightSunAndPolarNight() {
        val oslo = ZoneId.of("Europe/Oslo")
        val june = SunCalc.day(LocalDate.of(2026, 6, 21), oslo, 69.65, 18.96)
        assertTrue(june.alwaysUp)
        assertEquals(24 * 60L, june.dayLength.toMinutes())
        val december = SunCalc.day(LocalDate.of(2026, 12, 21), oslo, 69.65, 18.96)
        assertTrue(december.alwaysDown)
        assertNull(december.sun.up)
        assertEquals(0L, december.dayLength.toMinutes())
        // Twilight still comes: the sun stays only a few degrees under the horizon at noon.
        near("09:32", december.civil.up, 6)
    }

    @Test fun moonPhases() {
        val zone = ZoneId.of("Europe/Berlin")
        assertEquals(MoonPhase.Phase.NEW_MOON, SunCalc.moon(ZonedDateTime.of(2026, 10, 10, 12, 0, 0, 0, zone)).phase)
        assertEquals(MoonPhase.Phase.FIRST_QUARTER, SunCalc.moon(ZonedDateTime.of(2026, 10, 18, 12, 0, 0, 0, zone)).phase)
        val full = SunCalc.moon(ZonedDateTime.of(2026, 10, 26, 12, 0, 0, 0, zone))
        assertEquals(MoonPhase.Phase.FULL_MOON, full.phase)
        assertTrue(full.fraction > 0.97)
        assertTrue(SunCalc.moon(ZonedDateTime.of(2026, 10, 16, 12, 0, 0, 0, zone)).waxing)
    }
}

class SunExtrasTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun nearInstant(expected: String, actual: ZonedDateTime, minutes: Long) {
        val diff = abs(ChronoUnit.MINUTES.between(java.time.Instant.parse(expected), actual.toInstant()))
        assertTrue("expected $expected, got ${actual.toInstant()}", diff <= minutes)
    }

    @Test fun goldenAndBlueHourInBerlin() {
        val d = SunCalc.day(LocalDate.of(2026, 10, 16), berlin, 52.52, 13.405)
        // Blue hour starts with civil dawn; golden hour starts where blue hour ends.
        assertEquals(d.civil.up, d.blueMorning.start)
        assertEquals(d.blueMorning.end, d.goldenMorning.start)
        assertTrue(d.blueMorning.end!!.isBefore(d.sun.up) && d.goldenMorning.end!!.isAfter(d.sun.up))
        assertTrue(d.goldenEvening.start!!.isBefore(d.sun.down) && d.goldenEvening.end!!.isAfter(d.sun.down))
        assertEquals(d.civil.down, d.blueEvening.end)
        val goldenMinutes = Duration.between(d.goldenEvening.start, d.goldenEvening.end).toMinutes()
        assertTrue("golden hour $goldenMinutes min", goldenMinutes in 55..85)
    }

    @Test fun sunriseDirection() {
        val oct = SunCalc.day(LocalDate.of(2026, 10, 16), berlin, 52.52, 13.405)
        assertEquals(104.0, oct.riseAzimuth!!, 2.0)
        assertEquals(256.0, oct.setAzimuth!!, 2.0)
        // Midsummer: far to the northeast and northwest.
        val june = SunCalc.day(LocalDate.of(2026, 6, 21), berlin, 52.52, 13.405)
        assertEquals(47.0, june.riseAzimuth!!, 3.0)
        assertEquals(313.0, june.setAzimuth!!, 3.0)
    }

    @Test fun solsticesAndEquinoxes2026() {
        // Published times (UTC): 20 Mar 14:46, 21 Jun 08:24, 23 Sep 00:05, 21 Dec 20:50.
        nearInstant("2026-03-20T14:46:00Z", SunCalc.season(2026, 0, berlin).at, 15)
        nearInstant("2026-06-21T08:24:00Z", SunCalc.season(2026, 1, berlin).at, 15)
        nearInstant("2026-09-23T00:05:00Z", SunCalc.season(2026, 2, berlin).at, 15)
        nearInstant("2026-12-21T20:50:00Z", SunCalc.season(2026, 3, berlin).at, 15)
        val next = SunCalc.nextSeason(ZonedDateTime.of(2026, 12, 22, 0, 0, 0, 0, berlin))
        assertEquals(0, next.quarter)
        assertEquals(2027, next.at.year)
    }

    @Test fun nextFullAndNewMoon() {
        val from = ZonedDateTime.of(2026, 10, 16, 12, 0, 0, 0, berlin)
        // Full moon 26 Oct 2026 04:12 UTC, new moon 9 Nov 2026 07:02 UTC.
        nearInstant("2026-10-26T04:12:00Z", SunCalc.nextMoonPhase(from, MoonPhase.Phase.FULL_MOON), 120)
        nearInstant("2026-11-09T07:02:00Z", SunCalc.nextMoonPhase(from, MoonPhase.Phase.NEW_MOON), 120)
    }

    @Test fun nextSunEvent() {
        val afternoon = ZonedDateTime.of(2026, 10, 16, 16, 0, 0, 0, berlin)
        val e = SunCalc.nextSunEvent(afternoon, 52.52, 13.405)!!
        assertTrue(!e.rise)
        assertEquals(18, e.at.hour)
        val night = SunCalc.nextSunEvent(ZonedDateTime.of(2026, 10, 16, 22, 0, 0, 0, berlin), 52.52, 13.405)!!
        assertTrue(night.rise)
        assertEquals(17, night.at.dayOfMonth)
        assertNull(SunCalc.nextSunEvent(ZonedDateTime.of(2026, 6, 21, 12, 0, 0, 0, ZoneId.of("Europe/Oslo")), 69.65, 18.96))
    }

    @Test fun berlinYear() {
        val y = SunCalc.year(2026, berlin, 52.52, 13.405)
        assertEquals(365, y.days.size)
        assertEquals(LocalDate.of(2026, 6, 21), y.longest!!.first)
        assertEquals(16 * 60 + 50.0, y.longest!!.second.toMinutes().toDouble(), 4.0)
        assertTrue(y.shortest!!.first.monthValue == 12 && y.shortest!!.first.dayOfMonth in 20..23)
        assertTrue(y.earliestRise!!.monthValue == 6)
        assertTrue(y.latestSet!!.monthValue == 6)
        assertTrue(y.earliestSet!!.monthValue == 12 && y.earliestSet!!.dayOfMonth in 10..16)
        assertTrue(y.latestRise!!.monthValue == 12 || y.latestRise!!.monthValue == 1)
        assertNull(y.midnightSun)
        assertNull(y.polarNight)
    }

    @Test fun tromsoYear() {
        val y = SunCalc.year(2026, ZoneId.of("Europe/Oslo"), 69.65, 18.96)
        val mid = y.midnightSun!!
        assertTrue("${mid.from}", mid.from.monthValue == 5 && mid.from.dayOfMonth in 17..22)
        assertTrue("${mid.to}", mid.to.monthValue == 7 && mid.to.dayOfMonth in 22..27)
        // Polar night runs over New Year, as one spell.
        val polar = y.polarNight!!
        assertTrue("${polar.from}", polar.from.monthValue == 11 && polar.from.dayOfMonth in 25..30)
        assertTrue("${polar.to}", polar.to.monthValue == 1 && polar.to.dayOfMonth in 12..17)
        assertNull(y.longest)
        assertNull(y.shortest)
        // Late-July sunsets come after midnight and still count as the latest.
        assertTrue(y.latestSet!!.hour < 2 || y.latestSet!!.hour == 23)
    }
}

class CityCoordinatesTest {
    @Test fun everyCityHasPlausibleCoordinates() {
        val jan = java.time.Instant.parse("2026-01-15T12:00:00Z")
        for (city in de.akzepabel.armyknife.tools.worldclock.Cities) {
            val (lat, lon) = CityCoordinates[city.id] ?: error("no coordinates for ${city.id}")
            assertTrue(city.id, lat in -90.0..90.0 && lon in -180.0..180.0)
            // Solar time and zone time are rarely more than 3 hours apart; this catches a flipped sign.
            val offsetHours = ZoneId.of(city.zone).rules.getStandardOffset(jan).totalSeconds / 3600.0
            assertTrue("${city.id}: lon $lon vs UTC$offsetHours", abs(lon / 15 - offsetHours) < 3.0)
        }
    }
}
