package de.akzepabel.armyknife.tools.timer

import de.akzepabel.armyknife.tools.angleDelta
import kotlin.math.atan2
import kotlin.math.roundToLong

/**
 * The timer dial: dragging around the ring winds time on or off. The scale is not linear (as in
 * the classic Ovo timer), so short and long times are both easy to set on one lap:
 *
 *   0°–90°    0 s – 1 min     in 1 s steps
 *   90°–150°  1 – 5 min       in 30 s steps
 *   150°–270° 5 – 30 min      in 1 min steps
 *   270°–360° 30 min – 2 h    in 5 min steps
 *
 * Each further lap adds 2 h in 5-minute steps, up to 24 h.
 */
object DialMath {
    private class Segment(val fromDeg: Float, val toDeg: Float, val fromMs: Long, val toMs: Long, val stepMs: Long)

    private val firstLap = listOf(
        Segment(0f, 90f, 0, 60_000, 1_000),
        Segment(90f, 150f, 60_000, 300_000, 30_000),
        Segment(150f, 270f, 300_000, 1_800_000, 60_000),
        Segment(270f, 360f, 1_800_000, 7_200_000, 300_000),
    )
    private const val LAP_MS = 7_200_000L
    private const val LATER_STEP_MS = 300_000L
    const val MAX_DEG = 12 * 360f // 2 h + 11 × 2 h = 24 h

    /** Degrees clockwise from 12 o'clock for a point relative to the dial's centre. */
    fun angleAt(dx: Float, dy: Float): Float =
        (Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat() + 360f) % 360f

    /** Winds [deg] by the finger's movement from [from] to [to], the short way round, within 0…24 h. */
    fun wind(deg: Float, from: Float, to: Float): Float = (deg + angleDelta(to, from)).coerceIn(0f, MAX_DEG)

    /** The time at a dial position, snapped to that part of the scale's step. */
    fun toMs(deg: Float): Long {
        val d = deg.coerceIn(0f, MAX_DEG)
        if (d >= 360f) {
            val raw = LAP_MS + (d - 360f) / 360f * LAP_MS
            return snap(raw, LAP_MS, LATER_STEP_MS)
        }
        val s = firstLap.first { d <= it.toDeg }
        val raw = s.fromMs + (d - s.fromDeg) / (s.toDeg - s.fromDeg) * (s.toMs - s.fromMs)
        return snap(raw, s.fromMs, s.stepMs)
    }

    /** The dial position for a time (inverse of [toMs], before snapping). */
    fun fromMs(ms: Long): Float {
        if (ms <= 0) return 0f
        if (ms >= LAP_MS) return (360f + (ms - LAP_MS).toFloat() / LAP_MS * 360f).coerceAtMost(MAX_DEG)
        val s = firstLap.first { ms <= it.toMs }
        return s.fromDeg + (ms - s.fromMs).toFloat() / (s.toMs - s.fromMs) * (s.toDeg - s.fromDeg)
    }

    private fun snap(raw: Float, base: Long, step: Long): Long = base + ((raw - base) / step).roundToLong() * step
}
