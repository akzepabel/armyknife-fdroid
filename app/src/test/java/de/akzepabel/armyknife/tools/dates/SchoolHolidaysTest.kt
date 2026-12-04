package de.akzepabel.armyknife.tools.dates

import de.akzepabel.armyknife.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.LocalDate

class SchoolHolidaysTest {
    private val sample = """# source: KMK
# 2026/27 Stand: 09.10.2025
state	kind	first	last	free
NW	summer	2027-07-19	2027-08-31	0
BY	summer	2027-08-02	2027-09-13	0
NW	autumn	2026-10-17	2026-10-31	1
BY	autumn	2026-10-26	2026-11-06	0
""".trimIndent()

    @Test fun parseAndCoverage() {
        val data = SchoolHolidays.parse(sample)
        assertEquals(2026..2026, data.schoolYears)
        assertEquals(true, data.periods(Bundesland.NW).first().free)
        assertEquals(SchoolKind.autumn, data.next(Bundesland.NW, LocalDate.of(2026, 10, 1))?.kind)
        assertNull(data.next(Bundesland.NW, LocalDate.of(2027, 9, 1)))
    }

    @Test fun bothOffAndNextAcrossSchoolYear() {
        val data = SchoolHolidays.parse(sample)
        // Autumn 26–31 Oct and summer 2–31 Aug 2027: the summer ending a school year belongs to it.
        assertEquals(36, data.bothOff(Bundesland.NW, Bundesland.BY, 2026))
        assertEquals(LocalDate.of(2027, 7, 19), data.next(Bundesland.NW, LocalDate.of(2027, 7, 31))?.first)
        assertEquals(LocalDate.of(2027, 7, 19), data.next(Bundesland.NW, LocalDate.of(2027, 8, 1))?.first)
    }

    @Test fun realAsset() {
        val file = listOf(File("src/main/assets/dates/school_holidays.tsv"), File("app/src/main/assets/dates/school_holidays.tsv")).first { it.exists() }
        val data = SchoolHolidays.parse(file.readText())
        assertEquals(LocalDate.of(2026, 10, 17), data.periods(Bundesland.NW, 2026).first { it.kind == SchoolKind.autumn }.first)
        assertEquals(LocalDate.of(2026, 10, 31), data.periods(Bundesland.NW, 2026).first { it.kind == SchoolKind.autumn }.last)
        assertEquals(LocalDate.of(2027, 8, 2), data.periods(Bundesland.BY).first { it.kind == SchoolKind.summer && it.first.year == 2027 }.first)
        assertEquals(LocalDate.of(2027, 9, 13), data.periods(Bundesland.BY).first { it.kind == SchoolKind.summer && it.first.year == 2027 }.last)
        assertEquals(LocalDate.of(2027, 8, 2), data.periods(Bundesland.BY, 2026).first { it.kind == SchoolKind.summer }.first)
    }

    @Test fun nextStretchBothOff() {
        val school = SchoolHolidays.parse(java.io.File("src/main/assets/dates/school_holidays.tsv").readText())
        val next = nextTogether(school, Bundesland.BY, Bundesland.NW, 2026, java.time.LocalDate.parse("2026-11-03"))
        org.junit.Assert.assertEquals(java.time.LocalDate.parse("2026-12-24") to java.time.LocalDate.parse("2027-01-06"), next)
    }

    private val real by lazy {
        SchoolHolidays.parse(listOf(File("src/main/assets/dates/school_holidays.tsv"), File("app/src/main/assets/dates/school_holidays.tsv")).first { it.exists() }.readText())
    }

    @Test fun schoolYearRunsFromStartToNextStart() {
        assertEquals(LocalDate.of(2026, 9, 15), real.start(Bundesland.BY, 2026))
        assertEquals(LocalDate.of(2027, 9, 13), real.end(Bundesland.BY, 2026))
        assertEquals(LocalDate.of(2026, 8, 23) to LocalDate.of(2027, 9, 13), real.span(listOf(Bundesland.BE, Bundesland.BY), 2026))
        // 2026/27 holds the 2027 summer, not the 2026 one.
        assertEquals(listOf(LocalDate.of(2027, 8, 2)), real.periods(Bundesland.BY, 2026).filter { it.kind == SchoolKind.summer }.map { it.first })
        assertEquals(2025, real.yearOf(Bundesland.BY, LocalDate.of(2026, 9, 1)))
        assertEquals(2026, real.yearOf(Bundesland.BY, LocalDate.of(2026, 9, 15)))
        assertEquals(2026, real.yearOf(Bundesland.BE, LocalDate.of(2026, 9, 1)))
        assertEquals(2026, real.yearOf(null, LocalDate.of(2026, 9, 1)))
    }

