package de.akzepabel.armyknife.tools.converter

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.ui.text.NumberInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the converter shows. [input] is what was typed: a plain number ("42.195", "−40"), or for a
 * compound unit its parts separated by '|' ("6|2" = 6 ft 2 in, "48|51|24" = 48° 51′ 24″).
 */
data class ConverterState(
    val category: UnitCategory = Units.Length,
    val from: MeasureUnit = Units.Length.unit("km")!!,
    val to: MeasureUnit = Units.Length.unit("mi")!!,
    val input: String = "1",
    /** The exact value carried over by a swap, used until the input is edited. */
    val carried: Double? = null,
) {
    val inputValue: Double
        get() = carried ?: from.compound?.parse(input) ?: (input.replace('−', '-').toDoubleOrNull() ?: 0.0)

    val output: Double get() = convert(inputValue, from, to)

    /**
     * The input as shown on the card, split where the cursor goes: ("6", " ft") while typing feet,
     * ("6 ft 2", " in") after the inch key; (input, "") for plain units.
     */
    val inputDisplay: Pair<String, String>
        get() = from.compound?.typing(input) ?: (input to "")

    /** The part the unit key moves on to, or null when the last part is being typed (or the unit has none). */
    val nextPart: String?
        get() = from.compound?.parts?.getOrNull(input.count { it == '|' } + 1)

    /**
     * One keypad press: digits, '.', 'C' (clear), '<' (delete), '±' (sign), and 'U' which, for a
     * compound unit, moves on to the next part (the "in" key; ′ then ″ for an angle).
     */
    fun press(k: Char): ConverterState {
        if (isBases) return copy(input = NumberSystems.press(input, system(from), k))
        val s = input
        val next = when (k) {
            'C' -> "0"
            '<' -> s.dropLast(1).ifEmpty { "0" }.let { if (it == "−") "0" else it }
            '±' -> if (from.compound != null) s else if (s.startsWith('−')) s.drop(1) else if (s == "0") s else "−$s"
            'U' -> if (nextPart == null) s else "$s|"
            '.' -> s.substringAfterLast('|').let { part -> s.dropLast(part.length) + NumberInput.point(part) }
            else -> s.substringAfterLast('|').let { part -> s.dropLast(part.length) + NumberInput.digit(part, k) }
        }
        return copy(input = next, carried = if (next == s) carried else null)
    }

    /** Swaps the units and carries the result across, so the numbers stay meaningful. */
    fun swapped(): ConverterState =
        if (isBases) copy(from = to, to = from, input = NumberSystems.typed(NumberSystems.value(input, system(from)), system(to)))
        else output.let { copy(from = to, to = from, input = inputFor(it, to), carried = it) }

    /** Number systems: whole numbers typed as text in [from]'s system, not values with a factor. */
    val isBases: Boolean get() = category === Units.Bases

    /** The typed number, when the category is number systems. */
    val wholeValue: Long? get() = NumberSystems.value(input, system(from))

    /** Picks a new source unit; switching between plain and compound units keeps the quantity. */
    fun withFrom(unit: MeasureUnit): ConverterState {
        if (unit == to) return swapped()
        if (isBases) return copy(from = unit, input = NumberSystems.typed(NumberSystems.value(input, system(from)), system(unit)), carried = null)
        val keepText = (unit.compound == null) == (from.compound == null)
        return copy(from = unit, input = if (keepText) input else inputFor(convert(inputValue, from, unit), unit), carried = null)
    }

    fun withTo(unit: MeasureUnit): ConverterState = if (unit == from) swapped() else copy(to = unit)

    companion object {
        fun system(unit: MeasureUnit) = NumberSystem.of(unit.id) ?: NumberSystem.DEC

        /** A value as editable input in [unit]: compound parts, whole cents for money, or up to 8 significant digits. */
        fun inputFor(value: Double, unit: MeasureUnit): String {
            unit.compound?.let { return it.toInput(value) }
            if (!value.isFinite()) return "0"
            val exact = java.math.BigDecimal(value)
            val rounded = unit.decimals?.let { exact.setScale(it, java.math.RoundingMode.HALF_UP) } ?: exact.round(java.math.MathContext(8))
            val plain = rounded.stripTrailingZeros().toPlainString()
            return plain.replace('-', '−')
        }
    }
}

/** Remembers the last category and the last unit pair within each category. */
object ConverterStore {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(ConverterState())
    val state: StateFlow<ConverterState> = _state.asStateFlow()
    /** The unit categories, in chip order. */
    val categories: List<UnitCategory> = Units.all.flatMap { if (it === Units.Data) listOf(it, Units.Bases) else listOf(it) }

    fun init(context: Context) {
        prefs = context.getSharedPreferences("converter", Context.MODE_PRIVATE)
        val stored = prefs.getString("category", null)
        // Currencies moved to the Money tool, sizes and paper to Look up; a converter left on them opens on length.
        val category = categories.firstOrNull { it.id == stored } ?: Units.Length
        _state.value = stateFor(category).copy(input = prefs.getString(inputKey(category), null) ?: defaultInput(category))
    }

    private fun stateFor(category: UnitCategory): ConverterState {
        val pair = prefs.getString("units_${category.id}", null)?.split(',')
        val from = category.unit(pair?.getOrNull(0)) ?: category.unit(category.defaultFrom)!!
        val to = category.unit(pair?.getOrNull(1)) ?: category.unit(category.defaultTo)!!
        // Number systems keep their own typed text ("7CA" means nothing in metres), and units theirs.
        val now = _state.value
        val input = when {
            category === Units.Bases -> prefs.getString(inputKey(category), null) ?: defaultInput(category)
            now.isBases -> prefs.getString(inputKey(category), null) ?: defaultInput(category)
            // A typed "6|2" (feet & inches) means nothing to a plain unit; keep just the number.
            from.compound == null -> now.input.substringBefore('|')
            else -> now.input
        }
        return ConverterState(category, from, to, input)
    }

    fun selectCategory(category: UnitCategory) {
        set(stateFor(category))
    }

    /** A conversion typed into home's search: [from] → [to] with [input] typed. */
    fun open(category: UnitCategory, from: MeasureUnit, to: MeasureUnit, input: String) = set(ConverterState(category, from, to, input))

    fun setFrom(unit: MeasureUnit) = set(_state.value.withFrom(unit))

    fun setTo(unit: MeasureUnit) = set(_state.value.withTo(unit))

    fun swap() = set(_state.value.swapped())

    fun key(k: Char) = set(_state.value.press(k))

    private fun inputKey(category: UnitCategory) = if (category === Units.Bases) "input_bases" else "input"

    private fun defaultInput(category: UnitCategory) = if (category === Units.Bases) "255" else "1"

    private fun set(s: ConverterState) {
        _state.value = s
        prefs.edit {
            putString("category", s.category.id)
            putString("units_${s.category.id}", "${s.from.id},${s.to.id}")
            putString(inputKey(s.category), s.input)
        }
    }
}
