package de.akzepabel.armyknife.tools.sun

import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Direction
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.searchRiseSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Expected values for Berlin from Astronomy Engine's Python port, same version 2.1.19. */
class SkyCalcTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val berlin = SunPlace(52.52, 13.405, zone)

    private fun at(date: String, time: String) = LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(zone).toInstant()
    private fun close(expected: Instant, actual: Instant?, minutes: Long = 2) {
        assertTrue("$actual, expected about $expected", actual != null && Duration.between(expected, actual).abs() <= Duration.ofMinutes(minutes))
    }

    @Test fun `a night with a dark moonless time that ends at moonrise`() {
        val n = SkyCalc.night(LocalDate.of(2026, 10, 31), berlin)
        assertEquals(NightKind.MOONLESS, n.kind)
        close(at("2026-10-31", "18:34"), n.heroSpan!!.from)
        close(at("2026-10-31", "20:57"), n.heroSpan!!.to)
        close(at("2026-10-31", "20:57"), n.moonRise)
        val visible = n.planets.filter { it.visible }.map { it.planet }
        assertEquals(listOf(SkyPlanet.MARS, SkyPlanet.JUPITER, SkyPlanet.SATURN), visible)
        val saturn = n.planets.first { it.planet == SkyPlanet.SATURN }
        assertEquals(39.0, saturn.best!!.altitude, 1.0)
        assertEquals("Cetus", saturn.constellation)
        close(at("2026-11-01", "04:12"), saturn.set?.at)
        assertEquals(-2.0, n.planets.first { it.planet == SkyPlanet.JUPITER }.magnitude, 0.1)
    }

    @Test fun `a moon already up at the start gets today's rise and the set the chart shows`() {
        val n = SkyCalc.night(LocalDate.parse("2026-11-15"), berlin)
        assertTrue(n.moonUp.first().from == n.start)
        val rise = n.moonRise!!
        assertTrue(rise < n.start && rise > n.start.minus(Duration.ofHours(12)))
        close(n.moonUp.first().to, n.moonSet)
    }

    @Test fun `a planet that rose minutes before the start keeps today's rise`() {
        val observer = Observer(berlin.lat, berlin.lon, 0.0)
        val midnight = Time.fromMillisecondsSince1970(at("2026-11-15", "00:00").toEpochMilli())
        val today = searchRiseSet(Body.Saturn, observer, Direction.Rise, midnight, 1.0)!!
        val rise = SkyCalc.lastRiseBefore(Body.Saturn, observer, Instant.ofEpochMilli(today.toMillisecondsSince1970()).plusSeconds(120))!!
        assertEquals(today.toMillisecondsSince1970().toDouble(), rise.toMillisecondsSince1970().toDouble(), 60_000.0)
    }

    @Test fun `a full moon is up all night`() {
        val n = SkyCalc.night(LocalDate.of(2026, 11, 24), berlin)
        assertEquals(NightKind.MOON_ALL_NIGHT, n.kind)
        assertTrue(n.moonless.isEmpty())
        close(at("2026-11-24", "18:04"), n.heroSpan!!.from)
        assertEquals(5, n.planets.count { it.visible })
        // the moon's facts on a full-moon night: half a month old, highest between rise and set
        val m = n.moon
        assertTrue("${m.ageDays}", m.ageDays in 13.5..16.0)
        assertTrue(m.distanceKm in 356_000.0..407_000.0)
        assertTrue(m.highest!!.at > m.rise!!.at && m.highest!!.at < m.set!!.at)
        assertTrue(m.highest!!.altitude > 30)
        assertTrue(m.magnitude < -12)
        assertTrue(m.constellation.isNotEmpty())
        val start = n.start
        assertTrue(m.nearest.first > start && m.farthest.first > start)
        assertTrue(m.nearest.second < m.distanceKm || m.farthest.second > m.distanceKm)
        assertTrue(Duration.between(m.nearest.first, m.farthest.first).abs() < Duration.ofDays(20))
    }

    @Test fun `midsummer in Berlin never gets fully dark`() {
        val n = SkyCalc.night(LocalDate.of(2027, 6, 21), berlin)
        assertEquals(NightKind.NO_FULL_DARK, n.kind)
        close(at("2027-06-21", "23:46"), n.heroSpan!!.from)
        close(at("2027-06-22", "02:29"), n.heroSpan!!.to)
        assertEquals(-14.0, n.lowest.altitude, 0.7)
    }

    @Test fun `no night under the midnight sun`() {
        val tromso = SunPlace(69.65, 18.96, ZoneId.of("Europe/Oslo"))
        val n = SkyCalc.night(LocalDate.of(2027, 6, 21), tromso)
        assertEquals(NightKind.NO_NIGHT, n.kind)
        assertNull(n.heroSpan)
    }

    @Test fun `polar night is dark from noon to noon`() {
        val svalbard = SunPlace(78.22, 15.65, ZoneId.of("Arctic/Longyearbyen"))
        val n = SkyCalc.night(LocalDate.of(2026, 12, 21), svalbard)
        assertTrue(n.kind == NightKind.MOONLESS || n.kind == NightKind.MOON_ALL_NIGHT)
        assertEquals(Duration.ofHours(24), Duration.between(n.start, n.end))
    }

    @Test fun `the parts of the clock add up to solar noon`() {
        val today = SkyCalc.clock(LocalDate.of(2026, 10, 31), berlin)
        assertEquals(16.40, today.equationOfTime, 0.05)
        assertEquals(6.38, today.place, 0.01)
        assertEquals(0.0, today.summer, 0.0)
        assertEquals(-10.0, today.noonOffset, 0.1)
        assertEquals(148.5e6, today.distanceKm, 0.1e6)
        assertEquals(495.0, today.lightSeconds, 1.0)
        val june = SkyCalc.clock(LocalDate.of(2027, 6, 21), berlin)
        assertEquals(60.0, june.summer, 0.0)
        assertEquals(68.13, june.noonOffset, 0.1)
    }

    @Test fun `the year's extremes`() {
        val y = SkyCalc.year(2026, berlin)
        assertEquals(LocalDate.of(2026, 11, 3), y.ahead.first)
        assertEquals(16.46, y.ahead.second, 0.05)
        assertEquals(-14.17, y.behind.second, 0.05)
        close(at("2026-01-03", "17:42"), y.perihelion!!.first, 10)
        close(at("2026-07-06", "20:00"), y.aphelion!!.first, 10)
        assertEquals(365, y.analemma.size)
    }

    @Test fun `what is coming up`() {
        val list = SkyCalc.happenings(berlin, at("2026-10-31", "14:30"))
        assertEquals(list.sortedBy { it.at }, list)
        val meetings = list.filterIsInstance<SkyHappening.Meeting>()
        val marsJupiter = meetings.first { it.first == SkyPlanet.MARS && it.second == SkyPlanet.JUPITER }
        assertEquals(1.2, marsJupiter.separation, 0.2)
        assertEquals(LocalDate.of(2026, 11, 16), marsJupiter.at.atZone(zone).toLocalDate())
        assertEquals(1, meetings.count { it.first == SkyPlanet.MARS && it.second == SkyPlanet.JUPITER })
        assertTrue(meetings.any { it.moon && it.second == SkyPlanet.VENUS && it.at.atZone(zone).toLocalDate() == LocalDate.of(2026, 11, 7) })
        val opposition = list.filterIsInstance<SkyHappening.Opposition>().first { it.planet == SkyPlanet.JUPITER }
        assertEquals(LocalDate.of(2027, 2, 11), opposition.at.atZone(zone).toLocalDate())
        assertEquals(-2.6, opposition.magnitude, 0.1)
        assertEquals("Leo", opposition.constellation)
        assertTrue(list.filterIsInstance<SkyHappening.EarthDistance>().any { it.nearest })
        val transits = list.filterIsInstance<SkyHappening.Transit>()
        assertEquals(listOf(SkyPlanet.MERCURY), transits.map { it.planet }) // Venus 2117 is at night in Berlin
        assertEquals(2032, transits[0].at.atZone(zone).year)
    }

    @Test fun `taking out times`() {
        val t0 = Instant.parse("2026-01-01T00:00:00Z")
        fun s(a: Long, b: Long) = TimeSpan(t0.plusSeconds(a), t0.plusSeconds(b))
        assertEquals(listOf(s(0, 10), s(20, 30)), SkyCalc.subtract(listOf(s(0, 30)), listOf(s(10, 20))))
        assertEquals(listOf(s(10, 20)), SkyCalc.intersect(listOf(s(0, 20)), listOf(s(10, 30))))
        assertFalse(SkyCalc.subtract(listOf(s(0, 30)), listOf(s(0, 30))).isNotEmpty())
    }
}
