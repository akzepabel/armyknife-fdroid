package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.plainNumber
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The currency converter: an amount (typed, and allowed to be a sum) in [from], shown in [to].
 * "=" turns a sum into its amount; swapping carries the converted amount across.
 */
data class CurrencyState(
    val input: String = "100",
    val from: String = "EUR",
    val to: String = "USD",
) {
    val amount: Double get() = (ExprInput.value(input) ?: 0.0).coerceAtLeast(0.0)

    /** The amount in [to], or null while [rates] lack one of the two currencies. */
    fun converted(rates: Rates): Double? {
        val a = rates.rate(from) ?: return null
        val b = rates.rate(to) ?: return null
        return amount / a * b
    }

    /** How many [to] one [from] buys, or null as for [converted]. */
    fun rate(rates: Rates): Double? = rates.rate(from)?.let { a -> rates.rate(to)?.let { b -> b / a } }

    fun press(key: Char): CurrencyState = when (key) {
        '=' -> if (ExprInput.isSum(input)) copy(input = toInput(amount, from)) else this
        else -> copy(input = ExprInput.press(input, key))
    }

    fun swapped(rates: Rates): CurrencyState = copy(from = to, to = from, input = converted(rates)?.let { toInput(it, to) } ?: input)

    /** Picking the other side's currency swaps the two. */
    fun withFrom(code: String, rates: Rates) = if (code == to) swapped(rates) else copy(from = code)

    fun withTo(code: String, rates: Rates) = if (code == from) swapped(rates) else copy(to = code)

    companion object {
        /** Whole cents (or whatever the currency counts in), without trailing zeros. */
        fun toInput(v: Double, code: String): String =
            plainNumber(BigDecimal.valueOf(v).setScale(decimals(code), RoundingMode.HALF_UP).toDouble())

        fun decimals(code: String): Int =
            runCatching { java.util.Currency.getInstance(code).defaultFractionDigits }.getOrNull()?.takeIf { it >= 0 } ?: 2
    }
}
