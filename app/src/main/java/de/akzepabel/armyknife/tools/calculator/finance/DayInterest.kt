package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.school.FieldInput
import de.akzepabel.armyknife.tools.calculator.school.Fields

/**
 * Day interest: what a capital at a rate per year earns over a few days, on a year of [basis]
 * days — 360 (the German commercial method) or 365.
 */
data class DayInterestState(
    val basis: Int = 360,
    override val texts: List<String> = listOf("", "", ""),
    override val active: Int = 0,
) : Fields<DayInterestState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    private val capital: Exact? get() = FieldInput.value(texts[0])?.takeIf { it.sign > 0 }
    private val rate: Exact? get() = FieldInput.value(texts[1])?.takeIf { it.sign >= 0 }
    private val days: Exact? get() = FieldInput.value(texts[2])?.takeIf { it.sign >= 0 }

    /** capital · rate · days / (100 · basis). */
    val interest: Exact?
        get() = capital?.let { c -> rate?.let { r -> days?.let { d -> c * r * d / (Exact.HUNDRED * Exact.of(basis.toLong())) } } }

    val total: Exact? get() = interest?.let { i -> capital?.let { c -> c + i } }
}
