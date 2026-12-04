package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.school.FieldInput
import de.akzepabel.armyknife.tools.calculator.school.Fields

/** What the markup pane works out: both percentages (the default), or the price, or the cost. */
enum class MarkupSolve { Margins, Price, Cost }

/** What the percentage is: the markup on the cost (Aufschlag) or the margin of the price (Handelsspanne). */
enum class MarkupPercent { Markup, Margin }

/**
 * Pricing from cost and selling price (both net): the markup on the cost (Aufschlag) and the
 * margin of the price (Handelsspanne), in per cent. [solve] works backwards from a percentage:
 * the price from the cost, or the most the cost may be for a price, the percentage being a
 * [MarkupPercent] of whichever of the two it is measured on.
 */
data class MarkupState(
    val solve: MarkupSolve = MarkupSolve.Margins,
    val percentKind: MarkupPercent = MarkupPercent.Markup,
    override val texts: List<String> = listOf("", ""),
    override val active: Int = 0,
) : Fields<MarkupState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    /** The money value the percentage works from: the cost in the Price mode, the price in the Cost mode. */
    private val money: Exact? get() = FieldInput.value(texts[0])?.takeIf { it.sign > 0 }

    /** The percentage of the Price and Cost modes. */
    private val percent: Exact? get() = if (solve == MarkupSolve.Margins) null else FieldInput.value(texts[1])

    /** 1 ± percentage/100, or null while it is missing or leaves nothing of the money. */
    private val factor: Exact?
        get() = percent?.let { p ->
            when (percentKind) {
                MarkupPercent.Markup -> Exact.ONE + p / Exact.HUNDRED
                MarkupPercent.Margin -> Exact.ONE - p / Exact.HUNDRED
            }
        }?.takeIf { it.sign > 0 }

    /** The selling price worked out in the Price mode. */
    val solvedPrice: Exact?
        get() {
            if (solve != MarkupSolve.Price) return null
            return money?.let { m -> factor?.let { if (percentKind == MarkupPercent.Markup) m * it else m / it } }
        }

    /** The most the cost may be, worked out in the Cost mode. */
    val solvedCost: Exact?
        get() {
            if (solve != MarkupSolve.Cost) return null
            return money?.let { m -> factor?.let { if (percentKind == MarkupPercent.Markup) m / it else m * it } }
        }

    /** The cost (net): typed, or worked out in the Cost mode. */
    val cost: Exact? get() = if (solve == MarkupSolve.Cost) solvedCost else FieldInput.value(texts[0])?.takeIf { it.sign > 0 }

    /** The selling price (net): typed, or worked out in the Price mode. */
    val price: Exact?
        get() = when (solve) {
            MarkupSolve.Margins -> FieldInput.value(texts[1])?.takeIf { it.sign > 0 }
            MarkupSolve.Price -> solvedPrice
            MarkupSolve.Cost -> FieldInput.value(texts[0])?.takeIf { it.sign > 0 }
        }

    val profit: Exact? get() = cost?.let { c -> price?.let { it - c } }
    val markup: Exact? get() = profit?.let { it / cost!! * Exact.HUNDRED }
    val margin: Exact? get() = profit?.let { it / price!! * Exact.HUNDRED }

    /** Switches what is solved for; what was typed moves to the slot that means the same in the new mode. */
    fun withSolve(s: MarkupSolve): MarkupState {
        if (s == solve) return this
        val costText = if (solve == MarkupSolve.Cost) "" else texts[0]
        val priceText = when (solve) { MarkupSolve.Margins -> texts[1]; MarkupSolve.Cost -> texts[0]; MarkupSolve.Price -> "" }
        val percentText = if (solve == MarkupSolve.Margins) "" else texts[1]
        val t = when (s) {
            MarkupSolve.Margins -> listOf(costText, priceText)
            MarkupSolve.Price -> listOf(costText, percentText)
            MarkupSolve.Cost -> listOf(priceText, percentText)
        }
        return copy(solve = s, texts = t, active = 0)
    }

    fun withPercent(p: MarkupPercent): MarkupState = if (p == percentKind) this else copy(percentKind = p)
}
