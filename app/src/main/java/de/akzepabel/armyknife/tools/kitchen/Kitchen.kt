package de.akzepabel.armyknife.tools.kitchen

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.SWAP_KEY
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** The Kitchen tool's tabs. */
enum class KitchenMode(@param:StringRes val label: Int) {
    Servings(R.string.kitchen_servings),
    Tin(R.string.kitchen_tin),
    Ingredients(R.string.kitchen_ingredients),
    Oven(R.string.kitchen_oven),
}

/** What the Oven tab shows. */
enum class OvenPage(@param:StringRes val label: Int) {
    Temperatures(R.string.kitchen_temperatures),
    Core(R.string.kitchen_core),
}

/**
 * A kitchen amount as people write it: the nearest quarter or third below 20 (4½, ¾), else at most
 * two decimals, fewer for larger amounts ("375", "12.5"). A point, for [de.akzepabel.armyknife.ui.text.localized].
 */
fun kitchenNumber(v: Double): String {
    if (!v.isFinite()) return "—"
    if (v > 0 && v < 20) {
        val whole = floor(v + 1e-9)
        val f = v - whole
        val w = whole.toLong()
        if (f < 0.015) return "$w"
        if (f > 0.985) return "${w + 1}"
        FRACTIONS.firstOrNull { abs(f - it.first) < 0.015 }?.let { return (if (w > 0) "$w" else "") + it.second }
    }
    return plain(v, if (v < 10) 2 else if (v < 100) 1 else 0)
}

