package de.akzepabel.armyknife.tools.spot

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SpotTest {
    @Test fun metricDistances() {
        assertEquals("8 m", formatDistance(8.4f, Locale.GERMANY))
        assertEquals("240 m", formatDistance(238f, Locale.GERMANY))
        assertEquals("1,2 km", formatDistance(1234f, Locale.GERMANY))
        assertEquals("1.2 km", formatDistance(1234f, Locale.UK))
        assertEquals("18 km", formatDistance(18_300f, Locale.GERMANY))
    }

    @Test fun imperialWhereUsed() {
        assertEquals("330 ft", formatDistance(100f, Locale.US))
        assertEquals("1.2 mi", formatDistance(1931f, Locale.US))
    }
}
