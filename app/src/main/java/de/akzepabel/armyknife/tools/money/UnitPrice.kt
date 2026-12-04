package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.converter.MeasureUnit
import de.akzepabel.armyknife.tools.converter.UnitGroup
import de.akzepabel.armyknife.tools.converter.Units
import de.akzepabel.armyknife.tools.converter.convert
import de.akzepabel.armyknife.ui.components.NEXT_KEY

/** What a pack is measured in; prices compare per kilogram, litre or piece. */
enum class PriceKind(val units: List<MeasureUnit>, val base: MeasureUnit) {
    Mass(listOf("g", "kg", "oz", "lb").map { Units.Mass.unit(it)!! }, Units.Mass.unit("kg")!!),
    Volume(listOf("ml", "l", "floz", "pt", "gal").map { Units.Volume.unit(it)!! }, Units.Volume.unit("l")!!),
    Pieces(listOf(UnitPrice.PIECE), UnitPrice.PIECE);

    companion object {
        fun of(unitId: String): PriceKind = entries.firstOrNull { k -> k.units.any { it.id == unitId } } ?: Mass
        val allUnits: List<MeasureUnit> get() = entries.flatMap { it.units }

        /**
         * The units to pick from, in the order people shop by: pieces first, then metric, then
         * imperial and US, each under its heading (not grouped by weight and volume). [only]
         * narrows them to one kind, as for the second and third pack.
         */
        fun pickerUnits(only: PriceKind? = null): List<MeasureUnit> {
            fun pick(ids: List<String>, group: UnitGroup?) = ids.mapNotNull { id ->
                allUnits.firstOrNull { it.id == id && (only == null || it in only.units) }
                    ?.let { u -> if (u == UnitPrice.PIECE) u else MeasureUnit(u.id, u.name, u.symbol, group = group) }
            }
            return pick(listOf("pc"), null) + pick(listOf("g", "kg", "ml", "l"), UnitGroup.Metric) + pick(listOf("oz", "lb", "floz", "pt", "gal"), UnitGroup.ImperialAndUS)
        }
    }
}

/** One pack on the shelf: how much is in it ([amount] in [unitId]) and what it costs. */
/** [amount] and [price] are typed on the keypad and may be sums ("3×250"). */
data class Offer(val amount: String = "", val unitId: String = "g", val price: String = "") {
    val unit: MeasureUnit get() = PriceKind.allUnits.firstOrNull { it.id == unitId } ?: PriceKind.Mass.units.first()
    val kind: PriceKind get() = PriceKind.of(unitId)

    /** The price per kilogram, litre or piece; null until both amount and price are there. */
    val perBase: Double?
        get() {
            val qty = convert(ExprInput.value(amount) ?: return null, unit, kind.base)
            val p = ExprInput.value(price) ?: return null
            return if (qty > 0 && p > 0) p / qty else null
        }
}

enum class OfferField { Amount, Price }

/**
 * Two or three packs compared by their price per unit. All packs are measured in the same kind
 * of unit as the first one, so they always compare like with like.
 */
data class UnitPrice(
    val offers: List<Offer> = listOf(Offer(), Offer()),
    val active: Int = 0,
    val field: OfferField = OfferField.Amount,
) {
    val kind: PriceKind get() = offers.first().kind

    /**
     * Decimals for the prices per unit: two as a rule. A pack under 0.10 per unit (1650 sheets
     * for 2.60) gets as many as show two digits that count, and the others follow it so the
     * prices line up.
     */
    val decimals: Int
        get() = offers.mapNotNull { it.perBase }.maxOfOrNull { v ->
            if (v >= 0.1) 2 else (1 - kotlin.math.floor(kotlin.math.log10(v)).toInt()).coerceIn(2, MAX_DECIMALS)
        } ?: 2

    /** The single cheapest pack, when at least two have a price and one is strictly cheaper. */
    val cheapest: Int?
        get() {
            val ranked = offers.withIndex().mapNotNull { (i, o) -> o.perBase?.let { i to it } }.sortedBy { it.second }
            return if (ranked.size >= 2 && ranked[0].second < ranked[1].second) ranked[0].first else null
        }

    /** How much cheaper the cheapest pack is than the next one, in whole percent. */
    val saving: Int?
        get() {
            val best = cheapest ?: return null
            val next = offers.withIndex().filter { it.index != best }.mapNotNull { it.value.perBase }.minOrNull() ?: return null
            return Math.round((1 - offers[best].perBase!! / next) * 100).toInt()
        }

    fun select(index: Int, f: OfferField) = copy(active = index.coerceIn(offers.indices), field = f)

    /**
     * A pack's unit. A new kind on the first pack (litres instead of grams) carries the others
     * along, to the same unit, so they keep comparing.
     */
    fun withUnit(index: Int, unitId: String): UnitPrice {
        val newKind = PriceKind.of(unitId)
        if (index != 0 && newKind != kind) return this
        return copy(offers = offers.mapIndexed { i, o ->
            when {
                i == index -> o.copy(unitId = unitId)
                index == 0 && o.kind != newKind -> o.copy(unitId = unitId)
                else -> o
            }
        })
    }

    fun addOffer(): UnitPrice =
        if (offers.size >= MAX_OFFERS) this else copy(offers = offers + Offer(unitId = offers.last().unitId), active = offers.size, field = OfferField.Amount)

    fun removeOffer(index: Int): UnitPrice {
        if (offers.size <= MIN_OFFERS || index !in offers.indices) return this
        val left = offers.filterIndexed { i, _ -> i != index }
        return copy(offers = left, active = active.coerceAtMost(left.lastIndex))
    }

    /** A keypad key into the active field; "Next" goes amount → price → the next pack's amount. */
    fun press(key: Char): UnitPrice {
        if (key == NEXT_KEY) {
            return if (field == OfferField.Amount) copy(field = OfferField.Price)
            else copy(active = (active + 1) % offers.size, field = OfferField.Amount)
        }
        val o = offers[active]
        val edited = when (field) {
            OfferField.Amount -> o.copy(amount = ExprInput.press(o.amount, key))
            OfferField.Price -> o.copy(price = ExprInput.press(o.price, key))
        }
        return copy(offers = offers.mapIndexed { i, x -> if (i == active) edited else x })
    }

    companion object {
        const val MIN_OFFERS = 2
        const val MAX_OFFERS = 3
        const val MAX_DECIMALS = 8
        val PIECE = MeasureUnit("pc", R.string.unit_piece, "pc")
    }
}
