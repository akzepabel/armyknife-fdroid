package de.akzepabel.armyknife.tools.timer

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Boiled-egg times from Charles Williams' heat conduction in a sphere (University of Exeter):
 * t = A · M^(2/3) · ln(B · (T_start − T_water) / (T_yolk − T_water)), with his own constants.
 * They give his published examples: 57 g from the fridge 4½ min, 47 g 4 min, 67 g 5 min.
 */
object EggMath {
    /** Seconds per g^(2/3): c · ρ^(1/3) / (K · π² · (4π/3)^(2/3)) with c 3.7 J/(g·K), ρ 1.038 g/cm³, K 5.4 mW/(cm·K). */
    const val A = 27.05
    const val B = 0.76
    const val SEA_LEVEL_HPA = 1013.25

    const val MIN_GRAMS = 40
    const val MAX_GRAMS = 90
    const val MIN_YOLK = 58
    const val MAX_YOLK = 84

    /** Cooking time in ms for an egg of [grams] put into boiling water at [fromC], until the yolk's centre reaches [yolkC]. */
    fun cookMs(grams: Int, fromC: Double, yolkC: Double, waterC: Double): Long {
        // Never aim at or above the water's own temperature (very high up), where the formula breaks.
        val yolk = yolkC.coerceAtMost(waterC - 1)
        val ratio = B * (fromC - waterC) / (yolk - waterC)
        if (ratio <= 1) return 0
        return (A * grams.toDouble().pow(2.0 / 3) * ln(ratio) * 1000).roundToLong()
    }

    /** Where water boils at [hPa], by Clausius–Clapeyron (100 °C at sea level). */
    fun boilingC(hPa: Double): Double = 1 / (1 / 373.15 - 8.314 / 40660 * ln(hPa / SEA_LEVEL_HPA)) - 273.15

    /** Standard-atmosphere pressure at [metres] above sea level, for phones without a barometer. */
    fun pressureAt(metres: Double): Double = SEA_LEVEL_HPA * (1 - 2.25577e-5 * metres).coerceAtLeast(0.1).pow(5.25588)

    enum class Doneness(val yolkC: Int) { RUNNY(62), SOFT(66), JAMMY(70), HARD(78) }

    enum class Size(val grams: Int) { S(50), M(58), L(68), XL(76) }

    /** The named doneness closest to [yolkC]. */
    fun nearestDoneness(yolkC: Int) = Doneness.entries.minBy { kotlin.math.abs(it.yolkC - yolkC) }

    /** The egg size class closest to [grams]. */
    fun nearestSize(grams: Int) = Size.entries.minBy { kotlin.math.abs(it.grams - grams) }

    const val FRIDGE_C = 7
    const val CELLAR_C = 12
    const val ROOM_C = 20
    const val MIN_FROM_C = 1
    const val MAX_FROM_C = 30
}
