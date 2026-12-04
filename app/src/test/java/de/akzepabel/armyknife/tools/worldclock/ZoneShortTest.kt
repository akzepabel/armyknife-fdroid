package de.akzepabel.armyknife.tools.worldclock

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class ZoneShortTest {
    private val summer = Instant.parse("2026-07-01T12:00:00Z")
    private val winter = Instant.parse("2026-01-15T12:00:00Z")
    private fun short(zone: String, at: Instant, locale: Locale = Locale.US) = zoneShort(ZoneId.of(zone), at, locale)

    @Test fun abbreviationsNotOffsets() {
        assertEquals("BST", short("Europe/London", summer))
        assertEquals("GMT", short("Europe/London", winter))
        assertEquals("JST", short("Asia/Tokyo", summer))
        assertEquals("MSK", short("Europe/Moscow", winter))
        assertEquals("GST", short("Asia/Dubai", winter))
        assertEquals("EDT", short("America/New_York", summer))
    }

    @Test fun thePhonesOwnLanguageFirst() {
        assertEquals("MESZ", short("Europe/Berlin", summer, Locale.GERMAN))
    }
}
