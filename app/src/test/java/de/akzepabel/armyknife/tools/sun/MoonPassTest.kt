package de.akzepabel.armyknife.tools.sun

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The Mondbahn's pass: always one with its own rise and set, also near new moon. */
class MoonPassTest {
    private val zone = ZoneId.of("Europe/Berlin")

    /** Every night of a lunar month in Bamberg: the chosen pass starts and ends inside the window. */
    @Test fun passHasRiseAndSetAllMonth() {
        for (day in 0L..30L) {
            val date = LocalDate.of(2026, 11, 1).plusDays(day)
            val start = date.minusDays(1).atTime(12, 0).atZone(zone)
            val minutes = 72 * 60
            val altitude = DoubleArray(minutes + 1) { SunCalc.moonPosition(start.plusMinutes(it.toLong()), 49.89, 10.89).altitude }
            val dusk = SunCalc.day(date, zone, 49.89, 10.89).sun.down!!
            val dawn = SunCalc.day(date.plusDays(1), zone, 49.89, 10.89).sun.up!!
            val night = ((dusk.toInstant().toEpochMilli() - start.toInstant().toEpochMilli()) / 60_000).toInt()..
                ((dawn.toInstant().toEpochMilli() - start.toInstant().toEpochMilli()) / 60_000).toInt()
            val pass = moonPass(altitude, night)!!
            assertTrue("$date rise", pass.first > 0)
            assertTrue("$date set", pass.last < minutes)
        }
    }
}