private val FRACTIONS = listOf(0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾")

/** [v] with at most [decimals] decimals, trailing zeros dropped. */
fun plain(v: Double, decimals: Int): String =
    if (!v.isFinite()) "—" else BigDecimal(v).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('-', '−')

// --- Servings ---

/** One amount of the recipe, and the name it may have been given ("Flour"). */
data class Amount(val text: String, val name: String = "")

enum class ServingsField { From, To, Amount }

/**
 * The recipe scaler: the recipe serves [from], [to] are wanted, and every amount is multiplied by
 * to ÷ from. Amounts are typed one after another into [input]; Next adds it to [amounts].
 * Each field takes sums, as Money's fields do.
 */
data class ServingsState(
    val from: String = "4",
    val to: String = "4",
    val amounts: List<Amount> = emptyList(),
    val input: String = "",
    val active: ServingsField = ServingsField.Amount,
) {
    val factor: Double?
        get() {
            val f = ExprInput.value(from) ?: return null
            val t = ExprInput.value(to) ?: return null
            return if (f > 0 && t >= 0) t / f else null
        }

    fun scaled(text: String): Double? = factor?.let { f -> ExprInput.value(text)?.let { it * f } }

    fun press(key: Char): ServingsState = when {
        key == NEXT_KEY -> when (active) {
            ServingsField.From -> copy(active = ServingsField.To)
            ServingsField.To -> copy(active = ServingsField.Amount)
            ServingsField.Amount ->
                if (input.isNotEmpty() && ExprInput.value(input) != null && amounts.size < MAX_AMOUNTS) copy(amounts = amounts + Amount(input), input = "")
                else this
        }
        else -> when (active) {
            ServingsField.From -> copy(from = ExprInput.press(from, key))
            ServingsField.To -> copy(to = ExprInput.press(to, key))
            ServingsField.Amount -> copy(input = ExprInput.press(input, key))
        }
    }

    fun rename(i: Int, name: String) = copy(amounts = amounts.mapIndexed { j, a -> if (j == i) a.copy(name = name.trim()) else a })

    fun remove(i: Int) = copy(amounts = amounts.filterIndexed { j, _ -> j != i })

    /** A factor from elsewhere (the baking tin): the recipe stays at 1, the wanted amount becomes the factor. */
    fun withFactor(f: Double) = copy(from = "1", to = plain(f, 3).replace('−', '-'), active = ServingsField.Amount)

    companion object {
        const val MAX_AMOUNTS = 40
    }
}

// --- Baking tin ---

enum class TinShape { Round, Rect }

/** A tin: round with diameter [a], or rectangular [a] × [b], in cm. */
data class Tin(val shape: TinShape = TinShape.Round, val a: String = "26", val b: String = "") {
    val area: Double?
        get() {
            val x = ExprInput.value(a)?.takeIf { it > 0 } ?: return null
            return if (shape == TinShape.Round) PI * x * x / 4 else ExprInput.value(b)?.takeIf { it > 0 }?.let { x * it }
        }
}

/** The recipe's tin and yours; the recipe scales by the ratio of their areas. [part] is 'a' or 'b'. */
data class TinState(
    val recipe: Tin = Tin(TinShape.Round, "26"),
    val yours: Tin = Tin(TinShape.Round, "20"),
    val yoursActive: Boolean = true,
    val part: Char = 'a',
) {
    val factor: Double? get() = recipe.area?.let { r -> yours.area?.let { it / r } }

    private val tin get() = if (yoursActive) yours else recipe

    private fun withTin(t: Tin) = if (yoursActive) copy(yours = t) else copy(recipe = t)

    fun press(key: Char): TinState {
        if (key == NEXT_KEY) {
            // recipe a (b) → yours a (b) → recipe a …
            return when {
                part == 'a' && tin.shape == TinShape.Rect -> copy(part = 'b')
                else -> copy(yoursActive = !yoursActive, part = 'a')
            }
        }
        val t = tin
        return withTin(if (part == 'a') t.copy(a = ExprInput.press(t.a, key)) else t.copy(b = ExprInput.press(t.b, key)))
    }

    fun pick(yours: Boolean, part: Char = 'a') = copy(yoursActive = yours, part = part)

    fun setShape(yours: Boolean, shape: TinShape): TinState {
        val t = if (yours) this.yours else recipe
        if (t.shape == shape) return pick(yours)
        val n = if (shape == TinShape.Round) Tin(shape, "26") else Tin(shape, "20", "30")
        return (if (yours) copy(yours = n) else copy(recipe = n)).pick(yours)
    }

    fun setSize(yours: Boolean, a: String, b: String = "") =
        (if (yours) copy(yours = this.yours.copy(a = a, b = b)) else copy(recipe = recipe.copy(a = a, b = b))).pick(yours)

    companion object {
        val ROUND_SIZES = listOf(18, 20, 22, 24, 26, 28)
        val RECT_SIZES = listOf(20 to 20, 25 to 25, 20 to 30, 30 to 40)
    }
}

// --- Ingredients: cups and grams ---

/**
 * Grams in one US cup, from King Arthur Baking's ingredient weight chart
 * (kingarthurbaking.com/learn/ingredient-weight-chart; where it lists half a cup or a spoon, scaled to a cup).
 */
enum class Ingredient(@param:StringRes val label: Int, val gramsPerCup: Double) {
    Flour(R.string.ingredient_flour, 120.0),
    WholeWheat(R.string.ingredient_whole_wheat, 113.0),
    Sugar(R.string.ingredient_sugar, 198.0),
    BrownSugar(R.string.ingredient_brown_sugar, 213.0),
    IcingSugar(R.string.ingredient_icing_sugar, 113.0),
    Butter(R.string.ingredient_butter, 226.0),
    Oats(R.string.ingredient_oats, 89.0),
    Cocoa(R.string.ingredient_cocoa, 84.0),
    Almonds(R.string.ingredient_almonds, 96.0),
    Walnuts(R.string.ingredient_walnuts, 113.0),
    ChocolateChips(R.string.ingredient_chocolate_chips, 170.0),
    Raisins(R.string.ingredient_raisins, 149.0),
    Rice(R.string.ingredient_rice, 198.0),
    Cornstarch(R.string.ingredient_cornstarch, 112.0),
    Salt(R.string.ingredient_salt, 288.0),
    Honey(R.string.ingredient_honey, 336.0),
    PeanutButter(R.string.ingredient_peanut_butter, 270.0),
    Milk(R.string.ingredient_milk, 227.0),
    Cream(R.string.ingredient_cream, 227.0),
    Water(R.string.ingredient_water, 227.0),
    Oil(R.string.ingredient_oil, 198.0),
}

/** US measures in cups: 16 tablespoons to the cup, 3 teaspoons to the tablespoon. Grams last, for the other way round. */
enum class Measure(@param:StringRes val label: Int, val cups: Double) {
    Cup(R.string.measure_cup, 1.0),
    Tbsp(R.string.measure_tbsp, 1.0 / 16),
    Tsp(R.string.measure_tsp, 1.0 / 48),
    Grams(R.string.measure_g, 0.0),
}

data class CupsState(val ingredient: Ingredient = Ingredient.Flour, val measure: Measure = Measure.Cup, val input: String = "1") {
    val amount: Double? get() = ExprInput.value(input)

    /** Grams for a measure; or, typed in grams, the cups. */
    val result: Double? get() = amount?.let { if (measure == Measure.Grams) it / ingredient.gramsPerCup else it * measure.cups * ingredient.gramsPerCup }

    fun press(key: Char) = if (key == SWAP_KEY) swapped() else copy(input = ExprInput.press(input, key))

    /** From cups to grams and back, carrying the amount across. */
    fun swapped(): CupsState {
        val r = result ?: return copy(measure = if (measure == Measure.Grams) Measure.Cup else Measure.Grams)
        return if (measure == Measure.Grams) copy(measure = Measure.Cup, input = plain(r, 2).replace('−', '-'))
        else copy(measure = Measure.Grams, input = plain(r, 0).replace('−', '-'))
    }
}


// --- Oven ---

/** British gas marks with the Celsius and Fahrenheit printed beside them. */
val GasMarks = listOf(1 to (140 to 275), 2 to (150 to 300), 3 to (170 to 325), 4 to (180 to 350), 5 to (190 to 375), 6 to (200 to 400), 7 to (220 to 425), 8 to (230 to 450), 9 to (240 to 475))

data class OvenState(val input: String = "180", val fahrenheit: Boolean = false) {
    val celsius: Double? get() = ExprInput.value(input)?.let { if (fahrenheit) (it - 32) * 5 / 9 else it }

    /** The other scale, rounded to a whole degree. */
    val other: Int? get() = ExprInput.value(input)?.let { if (fahrenheit) ((it - 32) * 5 / 9).roundToInt() else (it * 9 / 5 + 32).roundToInt() }

    /** The gas mark within 10 °C, or null. */
    val gasMark: Int? get() = celsius?.let { c -> GasMarks.minByOrNull { abs(it.second.first - c) }?.takeIf { abs(it.second.first - c) <= 10 }?.first }

    /** A fan oven, 20 °C lower than top and bottom heat, in the scale typed. */
    val fan: Int? get() = celsius?.let { c -> if (fahrenheit) ((c - FAN_LOWER) * 9 / 5 + 32).roundToInt() else (c - FAN_LOWER).roundToInt() }

    fun press(key: Char) = if (key == SWAP_KEY) copy(fahrenheit = !fahrenheit, input = other?.toString() ?: input) else copy(input = ExprInput.press(input, key))

    companion object {
        const val FAN_LOWER = 20
    }
}

// --- Core temperatures ---

class CoreRow(@param:StringRes val what: Int, val celsius: String)
class CoreGroup(@param:StringRes val title: Int, val rows: List<CoreRow>)

/** From Betty Bossi's low-temperature cooking table (Niedergartabelle), the only source used here. */
val CoreTemperatures = listOf(
    CoreGroup(R.string.core_beef, listOf(CoreRow(R.string.core_rare, "50–55"), CoreRow(R.string.core_medium, "55"), CoreRow(R.string.core_more_done, "60"))),
    CoreGroup(R.string.core_veal, listOf(CoreRow(R.string.core_veal_roast, "60"))),
    CoreGroup(R.string.core_pork, listOf(CoreRow(R.string.core_pork_fillet, "60–65"))),
    CoreGroup(R.string.core_lamb, listOf(CoreRow(R.string.core_lamb_leg, "60"), CoreRow(R.string.core_lamb_loin, "55"))),
    CoreGroup(R.string.core_poultry, listOf(CoreRow(R.string.core_chicken_breast, "70"), CoreRow(R.string.core_duck_breast, "65"))),
)
