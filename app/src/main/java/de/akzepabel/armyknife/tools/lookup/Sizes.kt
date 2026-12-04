package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R

/**
 * One table of a size chart: its column headings (string resources), its rows (one cell per
 * column, a '.' decimal point; see [SizeChart.Kids] for the age cells) and the row picked at first.
 */
class SizeTable(@param:StringRes val head: List<Int>, val rows: List<List<String>>, val defaultRow: Int) {
    init {
        require(rows.all { it.size == head.size }) { "every row needs a cell per column" }
        require(defaultRow in rows.indices)
    }
}

/**
 * Clothing, jeans, shoe, bra and ring sizes. These are generic tables: brands cut differently, so the
 * screen calls them a guide. Most charts are one table, read across a row; the bra has two (band
 * and cup), as do jeans (waist and leg), picked separately and put together by [combine].
 */
enum class SizeChart(@param:StringRes val label: Int, val tables: List<SizeTable>) {
    // UK sizes from the Paris point: EU ≈ 1.27 × (UK + 25); US men = UK + 1, US women = UK + 2.5;
    // foot length ≈ EU / 1.5 − 1.5 cm.
    Shoes(
        R.string.size_shoes,
        listOf(
            SizeTable(
                listOf(R.string.size_eu, R.string.size_uk, R.string.size_us_women, R.string.size_us_men, R.string.size_foot_cm),
                listOf(
                    listOf("35", "2½", "5", "3½", "22"), listOf("36", "3½", "6", "4½", "22.5"), listOf("37", "4", "6½", "5", "23"),
                    listOf("38", "5", "7½", "6", "24"), listOf("39", "6", "8½", "7", "24.5"), listOf("40", "6½", "9", "7½", "25"),
                    listOf("41", "7½", "10", "8½", "26"), listOf("42", "8", "10½", "9", "26.5"), listOf("43", "9", "11½", "10", "27"),
                    listOf("44", "9½", "12", "10½", "28"), listOf("45", "10½", "13", "11½", "28.5"), listOf("46", "11", "13½", "12", "29"),
                    listOf("47", "12", "14½", "13", "30"), listOf("48", "13", "15½", "14", "30.5"),
                ),
                defaultRow = 7,
            ),
        ),
    ),

    // Children's UK sizes count from a lower zero: EU ≈ 1.27 × (UK + 12); from UK 13½ on they are adult sizes (1, 2…).
    KidsShoes(
        R.string.size_kids_shoes,
        listOf(
            SizeTable(
                listOf(R.string.size_eu, R.string.size_uk, R.string.size_us, R.string.size_foot_cm),
                listOf(
                    listOf("18", "2", "3", "10.5"), listOf("19", "3", "4", "11"), listOf("20", "4", "5", "12"), listOf("21", "4½", "5½", "12.5"),
                    listOf("22", "5½", "6½", "13"), listOf("23", "6", "7", "14"), listOf("24", "7", "8", "14.5"), listOf("25", "7½", "8½", "15"),
                    listOf("26", "8½", "9½", "16"), listOf("27", "9½", "10½", "16.5"), listOf("28", "10", "11", "17"), listOf("29", "11", "12", "18"),
                    listOf("30", "11½", "12½", "18.5"), listOf("31", "12½", "13½", "19"), listOf("32", "13", "1Y", "20"), listOf("33", "1", "2Y", "20.5"),
                    listOf("34", "2", "3Y", "21"),
                ),
                defaultRow = 8,
            ),
        ),
    ),

    // DE 36 = FR 38 = IT 42 = UK 10 = US 6: Italian sizes run six above German ones.
    Women(
        R.string.size_women,
        listOf(
            SizeTable(
                listOf(R.string.size_int, R.string.size_de, R.string.size_fr, R.string.size_it, R.string.size_uk, R.string.size_us),
                listOf(
                    listOf("XXS", "32", "34", "38", "6", "2"), listOf("XS", "34", "36", "40", "8", "4"), listOf("S", "36", "38", "42", "10", "6"),
                    listOf("M", "38", "40", "44", "12", "8"), listOf("L", "40", "42", "46", "14", "10"), listOf("XL", "42", "44", "48", "16", "12"),
                    listOf("XXL", "44", "46", "50", "18", "14"), listOf("3XL", "46", "48", "52", "20", "16"), listOf("4XL", "48", "50", "54", "22", "18"),
                ),
                defaultRow = 3,
            ),
        ),
    ),

