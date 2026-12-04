package de.akzepabel.armyknife.tools.timer

import org.junit.Assert.assertEquals
import org.junit.Test

class DialMathTest {
    @Test fun anglesClockwiseFromTwelve() {
        assertEquals(0f, DialMath.angleAt(0f, -1f), 1e-4f)
        assertEquals(90f, DialMath.angleAt(1f, 0f), 1e-4f)
        assertEquals(180f, DialMath.angleAt(0f, 1f), 1e-4f)
        assertEquals(270f, DialMath.angleAt(-1f, 0f), 1e-4f)
    }

    @Test fun scaleIsSecondsThenHalfMinutesThenMinutesThenFiveMinutes() {
        assertEquals(15_000L, DialMath.toMs(22.5f)) // first quarter: seconds
        assertEquals(60_000L, DialMath.toMs(90f))
        assertEquals(90_000L, DialMath.toMs(97.5f)) // 1–5 min: half minutes
        assertEquals(300_000L, DialMath.toMs(150f))
        assertEquals(600_000L, DialMath.toMs(174f)) // 5–30 min: minutes
        assertEquals(1_800_000L, DialMath.toMs(270f))
        assertEquals(3_600_000L, DialMath.toMs(300f)) // 30 min–2 h: five minutes
        assertEquals(7_200_000L, DialMath.toMs(360f))
    }

    @Test fun snapsToTheStepOfEachSection() {
        assertEquals(46_000L, DialMath.toMs(69.2f)) // 46.13 s → 46 s
        assertEquals(120_000L, DialMath.toMs(104.6f)) // 1:58 → 2:00
        assertEquals(2_400_000L, DialMath.toMs(279f)) // 39 min → 40 min
    }

    @Test fun laterLapsAddTwoHoursInFiveMinuteSteps() {
        assertEquals(7_200_000L + 3_600_000L, DialMath.toMs(540f))
        assertEquals(24 * 3_600_000L, DialMath.toMs(DialMath.MAX_DEG))
    }

    @Test fun inverseRoundTripsOnStepValues() {
        for (ms in listOf(0L, 30_000L, 60_000L, 150_000L, 300_000L, 900_000L, 1_800_000L, 3_600_000L, 7_200_000L, 10_800_000L)) {
            assertEquals(ms, DialMath.toMs(DialMath.fromMs(ms)))
        }
    }

    @Test fun windingPastTwelveKeepsCounting() {
        assertEquals(380f, DialMath.wind(360f, 350f, 10f), 1e-3f)
        assertEquals(0f, DialMath.wind(10f, 90f, 30f), 0f)
    }
}
