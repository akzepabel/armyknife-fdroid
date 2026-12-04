package de.akzepabel.armyknife.tools.compass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.Surface
import de.akzepabel.armyknife.tools.angleDelta
import de.akzepabel.armyknife.tools.hasSensor
import de.akzepabel.armyknife.tools.Reading
import de.akzepabel.armyknife.tools.sensorReadings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlin.math.*

/** The nearest of the eight compass points, 0 = north, clockwise (1 = northeast for 42°). */
fun cardinalIndex(deg: Float) = (((deg % 360 + 360) % 360 + 22.5f) / 45f).toInt() % 8

/**
 * Azimuth in degrees (0 = magnetic north, clockwise) from gravity and the magnetic field, both in
 * device coordinates, for the direction the screen's top points, corrected for how the screen is
 * currently rotated. Null while the two can't fix a direction (in free fall, or field along gravity).
 *
 * Not from the fused rotation-vector sensor: on some phones (the user's BL9000) it comes out
 * mirrored, north and south swapped, while the raw sensors are right.
 */
fun azimuthFromGravityAndField(gravity: FloatArray, field: FloatArray, displayRotation: Int): Float? {
    val r = FloatArray(9)
    if (!SensorManager.getRotationMatrix(r, null, gravity, field)) return null
    return headingFromRotationMatrix(r, displayRotation)
}

/**
 * The heading from a device-to-world rotation matrix (row-major; world x east, y north, z up).
 *
 * Android's getOrientation() azimuth swings wildly as the phone tilts up towards upright (its
 * angles break down near 90° pitch), which made the compass jump with the angle it was held at.
 * Instead: take the screen's "up" axis and the camera's line of sight (out of the back), both
 * of which point forward when the phone tips forward, and use their horizontal parts. Up to
 * about 60° the up axis alone gives the heading, exactly, however the phone leans sideways;
 * from there to about 84° the line of sight takes over, as an upright phone points where its
 * camera looks.
 */
fun headingFromRotationMatrix(r: FloatArray, displayRotation: Int): Float {
    // The screen's up axis in device coordinates, as the screen is rotated.
    val (ux, uy) = when (displayRotation) {
        Surface.ROTATION_90 -> -1f to 0f
        Surface.ROTATION_180 -> 0f to -1f
        Surface.ROTATION_270 -> 1f to 0f
        else -> 0f to 1f
    }
    // World components of that axis (columns 0 and 1 of r), and of the line of sight, −z (column 2).
    val upEast = r[0] * ux + r[1] * uy
    val upNorth = r[3] * ux + r[4] * uy
    val upUp = r[6] * ux + r[7] * uy
    val w = ((kotlin.math.abs(upUp) - 0.87f) / 0.12f).coerceIn(0f, 1f)
    val east = upEast - w * r[2]
    val north = upNorth - w * r[5]
    return ((Math.toDegrees(kotlin.math.atan2(east.toDouble(), north.toDouble())).toFloat()) + 360f) % 360f
}

/** A smoothed heading in degrees from magnetic north, with the magnetometer's calibration accuracy. */
data class HeadingReading(val degrees: Float, val accuracy: Int)

/**
 * Headings while collected, from gravity and the calibrated magnetic field, for the screen's
 * current [rotation]. A smaller [smoothing] eases more.
 */
fun headingReadings(context: Context, smoothing: Float = 0.15f, rotation: () -> Int): Flow<HeadingReading> = channelFlow {
    val gyroAvailable = hasSensor(context, Sensor.TYPE_GYROSCOPE)
    val gravityType = if (hasSensor(context, Sensor.TYPE_GRAVITY)) Sensor.TYPE_GRAVITY else Sensor.TYPE_ACCELEROMETER
    val input = Channel<Pair<Int, Reading>>(Channel.BUFFERED)
    for (type in listOf(gravityType, Sensor.TYPE_MAGNETIC_FIELD) + if (gyroAvailable) listOf(Sensor.TYPE_GYROSCOPE) else emptyList()) {
        launch { sensorReadings(context, type).collect { input.send(type to it) } }
    }
    val smoother = HeadingSmoother(if (gyroAvailable) smoothing * (0.35f / 0.15f) else smoothing)
    val fusion = if (gyroAvailable) OrientationFusion() else null
    val interference = FieldInterference()
    val latch = DisturbanceLatch()
    var gravity: FloatArray? = null
    var gravityTime = 0L
    var field: FloatArray? = null
    var fieldTime = 0L
    var accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    for ((type, reading) in input) {
        when (type) {
            gravityType -> {
                // Gravity is already filtered by Android; ease only the accelerometer fallback.
                val dt = seconds(reading.timestamp, gravityTime)
                gravity = if (gravityType == Sensor.TYPE_GRAVITY || gravity == null) reading.values else
                    lowPass(gravity, reading.values, dt, 0.3f)
                gravityTime = reading.timestamp
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val dt = seconds(reading.timestamp, fieldTime)
                field = field?.let { lowPass(it, reading.values, dt, 0.25f) } ?: reading.values
                fieldTime = reading.timestamp
                val g = gravity ?: continue
                // The eased field and a latch: judged on raw samples, accuracy flipped between low and high.
                val disturbed = latch.update(interference.update(field, g), reading.timestamp)
                accuracy = if (disturbed) minOf(reading.accuracy, SensorManager.SENSOR_STATUS_ACCURACY_LOW) else reading.accuracy
                val absolute = FloatArray(9)
                if (!SensorManager.getRotationMatrix(absolute, null, g, field)) continue
                fusion?.updateAbsolute(absolute, disturbed)
                val matrix = fusion?.matrix ?: absolute
                send(HeadingReading(smoother.update(headingFromRotationMatrix(matrix, rotation()), reading.timestamp), accuracy))
            }
            Sensor.TYPE_GYROSCOPE -> {
                val matrix = fusion?.updateGyroscope(reading.values, reading.timestamp, rotation()) ?: continue
                send(HeadingReading(smoother.update(headingFromRotationMatrix(matrix, rotation()), reading.timestamp), accuracy))
            }
        }
    }
}

