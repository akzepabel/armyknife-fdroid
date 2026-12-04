package de.akzepabel.armyknife.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationTest {
    private val second = 1_000_000_000L

    @Test fun recentGpsKeepsPriority() {
        val now = 100 * second
        assertFalse(shouldUseFix("gps", 71 * second, "network", 99 * second, now))
        assertFalse(shouldUseFix("gps", 71 * second, "passive", 100 * second, now))
        assertTrue(shouldUseFix("gps", 71 * second, "gps", 99 * second, now))
    }

    @Test fun olderGpsYieldsToNewerFix() {
        val now = 100 * second
        assertTrue(shouldUseFix("gps", 70 * second, "network", 99 * second, now))
        assertFalse(shouldUseFix("gps", 60 * second, "network", 59 * second, now))
    }

    @Test fun newestFixWinsWithoutRecentGps() {
        val now = 100 * second
        assertTrue(shouldUseFix(null, null, "passive", 10 * second, now))
        assertTrue(shouldUseFix("network", 80 * second, "gps", 90 * second, now))
        assertFalse(shouldUseFix("network", 90 * second, "passive", 80 * second, now))
    }

    @Test fun muchCoarserFixWaitsWhileCurrentIsRecent() {
        val now = 100 * second
        assertFalse(shouldUseFix("fused", 90 * second, "network", 99 * second, now, 8f, 120f))
        assertTrue(shouldUseFix("fused", 90 * second, "network", 99 * second, now, 8f, 20f))
        assertTrue(shouldUseFix("fused", 60 * second, "network", 99 * second, now, 8f, 120f))
    }
}
