package de.akzepabel.armyknife.tools.calculator.school

import de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator
import de.akzepabel.armyknife.tools.calculator.math.Exact
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * The numbers behind the Wertetabelle's graph: the curve sampled, and its zeros, turning points and
 * crossings found by bisection and golden-section search between the samples. Doubles only; the
 * table keeps the exact values.
 */
object GraphMath {
    /** f at x through the exact engine, or null where f has no value (√ of a negative, 1 ÷ 0). */
    fun eval(f: String, x: Double, degrees: Boolean): Double? {
        if (f.isEmpty() || !x.isFinite()) return null
        val bd = BigDecimal(x).round(MathContext(15))
        val exact = Exact.of(bd.unscaledValue()).let { if (bd.scale() > 0) it / Exact.of(java.math.BigInteger.TEN.pow(bd.scale())) else it * Exact.of(java.math.BigInteger.TEN.pow(-bd.scale())) }
        val v = ExpressionEvaluator.tryExact(f, degrees, exact)?.value ?: return null
        // crcalc's doubleValue asserts on some values very close to 0; their decimals do instead.
        val d = try { v.toDouble() } catch (_: AssertionError) { runCatching { v.toBigDecimal(60).toDouble() }.getOrNull() }
        return d?.takeIf { it.isFinite() }
    }

    /** f at [count] + 1 evenly spaced x from [x0] to [x1]. */
    fun sample(fn: (Double) -> Double?, x0: Double, x1: Double, count: Int): List<Pair<Double, Double?>> =
        (0..count).map { i -> (x0 + (x1 - x0) * i / count).let { x -> x to fn(x) } }

    enum class Kind { Zero, Min, Max, Crossing }

    data class Point(val x: Double, val y: Double, val kind: Kind)

    /** Where the sampled values change sign (or touch 0 at a turning point), refined. */
    fun zeros(fn: (Double) -> Double?, s: List<Pair<Double, Double?>>, turning: List<Point> = emptyList()): List<Point> {
        val out = ArrayList<Point>()
        for (i in 0 until s.lastIndex) {
            val (xa, ya) = s[i]
            val (xb, yb) = s[i + 1]
            if (ya == null || yb == null) continue
            when {
                ya == 0.0 -> out += Point(xa, 0.0, Kind.Zero)
                ya * yb < 0 && jumpFree(ya, yb, s, i) -> bisect(fn, xa, xb, ya)?.let { out += Point(it, 0.0, Kind.Zero) }
            }
        }
        s.lastOrNull()?.takeIf { it.second == 0.0 }?.let { out += Point(it.first, 0.0, Kind.Zero) }
        // x² touches 0 without changing sign: its turning point is a zero too.
        val span = s.mapNotNull { it.second }.let { v -> if (v.isEmpty()) 1.0 else (v.max() - v.min()).coerceAtLeast(1e-12) }
        turning.filter { abs(it.y) < span * 1e-9 }.forEach { t -> if (out.none { abs(it.x - t.x) < 1e-6 * max(1.0, abs(t.x)) }) out += Point(t.x, 0.0, Kind.Zero) }
        return out.sortedBy { it.x }.let(::distinct)
    }

    /** Highs and lows: where the samples turn, refined by golden-section search. */
    fun turningPoints(fn: (Double) -> Double?, s: List<Pair<Double, Double?>>): List<Point> {
        val out = ArrayList<Point>()
        for (i in 1 until s.lastIndex) {
            val a = s[i - 1].second ?: continue
            val b = s[i].second ?: continue
            val c = s[i + 1].second ?: continue
            val low = b <= a && b < c || b < a && b <= c
            val high = b >= a && b > c || b > a && b >= c
            if (!low && !high) continue
            // A pole (1 ÷ x) or jump looks like a turn between samples; a real one is gentle.
            val step = max(abs(b - a), abs(c - b))
            val range = s.mapNotNull { it.second }.let { it.max() - it.min() }
            if (range > 0 && step > range * 0.5) continue
            val x = golden(fn, s[i - 1].first, s[i + 1].first, low) ?: continue
            val y = fn(x) ?: continue
            out += Point(x, y, if (low) Kind.Min else Kind.Max)
        }
        return distinct(out)
    }

    /** Where f and g cross: the zeros of f − g. */
    fun crossings(f: (Double) -> Double?, g: (Double) -> Double?, x0: Double, x1: Double, count: Int): List<Point> {
        val d = { x: Double -> f(x)?.let { a -> g(x)?.let { b -> a - b } } }
        val s = sample(d, x0, x1, count)
        return zeros(d, s, turningPoints(d, s)).mapNotNull { z -> f(z.x)?.let { Point(z.x, it, Kind.Crossing) } }
    }

    /** A sign change across a pole (1 ÷ x at 0) is no zero: the values on either side are far apart. */
    private fun jumpFree(ya: Double, yb: Double, s: List<Pair<Double, Double?>>, i: Int): Boolean {
        val neighbours = listOfNotNull(s.getOrNull(i - 1)?.second, s.getOrNull(i + 2)?.second)
        if (neighbours.isEmpty()) return true
        val typical = neighbours.zip(listOf(ya, yb)).maxOfOrNull { (n, y) -> abs(n - y) } ?: return true
        return abs(yb - ya) <= max(typical * 8, 1e-9)
    }

    private fun bisect(fn: (Double) -> Double?, a0: Double, b0: Double, ya0: Double): Double? {
        var a = a0
        var b = b0
        var ya = ya0
        repeat(60) {
            val m = (a + b) / 2
            val ym = fn(m) ?: return null
            if (ym == 0.0) return m
            if (ya * ym < 0) b = m else { a = m; ya = ym }
        }
        return (a + b) / 2
    }

    private fun golden(fn: (Double) -> Double?, a0: Double, b0: Double, low: Boolean): Double? {
        val r = (kotlin.math.sqrt(5.0) - 1) / 2
        var a = a0
        var b = b0
        val v = { x: Double -> fn(x)?.let { if (low) it else -it } }
        var c = b - r * (b - a)
        var d = a + r * (b - a)
        var fc = v(c) ?: return null
        var fd = v(d) ?: return null
        repeat(80) {
            if (fc < fd) { b = d; d = c; fd = fc; c = b - r * (b - a); fc = v(c) ?: return null }
            else { a = c; c = d; fc = fd; d = a + r * (b - a); fd = v(d) ?: return null }
        }
        return (a + b) / 2
    }

    private fun distinct(ps: List<Point>): List<Point> {
        val out = ArrayList<Point>()
        ps.sortedBy { it.x }.forEach { p -> if (out.none { it.kind == p.kind && abs(it.x - p.x) < 1e-7 * max(1.0, abs(p.x)) }) out += p }
        return out
    }

    /** A grid step of 1, 2 or 5 × 10ⁿ, giving about [lines] lines across [span]. */
    fun niceStep(span: Double, lines: Int = 8): Double {
        val raw = span / lines
        val p = 10.0.pow(floor(log10(raw)))
        return listOf(1.0, 2.0, 5.0, 10.0).first { it * p >= raw } * p
    }

    /** A rounded value for the graph's labels: at most 3 decimals, −0 as 0; values a hair from a whole number as that number. */
    fun round(v: Double, decimals: Int = 3): BigDecimal {
        val near = Math.rint(v)
        val x = if (abs(v - near) < 1e-9 * max(1.0, abs(v))) near else v
        return BigDecimal(x).setScale(decimals, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros().let { if (it.signum() == 0) BigDecimal.ZERO else it }
    }
}
