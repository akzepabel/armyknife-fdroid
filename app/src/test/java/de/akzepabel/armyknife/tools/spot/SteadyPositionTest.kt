package de.akzepabel.armyknife.tools.spot

import org.junit.Assert.assertEquals
import org.junit.Test

class SteadyPositionTest {
    @Test fun firstFixIsTakenAsItIs() {
        assertEquals(SteadyPosition(48.0, 11.0), steadyPosition(null, 48.0, 11.0, 5f))
    }

    @Test fun scatterOnlyNudges() {
        // About 9 m north: a quarter of the way.
        val next = steadyPosition(SteadyPosition(48.0, 11.0), 48.00008, 11.0, 8f)
        assertEquals(48.00002, next.lat, 1e-9)
        assertEquals(11.0, next.lon, 1e-9)
    }

    @Test fun aRealMoveIsTaken() {
        // About 33 m north with an 8 m fix: moved.
        assertEquals(SteadyPosition(48.0003, 11.0), steadyPosition(SteadyPosition(48.0, 11.0), 48.0003, 11.0, 8f))
    }
}
