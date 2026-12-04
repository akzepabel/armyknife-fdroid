package de.akzepabel.armyknife.tools.dates

import com.ibm.icu.util.Calendar
import com.ibm.icu.util.ChineseCalendar
import com.ibm.icu.util.EthiopicCalendar
import com.ibm.icu.util.GregorianCalendar
import com.ibm.icu.util.HebrewCalendar
import com.ibm.icu.util.IslamicCalendar
import com.ibm.icu.util.TimeZone
import com.ibm.icu.util.ULocale
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Date

/** [OtherCalendar]'s set-up, line for line, on icu4j: the library android.icu is repackaged from. */
class OtherCalendarsTest {
    private val noon = LocalDate.parse("2026-11-03").toEpochDay() * 86_400_000L + 43_200_000L
    private val en = ULocale.ENGLISH

    private fun Calendar.at() = apply { timeInMillis = noon }

    @Test fun hebrew() {
        val c = HebrewCalendar(TimeZone.GMT_ZONE, en).at()
        assertEquals(5787, c.get(Calendar.EXTENDED_YEAR))
        assertEquals(HebrewCalendar.HESHVAN, c.get(Calendar.MONTH))
        assertEquals(23, c.get(Calendar.DAY_OF_MONTH)) // 1 Tishri = 12 Sep 2026, Tishri has 30 days
    }

    @Test fun islamicUmmAlQura() {
        val c = IslamicCalendar(TimeZone.GMT_ZONE, en).apply { calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }.at()
        assertEquals(1448, c.get(Calendar.YEAR))
        assertEquals(4, c.get(Calendar.MONTH)) // Jumada al-Ula
    }

    @Test fun julianIsThirteenDaysBehind() {
        val c = GregorianCalendar(TimeZone.GMT_ZONE, en).apply { gregorianChange = Date(Long.MAX_VALUE) }.at()
        assertEquals(2026, c.get(Calendar.YEAR))
        assertEquals(Calendar.OCTOBER, c.get(Calendar.MONTH))
        assertEquals(21, c.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun persianAndEthiopic() {
        assertEquals(1405, Calendar.getInstance(TimeZone.GMT_ZONE, en.setKeywordValue("calendar", "persian")).at().get(Calendar.YEAR))
        assertEquals(2019, EthiopicCalendar(TimeZone.GMT_ZONE, en).at().get(Calendar.YEAR))
    }

    @Test fun chineseCycleYear() {
        assertEquals(43, ChineseCalendar(TimeZone.GMT_ZONE, en).at().get(Calendar.YEAR))
        assertEquals("bing-wu", OtherCalendar.cycleYear(43))
        assertEquals("jia-zi", OtherCalendar.cycleYear(1))
        assertEquals("gui-hai", OtherCalendar.cycleYear(60))
    }
}
