package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.R
import org.junit.Assert.assertEquals
import org.junit.Test

class SizesTest {
    @Test fun everyChartLoads() {
        // SizeTable checks each row has a cell per column and the default row exists.
        SizeChart.entries.forEach { chart -> assertEquals(true, chart.tables.isNotEmpty()) }
    }

    @Test fun shoesOpenOnEu42() {
        val row = SizesState().pickedRows(SizeChart.Shoes).single()
        assertEquals(listOf("42", "8", "10½", "9", "26.5"), row)
    }

    @Test fun braPutsBandAndCupTogether() {
        val s = SizesState(SizeChart.Bra).pick(0, 3).pick(1, 4) // band EU 80, cup EU E
        assertEquals(
            listOf(R.string.size_eu to "80E", R.string.size_fr to "95E", R.string.size_uk to "36DD", R.string.size_us to "36DD"),
            SizeChart.Bra.combine(s.pickedRows()),
        )
    }

    @Test fun jeansPutWaistAndLegTogether() {
        val s = SizesState(SizeChart.Jeans).pick(0, 10).pick(1, 3) // W34, L34
        assertEquals(
            listOf(R.string.size_w_l to "34/34", R.string.size_de_women to "44", R.string.size_de_men to "50"),
            SizeChart.Jeans.combine(s.pickedRows()),
        )
    }

    @Test fun picksAreKeptPerChart() {
        val s = SizesState().pick(0, 2).copy(chart = SizeChart.Rings).pick(0, 0)
        assertEquals(2, s.picked(SizeChart.Shoes, 0))
        assertEquals(0, s.picked(SizeChart.Rings, 0))
        assertEquals(SizeChart.Women.tables[0].defaultRow, s.picked(SizeChart.Women, 0))
    }

    @Test fun picksSurviveARestart() {
        val picks = SizesState().pick(0, 2).copy(chart = SizeChart.Bra).pick(1, 5).picks
        assertEquals(picks, SizesState.decode(SizesState.encode(picks)))
        assertEquals(emptyMap<String, Int>(), SizesState.decode(null))
    }

    @Test fun aStoredRowPastTheEndFallsBack() =
        assertEquals(SizeChart.Shoes.tables[0].defaultRow, SizesState(picks = mapOf("Shoes.0" to 99)).picked(SizeChart.Shoes, 0))

    @Test fun shoeSizesGrowTogether() {
        // Every column of the adult shoe table rises from row to row.
        val rows = SizeChart.Shoes.tables[0].rows
        fun num(s: String) = s.replace("½", ".5").toDouble()
        for (c in rows[0].indices) rows.zipWithNext().forEach { (a, b) -> assert(num(b[c]) > num(a[c])) { "column $c: ${a[c]} → ${b[c]}" } }
    }
}
