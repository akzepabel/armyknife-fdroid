package de.akzepabel.armyknife.tools.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EggMathTest {
    @Test fun waterBoilsAtHundredAtSeaLevelAndLowerUpHigh() {
        assertEquals(100.0, EggMath.boilingC(EggMath.SEA_LEVEL_HPA), 0.01)
        assertEquals(99.7, EggMath.boilingC(1003.0), 0.1)
        assertEquals(EggMath.boilingC(EggMath.pressureAt(1000.0)), 96.7, 0.3)
    }

    @Test fun mediumSoftEggFromTheFridgeTakesAboutFiveMinutes() {
        // 27.05 · 58^(2/3) · ln(0.76 · 93 / 34) ≈ 297 s
        assertEquals(297.0, EggMath.cookMs(58, 7.0, 66.0, 100.0) / 1000.0, 1.0)
    }

    @Test fun matchesWilliamsOwnExamples() {
        // 57 g at 63 °C: 4½ min from the fridge (4 °C), 3½ from the room (21 °C); 47 g 4 min, 67 g 5 min
        fun min(g: Int, from: Double) = EggMath.cookMs(g, from, 63.0, 100.0) / 60_000.0
        assertEquals(4.5, min(57, 4.0), 0.1)
        assertEquals(3.5, min(57, 21.0), 0.3)
        assertEquals(4.0, min(47, 4.0), 0.1)
        assertEquals(5.0, min(67, 4.0), 0.1)
    }

    @Test fun biggerColderAndFirmerAllTakeLonger() {
        val base = EggMath.cookMs(58, 20.0, 66.0, 100.0)
        assertTrue(EggMath.cookMs(68, 20.0, 66.0, 100.0) > base)
        assertTrue(EggMath.cookMs(58, 7.0, 66.0, 100.0) > base)
        assertTrue(EggMath.cookMs(58, 20.0, 78.0, 100.0) > base)
        assertTrue(EggMath.cookMs(58, 20.0, 66.0, 95.0) > base)
    }

    @Test fun neverAimsAboveTheWater() {
        assertTrue(EggMath.cookMs(58, 7.0, 84.0, 80.0) > 0)
    }

    @Test fun picksTheNearestNamedDonenessAndSize() {
        assertEquals(EggMath.Doneness.SOFT, EggMath.nearestDoneness(65))
        assertEquals(EggMath.Doneness.HARD, EggMath.nearestDoneness(84))
        assertEquals(EggMath.Size.L, EggMath.nearestSize(66))
    }
}
