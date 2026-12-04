package de.akzepabel.armyknife.tools.worldclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class WorldClockTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test fun everyCityHasAKnownZoneAndUniqueId() {
        Cities.forEach { ZoneId.of(it.zone) }
        assertEquals(Cities.size, Cities.map { it.id }.toSet().size)
    }

    @Test fun offsetsAndDaysAcrossTheDateLine() {
        // 22:30 in Berlin (summer time): Tokyo is 05:30 the next morning, New York 16:30 the same day.
        val at = Instant.parse("2026-07-01T20:30:00Z")
        val today = LocalDate.of(2026, 7, 1)
        assertEquals(Relative(7 * 60, 1, daytime = false), relative(at, ZoneId.of("Asia/Tokyo"), berlin, today))
        assertEquals(Relative(-6 * 60, 0, daytime = true), relative(at, ZoneId.of("America/New_York"), berlin, today))
        assertEquals(Relative(0, 0, daytime = false), relative(at, berlin, berlin, today))
    }

    @Test fun planningPastMidnightStillCountsFromToday() {
        // 22:27 here, slider 10 h right: 08:27 tomorrow here, and a zone 8 h ahead is at 16:27 tomorrow.
        val late = Instant.parse("2026-10-14T20:27:00Z").plusSeconds(10 * 3600)
        val oct14 = LocalDate.of(2026, 10, 14)
        assertEquals(1, relative(late, ZoneId.of("Asia/Shanghai"), berlin, oct14).dayDiff)
        // In winter Kiritimati (UTC+14) is 13 h ahead: at 23:30 here, 12 h on, it is already the day after tomorrow.
        val winter = Instant.parse("2026-12-14T22:30:00Z").plusSeconds(12 * 3600)
        assertEquals(2, relative(winter, ZoneId.of("Pacific/Kiritimati"), berlin, LocalDate.of(2026, 12, 14)).dayDiff)
        // 22:30 in Berlin, planned 3 h ahead: 01:30 tomorrow here, 19:30 today in New York, 08:30 tomorrow in Tokyo.
        val planned = Instant.parse("2026-07-01T20:30:00Z").plusSeconds(3 * 3600)
        val today = LocalDate.of(2026, 7, 1)
        assertEquals(0, relative(planned, ZoneId.of("America/New_York"), berlin, today).dayDiff)
        assertEquals(1, relative(planned, ZoneId.of("Asia/Tokyo"), berlin, today).dayDiff)
        assertEquals(1, relative(planned, berlin, berlin, today).dayDiff)
        // 00:30 on 2 July here, planned 12 h back: 22:00 on 30 June in Pago Pago, two days before today.
        val back = Instant.parse("2026-07-01T22:30:00Z").minusSeconds(12 * 3600 + 1800)
        assertEquals(-2, relative(back, ZoneId.of("Pacific/Pago_Pago"), berlin, LocalDate.of(2026, 7, 2)).dayDiff)
    }

    @Test fun offsetsFollowEachZonesOwnDaylightSaving() {
        val today = LocalDate.of(2026, 3, 20)
        val ny = ZoneId.of("America/New_York")
        // 20 March: the US is on summer time (since 8 March), Europe not yet (29 March): 5 h, not 6.
        assertEquals(-5 * 60, relative(Instant.parse("2026-03-20T12:00:00Z"), ny, berlin, today).offsetMinutes)
        // After Europe switches too: 6 h again.
        assertEquals(-6 * 60, relative(Instant.parse("2026-04-01T12:00:00Z"), ny, berlin, today).offsetMinutes)
        // Planned across Europe's switch (29 March, 01:00 UTC): the offset is the one at the planned moment.
        val beforeSwitch = Instant.parse("2026-03-29T00:30:00Z")
        assertEquals(-5 * 60, relative(beforeSwitch, ny, berlin, today).offsetMinutes)
        assertEquals(-6 * 60, relative(beforeSwitch.plusSeconds(3 * 3600), ny, berlin, today).offsetMinutes)
        // Southern summer: Sydney is 10 h ahead of Berlin in January, 8 h in July.
        val sydney = ZoneId.of("Australia/Sydney")
        assertEquals(10 * 60, relative(Instant.parse("2026-01-15T12:00:00Z"), sydney, berlin, today).offsetMinutes)
        assertEquals(8 * 60, relative(Instant.parse("2026-07-15T12:00:00Z"), sydney, berlin, today).offsetMinutes)
    }

    @Test fun oddOffsets() {
        val jan = Instant.parse("2026-01-15T12:00:00Z")
        val today = LocalDate.of(2026, 1, 15)
        fun off(zone: String) = relative(jan, ZoneId.of(zone), berlin, today).offsetMinutes
        assertEquals(4 * 60 + 30, off("Asia/Kolkata")) // +5:30 vs +1
        assertEquals(4 * 60 + 45, off("Asia/Kathmandu")) // +5:45
        assertEquals(-(10 * 60 + 30), off("Pacific/Marquesas")) // −9:30
        assertEquals(12 * 60 + 45, off("Pacific/Chatham")) // +13:45 in southern summer
        assertEquals(10 * 60, off("Australia/Lord_Howe")) // +11 in summer: half-hour daylight saving
        // In July Lord Howe is on +10:30 and Berlin on +2.
        assertEquals(8 * 60 + 30, relative(Instant.parse("2026-07-15T12:00:00Z"), ZoneId.of("Australia/Lord_Howe"), berlin, today).offsetMinutes)
        assertEquals("4½", hoursText(off("Asia/Kolkata")))
        assertEquals("4¾", hoursText(off("Asia/Kathmandu")))
        assertEquals("10½", hoursText(off("Pacific/Marquesas")))
        assertEquals("12¾", hoursText(off("Pacific/Chatham")))
    }

    @Test fun theDateLine() {
        // Noon UTC: Kiritimati (+14) is already on the next day's 02:00, Pago Pago (−11) still on 01:00 the same day.
        val noon = Instant.parse("2026-01-15T12:00:00Z")
        val today = LocalDate.of(2026, 1, 15)
        assertEquals(1, relative(noon, ZoneId.of("Pacific/Kiritimati"), berlin, today).dayDiff)
        assertEquals(0, relative(noon, ZoneId.of("Pacific/Pago_Pago"), berlin, today).dayDiff)
        // Same minutes on the clock, a day apart: 25 h.
        assertEquals(25 * 60, relative(noon, ZoneId.of("Pacific/Kiritimati"), ZoneId.of("Pacific/Pago_Pago"), today).offsetMinutes)
    }

    @Test fun planningBackCrossesIntoYesterday() {
        // 00:30 on 15 Jan here, slider one hour left: 23:30 on the 14th here; New York 17:30 on the 14th.
        val at = Instant.parse("2026-01-14T23:30:00Z").minusSeconds(3600)
        val today = LocalDate.of(2026, 1, 15)
        assertEquals(-1, relative(at, ZoneId.of("America/New_York"), berlin, today).dayDiff)
        assertEquals(-1, relative(at, berlin, berlin, today).dayDiff)
        assertEquals(0, relative(at, ZoneId.of("Asia/Tokyo"), berlin, today).dayDiff)
    }

    @Test fun midnightBelongsToTheNewDay() {
        val today = LocalDate.of(2026, 1, 15)
        // 23:59:59 here is still today, 00:00 the next day.
        assertEquals(0, relative(Instant.parse("2026-01-15T22:59:59Z"), berlin, berlin, today).dayDiff)
        assertEquals(1, relative(Instant.parse("2026-01-15T23:00:00Z"), berlin, berlin, today).dayDiff)
    }

    @Test fun hoursAreWrittenAsSpoken() {
        assertEquals("7", hoursText(420))
        assertEquals("7", hoursText(-420))
        assertEquals("3½", hoursText(210))
        assertEquals("½", hoursText(-30))
        assertEquals("4¾", hoursText(285))
    }

    private val index = PlaceIndex(Places.all, Locale.ENGLISH)
    private val july = Instant.parse("2026-07-01T12:00:00Z")
    private fun find(q: String, idx: PlaceIndex = index) = idx.search(q, july).map { it.id }

    @Test fun searchIgnoresAccentsAndFindsGermanNamesAndCountries() {
        assertTrue("sao-paulo" in find("sao"))
        assertTrue("zurich" in find("zürich"))
        assertTrue("munich" in find("münch", PlaceIndex(Places.all, Locale.GERMAN)))
        assertTrue("tokyo" in find("japan"))
        assertTrue("vienna" in find("österreich", PlaceIndex(Places.all, Locale.GERMAN)))
        assertEquals(emptyList<String>(), find("xyzzy"))
    }

    @Test fun searchFindsZonesByNameAbbreviationAndOffset() {
        assertTrue("los-angeles" in find("pacific"))
        assertTrue("berlin" in find("cet"))
        assertTrue("berlin" in find("mez", PlaceIndex(Places.all, Locale.GERMAN)))
        assertTrue("utc" in find("utc"))
        assertTrue("delhi" in find("UTC+5:30"))
        assertTrue("kathmandu" in find("+5:45"))
        assertTrue("tokyo" in find("gmt+9"))
        assertTrue("zone:Pacific/Port_Moresby" in find("port moresby"))
    }

    @Test fun offsetsParse() {
        assertEquals(19800, parseOffset("UTC+5:30"))
        assertEquals(-10800, parseOffset("gmt-3"))
        assertEquals(-10800, parseOffset("GMT −3"))
        assertEquals(32400, parseOffset("+9"))
        assertEquals(null, parseOffset("utc"))
        assertEquals(null, parseOffset("+25"))
        assertEquals(19800, parseOffset("+530"))
        assertEquals(37800, parseOffset("utc+1030"))
        assertEquals(-34200, parseOffset("UTC−9:30"))
        assertEquals(0, parseOffset("utc+0"))
        assertEquals(null, parseOffset("+5:60"))
    }

    @Test fun placesAreStoredAndFoundAgainById() {
        assertEquals(Places.Utc, Places.byId("utc"))
        assertEquals("Pacific/Port_Moresby", Places.byId("zone:Pacific/Port_Moresby")?.zone)
        assertEquals(null, Places.byId("zone:Nowhere/Atlantis"))
        assertEquals(Places.all.size, Places.all.map { it.id }.toSet().size)
    }

    @Test fun cardsShowRealAbbreviationsOnly() {
        assertEquals("CEST", zoneAbbreviation(berlin, july, Locale.ENGLISH))
        assertEquals("MESZ", zoneAbbreviation(berlin, july, Locale.GERMAN))
        // Where a locale has no abbreviation (Android's German for Nepal), it gives an offset: not shown.
        assertTrue(isOffsetName("GMT+05:45"))
        assertTrue(isOffsetName("GMT+9"))
        assertTrue(isOffsetName("UTC−3"))
        assertEquals(false, isOffsetName("GMT"))
        assertEquals(false, isOffsetName("NPT"))
    }

    @Test fun hereIsNamedAfterItsCity() {
        assertEquals("Berlin", hereName(berlin, Locale.ENGLISH))
        assertEquals("Wien", hereName(ZoneId.of("Europe/Vienna"), Locale.GERMAN))
        assertEquals("Port Moresby", hereName(ZoneId.of("Pacific/Port_Moresby"), Locale.ENGLISH))
    }
}
