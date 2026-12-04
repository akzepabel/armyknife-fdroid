package de.akzepabel.armyknife.tools.lookup.school

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

private val ZERO = BigInteger.ZERO
private val ONE = BigInteger.ONE

data class Rational private constructor(val n: BigInteger, val d: BigInteger) : Comparable<Rational> {
    companion object {
        fun of(n: BigInteger, d: BigInteger = ONE): Rational {
            require(d != ZERO)
            val sign = d.signum()
            val g = n.gcd(d)
            return Rational(n / g * BigInteger.valueOf(sign.toLong()), d / g * BigInteger.valueOf(sign.toLong()))
        }
        fun parse(raw: String): Rational? {
            val s = raw.trim().replace('−', '-').replace(',', '.')
            if (!Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)").matches(s)) return null
            val decimal = BigDecimal(s)
            return of(decimal.unscaledValue(), BigInteger.TEN.pow(decimal.scale().coerceAtLeast(0)))
        }
    }
    operator fun plus(other: Rational) = of(n * other.d + other.n * d, d * other.d)
    operator fun minus(other: Rational) = of(n * other.d - other.n * d, d * other.d)
    operator fun times(other: Rational) = of(n * other.n, d * other.d)
    operator fun div(other: Rational) = of(n * other.d, d * other.n)
    operator fun unaryMinus() = of(-n, d)
    override fun compareTo(other: Rational) = (n * other.d).compareTo(other.n * d)
    fun abs() = if (n.signum() < 0) -this else this
    fun tex(german: Boolean): String = if (d == ONE) n.toString().replace("-", "−") else {
        val den = d.toString()
        // Terminating input decimals stay decimal in substitutions; roots use fractions.
        "${if (n.signum() < 0) "−" else ""}\\frac{${n.abs()}}{$den}"
    }
    fun number(german: Boolean): String {
        var denominator = d
        while (denominator.mod(BigInteger.valueOf(2)) == ZERO) denominator /= BigInteger.valueOf(2)
        while (denominator.mod(BigInteger.valueOf(5)) == ZERO) denominator /= BigInteger.valueOf(5)
        return if (denominator == ONE) BigDecimal(n).divide(BigDecimal(d)).stripTrailingZeros().toPlainString().replace("-", "−").let { if (german) it.replace(".", "{,}") else it }
        else tex(german)
    }
    fun decimal() = BigDecimal(n).divide(BigDecimal(d), 12, RoundingMode.HALF_UP)
}


/**
 * The whole square root, rounded down, as BigInteger.sqrt() gives it; that one exists on Android
 * only from 13 on and crashes the app before. Throws for negatives, like it.
 */
internal fun BigInteger.floorSqrt(): BigInteger {
    if (signum() < 0) throw ArithmeticException("Square root of a negative number")
    if (signum() == 0) return ZERO
    // Newton from above: 2^⌈bits/2⌉ is at least the root; each step lowers x until it would rise.
    var x = ONE.shiftLeft((bitLength() + 1) / 2)
    while (true) {
        val y = (x + this / x).shiftRight(1)
        if (y >= x) return x
        x = y
    }
}
