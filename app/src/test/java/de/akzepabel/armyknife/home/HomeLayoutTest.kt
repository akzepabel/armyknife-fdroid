package de.akzepabel.armyknife.home

import de.akzepabel.armyknife.tools.lookup.LookupSection
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    @Test fun recentlyUsedKeepsHiddenToolsOutAndManualOrderIntact() {
        val layout = HomeLayout(
            listOf(Tool.TIMER, Tool.CONVERTER, Tool.SUN), setOf(Tool.CONVERTER),
            HomeOrder.RECENT, mapOf(Tool.SUN to 200L, Tool.CONVERTER to 300L, Tool.TIMER to 100L),
        )
        assertEquals(listOf(Tool.SUN, Tool.TIMER), layout.visible { true })
        assertEquals(listOf(Tool.TIMER, Tool.SUN), layout.copy(mode = HomeOrder.MANUAL).visible { true })
    }

    @Test fun storedSectionOrderComesFirstAndNewSectionsFollow() {
        val layout = HomeLayout.fromStored(null, null, sections = "outdoors,plates,gone")
        val travel = layout.sectionsOf(Tool.TRAVEL)
        assertEquals(listOf(LookupSection.OUTDOORS, LookupSection.PLATES), travel.take(2))
        assertEquals(LookupSection.entries.filter { it.tool == Tool.TRAVEL }.toSet(), travel.toSet())
        assertEquals(LookupSection.entries.size, layout.sections.size)
        assertEquals(LookupSection.entries, HomeLayout.fromStored(null, null).sections)
    }
}
