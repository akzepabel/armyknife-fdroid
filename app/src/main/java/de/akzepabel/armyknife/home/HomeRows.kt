package de.akzepabel.armyknife.home

/** One row of the home grid: two half-width tiles, or one and a free half. */
sealed interface HomeRow {
    /** [settings]: the settings tile fills the empty second half. */
    data class Pair(val first: Tool, val second: Tool?, val settings: Boolean = false) : HomeRow
    /** The settings tile alone, in the first half of the last row. */
    data object Settings : HomeRow
}

/**
 * Lays tools out in order, two to a row, so any order fills the grid. The settings tile, when
 * wanted, comes last: in a free half if the last row has one, else in a row of its own.
 */
fun homeRows(tools: List<Tool>, settings: Boolean = false): List<HomeRow> {
    val rows: MutableList<HomeRow> = tools.chunked(2).map { HomeRow.Pair(it[0], it.getOrNull(1), settings && it.size == 1) }.toMutableList()
    if (settings && tools.size % 2 == 0) rows += HomeRow.Settings
    return rows
}
