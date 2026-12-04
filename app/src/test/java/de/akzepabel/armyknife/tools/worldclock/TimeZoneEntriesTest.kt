package de.akzepabel.armyknife.tools.worldclock

import com.ibm.icu.text.TimeZoneNames
import com.ibm.icu.util.ULocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** [AndroidZoneNames], line for line, on icu4j: the library android.icu is repackaged from. */
private object Icu4jZoneNames : ZoneNames {
    private fun names(locale: Locale) = TimeZoneNames.getInstance(ULocale.forLocale(locale))
    override fun metazones(): Set<String> = names(Locale.ENGLISH).availableMetaZoneIDs
    override fun referenceZone(metazone: String): String? = names(Locale.ENGLISH).getReferenceZoneID(metazone, "001")
    override fun metazoneOf(zone: String, atMs: Long): String? = names(Locale.ENGLISH).getMetaZoneID(zone, atMs)
    override fun name(metazone: String, locale: Locale): String? = names(locale).let {
        it.getMetaZoneDisplayName(metazone, TimeZoneNames.NameType.LONG_GENERIC)
            ?: it.getMetaZoneDisplayName(metazone, TimeZoneNames.NameType.LONG_STANDARD)
    }
}

class TimeZoneEntriesTest {
    private val january = Instant.parse("2026-01-15T12:00:00Z")
    private val entries = timeZoneEntries(Icu4jZoneNames, january.toEpochMilli())
    private fun entry(id: String) = entries.firstOrNull { it.id == Places.TIME_ZONE_PREFIX + id }

    @Test fun theWellKnownZonesAreThereWithBothNames() {
        val cet = entry("Europe_Central")!!
        assertEquals("Central European Time", cet.name)
        assertEquals("Mitteleuropäische Zeit", cet.name(Locale.GERMAN))
        assertEquals("Europe/Paris", cet.zone)
        assertEquals("Pacific Time", entry("America_Pacific")?.name)
        assertEquals("India Standard Time", entry("India")?.name)
        assertEquals("Japan Time", entry("Japan")?.name)
        assertTrue(entries.all { it.isZone })
        assertTrue("only ${entries.size} zones", entries.size > 100)
    }

    @Test fun eachEntryIsAZoneInUseWithAClockThatWorks() {
        entries.forEach { e ->
            ZoneId.of(e.zone)
            val mz = e.id.removePrefix(Places.TIME_ZONE_PREFIX)
            assertEquals(e.id, mz, Icu4jZoneNames.metazoneOf(e.zone, january.toEpochMilli()))
        }
        assertEquals(entries.size, entries.map { it.name }.toSet().size)
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
    }

    @Test fun westToEast() {
        val offsets = entries.map { ZoneId.of(it.zone).rules.getOffset(january).totalSeconds }
        assertEquals(offsets.sorted(), offsets)
        assertTrue(offsets.first() <= -10 * 3600)
        assertTrue(offsets.last() >= 13 * 3600)
    }

    @Test fun storedEntriesComeBack() {
        val cet = entry("Europe_Central")!!
        assertEquals(cet, timeZoneEntry(Icu4jZoneNames, "Europe_Central"))
        assertEquals(null, timeZoneEntry(Icu4jZoneNames, "Atlantis"))
    }

    @Test fun offsetsAreWrittenTheUtcWay() {
        assertEquals("UTC", utcOffsetText(0))
        assertEquals("UTC+1", utcOffsetText(3600))
        assertEquals("UTC+5:30", utcOffsetText(19800))
        assertEquals("UTC+5:45", utcOffsetText(20700))
        assertEquals("UTC−8", utcOffsetText(-28800))
        assertEquals("UTC−9:30", utcOffsetText(-34200))
    }

    @Test fun subtitlesShowAbbreviationAndOffset() {
        val cet = entry("Europe_Central")!!
        assertEquals("CET · UTC+1", timeZoneSubtitle(cet, january, Locale.ENGLISH))
        assertEquals("MESZ · UTC+2", timeZoneSubtitle(cet, Instant.parse("2026-07-15T12:00:00Z"), Locale.GERMAN))
        // UTC says nothing new by abbreviation or offset, so its long name stands there.
        assertEquals("Coordinated Universal Time", timeZoneSubtitle(Places.Utc, january, Locale.ENGLISH))
    }

    @Test fun zonesAreFoundByTheirNames() {
        val index = PlaceIndex(entries + Cities, Locale.ENGLISH)
        assertTrue(Places.TIME_ZONE_PREFIX + "Europe_Central" in index.search("central european", january).map { it.id })
        assertTrue(Places.TIME_ZONE_PREFIX + "America_Pacific" in index.search("pacific", january).map { it.id })
        assertTrue(Places.TIME_ZONE_PREFIX + "India" in index.search("UTC+5:30", january).map { it.id })
        val de = PlaceIndex(entries + Cities, Locale.GERMAN)
        assertTrue(Places.TIME_ZONE_PREFIX + "Europe_Central" in de.search("mitteleuro", january).map { it.id })
    }
}