private fun seconds(now: Long, before: Long): Float =
    if (before == 0L || now <= before) 0f else ((now - before) * 1e-9f).coerceAtMost(1f)

private fun lowPass(old: FloatArray, next: FloatArray, dt: Float, tau: Float): FloatArray {
    val a = dt / (tau + dt)
    return FloatArray(3) { old[it] + a * (next[it] - old[it]) }
}

/** A 1€ angle filter: motion raises the cutoff, but still headings receive stronger damping. */
class HeadingSmoother(private val factor: Float = 0.15f) {
    private var value: Float? = null
    private var previousRaw = 0f
    private var derivative = 0f
    private var timestamp = 0L

    fun update(raw: Float, time: Long): Float {
        val v = value ?: run {
            value = (raw % 360f + 360f) % 360f
            previousRaw = raw
            timestamp = time
            return value!!
        }
        val dt = seconds(time, timestamp)
        if (dt <= 0f) return v
        val velocity = angleDelta(raw, previousRaw) / dt
        previousRaw = raw
        val derivativeAlpha = alpha(1f, dt)
        derivative += derivativeAlpha * (velocity - derivative)
        val cutoff = (factor * 5f + factor * 0.3f * abs(derivative)).coerceIn(0.05f, 12f)
        val next = (v + angleDelta(raw, v) * alpha(cutoff, dt) + 360f) % 360f
        value = next
        timestamp = time
        return next
    }
}

private fun alpha(cutoff: Float, dt: Float): Float {
    val x = 2f * PI.toFloat() * cutoff * dt
    return x / (1f + x)
}

/** Field strength and dip should stay almost constant as the phone changes tilt. */
class FieldInterference {
    private var referenceMagnitude: Float? = null
    private var referenceDip = 0f
    private var referenceTilt = 0f

    fun update(field: FloatArray, gravity: FloatArray): Boolean {
        val magnitude = sqrt(field.sumOf { (it * it).toDouble() }).toFloat()
        if (magnitude !in 25f..65f) return true
        val gMagnitude = sqrt(gravity.sumOf { (it * it).toDouble() }).toFloat()
        if (gMagnitude < 1f) return true
        val dip = (field.indices.sumOf { (field[it] * gravity[it]).toDouble() } / (magnitude * gMagnitude)).toFloat()
        val tilt = acos((abs(gravity[2]) / gMagnitude).coerceIn(0f, 1f))
        val baseline = referenceMagnitude
        if (baseline == null) {
            referenceMagnitude = magnitude
            referenceDip = dip
            referenceTilt = tilt
            return false
        }
        val changedTilt = abs(tilt - referenceTilt) > Math.toRadians(20.0)
        val disturbed = changedTilt && (abs(magnitude - baseline) > 6f || abs(dip - referenceDip) > 0.12f)
        if (!disturbed && abs(tilt - referenceTilt) < Math.toRadians(10.0)) {
            referenceMagnitude = baseline * 0.995f + magnitude * 0.005f
            referenceDip = referenceDip * 0.995f + dip * 0.005f
        }
        return disturbed
    }
}

/**
 * Holds a disturbance verdict steady: it turns on only after [onAfterNs] of disturbed readings and
 * off only after [offAfterNs] of clean ones, so a field near a threshold doesn't flicker the label.
 */
class DisturbanceLatch(private val onAfterNs: Long = 700_000_000L, private val offAfterNs: Long = 3_000_000_000L) {
    private var state = false
    private var since = 0L

