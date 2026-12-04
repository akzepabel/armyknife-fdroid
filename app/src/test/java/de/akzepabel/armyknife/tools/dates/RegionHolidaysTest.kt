package de.akzepabel.armyknife.tools.dates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.time.LocalDate

class RegionHolidaysTest {
    private fun day(value: String) = LocalDate.parse(value)

    companion object {
        @JvmStatic @BeforeClass fun loadAssets() {
            Holidays.install(
                File("src/main/assets/dates/public_holidays.tsv").readText(),
                File("src/main/assets/dates/holiday_subdivisions.tsv").readText(),
            )
        }
    }

    @Test fun oldStoredStateCodesStillSelectGermany() {
        assertEquals(Region("DE", "BY"), Region.parse("BY"))
        assertEquals(Region("DE", "BY"), Region.parse("DE-BY"))
        assertEquals("DE-BY", Region.parse("BY")?.code)
        assertEquals(Region("FR"), Region.parse("FR"))
        assertEquals(Region("FR", "6AE"), Region.parse("FR-6AE"))
        assertEquals(Region("FR", "ZC"), Region.parse("FR-ZC"))
        assertEquals(Region("NL", "NOORD"), Region.parse("NL-NOORD"))
        assertNull(Region.parse("XX"))
    }

    @Test fun knownForeignDatesAndRegionalDifferences() {
        assertTrue(day("2026-07-14") in Holidays.of(2026, Region("FR")))
        assertTrue(day("2026-09-11") in Holidays.of(2026, Region("ES", "CT")))
        assertFalse(day("2026-09-11") in Holidays.of(2026, Region("ES")))
        assertTrue(day("2026-06-20") in Holidays.of(2026, Region("SE")))
        assertTrue(day("2026-05-17") in Holidays.of(2026, Region("NO")))
        assertEquals(Holidays.of(2026, Region("AT")).keys, Holidays.of(2026, Region("AT", "9")).keys)
        assertTrue(day("2026-03-19") in Holidays.of(2026, Region("CH", "TI")))
        assertFalse(day("2026-03-19") in Holidays.of(2026, Region("CH", "ZH")))
        assertEquals(10, Holidays.of(2026, Region("BE")).size)
        assertEquals(13, Holidays.of(2026, Region("FI")).size)
        assertTrue(day("2026-04-03") in Holidays.of(2026, Region("FR", "6AE")))
        assertFalse(day("2026-04-03") in Holidays.of(2026, Region("FR")))
    }

    @Test fun frenchWorkingDaysSkipBastilleDay() {
        assertEquals(1, DateMath.workingDays(day("2026-07-13"), day("2026-07-14")))
        assertEquals(0, DateMath.workingDays(day("2026-07-13"), day("2026-07-14"), state = Region("FR")))
        assertEquals(day("2026-07-15"), DateMath.addWorkingDays(day("2026-07-13"), 1, Region("FR")))
    }

    @Test fun spainRegionalCalendarStopsAtLibraryKnownYear() {
        assertEquals(Holidays.of(2027, Region("ES")).keys, Holidays.of(2027, Region("ES", "CT")).keys)
        assertTrue(Holidays.of(2026, Region("ES", "CT")).size > Holidays.of(2026, Region("ES")).size)
    }
}
