package de.akzepabel.armyknife.tools.sun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZoneOffset

/** Expected peaks from the text of the IMO 2027 Meteor Shower Calendar. */
class MeteorCalcTest {
    private val showers: List<MeteorShower> = File("src/main/assets/sun/meteor_showers.tsv").useLines { MeteorCalc.parse(it) }
    private val zone = ZoneId.of("Europe/Berlin")
    private val berlin = SunPlace(52.52, 13.405, zone)

    private fun shower(code: String) = showers.first { it.code.endsWith(code) }
    private fun peak2027(code: String) = MeteorCalc.peakAfter(shower(code).longitude, Instant.parse("2027-01-01T00:00:00Z"))

    @Test
    fun peaksMatchTheCalendarsHours() {
        val expected = mapOf(
            "QUA" to "2027-01-04T03:25:00Z",
            "PER" to "2027-08-13T08:00:00Z",
            "AUR" to "2027-09-01T15:30:00Z",
            "SPE" to "2027-09-10T00:00:00Z",
            "OCT" to "2027-10-06T11:00:00Z",
            "DRA" to "2027-10-09T07:00:00Z",
            "LEO" to "2027-11-18T06:00:00Z",
            "URS" to "2027-12-23T04:00:00Z",
        )
        expected.forEach { (code, at) ->
            val off = Duration.between(Instant.parse(at), peak2027(code)).abs()
            assertTrue("$code is $off off the calendar", off <= Duration.ofMinutes(90))
        }
    }

    /** The calendar's 09h UT for the η-Aquariids doesn't fit its own 45.5°, unlike the others: the longitude gives about 15h. */
    @Test
    fun etaAquariidsFollowTheLongitudeNotTheCalendarsHour() {
        val off = Duration.between(Instant.parse("2027-05-06T15:20:00Z"), peak2027("ETA")).abs()
        assertTrue(off <= Duration.ofMinutes(5))
    }

    @Test
    fun everyPeakFallsOnTheCalendarsDate() {
        showers.forEach { s ->
            val found = MeteorCalc.peakAfter(s.longitude, Instant.parse("2027-01-01T00:00:00Z")).atZone(ZoneOffset.UTC).toLocalDate()
            val days = Duration.between(s.calendarPeak.atYear(2027).atStartOfDay(), found.atStartOfDay()).toDays()
            assertTrue("${s.code}: $found against ${s.calendarPeak}", days in -1..1)
        }
    }

    @Test
    fun peaksMoveWithTheCalendarYear() {
        val geminids = shower("GEM")
        val first = MeteorCalc.peakAfter(geminids.longitude, Instant.parse("2028-01-01T00:00:00Z"))
        val second = MeteorCalc.peakAfter(geminids.longitude, first.plus(Duration.ofDays(1)))
        assertEquals(LocalDate.of(2028, 12, 14), first.atZone(ZoneOffset.UTC).toLocalDate())
        assertEquals(365.25, Duration.between(first, second).toHours() / 24.0, 0.1)
    }

    @Test
    fun activityRunsOverNewYear() {
        val quadrantids = shower("QUA")
        assertTrue(quadrantids.activeOn(MonthDay.of(12, 30)))
        assertTrue(quadrantids.activeOn(MonthDay.of(1, 5)))
        assertFalse(quadrantids.activeOn(MonthDay.of(6, 1)))
        // the night beginning the day before it starts reaches into its first day
        assertTrue(quadrantids.activeInNight(LocalDate.of(2026, 12, 27)))
        assertFalse(quadrantids.activeInNight(LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun theYearLeavesOutRadiantsThatNeverRiseHere() {
        val year = MeteorCalc.year(showers, berlin, LocalDate.of(2026, 11, 1))
        val codes = year.map { it.shower.code.takeLast(3) }
        assertTrue("ACE" !in codes) // declination −58°: under Berlin's horizon
        assertTrue("PPU" !in codes)
        assertTrue("GEM" in codes && "PER" in codes)
        assertEquals(year.sortedBy { it.peak }, year)
        val geminids = year.first { it.shower.code.endsWith("GEM") }
        assertEquals(LocalDate.of(2026, 12, 14), geminids.night)
        assertTrue("Geminids' radiant stands high", geminids.best.altitude > 60)
    }

    @Test
    fun theSouthSeesTheOtherRadiants() {
        val sydney = SunPlace(-33.87, 151.21, ZoneId.of("Australia/Sydney"))
        val codes = MeteorCalc.year(showers, sydney, LocalDate.of(2026, 11, 1)).map { it.shower.code.takeLast(3) }
        assertTrue("ACE" in codes)
        assertTrue("URS" !in codes) // declination +76°: never above Sydney's horizon
    }

    @Test
    fun aNightShowsWhatIsActiveBiggestFirst() {
        val sky = MeteorCalc.sky(showers, berlin, LocalDate.of(2026, 12, 14))
        assertEquals("004 GEM", sky.active.first().night.shower.code)
        assertTrue(sky.active.first().atPeak)
        assertTrue(sky.active.size <= 3)
        assertFalse(sky.active.drop(1).any { it.atPeak && it.night.shower.rate >= 10 })
        assertNotNull(sky.next)
        assertTrue(sky.next!!.shower.rate >= 10)
        assertTrue(sky.active.none { it.night.shower == sky.next!!.shower })
    }

    @Test
    fun noDarkNoShower() {
        val tromso = SunPlace(69.65, 18.96, ZoneId.of("Europe/Oslo"))
        val sky = MeteorCalc.sky(showers, tromso, LocalDate.of(2027, 6, 21))
        assertTrue(sky.active.isEmpty())
    }

    @Test
    fun theMoonIsOnlyGivenWhenItIsUp() {
        val all = MeteorCalc.year(showers, berlin, LocalDate.of(2026, 11, 1))
        all.forEach { n -> n.moonLit?.let { assertTrue(it in 0..100) } }
        assertTrue(all.any { it.moonLit == null })
        assertTrue(all.any { it.moonLit != null })
    }
}
