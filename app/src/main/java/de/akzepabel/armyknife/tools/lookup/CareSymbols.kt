package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R

/** Laundry care symbols drawn with our own SVG paths in a 48 × 44 box. */
data class CareSymbol(
    val paths: List<String>,
    @param:StringRes val meaning: Int,
    val label: String = "",
    val labelY: Float = 29f,
    val labelSize: Float = 13f,
    val fill: String = "",
)

data class CareGroup(@param:StringRes val name: Int, val symbols: List<CareSymbol>)

private const val TUB = "M5 12l5 22h28l5-22 M5 12c3 3 6.5 3 9.5 0s6.5-3 9.5 0 6.5 3 9.5 0 6.5-3 9.5 0"
private const val TRIANGLE = "M24 5 43 36H5z"
private const val SQUARE = "M8 6h32v30H8z"
private const val DRUM = "M14 21a10 10 0 1 0 20 0a10 10 0 1 0-20 0"
private const val IRON = "M6 34h36c0-11-6-18-16-18H14 M6 34c1-6 3-12 8-18 M14 16v-4h12"
private const val IRON_HIGH = "M6 27h36c0-11-6-18-16-18H14 M6 27c1-6 3-12 8-18 M14 9V5h12"
private const val NO_STEAM = "M16 33l2-4 M23 33l2-4 M30 33l2-4 M13 30l22 11 M35 30 13 41"
private const val CIRCLE = "M10 21a14 14 0 1 0 28 0a14 14 0 1 0-28 0"
private const val CROSS = "M8 4 40 40 M40 4 8 40"
private const val BAR = "M9 40h30"
private const val BARS = "M9 40h30 M9 43.5h30"
private const val HAND = "M16 5v21a2.75 2.75 0 0 0 5.5 0V18v11a2.75 2.75 0 0 0 5.5 0V18v8a2.75 2.75 0 0 0 5.5 0V5"
private const val SHADE = "M8 16 18 6"
private const val LINE = "M24 10v22"
private const val DRIP_LINE = "M21 10v22 M27 10v22"
private const val FLAT = "M12 21h24"
private const val DRIP_FLAT = "M12 18h24 M12 24h24"
private const val NA_LINE = "M8 6c8 16 24 16 32 0"
private const val NA_DRIP = "M17 10v22 M24 10v22 M31 10v22"
private const val NA_SHADE = "M8 17 19 6 M8 24 26 6"
private const val WRING = "M7 14c7 0 11 13 17 9s10-9 17-9v18c-7 0-11-13-17-9S14 32 7 32z"

/** Rounded short strokes make small, visible dots at both icon sizes. */
private fun dots(n: Int, y: Int): String {
    val rows = when (n) {
        1 -> listOf(listOf(24))
        2 -> listOf(listOf(20, 28))
        3 -> listOf(listOf(17, 24, 31))
        4 -> listOf(listOf(20, 28), listOf(20, 28))
        5 -> listOf(listOf(17, 24, 31), listOf(20, 28))
        6 -> listOf(listOf(17, 24, 31), listOf(17, 24, 31))
        else -> error("Invalid dot count: $n")
    }
    return rows.flatMapIndexed { row, xs -> xs.map { "M$it ${y + row * 7}h.01" } }.joinToString(" ")
}

private fun wash(meaning: Int, number: String = "", bar: String = "") =
    CareSymbol(listOfNotNull(TUB, bar.takeIf { it.isNotEmpty() }), meaning, number)
private fun natural(meaning: Int, mark: String, shade: Boolean = false) =
    CareSymbol(listOfNotNull(SQUARE, mark, SHADE.takeIf { shade }), meaning)
private fun iron(meaning: Int, count: Int = 0) =
    CareSymbol(listOfNotNull(IRON, if (count > 0) dots(count, 27) else null), meaning)
private fun clean(meaning: Int, letter: String = "", bar: String = "") =
    CareSymbol(listOfNotNull(CIRCLE, bar.takeIf { it.isNotEmpty() }), meaning, letter, 27f, 17f)

