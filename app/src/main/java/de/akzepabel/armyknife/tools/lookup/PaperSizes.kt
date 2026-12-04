package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R

/** A paper, envelope or card size in millimetres, portrait; [fits] says what goes in an envelope. */
data class PaperSize(val name: String, val width: Double, val height: Double, @param:StringRes val fits: Int? = null)

/** A group of sizes and, by [defaultSize], the one picked at first; [source] is shown under its list. */
data class PaperGroup(@param:StringRes val title: Int, val sizes: List<PaperSize>, val defaultSize: Int, @param:StringRes val source: Int? = null) {
    init {
        require(defaultSize in sizes.indices)
    }
}

/**
 * ISO 216 (A, B) and ISO 269 / DIN 678 (C, DL); US sizes from ANSI; photo prints as labs sell them;
 * book formats as Books on Demand lists them (Autorenbroschüre, PDF of 12 Aug 2026, page "Format":
 * Standardformate, Großformate, Maxiformat), in its order, width × height.
 */
val PaperGroups: List<PaperGroup> = listOf(
    PaperGroup(
        R.string.paper_a,
        listOf(
            PaperSize("A0", 841.0, 1189.0), PaperSize("A1", 594.0, 841.0), PaperSize("A2", 420.0, 594.0), PaperSize("A3", 297.0, 420.0),
            PaperSize("A4", 210.0, 297.0), PaperSize("A5", 148.0, 210.0), PaperSize("A6", 105.0, 148.0), PaperSize("A7", 74.0, 105.0),
            PaperSize("A8", 52.0, 74.0), PaperSize("A9", 37.0, 52.0), PaperSize("A10", 26.0, 37.0),
        ),
        4,
    ),
    PaperGroup(
        R.string.paper_envelopes,
        listOf(
            PaperSize("C4", 229.0, 324.0, R.string.paper_fits_c4), PaperSize("C5", 162.0, 229.0, R.string.paper_fits_c5),
            PaperSize("C6", 114.0, 162.0, R.string.paper_fits_c6), PaperSize("DL", 110.0, 220.0, R.string.paper_fits_dl),
            PaperSize("C6/5", 114.0, 229.0, R.string.paper_fits_dl), PaperSize("B4", 250.0, 353.0, R.string.paper_fits_b4),
        ),
        3,
    ),
    PaperGroup(
        R.string.paper_us,
        listOf(
            PaperSize("Letter", 215.9, 279.4), PaperSize("Legal", 215.9, 355.6), PaperSize("Tabloid", 279.4, 431.8),
            PaperSize("Executive", 184.15, 266.7), PaperSize("Half Letter", 139.7, 215.9),
        ),
        0,
    ),
    PaperGroup(
        R.string.paper_b,
        listOf(
            PaperSize("B0", 1000.0, 1414.0), PaperSize("B1", 707.0, 1000.0), PaperSize("B2", 500.0, 707.0), PaperSize("B3", 353.0, 500.0),
            PaperSize("B4", 250.0, 353.0), PaperSize("B5", 176.0, 250.0), PaperSize("B6", 125.0, 176.0), PaperSize("B7", 88.0, 125.0),
        ),
        5,
    ),
    PaperGroup(
        R.string.paper_photos,
        listOf(
            PaperSize("9 × 13", 89.0, 127.0), PaperSize("10 × 15", 102.0, 152.0), PaperSize("13 × 18", 127.0, 178.0),
            PaperSize("20 × 30", 203.0, 305.0), PaperSize("ID-1", 53.98, 85.6, R.string.paper_card), PaperSize("85 × 55", 55.0, 85.0, R.string.paper_business_card),
        ),
        1,
    ),
    // last, so the group indices kept in the preferences still point where they did
    PaperGroup(
        R.string.paper_books,
        listOf(
            PaperSize("12 × 19", 120.0, 190.0), PaperSize("13.5 × 21.5", 135.0, 215.0), PaperSize("14.8 × 21", 148.0, 210.0),
            PaperSize("15.5 × 22", 155.0, 220.0), PaperSize("17 × 22", 170.0, 220.0), PaperSize("17 × 17", 170.0, 170.0),
            PaperSize("21 × 15", 210.0, 150.0, R.string.paper_book_landscape),
            PaperSize("19 × 27", 190.0, 270.0, R.string.paper_book_large), PaperSize("21 × 21", 210.0, 210.0, R.string.paper_book_large),
            PaperSize("21 × 29.7", 210.0, 297.0, R.string.paper_book_maxi),
        ),
        1,
        R.string.paper_books_source,
    ),
)

/** The name as shown: "13,5 × 21,5" in German, "13.5 × 21.5" in English. */
fun PaperSize.label(locale: java.util.Locale): String =
    if (name.first().isDigit()) name.replace('.', java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator) else name

/** The sizes a search names: "A4", "letter", "DL", "10x15". */
fun paperSearch(query: String): List<PaperSize> {
    val q = Regex("""(\d)[x*](\d)""").replace(query.trim().lowercase().replace(" ", "").replace(',', '.'), "$1×$2")
    if (q.isEmpty()) return emptyList()
    return PaperGroups.flatMap { it.sizes }.filter { it.name.lowercase().replace(" ", "") == q }.distinctBy { it.name + it.width }
}

/**
 * Which group shows and the size picked in each, kept per group so that looking at the envelopes
 * doesn't lose the A4.
 */
data class PaperState(val group: Int = 0, val picks: Map<Int, Int> = emptyMap()) {
    fun picked(g: Int): Int = picks[g]?.takeIf { it in PaperGroups[g].sizes.indices } ?: PaperGroups[g].defaultSize

    val size: PaperSize get() = PaperGroups[group].sizes[picked(group)]

    fun pick(i: Int) = copy(picks = picks + (group to i))

    /** Shows [size]'s group with it picked, as when a search for "DL" opens the page. */
    fun showing(size: PaperSize): PaperState {
        val g = PaperGroups.indexOfFirst { size in it.sizes }.takeIf { it >= 0 } ?: return this
        return copy(group = g).pick(PaperGroups[g].sizes.indexOf(size))
    }

    companion object {
        fun encode(picks: Map<Int, Int>) = picks.entries.joinToString(",") { "${it.key}:${it.value}" }

        fun decode(s: String?): Map<Int, Int> = s.orEmpty().split(',').mapNotNull { e ->
            val (g, i) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            g.toIntOrNull()?.takeIf { it in PaperGroups.indices }?.let { it to (i.toIntOrNull() ?: return@mapNotNull null) }
        }.toMap()
    }
}