    @Test fun previousSummerBelongsOnlyToTheStrip() {
        assertEquals(listOf(LocalDate.of(2026, 8, 3) to LocalDate.of(2026, 9, 14)),
            real.previousSummer(Bundesland.BY, 2026).map { it.first to it.last })
        val cardPeriods = real.cards(Bundesland.BY, Bundesland.NW, 2026)
            .filterIsInstance<SchoolYearCard.Vacation>().flatMap { it.a + it.b }
        assertEquals(false, cardPeriods.any { it.kind == SchoolKind.summer && it.first.year == 2026 })
        assertEquals(true, cardPeriods.any { it.kind == SchoolKind.summer && it.first.year == 2027 })
    }

    @Test fun namesSplitByDate() {
        fun names(state: Bundesland, kind: SchoolKind) = real.periods(state, 2026).filter { it.kind == kind }.map { it.name }
        assertEquals(listOf(SchoolName.spring, SchoolName.easter), names(Bundesland.BY, SchoolKind.easter))
        assertEquals(listOf(SchoolName.whitsun), names(Bundesland.BY, SchoolKind.whitsun))
        assertEquals(listOf(SchoolName.ascension, SchoolName.whitsun), names(Bundesland.BE, SchoolKind.whitsun))
        assertEquals(listOf(SchoolName.spring), names(Bundesland.HH, SchoolKind.easter))
    }

    @Test fun overlappingWinterAndSpringPairByDateInEitherStateOrder() {
        val day = LocalDate.of(2027, 2, 8)
        for ((states, heading, otherName) in listOf(
            Triple(Bundesland.SL to Bundesland.BY, SchoolName.winter, SchoolName.spring),
            Triple(Bundesland.BY to Bundesland.SL, SchoolName.spring, SchoolName.winter),
        )) {
            val matching = real.cards(states.first, states.second, 2026)
                .filterIsInstance<SchoolYearCard.Vacation>()
                .filter { card -> (card.a + card.b).any { it.contains(day) } }
            assertEquals(1, matching.size)
            val card = matching.single()
            assertEquals(heading, card.name)
            assertEquals(day, card.a.single().first)
            assertEquals(day, card.b.single().first)
            assertEquals(otherName, card.b.single().name)
        }
    }

    @Test fun overlappingCardsUseMostSharedDaysThenEarlierCard() {
        for ((last, expected) in listOf("2027-02-06" to SchoolName.winter, "2027-02-08" to SchoolName.spring)) {
            val data = SchoolHolidays.parse("""# 2026/27 Stand: 09.10.2025
state\tkind\tfirst\tlast\tfree
SL\twinter\t2027-02-01\t2027-02-03\t0
SL\teaster\t2027-02-05\t2027-02-09\t0
BY\teaster\t2027-02-02\t$last\t0
""".trimIndent().replace("\\t", "\t"))
            val matching = data.cards(Bundesland.SL, Bundesland.BY, 2026)
                .filterIsInstance<SchoolYearCard.Vacation>().single { it.b.isNotEmpty() }
            assertEquals(expected, matching.name)
        }
    }

    @Test fun nonOverlappingAutumnStillPairsAndEasterSharesItsCard() {
        val cards = real.cards(Bundesland.BY, Bundesland.NW, 2026).filterIsInstance<SchoolYearCard.Vacation>()
        val autumn = cards.single { it.name == SchoolName.autumn }
        assertEquals(LocalDate.of(2026, 11, 2), autumn.a.single().first)
        assertEquals(LocalDate.of(2026, 10, 17), autumn.b.single().first)
        assertEquals(0, SchoolHolidays.overlapDays(autumn.a, autumn.b))
        val spring = cards.single { it.name == SchoolName.spring }
        val easter = cards.single { it.name == SchoolName.easter }
        assertEquals(listOf(Bundesland.BY), spring.a.map { it.state })
        assertEquals(emptyList<SchoolPeriod>(), spring.b)
        assertEquals(listOf(Bundesland.BY), easter.a.map { it.state })
        assertEquals(listOf(Bundesland.NW), easter.b.map { it.state })
    }