    fun update(disturbed: Boolean, time: Long): Boolean {
        if (disturbed == state) {
            since = 0L
            return state
        }
        if (since == 0L) since = time
        if (time - since >= if (disturbed) onAfterNs else offAfterNs) {
            state = disturbed
            since = 0L
        }
        return state
    }
}

/** Integrates device gyro motion and slowly corrects drift using absolute gravity and field. */
class OrientationFusion {
    private var estimate: Quaternion? = null
    private var absolute: Quaternion? = null
    private var disturbed = false
    private var gyroTime = 0L
    private var divergentSince = 0L

    val matrix: FloatArray? get() = estimate?.matrix()

    fun updateAbsolute(matrix: FloatArray, disturbed: Boolean) {
        absolute = Quaternion.fromMatrix(matrix)
        this.disturbed = disturbed
        if (estimate == null) estimate = absolute
    }

    fun updateGyroscope(rate: FloatArray, time: Long, displayRotation: Int): FloatArray? {
        var q = estimate ?: return null
        val dt = seconds(time, gyroTime)
        gyroTime = time
        if (dt <= 0f) return q.matrix()
        val length = sqrt(rate.sumOf { (it * it).toDouble() }).toFloat()
        if (length > 0f) {
            val half = length * dt / 2f
            val scale = sin(half) / length
            q = (q * Quaternion(cos(half), rate[0] * scale, rate[1] * scale, rate[2] * scale)).normalized()
        }
        absolute?.let { target ->
            val difference = abs(angleDelta(headingFromRotationMatrix(q.matrix(), displayRotation), headingFromRotationMatrix(target.matrix(), displayRotation)))
            // A disturbed field is not a trustworthy reason to snap the gyro estimate.
            divergentSince = if (!disturbed && difference > 30f) (divergentSince.takeIf { it != 0L } ?: time) else 0L
            q = if (divergentSince != 0L && time - divergentSince > 1_000_000_000L) {
                divergentSince = 0L
                target
            } else q.towards(target, 1f - exp(-dt / if (disturbed) 8f else 1.5f))
        }
        estimate = q
        return q.matrix()
    }
}

private data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {
    operator fun times(b: Quaternion) = Quaternion(
        w*b.w - x*b.x - y*b.y - z*b.z,
        w*b.x + x*b.w + y*b.z - z*b.y,
        w*b.y - x*b.z + y*b.w + z*b.x,
        w*b.z + x*b.y - y*b.x + z*b.w,
    )

    fun normalized(): Quaternion {
        val n = sqrt(w*w + x*x + y*y + z*z)
        return Quaternion(w/n, x/n, y/n, z/n)
    }

    fun towards(other: Quaternion, fraction: Float): Quaternion {
        val sign = if (w*other.w + x*other.x + y*other.y + z*other.z < 0f) -1f else 1f
        return Quaternion(w*(1f-fraction) + other.w*fraction*sign,
            x*(1f-fraction) + other.x*fraction*sign,
            y*(1f-fraction) + other.y*fraction*sign,
            z*(1f-fraction) + other.z*fraction*sign).normalized()
    }

    fun matrix(): FloatArray {
        val xx = x*x; val yy = y*y; val zz = z*z
        val xy = x*y; val xz = x*z; val yz = y*z
        val wx = w*x; val wy = w*y; val wz = w*z
        return floatArrayOf(
            1f-2f*(yy+zz), 2f*(xy-wz), 2f*(xz+wy),
            2f*(xy+wz), 1f-2f*(xx+zz), 2f*(yz-wx),
            2f*(xz-wy), 2f*(yz+wx), 1f-2f*(xx+yy),
        )
    }

    companion object {
        fun fromMatrix(r: FloatArray): Quaternion {
            val trace = r[0] + r[4] + r[8]
            return when {
                trace > 0f -> {
                    val s = sqrt(trace + 1f) * 2f
                    Quaternion(s/4f, (r[7]-r[5])/s, (r[2]-r[6])/s, (r[3]-r[1])/s)
                }
                r[0] > r[4] && r[0] > r[8] -> {
                    val s = sqrt(1f+r[0]-r[4]-r[8]) * 2f
                    Quaternion((r[7]-r[5])/s, s/4f, (r[1]+r[3])/s, (r[2]+r[6])/s)
                }
                r[4] > r[8] -> {
                    val s = sqrt(1f+r[4]-r[0]-r[8]) * 2f
                    Quaternion((r[2]-r[6])/s, (r[1]+r[3])/s, s/4f, (r[5]+r[7])/s)
                }
                else -> {
                    val s = sqrt(1f+r[8]-r[0]-r[4]) * 2f
                    Quaternion((r[3]-r[1])/s, (r[2]+r[6])/s, (r[5]+r[7])/s, s/4f)
                }
            }.normalized()
        }
    }
}
