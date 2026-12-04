package de.akzepabel.armyknife.tools.dates

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldSchoolHolidaysTest {
    private val data = SchoolHolidays.parse(
        File("src/main/assets/dates/school_holidays.tsv").readText(),
        File("src/main/assets/dates/school_holidays_world.tsv").readText(),
    )

    @Test fun official2026And2027Dates() {
        val fr = data.periods(Region("FR", "ZC"), 2026).single { it.kind == SchoolKind.autumn }
        assertEquals("Vacances de la Toussaint", fr.sourceName)
        assertEquals(LocalDate.of(2026, 10, 17) to LocalDate.of(2026, 11, 1), fr.first to fr.last)
        val nl = data.periods(Region("NL", "M"), 2026).single { it.kind == SchoolKind.summer }
        assertEquals("Zomervakantie", nl.sourceName)
        assertEquals(LocalDate.of(2027, 7, 17) to LocalDate.of(2027, 8, 29), nl.first to nl.last)
        val at = data.periods(Region("AT", "9"), 2026).single { it.kind == SchoolKind.winter }
        assertEquals("Semesterferien", at.sourceName)
        assertEquals(LocalDate.of(2027, 2, 1) to LocalDate.of(2027, 2, 6), at.first to at.last)
        val pt = data.periods(Region("PT"), 2026).single { it.kind == SchoolKind.christmas }
        assertEquals("1.ª interrupção", pt.sourceName)
        assertEquals(LocalDate.of(2026, 12, 16) to LocalDate.of(2026, 12, 31), pt.first to pt.last)
        val amended = data.periods(Region("PT"), 2025).single { it.kind == SchoolKind.christmas }
        assertEquals(LocalDate.of(2025, 12, 17) to LocalDate.of(2026, 1, 2), amended.first to amended.last)
    }

    @Test fun frenchSchoolYearStartsAfterPreviousSummer() {
        val fr = Region("FR", "ZC")
        assertEquals(LocalDate.of(2026, 8, 31), data.previousSummer(fr, 2026).single().last)
        assertEquals(LocalDate.of(2026, 9, 1), data.start(fr, 2026))
        assertEquals(2026, data.yearOfRegion(fr, LocalDate.of(2026, 9, 1)))
    }

    @Test fun germanAndFrenchCardsPairByDatesAcrossDifferentNames() {
        val cards = data.cards(Bundesland.BY.region, Region("FR", "ZC"), 2026)
            .filterIsInstance<SchoolYearCard.Vacation>()
        val autumn = cards.single { it.name == SchoolName.autumn }
        assertEquals(Region("DE", "BY"), autumn.a.single().region)
        assertEquals(Region("FR", "ZC"), autumn.b.single().region)
        assertEquals(LocalDate.of(2026, 10, 17), autumn.b.single().first)
        val february = cards.single { card -> card.a.any { it.contains(LocalDate.of(2027, 2, 8)) } }
        assertEquals(SchoolName.spring, february.name)
        assertEquals(SchoolKind.winter, february.b.single().kind)
        assertEquals("Vacances d'Hiver", february.b.single().sourceName)
    }

    @Test fun unsupportedRegionHasNoSchoolData() {
        assertFalse(data.hasData(Region("ES", "CT"), 2026))
        assertFalse(data.hasData(Region("FR", "ZC"), 2028))
        assertTrue(data.hasData(Region("NL", "M"), 2028))
    }

    @Test fun schoolZonesUseTheirCountriesPublicHolidays() {
        val year = 2027
        assertEquals(Holidays.of(year, Region("FR")), Holidays.of(year, Region("FR", "ZC")))
        assertEquals(Holidays.of(year, Region("NL")), Holidays.of(year, Region("NL", "M")))
        assertTrue(Holidays.of(year, Region("AT", "9")).isNotEmpty())
    }

    @Test fun sameDayHolidaysOfTwoCountriesShareOneCard() {
        Holidays.install(File("src/main/assets/dates/public_holidays.tsv").readText(),
            File("src/main/assets/dates/holiday_subdivisions.tsv").readText())
        val fr = Region("FR", "ZC")
        val allSaints = data.cards(Bundesland.BY.region, fr, 2026).filterIsInstance<SchoolYearCard.PublicHoliday>()
            .filter { it.date == LocalDate.of(2026, 11, 1) }
        assertEquals(1, allSaints.size)
        assertEquals(Holiday.AllSaints, allSaints.single().holiday)
        assertEquals(setOf(Bundesland.BY.region, fr), allSaints.single().byRegion.keys)
    }
}