    @Test fun calendarYearHeadingsFollowFirstCardInEachYear() {
        val cards = real.cards(Bundesland.BY, Bundesland.NW, 2026)
        val first2027 = cards.indexOfFirst { it.first.year == 2027 }
        assertEquals(true, first2027 > 0)
        assertEquals(mapOf(0 to 2026, first2027 to 2027), calendarYearHeadings(cards))
        assertEquals(emptyMap<Int, Int>(), calendarYearHeadings(emptyList()))
        assertEquals(mapOf(0 to 2026, first2027 to 2027, cards.size to 2028),
            calendarYearHeadings(cards + SchoolYearCard.PublicHoliday(LocalDate.of(2028, 1, 1), Holiday.NewYear)))
    }

    @Test fun publicHolidaysAreIncludedInDateOrderWithVacations() {
        val cards = real.cards(Bundesland.BY, Bundesland.NW, 2026)
        assertEquals(cards.map { it.first }.sorted(), cards.map { it.first })
        assertEquals(1, cards.filterIsInstance<SchoolYearCard.PublicHoliday>().count {
            it.holiday == Holiday.Epiphany && it.date == LocalDate.of(2027, 1, 6)
        })
        val christmas = cards.indexOfFirst { it is SchoolYearCard.Vacation && it.name == SchoolName.christmas }
        val epiphany = cards.indexOfFirst { it is SchoolYearCard.PublicHoliday && it.holiday == Holiday.Epiphany }
        val spring = cards.indexOfFirst { it is SchoolYearCard.Vacation && it.name == SchoolName.spring }
        assertEquals(true, christmas < epiphany && epiphany < spring)
    }

