package de.akzepabel.armyknife.tools.level

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class LevelMathTest {
    private val g = 9.81f
    private fun rad(d: Double) = Math.toRadians(d)

    /** Gravity as the phone reads it when turned [deg] degrees within the screen plane, standing. */
    private fun turned(deg: Double) = (g * sin(rad(deg))).toFloat() to (g * cos(rad(deg))).toFloat()

    @Test fun rotationIsNotSnappedToAnEdge() {
        for (deg in listOf(0.0, 37.5, 90.0, 135.0, -60.0)) {
            val (x, y) = turned(deg)
            assertEquals(deg.toFloat(), LevelMath.rotation(x, y), 1e-3f)
        }
    }

    @Test fun angleBetweenTwoEdges() {
        assertEquals(37.5f, LevelMath.angleBetween(10f, 47.5f), 1e-4f)
        assertEquals(37.5f, LevelMath.angleBetween(47.5f, 10f), 1e-4f)
        // Across the ±180 seam it takes the short way round.
        assertEquals(20f, LevelMath.angleBetween(170f, -170f), 1e-4f)
        assertEquals(180f, LevelMath.angleBetween(-90f, 90f), 1e-4f)
    }

    @Test fun flatIsLevel() {
        val (x, y) = LevelMath.surface(0f, 0f, g)
        assertEquals(0f, x, 1e-4f)
        assertEquals(0f, y, 1e-4f)
        assertTrue(LevelMath.isFlat(0f, 0f, g))
    }

    @Test fun surfaceTiltAroundEachAxis() {
        val (x, _) = LevelMath.surface((g * sin(rad(2.0))).toFloat(), 0f, (g * cos(rad(2.0))).toFloat())
        assertEquals(2f, x, 1e-3f)
        assertEquals(5f, LevelMath.surfaceTotal(0f, (g * sin(rad(5.0))).toFloat(), (g * cos(rad(5.0))).toFloat()), 1e-3f)
    }

    @Test fun edgeWorksOnEveryEdge() {
        // Upright on the bottom edge, tilted 1.5°.
        assertEquals(1.5f, LevelMath.edge((g * sin(rad(1.5))).toFloat(), (g * cos(rad(1.5))).toFloat()), 1e-3f)
        // On its long side (landscape), tilted −2°.
        assertEquals(-2f, LevelMath.edge(g * cos(rad(2.0)).toFloat(), (g * sin(rad(2.0))).toFloat()), 1e-3f)
        assertFalse(LevelMath.isFlat(0f, g, 0.5f))
    }

    @Test fun slopeAsAGradient() {
        assertEquals(100f, LevelMath.slopePercent(45f), 0.01f)
        assertEquals(1.745f, LevelMath.slopePercent(1f), 0.001f) // 17 mm per metre
        assertEquals(0f, LevelMath.slopePercent(0f), 0f)
    }

    @Test fun horizonSitsInTheMiddleWhenLookingLevel() {
        val (p, d) = LevelMath.cameraHorizon(0f, 9.81f, 0f, 1000f)!!
        assertEquals(0f, p.first, 1e-3f)
        assertEquals(0f, p.second, 1e-3f)
        assertEquals(1f, d.first, 1e-3f)
        assertEquals(0f, d.second, 1e-3f)
    }

    @Test fun lookingUpMovesTheHorizonDown() {
        // the top tilted back by 10°: the camera looks up, so the horizon is f·tan 10° below the centre
        val a = Math.toRadians(10.0)
        val (p, _) = LevelMath.cameraHorizon(0f, (9.81 * kotlin.math.cos(a)).toFloat(), (-9.81 * kotlin.math.sin(a)).toFloat(), 1000f)!!
        assertEquals(0f, p.first, 1e-3f)
        assertEquals((1000 * kotlin.math.tan(a)).toFloat(), p.second, 0.5f)
    }

    @Test fun noHorizonWhenLyingFlat() {
        assertEquals(null, LevelMath.cameraHorizon(0.1f, 0.1f, 9.8f, 1000f))
    }

    @Test fun edgeAgainstTheTrueHorizontalAndVertical() {
        // an edge rising 1° to the right, the phone level
        val dy = -(100 * kotlin.math.tan(Math.toRadians(1.0))).toFloat()
        val (deg, vertical) = LevelMath.edgeAgainstLevel(100f, dy, 0f, 9.81f)
        assertEquals(1f, deg, 0.01f)
        assertEquals(false, vertical)
        // the same edge seen with the phone turned 1° clockwise (its x reading negative): the world's
        // horizontal shows turned 1° anticlockwise on screen, so the edge is level
        val r = Math.toRadians(1.0)
        assertEquals(0f, LevelMath.edgeAgainstLevel(100f, dy, (-9.81 * kotlin.math.sin(r)).toFloat(), (9.81 * kotlin.math.cos(r)).toFloat()).first, 0.01f)
        // a door frame leaning: drawn upwards and slightly left
        val (lean, plumb) = LevelMath.edgeAgainstLevel(-2f, -100f, 0f, 9.81f)
        assertEquals(true, plumb)
        assertEquals(1.15f, lean, 0.02f)
    }

    @Test
    fun calibrationFromTwoReadingsTurnedRound() {
        // a table sloping 0.6° and a sensor 0.4° off: 1.0° one way round, −0.2° the other
        val offset = LevelMath.offset(1.0f, -0.2f)
        assertEquals(0.4f, offset, 1e-5f)
        assertEquals(0.6f, 1.0f - offset, 1e-5f)
        // turned round, the slope reads the other way
        assertEquals(-0.6f, -0.2f - offset, 1e-5f)
    }
}
