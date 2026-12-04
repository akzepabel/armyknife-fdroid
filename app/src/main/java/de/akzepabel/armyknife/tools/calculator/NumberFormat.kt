package de.akzepabel.armyknife.tools.calculator

import java.math.BigDecimal
import java.math.MathContext

private const val THIN_SPACE = ' '

/**
 * Formats a result for display: up to 12 significant digits, trailing zeros dropped, thousands
 * grouped with thin spaces, a real minus sign, and scientific notation for huge or tiny values
 * (1.5 × 10¹³).
 * Returns null for NaN/∞ so callers can show an error instead.
 */
fun formatNumber(v: Double, maxSignificant: Int = 12): String? {
    if (v.isNaN() || v.isInfinite()) return null
    return formatDecimal(BigDecimal(v), maxSignificant)
}

/** [formatNumber] for an exact decimal; the rounding to [maxSignificant] digits is the only loss. */
fun formatDecimal(v: BigDecimal, maxSignificant: Int = 12): String {
    if (v.signum() == 0) return "0"
    val a = v.abs()
    val text = if (a >= BigDecimal("1e12") || a < BigDecimal("1e-6")) {
        // Seven significant digits, as "%.6e" gives them: 1.5 × 10¹³.
        val r = v.round(MathContext(7))
        val exp = r.precision() - r.scale() - 1
        val mantissa = r.movePointLeft(exp).stripTrailingZeros().toPlainString()
        // Narrow no-break spaces keep "× 10¹³" from wrapping away from its number.
        mantissa + " × 10" + superscript(exp)
    } else {
        val plain = v.round(MathContext(maxSignificant)).stripTrailingZeros().toPlainString()
        val neg = plain.startsWith('-')
        val body = plain.removePrefix("-")
        val intPart = body.substringBefore('.')
        val frac = body.substringAfter('.', "")
        (if (neg) "-" else "") + groupThousands(intPart) + (if (frac.isNotEmpty()) ".$frac" else "")
    }
    return text.replace('-', '−')
}

/** "1234567" as "1 234 567", with thin spaces. */
fun groupThousands(digits: String): String = digits.reversed().chunked(3).joinToString(THIN_SPACE.toString()).reversed()

private fun superscript(n: Int): String =
    n.toString().map { c -> if (c == '-') '⁻' else "⁰¹²³⁴⁵⁶⁷⁸⁹"[c - '0'] }.joinToString("")

/** The same value as plain text the evaluator accepts again (for continuing after "="). */
fun plainNumber(v: Double): String =
    BigDecimal(v).round(MathContext(12)).stripTrailingZeros().toPlainString()

/** Money with exactly [decimals] decimals, thousands grouped like [formatNumber]: 1 234.50. */
fun formatMoney(v: BigDecimal, decimals: Int = 2): String {
    val plain = v.setScale(decimals, java.math.RoundingMode.HALF_UP).toPlainString()
    val neg = plain.startsWith('-')
    val body = plain.removePrefix("-")
    val intPart = body.substringBefore('.')
    val frac = body.substringAfter('.', "")
    val grouped = intPart.reversed().chunked(3).joinToString(THIN_SPACE.toString()).reversed()
    return (if (neg) "−" else "") + grouped + (if (frac.isNotEmpty()) ".$frac" else "")
}

fun formatMoney(v: Double, decimals: Int = 2): String? = if (v.isFinite()) formatMoney(BigDecimal(v), decimals) else null
