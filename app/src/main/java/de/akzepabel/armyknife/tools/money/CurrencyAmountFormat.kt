package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.calculator.formatMoney
import java.math.BigDecimal
import java.math.RoundingMode

internal enum class CurrencyScale { Lakh, Crore, Million, Billion }

internal data class CompactCurrencyAmount(val number: String, val scale: CurrencyScale)

/** A short reading for large converted amounts. The exact amount is always shown separately. */
internal fun compactCurrencyAmount(value: Double, code: String): CompactCurrencyAmount? {
    if (!value.isFinite()) return null
    val amount = BigDecimal.valueOf(value)
    val magnitude = amount.abs()
    var (divisor, scale) = when {
        code == "INR" && magnitude >= BigDecimal("10000000") -> BigDecimal("10000000") to CurrencyScale.Crore
        code == "INR" && magnitude >= BigDecimal("100000") -> BigDecimal("100000") to CurrencyScale.Lakh
        code != "INR" && magnitude >= BigDecimal("1000000000") -> BigDecimal("1000000000") to CurrencyScale.Billion
        code != "INR" && magnitude >= BigDecimal("1000000") -> BigDecimal("1000000") to CurrencyScale.Million
        else -> return null
    }
    var rounded = amount.divide(divisor, 2, RoundingMode.HALF_UP)
    if (scale == CurrencyScale.Lakh && rounded.abs() >= BigDecimal("100")) {
        divisor = BigDecimal("10000000")
        scale = CurrencyScale.Crore
        rounded = amount.divide(divisor, 2, RoundingMode.HALF_UP)
    } else if (scale == CurrencyScale.Million && rounded.abs() >= BigDecimal("1000")) {
        divisor = BigDecimal("1000000000")
        scale = CurrencyScale.Billion
        rounded = amount.divide(divisor, 2, RoundingMode.HALF_UP)
    }
    val number = rounded.stripTrailingZeros().toPlainString()
    return CompactCurrencyAmount(number, scale)
}

/** Full currency amount, using Indian 3-2-2 digit grouping for rupees. */
internal fun exactCurrencyAmount(value: Double, code: String): String? {
    val formatted = formatMoney(value, CurrencyState.decimals(code)) ?: return null
    if (code != "INR") return formatted
    val negative = formatted.startsWith('−')
    val body = formatted.removePrefix("−")
    val integer = body.substringBefore('.').replace(" ", "")
    val fraction = body.substringAfter('.', "")
    val grouped = if (integer.length <= 3) integer else {
        val leading = integer.dropLast(3).reversed().chunked(2).joinToString(" ").reversed()
        "$leading ${integer.takeLast(3)}"
    }
    return (if (negative) "−" else "") + grouped + (if (fraction.isNotEmpty()) ".$fraction" else "")
}
