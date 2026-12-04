package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

enum class TipField { Bill, Percent, People }

/**
 * Tip and split: the [bill], a tip [percent] and how many [people] share it, each typed on the
 * keypad and each allowed to be a sum ("48.60+12.30"). Money is exact (BigDecimal). Each share is
 * rounded up to the cent, so the shares never fall short; with [roundUp] each share is a whole
 * amount and the total and tip follow from it.
 */
data class TipState(
    val bill: String = "",
    val percent: String = "10",
    val people: String = "1",
    val roundUp: Boolean = false,
    val active: TipField = TipField.Bill,
) {
    val billAmount: BigDecimal
        get() = (ExprInput.value(bill) ?: 0.0).coerceAtLeast(0.0).toBigDecimal().setScale(2, RoundingMode.HALF_UP)

    /** The tip in percent, 0 to [MAX_PERCENT]; decimals such as 12.5 are fine. */
    val percentValue: BigDecimal
        get() = (ExprInput.value(percent) ?: 0.0).coerceIn(0.0, MAX_PERCENT.toDouble()).toBigDecimal().stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }

    val peopleCount: Int get() = (ExprInput.value(people) ?: 1.0).roundToInt().coerceIn(1, MAX_PEOPLE)

    // Exact: Kotlin's "/" on BigDecimal would keep the bill's scale and drop cents.
    private val withTip: BigDecimal get() = (billAmount * (BigDecimal(100) + percentValue)).movePointLeft(2)

    val perPerson: BigDecimal
        get() = withTip.divide(peopleCount.toBigDecimal(), if (roundUp) 0 else 2, RoundingMode.CEILING)

    val total: BigDecimal
        get() = if (roundUp) perPerson * peopleCount.toBigDecimal() else withTip.setScale(2, RoundingMode.HALF_UP)

    val tip: BigDecimal get() = total - billAmount

    /** Whether the tip is exactly [p] percent, for highlighting the quick choices. */
    fun isPercent(p: Int) = !ExprInput.isSum(percent) && percentValue.compareTo(BigDecimal(p)) == 0

    /** A keypad key into the active field; "Next" goes bill → tip → people → bill. */
    fun press(key: Char): TipState = when (key) {
        NEXT_KEY -> copy(active = TipField.entries[(active.ordinal + 1) % TipField.entries.size])
        else -> when (active) {
            TipField.Bill -> copy(bill = ExprInput.press(bill, key))
            TipField.Percent -> copy(percent = ExprInput.press(percent, key))
            TipField.People -> copy(people = ExprInput.press(people, key))
        }
    }

    fun withPercent(p: Int) = copy(percent = p.coerceIn(0, MAX_PERCENT).toString())

    companion object {
        const val MAX_PERCENT = 100
        const val MAX_PEOPLE = 99
        val QUICK_PERCENTS = listOf(0, 5, 10, 15, 20)
    }
}
