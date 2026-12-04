package de.akzepabel.armyknife.tools.sun

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EclipseCalcTest {
    private val berlin = SunPlace(52.52, 13.405, ZoneId.of("Europe/Berlin"))
    private val from = Instant.parse("2026-10-28T00:00:00Z")
    private fun EclipseItem.date(place: SunPlace) = localVisibleAt.atZone(place.zone).toLocalDate()

    @Test fun cardShowsTheNextTwoInDateOrderWithoutPenumbral() {
        // NASA lists 2027 Feb 20–21 as penumbral (left to the list), 2027 Aug 2 as partial in much of
        // Europe and 2028 Jan 12 as a small partial lunar eclipse.
        val (first, second) = EclipseCalc.next(berlin, from)
        assertEquals(LocalDate.of(2027, 8, 2), first.date(berlin))
        assertEquals(EclipseBody.SUN, first.body)
        assertEquals(EclipseType.PARTIAL, first.localType)
        assertEquals(EclipseType.TOTAL, first.globalType)
        assertEquals(LocalDate.of(2028, 1, 12), second.date(berlin))
        assertEquals(EclipseBody.MOON, second.body)
    }

    @Test fun totalSolarEclipseIsTotalInDallas() {
        val dallas = SunPlace(32.7767, -96.7970, ZoneId.of("America/Chicago"))
        val solar = EclipseCalc.visible(dallas, Instant.parse("2024-04-01T00:00:00Z")).first { it.body == EclipseBody.SUN }
        assertEquals(LocalDate.of(2024, 4, 8), solar.date(dallas))
        assertEquals(EclipseType.TOTAL, solar.localType)
        assertNotNull(solar.localPeak)
        assertEquals(1.0, solar.localCoverage!!, 0.0001)
        assertTrue(solar.contacts.any { it.stage == EclipseStage.TOTAL_BEGIN && it.above })
    }

    @Test fun listIsVisibleAndInDateOrder() {
        val list = EclipseCalc.visible(berlin, from).take(8).toList()
        assertEquals(list.map { it.localVisibleAt }.sorted(), list.map { it.localVisibleAt })
        assertEquals(EclipseType.PENUMBRAL, list.first().localType)
        assertTrue(list.none { it.body == EclipseBody.SUN && it.date(berlin) == LocalDate.of(2027, 2, 6) })
        val juneTotal = list.first { it.body == EclipseBody.MOON && it.globalPeak.atZone(berlin.zone).toLocalDate() == LocalDate.of(2029, 6, 26) }
        assertEquals(EclipseType.TOTAL, juneTotal.localType)
    }

    @Test fun sunRisingEclipsedKeepsTheContactBelowTheHorizon() {
        val june = EclipseCalc.visible(berlin, from).first { it.body == EclipseBody.SUN && it.date(berlin) == LocalDate.of(2029, 6, 12) }
        val begin = june.contacts.first { it.stage == EclipseStage.PARTIAL_BEGIN }
        assertFalse(begin.above)
        val horizon = june.horizon!!
        assertTrue(horizon.rises)
        assertTrue(horizon.at > begin.at && horizon.at < june.contacts.last().at)
    }

    @Test fun invisibleSolarEclipseIsLeftOut() {
        val sydney = SunPlace(-33.8688, 151.2093, ZoneId.of("Australia/Sydney"))
        val list = EclipseCalc.visible(sydney, Instant.parse("2024-04-01T00:00:00Z")).take(5).toList()
        assertTrue(list.none { it.body == EclipseBody.SUN && it.globalPeak.atZone(ZoneId.of("UTC")).toLocalDate() == LocalDate.of(2024, 4, 8) })
    }

    @Test fun shadowCoversTheAskedShare() {
        fun share(d: Double, r: Double, s: Double): Double {
            val a = r * r * acos((d * d + r * r - s * s) / (2 * d * r))
            val b = s * s * acos((d * d + s * s - r * r) / (2 * d * s))
            return (a + b - 0.5 * sqrt((-d + r + s) * (d + r - s) * (d - r + s) * (d + r + s))) / (PI * r * r)
        }
        for (f in listOf(0.03, 0.34, 0.5, 0.9)) {
            assertEquals(f, share(shadowOffset(f, 1.0, 1.03), 1.0, 1.03), 1e-6)
            assertEquals(f, share(shadowOffset(f, 1.0, 1.73), 1.0, 1.73), 1e-6)
        }
    }
}
