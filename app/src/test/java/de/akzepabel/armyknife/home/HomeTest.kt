package de.akzepabel.armyknife.home

import de.akzepabel.armyknife.tools.lookup.LookupSection
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTest {
    @Test fun coloursIsAfterKitchen() {
        assertEquals(Tool.KITCHEN.ordinal + 1, Tool.COLOURS.ordinal)
        assertEquals("colours", Tool.COLOURS.id)
    }

    @Test fun everyToolPairsUpInOrder() {
        val rows = homeRows(listOf(Tool.COMPASS, Tool.FLASHLIGHT, Tool.LEVEL, Tool.RULER, Tool.MIRROR))
        assertEquals(
            listOf(
                HomeRow.Pair(Tool.COMPASS, Tool.FLASHLIGHT),
                HomeRow.Pair(Tool.LEVEL, Tool.RULER),
                HomeRow.Pair(Tool.MIRROR, null),
            ),
            rows,
        )
    }

    @Test fun settingsFillAFreeHalfOrGetTheirOwnRow() {
        assertEquals(
            listOf(HomeRow.Pair(Tool.LEVEL, Tool.RULER), HomeRow.Pair(Tool.MIRROR, null, settings = true)),
            homeRows(listOf(Tool.LEVEL, Tool.RULER, Tool.MIRROR), settings = true),
        )
        assertEquals(
            listOf(HomeRow.Pair(Tool.LEVEL, Tool.RULER), HomeRow.Settings),
            homeRows(listOf(Tool.LEVEL, Tool.RULER), settings = true),
        )
        assertEquals(listOf(HomeRow.Pair(Tool.FLASHLIGHT, null, settings = true)), homeRows(listOf(Tool.FLASHLIGHT), settings = true))
    }

    @Test fun oldLookupBecomesItsToolsInItsPlace() {
        val layout = HomeLayout.fromStored("ruler,lookup,compass", setOf("lookup"))
        assertEquals(listOf(Tool.RULER, Tool.TRAVEL, Tool.LANGUAGE, Tool.HOUSEHOLD, Tool.FORMULAS, Tool.COMPASS), layout.order.take(6))
        assertEquals(Tool.entries.size, layout.order.size)
        assertEquals(Tool.FromLookup.toSet(), layout.hidden)
    }

    @Test fun everyLookupSectionHasATool() {
        assertEquals(Tool.FromLookup.toSet() + Tool.EMERGENCY, LookupSection.entries.map { it.tool }.toSet())
        assertEquals(listOf(LookupSection.ELEMENTS), LookupSection.entries.filter { it.tool == Tool.FORMULAS })
    }

    @Test fun storedLayoutKeepsOrderAndAppendsNewTools() {
        val layout = HomeLayout.fromStored("ruler,compass,bogus,ruler", setOf("compass"))
        assertEquals(Tool.RULER, layout.order[0])
        assertEquals(Tool.COMPASS, layout.order[1])
        assertEquals(Tool.entries.size, layout.order.size)
        assertEquals(setOf(Tool.COMPASS), layout.hidden)
        assertEquals(Tool.entries.size - 1, layout.visible { true }.size)
    }
}
