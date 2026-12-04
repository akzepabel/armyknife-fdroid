package de.akzepabel.armyknife.tools.compass

import de.akzepabel.armyknife.tools.angleDelta
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.abs

class HeadingTest {
    @Test fun cardinals() {
        assertEquals(1, cardinalIndex(42f))
        assertEquals(0, cardinalIndex(359f))
        assertEquals(0, cardinalIndex(-10f))
        assertEquals(6, cardinalIndex(270f))
    }

    @Test fun deltaTakesTheShortWay() {
        assertEquals(2f, angleDelta(1f, 359f), 1e-4f)
        assertEquals(-2f, angleDelta(359f, 1f), 1e-4f)
        assertEquals(180f, angleDelta(180f, 0f), 1e-4f)
    }

    @Test fun smootherCrossesNorthWithoutSpinning() {
        val s = HeadingSmoother()
        s.update(359f, 1_000_000_000L)
        val next = s.update(1f, 1_020_000_000L)
        assertEquals(true, abs(angleDelta(next, 0f)) < 2f)
    }

    @Test fun oneEuroDampsNoiseAndFollowsATurn() {
        val steady = HeadingSmoother()
        var time = 1_000_000_000L
        steady.update(0f, time)
        repeat(100) {
            time += 20_000_000L
            steady.update(if (it % 2 == 0) 1f else 359f, time)
        }
        assertEquals(true, abs(angleDelta(steady.update(0f, time + 20_000_000L), 0f)) < 0.5f)

        val turning = HeadingSmoother()
        time = 1_000_000_000L
        turning.update(0f, time)
        var result = 0f
        for (angle in 6..90 step 6) {
            time += 20_000_000L
            result = turning.update(angle.toFloat(), time)
        }
        assertEquals(true, result > 75f)
    }

    // Device-to-world rotation: heading [yaw] clockwise from north, then the top tipped up by
    // [pitch], then leaned about the long axis by [roll] (degrees). Row-major, as Android's.
    private fun rotation(yaw: Double, pitch: Double, roll: Double): FloatArray {
        fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>) = Array(3) { i -> DoubleArray(3) { j -> (0..2).sumOf { a[i][it] * b[it][j] } } }
        val y = Math.toRadians(-yaw); val p = Math.toRadians(pitch); val r = Math.toRadians(roll)
        val rz = arrayOf(doubleArrayOf(cos(y), -sin(y), 0.0), doubleArrayOf(sin(y), cos(y), 0.0), doubleArrayOf(0.0, 0.0, 1.0))
        val rx = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, cos(p), -sin(p)), doubleArrayOf(0.0, sin(p), cos(p)))
        val ry = arrayOf(doubleArrayOf(cos(r), 0.0, sin(r)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(-sin(r), 0.0, cos(r)))
        return mul(mul(rz, rx), ry).flatMap { row -> row.map { it.toFloat() } }.toFloatArray()
    }

    @Test fun headingStaysPutAsThePhoneTipsUp() {
        for (pitch in listOf(0.0, 20.0, 45.0, 60.0, 75.0, 89.0, 90.0)) {
            assertEquals("pitch $pitch", 30f, headingFromRotationMatrix(rotation(30.0, pitch, 0.0), 0), 0.01f)
        }
    }

    @Test fun leaningSidewaysDoesNotTurnIt() {
        for (pitch in listOf(0.0, 30.0, 60.0)) for (roll in listOf(-20.0, 10.0, 25.0)) {
            assertEquals("pitch $pitch roll $roll", 30f, headingFromRotationMatrix(rotation(30.0, pitch, roll), 0), 0.01f)
        }
    }

    @Test fun uprightItPointsWhereTheCameraLooks() =
        // Turned 20° about its own upright axis, the camera looks 20° further left.
        assertEquals(10f, headingFromRotationMatrix(rotation(30.0, 90.0, 20.0), 0), 0.01f)

    @Test fun acrossNorth() = assertEquals(350f, headingFromRotationMatrix(rotation(350.0, 40.0, 0.0), 0), 0.01f)

    @Test fun fusionFollowsGyroThenConvergesToAbsolute() {
        val fusion = OrientationFusion()
        fusion.updateAbsolute(rotation(0.0, 0.0, 0.0), false)
        fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_000_000_000L, 0)
        val turned = fusion.updateGyroscope(floatArrayOf(0f, 0f, (-Math.PI / 2).toFloat()), 1_200_000_000L, 0)!!
        assertEquals(true, headingFromRotationMatrix(turned, 0) > 15f)
        fusion.updateAbsolute(rotation(20.0, 0.0, 0.0), false)
        for (i in 1..150) fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_200_000_000L + i * 20_000_000L, 0)
        assertEquals(20f, headingFromRotationMatrix(fusion.matrix!!, 0), 1f)
    }

    @Test fun fusionResetsAfterSustainedLargeDisagreement() {
        val fusion = OrientationFusion()
        fusion.updateAbsolute(rotation(0.0, 0.0, 0.0), false)
        fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_000_000_000L, 0)
        fusion.updateAbsolute(rotation(90.0, 0.0, 0.0), false)
        for (i in 1..60) fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_000_000_000L + i * 20_000_000L, 0)
        assertEquals(90f, headingFromRotationMatrix(fusion.matrix!!, 0), 1f)
    }

    @Test fun disturbedFieldDoesNotResetGyroEstimate() {
        val fusion = OrientationFusion()
        fusion.updateAbsolute(rotation(0.0, 0.0, 0.0), false)
        fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_000_000_000L, 0)
        fusion.updateAbsolute(rotation(90.0, 0.0, 0.0), true)
        for (i in 1..60) fusion.updateGyroscope(floatArrayOf(0f, 0f, 0f), 1_000_000_000L + i * 20_000_000L, 0)
        assertEquals(true, headingFromRotationMatrix(fusion.matrix!!, 0) < 20f)
    }

    @Test fun interferenceChecksMagnitudeAndTiltDependentDip() {
        val check = FieldInterference()
        assertEquals(false, check.update(floatArrayOf(40f, 0f, 0f), floatArrayOf(0f, 0f, 9.8f)))
        assertEquals(true, check.update(floatArrayOf(70f, 0f, 0f), floatArrayOf(0f, 0f, 9.8f)))
        assertEquals(true, check.update(floatArrayOf(40f, 0f, 0f), floatArrayOf(9.8f, 0f, 0f)))
        assertEquals(false, check.update(floatArrayOf(40f, 0f, 0f), floatArrayOf(0f, 0f, 9.8f)))
    }

    @Test fun latchIgnoresShortFlickers() {
        val latch = DisturbanceLatch()
        val ms = 1_000_000L
        assertEquals(false, latch.update(false, 1 * ms))
        assertEquals(false, latch.update(true, 100 * ms))
        assertEquals(false, latch.update(false, 200 * ms))
        assertEquals(false, latch.update(true, 300 * ms))
        assertEquals(true, latch.update(true, 1100 * ms))
        assertEquals(true, latch.update(false, 1200 * ms))
        assertEquals(true, latch.update(true, 1300 * ms))
        assertEquals(true, latch.update(false, 1400 * ms))
        assertEquals(false, latch.update(false, 4500 * ms))
    }
}