    // Jackets and suits: the EU size is half the chest in cm; UK and US give the chest in inches.
    Men(
        R.string.size_men,
        listOf(
            SizeTable(
                listOf(R.string.size_int, R.string.size_eu, R.string.size_uk_us, R.string.size_chest_cm),
                listOf(
                    listOf("XS", "44", "34", "88"), listOf("S", "46", "36", "92"), listOf("M", "48", "38", "96"),
                    listOf("L", "50", "40", "100"), listOf("XL", "52", "42", "104"), listOf("XXL", "54", "44", "108"),
                    listOf("3XL", "56", "46", "112"), listOf("4XL", "58", "48", "116"), listOf("5XL", "60", "50", "120"),
                ),
                defaultRow = 3,
            ),
        ),
    ),

    // Jeans are sold by waist (W) and inside leg (L) in inches; the German sizes beside them are
    // the usual equivalents, which brands round either way.
    Jeans(
        R.string.size_jeans,
        listOf(
            SizeTable(
                listOf(R.string.size_w, R.string.size_waist_cm, R.string.size_de_women, R.string.size_de_men),
                listOf(
                    listOf("24", "61", "32", "–"), listOf("25", "64", "34", "–"), listOf("26", "66", "34", "–"), listOf("27", "69", "36", "–"),
                    listOf("28", "71", "38", "42"), listOf("29", "74", "38", "44"), listOf("30", "76", "40", "46"), listOf("31", "79", "40", "46"),
                    listOf("32", "81", "42", "48"), listOf("33", "84", "42", "48"), listOf("34", "86", "44", "50"), listOf("36", "91", "46", "52"),
                    listOf("38", "97", "48", "54"), listOf("40", "102", "–", "56"), listOf("42", "107", "–", "58"),
                ),
                defaultRow = 8,
            ),
            SizeTable(
                listOf(R.string.size_l, R.string.size_inside_leg_cm),
                listOf(listOf("28", "71"), listOf("30", "76"), listOf("32", "81"), listOf("34", "86"), listOf("36", "91"), listOf("38", "97")),
                defaultRow = 2,
            ),
        ),
    ),

    Shirts(
        R.string.size_shirts,
        listOf(
            SizeTable(
                listOf(R.string.size_int, R.string.size_collar_cm, R.string.size_collar_in),
                listOf(
                    listOf("S", "37", "14½"), listOf("S", "38", "15"), listOf("M", "39", "15½"), listOf("M", "40", "15¾"), listOf("L", "41", "16"),
                    listOf("L", "42", "16½"), listOf("XL", "43", "17"), listOf("XL", "44", "17½"), listOf("XXL", "45", "17¾"), listOf("XXL", "46", "18"),
                ),
                defaultRow = 3,
            ),
        ),
    ),

    Bra(
        R.string.size_bra,
        listOf(
            SizeTable(
                listOf(R.string.size_eu_band, R.string.size_fr_band, R.string.size_uk_us_band, R.string.size_underbust_cm),
                listOf(
                    listOf("65", "80", "30", "63–67"), listOf("70", "85", "32", "68–72"), listOf("75", "90", "34", "73–77"), listOf("80", "95", "36", "78–82"),
                    listOf("85", "100", "38", "83–87"), listOf("90", "105", "40", "88–92"), listOf("95", "110", "42", "93–97"), listOf("100", "115", "44", "98–102"),
                ),
                defaultRow = 2,
            ),
            SizeTable(
                listOf(R.string.size_eu_fr_cup, R.string.size_uk_cup, R.string.size_us_cup),
                listOf(
                    listOf("A", "A", "A"), listOf("B", "B", "B"), listOf("C", "C", "C"), listOf("D", "D", "D"),
                    listOf("E", "DD", "DD"), listOf("F", "E", "DDD"), listOf("G", "F", "G"), listOf("H", "FF", "H"),
                ),
                defaultRow = 1,
            ),
        ),
    ),