    @Test fun firstStateSetsOrderAndDays() {
        // NW's Christmas starts 23 Dec, BY's on 24 Dec and ends 8 Jan: the card follows the first state.
        val byFirst = real.cards(Bundesland.BY, Bundesland.NW, 2026).filterIsInstance<SchoolYearCard.Vacation>().single { it.name == SchoolName.christmas }
        assertEquals(LocalDate.of(2026, 12, 24), byFirst.first)
        assertEquals(LocalDate.of(2027, 1, 8), byFirst.last)
        val nwFirst = real.cards(Bundesland.NW, Bundesland.BY, 2026).filterIsInstance<SchoolYearCard.Vacation>().single { it.name == SchoolName.christmas }
        assertEquals(LocalDate.of(2026, 12, 23), nwFirst.first)
        assertEquals(LocalDate.of(2027, 1, 6), nwFirst.last)
        // Holidays inside the first state's Christmas holidays come straight after its card.
        val cards = real.cards(Bundesland.BY, Bundesland.NW, 2026)
        val christmas = cards.indexOf(byFirst)
        val inside = cards.filterIsInstance<SchoolYearCard.PublicHoliday>().filter { byFirst.a.any { p -> p.contains(it.date) } }
        assertEquals(listOf(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26), LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 6)), inside.map { it.date })
        assertEquals((christmas + 1..christmas + inside.size).toList(), inside.map { cards.indexOf(it) })
    }

    @Test fun summaryCountsFirstStatesSchoolYear() {
        // BY 2026/27 runs 15 Sep 2026 – 13 Sep 2027; Augsburg's Friedensfest and Buß- und Bettag don't count.
        val summary = real.summary(Bundesland.BY.region, 2026)
        assertEquals(13, summary.holidays)
        assertEquals(3, summary.onSaturday) // 3 Oct, 26 Dec, 1 May
        assertEquals(2, summary.onSunday) // 1 Nov, 15 Aug
        assertEquals(real.periods(Bundesland.BY, 2026).filter { it.kind != SchoolKind.repentance }.sumOf { it.days }.toInt(), summary.vacationDays)
    }

    @Test fun stateOnlyHolidayUsesOtherStatesSchoolStatus() {
        val day = LocalDate.of(2027, 1, 6)
        val card = real.cards(Bundesland.BY, Bundesland.NW, 2026).filterIsInstance<SchoolYearCard.PublicHoliday>()
            .single { it.holiday == Holiday.Epiphany }
        assertEquals(day, card.date)
        val by = real.status(Bundesland.BY, day)
        val nw = real.status(Bundesland.NW, day)
        assertEquals(true, by.publicHoliday)
        assertEquals(false, nw.publicHoliday)
        assertEquals(SchoolName.christmas, nw.vacation?.name)
        assertEquals(true, by.isOff(day) && nw.isOff(day))
    }

    @Test fun localHolidaysAppearAsCardsWithoutStatewideStatus() {
        val peace = LocalDate.of(2027, 8, 8)
        assertEquals(1, real.cards(Bundesland.BY, null, 2026).filterIsInstance<SchoolYearCard.PublicHoliday>()
            .count { it.holiday == Holiday.PeaceFestival && it.date == peace })
        assertEquals(false, real.status(Bundesland.BY, peace).publicHoliday)
        val corpus = Holidays.easter(2027).plusDays(60)
        for (state in listOf(Bundesland.SN, Bundesland.TH)) {
            assertEquals(1, real.cards(state, null, 2026).filterIsInstance<SchoolYearCard.PublicHoliday>()
                .count { it.holiday == Holiday.CorpusChristi && it.date == corpus })
            assertEquals(false, real.status(state, corpus).publicHoliday)
            assertEquals(R.string.dates_school_public_local,
                schoolHolidayStatusLabel(state, Holiday.CorpusChristi, real.status(state, corpus), corpus))
        }
    }

    @Test fun bavariaRepentanceIsSchoolFreeAndSharesOneHolidayCard() {
        val day = LocalDate.of(2026, 11, 18)
        val byPeriod = real.periods(Bundesland.BY, 2026).single { it.contains(day) }
        assertEquals(SchoolKind.repentance, byPeriod.kind)
        assertEquals(true, byPeriod.free)
        assertEquals(day, byPeriod.first)
        assertEquals(day, byPeriod.last)
        assertEquals(false, real.status(Bundesland.BY, day).publicHoliday)
        assertEquals(true, real.status(Bundesland.BY, day).isOff(day))
        assertEquals(true, real.status(Bundesland.SN, day).publicHoliday)
        assertEquals(true, real.status(Bundesland.SN, day).isOff(day))
        assertEquals(R.string.dates_school_free, schoolHolidayStatusLabel(Bundesland.BY, Holiday.Repentance, real.status(Bundesland.BY, day), day))
        assertEquals(R.string.dates_school_public, schoolHolidayStatusLabel(Bundesland.SN, Holiday.Repentance, real.status(Bundesland.SN, day), day))
        val base = SchoolHolidays.overlapDays(real.periods(Bundesland.BY, 2026), real.periods(Bundesland.SN, 2026))
        assertEquals(base + 1, real.bothOff(Bundesland.BY, Bundesland.SN, 2026))
        assertEquals(day to day, nextTogether(real, Bundesland.BY, Bundesland.SN, 2026, day.minusDays(1)))
        val cards = real.cards(Bundesland.BY, Bundesland.SN, 2026)
        assertEquals(1, cards.filterIsInstance<SchoolYearCard.PublicHoliday>().count { it.holiday == Holiday.Repentance && it.date == day })
        assertEquals(0, cards.filterIsInstance<SchoolYearCard.Vacation>().count { it.first == day })
    }

    @Test fun kmkCoverageOfRepentanceDoesNotDuplicateBavariaPeriod() {
        val tsv = """# 2026/27 Stand: 09.10.2025
state\tkind\tfirst\tlast\tfree
BY\twinter\t2026-11-18\t2026-11-18\t1
""".trimIndent().replace("\\t", "\t")
        val day = LocalDate.of(2026, 11, 18)
        assertEquals(1, SchoolHolidays.parse(tsv).periods(Bundesland.BY).count { it.contains(day) })
    }
}
