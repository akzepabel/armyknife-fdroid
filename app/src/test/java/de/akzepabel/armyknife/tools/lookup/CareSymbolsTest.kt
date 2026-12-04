package de.akzepabel.armyknife.tools.lookup

import androidx.compose.ui.graphics.vector.PathParser
import de.akzepabel.armyknife.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CareSymbolsTest {
    @Test fun groupsHaveEveryDistinctDrawing() {
        assertEquals(listOf(
            R.string.care_washing to 15,
            R.string.care_bleaching to 3,
            R.string.care_tumble to 3,
            R.string.care_natural to 8,
            R.string.care_ironing to 5,
            R.string.care_dry_cleaning to 6,
            R.string.care_wet_cleaning to 4,
            R.string.care_north_america to 30,
            R.string.care_older to 3,
        ), CareGroups.map { it.name to it.symbols.size })
        for (group in CareGroups) {
            val drawings = group.symbols.map { Triple(it.paths, it.label, it.fill) }
            assertEquals("Group ${group.name}", drawings.size, drawings.toSet().size)
        }
        assertEquals(R.string.care_wash_40_mild, CareGroups[0].symbols[7].meaning)
    }

    @Test fun everyPathParses() {
        for (group in CareGroups) for (symbol in group.symbols) {
            assertTrue("${symbol.meaning} has no paths", symbol.paths.isNotEmpty())
            for (path in symbol.paths + listOfNotNull(symbol.fill.takeIf { it.isNotEmpty() })) {
                assertTrue("${symbol.meaning} has an empty path", path.isNotBlank())
                assertTrue("${symbol.meaning} has no parsed nodes", PathParser().parsePathString(path).toNodes().isNotEmpty())
            }
        }
    }
}
