package de.akzepabel.armyknife.tools.level

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Tilt from an accelerometer/gravity reading (device axes; the reading points away from the
 * ground). Angles are degrees; 0 means level.
 */
object LevelMath {
    /** Phone lying flat: tilt around the long axis (x) and the short axis (y). */
    fun surface(ax: Float, ay: Float, az: Float): Pair<Float, Float> =
        deg(atan2(ax, az)) to deg(atan2(ay, az))

    /** Total tilt of a flat phone, whatever the direction. */
    fun surfaceTotal(ax: Float, ay: Float, az: Float): Float = deg(atan2(sqrt(ax * ax + ay * ay), az))

    /**
     * Phone standing on an edge: the rotation within the screen plane, measured from the nearest
     * upright or sideways position (so it works on any of the four edges).
     */
    fun edge(ax: Float, ay: Float): Float {
        val roll = deg(atan2(ax, ay))
        return roll - (roll / 90f).roundToInt() * 90f
    }

    /**
     * Phone standing on an edge: the rotation within the screen plane, −180..180, not snapped to
     * an edge. 0 is upright, so the bottom edge's slope from horizontal.
     */
    fun rotation(ax: Float, ay: Float): Float = deg(atan2(ax, ay))

    /** The angle between two [rotation]s, 0..180, whichever way round. */
    fun angleBetween(a: Float, b: Float): Float {
        var d = (b - a) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return kotlin.math.abs(d)
    }

    /**
     * The phone's own error from two readings of one spot, the second with the phone turned end for
     * end: the slope reads opposite ways, the error the same, so it is their average.
     */
    fun offset(first: Float, second: Float): Float = (first + second) / 2f

    /** True when the phone is closer to flat than to standing. */
    fun isFlat(ax: Float, ay: Float, az: Float) = kotlin.math.abs(az) > sqrt(ax * ax + ay * ay)

    private fun deg(rad: Float) = Math.toDegrees(rad.toDouble()).toFloat()

    /** A tilt as a gradient: 1° is 1.7 % (17 mm rise per metre), as builders give falls for drains and ramps. */
    fun slopePercent(degrees: Float): Float = (kotlin.math.tan(Math.toRadians(degrees.toDouble())) * 100).toFloat()

    /**
     * Where the true horizontal at the phone's own height shows in the back camera's picture: the
     * picture points (u right, v down, from the centre, in px) whose view ray is horizontal, the line
     * ax·u − ay·v = f·az for the gravity reading and the focal length [f] in picture px. Returns the
     * line's point nearest the centre and its unit direction; null while the phone lies too flat.
     */
    fun cameraHorizon(ax: Float, ay: Float, az: Float, f: Float): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
        val n2 = ax * ax + ay * ay
        if (n2 < 1e-3f || abs(az) > 3 * sqrt(n2)) return null
        val n = sqrt(n2)
        val k = f * az / n2
        return (ax * k to -ay * k) to (ay / n to ax / n)
    }

    /**
     * An edge drawn from (0, 0) to ([dx], [dy]) in screen px (y down) against the true horizontal or
     * vertical, whichever it is nearer, with the gravity reading of when the picture was taken:
     * degrees (positive: turned anticlockwise, so a level edge's right end is higher, a plumb edge's
     * top leans left) and whether it is the vertical.
     */
    fun edgeAgainstLevel(dx: Float, dy: Float, ax: Float, ay: Float): Pair<Float, Boolean> {
        val screen = deg(atan2(-dy, dx))
        // the true horizontal at the centre runs along (ay, ax) on screen
        val horizontal = deg(atan2(-ax, ay))
        val rel = screen - horizontal
        val quarter = (rel / 90f).roundToInt()
        return (rel - quarter * 90f) to (abs(quarter) % 2 == 1)
    }
}