    /** European children's sizes are the child's height in cm; the age cells read "m1-2" (months), "y2-3" (years) or "0" (newborn). */
    Kids(
        R.string.size_kids,
        listOf(
            SizeTable(
                listOf(R.string.size_eu_height, R.string.size_age),
                listOf(
                    listOf("50", "0"), listOf("56", "m1-2"), listOf("62", "m2-4"), listOf("68", "m4-6"), listOf("74", "m6-9"), listOf("80", "m9-12"),
                    listOf("86", "m12-18"), listOf("92", "m18-24"), listOf("98", "y2-3"), listOf("104", "y3-4"), listOf("110", "y4-5"), listOf("116", "y5-6"),
                    listOf("122", "y6-7"), listOf("128", "y7-8"), listOf("134", "y8-9"), listOf("140", "y9-10"), listOf("146", "y10-11"), listOf("152", "y11-12"),
                    listOf("158", "y12-13"), listOf("164", "y13-14"), listOf("170", "y14-15"), listOf("176", "y15-16"),
                ),
                defaultRow = 10,
            ),
        ),
    ),

    // German ring sizes are the inside circumference in mm; US: diameter = 11.63 mm + 0.8128 mm × size.
    Rings(
        R.string.size_rings,
        listOf(
            SizeTable(
                listOf(R.string.size_de, R.string.size_diameter_mm, R.string.size_us, R.string.size_uk),
                listOf(
                    listOf("44", "14.1", "3", "F"), listOf("45", "14.5", "3½", "G"), listOf("47", "14.9", "4", "H"), listOf("48", "15.3", "4½", "I"),
                    listOf("49", "15.7", "5", "J½"), listOf("51", "16.1", "5½", "K½"), listOf("52", "16.5", "6", "L½"), listOf("53", "16.9", "6½", "M½"),
                    listOf("54", "17.3", "7", "N½"), listOf("56", "17.7", "7½", "O½"), listOf("57", "18.1", "8", "P½"), listOf("58", "18.5", "8½", "Q½"),
                    listOf("60", "18.9", "9", "R½"), listOf("61", "19.4", "9½", "S½"), listOf("62", "19.8", "10", "T½"), listOf("63", "20.2", "10½", "U½"),
                    listOf("65", "20.6", "11", "V½"), listOf("66", "21.0", "11½", "W½"), listOf("67", "21.4", "12", "Y"), listOf("68", "21.8", "12½", "Z"),
                    listOf("70", "22.2", "13", "Z+1"),
                ),
                defaultRow = 8,
            ),
        ),
    );

    /**
     * The picked size in every system, as (heading, value) pairs: the picked row of a one-table
     * chart, or for the bra its band and cup together (EU 75B, UK 34B…), for jeans waist and leg (32/34).
     */
    fun combine(picked: List<List<String>>): List<Pair<Int, String>> = when (this) {
        Bra -> {
            val (band, cup) = picked
            listOf(
                R.string.size_eu to band[0] + cup[0],
                R.string.size_fr to band[1] + cup[0],
                R.string.size_uk to band[2] + cup[1],
                R.string.size_us to band[2] + cup[2],
            )
        }
        Jeans -> {
            val (waist, leg) = picked
            listOf(
                R.string.size_w_l to "${waist[0]}/${leg[0]}",
                R.string.size_de_women to waist[2],
                R.string.size_de_men to waist[3],
            )
        }
        else -> tables[0].head.zip(picked[0])
    }
}

/** Which chart the sizes page shows, and the row picked in each of its tables. */
data class SizesState(val chart: SizeChart = SizeChart.Shoes, val picks: Map<String, Int> = emptyMap()) {
    fun picked(chart: SizeChart, table: Int): Int =
        picks[key(chart, table)]?.takeIf { it in chart.tables[table].rows.indices } ?: chart.tables[table].defaultRow

    fun pickedRows(chart: SizeChart = this.chart): List<List<String>> = chart.tables.indices.map { chart.tables[it].rows[picked(chart, it)] }

    fun pick(table: Int, row: Int) = copy(picks = picks + (key(chart, table) to row))

    companion object {
        fun key(chart: SizeChart, table: Int) = "${chart.name}.$table"

        fun encode(picks: Map<String, Int>) = picks.entries.joinToString(",") { "${it.key}=${it.value}" }

        fun decode(s: String?): Map<String, Int> = s.orEmpty().split(',').mapNotNull { e ->
            val k = e.substringBefore('=', "")
            e.substringAfter('=').toIntOrNull()?.takeIf { k.isNotEmpty() }?.let { k to it }
        }.toMap()
    }
}