val CareGroups = listOf(
    CareGroup(R.string.care_washing, listOf(
        wash(R.string.care_wash_95, "95"),
        wash(R.string.care_wash_70, "70"),
        wash(R.string.care_wash_60, "60"),
        wash(R.string.care_wash_60_mild, "60", BAR),
        wash(R.string.care_wash_50, "50"),
        wash(R.string.care_wash_50_mild, "50", BAR),
        wash(R.string.care_wash_40, "40"),
        wash(R.string.care_wash_40_mild, "40", BAR),
        wash(R.string.care_wash_40_very_mild, "40", BARS),
        wash(R.string.care_wash_30, "30"),
        wash(R.string.care_wash_30_mild, "30", BAR),
        wash(R.string.care_wash_30_very_mild, "30", BARS),
        CareSymbol(listOf(TUB, HAND), R.string.care_hand_40),
        CareSymbol(listOf(TUB, HAND, BAR), R.string.care_hand_ambient),
        CareSymbol(listOf(TUB, CROSS), R.string.care_no_wash),
    )),
    CareGroup(R.string.care_bleaching, listOf(
        CareSymbol(listOf(TRIANGLE), R.string.care_bleach_any),
        CareSymbol(listOf(TRIANGLE, "M19 34 27 18 M25 34 31 22"), R.string.care_bleach_oxygen),
        CareSymbol(listOf(TRIANGLE, CROSS), R.string.care_no_bleach),
    )),
    CareGroup(R.string.care_tumble, listOf(
        CareSymbol(listOf(SQUARE, DRUM, dots(2, 21)), R.string.care_dry_normal),
        CareSymbol(listOf(SQUARE, DRUM, dots(1, 21)), R.string.care_dry_low),
        CareSymbol(listOf(SQUARE, DRUM, CROSS), R.string.care_no_tumble),
    )),
    CareGroup(R.string.care_natural, listOf(
        natural(R.string.care_line, LINE),
        natural(R.string.care_drip_line, DRIP_LINE),
        natural(R.string.care_flat, FLAT),
        natural(R.string.care_drip_flat, DRIP_FLAT),
        natural(R.string.care_line_shade, LINE, true),
        natural(R.string.care_drip_line_shade, DRIP_LINE, true),
        natural(R.string.care_flat_shade, FLAT, true),
        natural(R.string.care_drip_flat_shade, DRIP_FLAT, true),
    )),
    CareGroup(R.string.care_ironing, listOf(
        iron(R.string.care_iron_210, 3),
        iron(R.string.care_iron_160, 2),
        iron(R.string.care_iron_120, 1),
        CareSymbol(listOf(IRON_HIGH, dots(1, 20), NO_STEAM), R.string.care_iron_120_no_steam),
        CareSymbol(listOf(IRON, CROSS), R.string.care_no_iron),
    )),
    CareGroup(R.string.care_dry_cleaning, listOf(
        clean(R.string.care_clean_p, "P"),
        clean(R.string.care_clean_p_mild, "P", BAR),
        clean(R.string.care_clean_p_very_mild, "P", BARS),
        clean(R.string.care_clean_f, "F"),
        clean(R.string.care_clean_f_mild, "F", BAR),
        CareSymbol(listOf(CIRCLE, CROSS), R.string.care_no_dry_clean),
    )),
    CareGroup(R.string.care_wet_cleaning, listOf(
        clean(R.string.care_wet, "W"),
        clean(R.string.care_wet_mild, "W", BAR),
        clean(R.string.care_wet_very_mild, "W", BARS),
        CareSymbol(listOf(CIRCLE, CROSS), R.string.care_no_wet, "W", 27f, 17f),
    )),
    CareGroup(R.string.care_north_america, listOf(
        wash(R.string.care_na_wash_any),
        CareSymbol(listOf(TUB, dots(1, 23)), R.string.care_na_wash_1),
        CareSymbol(listOf(TUB, dots(2, 23)), R.string.care_na_wash_2),
        CareSymbol(listOf(TUB, dots(3, 23)), R.string.care_na_wash_3),
        CareSymbol(listOf(TUB, dots(4, 19)), R.string.care_na_wash_4),
        CareSymbol(listOf(TUB, dots(5, 19)), R.string.care_na_wash_5),
        CareSymbol(listOf(TUB, dots(6, 19)), R.string.care_na_wash_6),
        wash(R.string.care_na_wash_press, bar = BAR),
        wash(R.string.care_na_wash_gentle, bar = BARS),
        CareSymbol(listOf(SQUARE, DRUM), R.string.care_na_dry_any),
        CareSymbol(listOf(SQUARE, DRUM, dots(1, 21)), R.string.care_na_dry_low),
        CareSymbol(listOf(SQUARE, DRUM, dots(2, 21)), R.string.care_na_dry_medium),
        CareSymbol(listOf(SQUARE, DRUM, dots(3, 21)), R.string.care_na_dry_high),
        CareSymbol(listOf(SQUARE), R.string.care_na_dry_no_heat, fill = "M24 21m-10 0a10 10 0 1 0 20 0a10 10 0 1 0-20 0"),
        CareSymbol(listOf(SQUARE, DRUM, BAR), R.string.care_na_dry_press),
        CareSymbol(listOf(SQUARE, DRUM, BARS), R.string.care_na_dry_gentle),
        CareSymbol(listOf(SQUARE, CROSS), R.string.care_na_no_dry),
        CareSymbol(listOf(SQUARE, NA_LINE), R.string.care_na_line),
        CareSymbol(listOf(SQUARE, NA_DRIP), R.string.care_na_drip),
        CareSymbol(listOf(SQUARE, NA_SHADE), R.string.care_na_shade),
        CareSymbol(listOf(WRING, CROSS), R.string.care_na_no_wring),
        iron(R.string.care_na_iron_any),
        iron(R.string.care_na_iron_low, 1),
        iron(R.string.care_na_iron_medium, 2),
        iron(R.string.care_na_iron_high, 3),
        CareSymbol(listOf(IRON_HIGH, NO_STEAM), R.string.care_na_no_steam),
        clean(R.string.care_na_clean_any),
        clean(R.string.care_na_clean_a, "A"),
        clean(R.string.care_na_clean_p, "P"),
        clean(R.string.care_na_clean_f, "F"),
    )),
    CareGroup(R.string.care_older, listOf(
        CareSymbol(listOf(TRIANGLE), R.string.care_old_cl, "Cl", 32f, 12f),
        CareSymbol(listOf(TRIANGLE, CROSS), R.string.care_old_no_cl, "Cl", 32f, 12f),
        clean(R.string.care_old_a, "A"),
    )),
)
