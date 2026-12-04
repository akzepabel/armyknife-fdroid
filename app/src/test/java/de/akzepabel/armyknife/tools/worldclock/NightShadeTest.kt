package de.akzepabel.armyknife.tools.worldclock

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class NightShadeTest {
    @Test fun sunOverTheTropicAtTheSolstices() {
        val june = subsolarPoint(Instant.parse("2026-06-21T12:00:00Z"))
        assertEquals(23.4, june.first, 0.2)
        // noon at Greenwich, give or take the equation of time (under 2° then)
        assertEquals(0.0, june.second, 2.0)
        val december = subsolarPoint(Instant.parse("2026-12-21T00:00:00Z"))
        assertEquals(-23.4, december.first, 0.2)
        assertEquals(180.0, kotlin.math.abs(december.second), 2.0)
    }

    @Test fun altitudeUnderTheSunIsNinety() {
        val sun = subsolarPoint(Instant.parse("2026-03-20T09:00:00Z"))
        assertEquals(90.0, sunAltitude(sun.first, sun.second, sun), 1e-6)
        assertEquals(-90.0, sunAltitude(-sun.first, sun.second + 180, sun), 1e-6)
    }

    @Test fun mapSpotsRoundTrip() {
        val spot = Places.point(-54.8, -68.3, "America/Argentina/Ushuaia", "Ushuaia", "", "AR")
        val again = Places.byId(spot.id)!!
        assertEquals("Ushuaia", again.name)
        assertEquals("America/Argentina/Ushuaia", again.zone)
        assertEquals(-54.8 to -68.3, Places.position(again))
        assertEquals(false, spot.id.contains(','))
    }
}
