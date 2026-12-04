package de.akzepabel.armyknife.tools.dates

import android.content.Context
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.ChronoUnit

enum class SchoolKind { autumn, christmas, winter, easter, whitsun, summer, repentance }

/** KMK's column names, with "Ostern/Frühjahr" and "Himmelfahrt/Pfingsten" split by the period's dates. */
enum class SchoolName { autumn, christmas, winter, easter, spring, easterSpring, ascension, whitsun, ascensionWhitsun, summer, repentance }

data class SchoolPeriod(
    val region: Region,
    val kind: SchoolKind,
    val first: LocalDate,
    val last: LocalDate,
    val free: Boolean,
    val sourceName: String? = null,
    val sourceYear: Int? = null,
) {
    constructor(state: Bundesland, kind: SchoolKind, first: LocalDate, last: LocalDate, free: Boolean) :
        this(state.region, kind, first, last, free)
    val state: Bundesland? get() = region.bundesland
    val days: Long get() = ChronoUnit.DAYS.between(first, last) + 1
    fun contains(day: LocalDate) = day >= first && day <= last
    fun overlaps(from: LocalDate, to: LocalDate) = first <= to && last >= from

    val name: SchoolName get() {
        if (region.country != "DE") return when (kind) {
            SchoolKind.autumn -> SchoolName.autumn
            SchoolKind.christmas -> SchoolName.christmas
            SchoolKind.winter -> SchoolName.winter
            SchoolKind.easter -> SchoolName.easterSpring
            SchoolKind.whitsun -> SchoolName.ascensionWhitsun
            SchoolKind.summer -> SchoolName.summer
            SchoolKind.repentance -> error("Foreign repentance period")
        }
        val easter = Holidays.easter(first.year)
        return when (kind) {
            SchoolKind.autumn -> SchoolName.autumn
            SchoolKind.christmas -> SchoolName.christmas
            SchoolKind.winter -> SchoolName.winter
            SchoolKind.summer -> SchoolName.summer
            SchoolKind.repentance -> SchoolName.repentance
            // Within two weeks of Easter Sunday: Easter; earlier weeks (Bayern, Hamburg) are spring holidays.
            SchoolKind.easter -> when {
                overlaps(easter.minusDays(14), easter.plusDays(14)) -> SchoolName.easter
                last < easter -> SchoolName.spring
                else -> SchoolName.easterSpring
            }
            SchoolKind.whitsun -> {
                val ascension = overlaps(easter.plusDays(39), easter.plusDays(40))
                val whitsun = overlaps(easter.plusDays(49), easter.plusDays(70))
                when {
                    ascension && whitsun -> SchoolName.ascensionWhitsun
                    ascension -> SchoolName.ascension
                    whitsun -> SchoolName.whitsun
                    else -> SchoolName.ascensionWhitsun
                }
            }
        }
    }
}

/** Cards below the school-year summary, in display order. */
sealed interface SchoolYearCard {
    val first: LocalDate

    data class Vacation(
        val name: SchoolName,
        val a: List<SchoolPeriod>,
        val b: List<SchoolPeriod>,
    ) : SchoolYearCard {
        /** The first state's dates lead; a card only the second state has falls back to its dates. */
        override val first: LocalDate = a.ifEmpty { b }.minOf { it.first }
        val last: LocalDate = a.ifEmpty { b }.maxOf { it.last }
    }

    /** One card per date: [holiday] heads it (the first state's), [byRegion] holds each state's own holiday that day. */
    data class PublicHoliday(val date: LocalDate, val holiday: HolidayEntry, val byRegion: Map<Region, HolidayEntry> = emptyMap()) : SchoolYearCard {
        override val first: LocalDate get() = date
    }
}

/** Card indices that begin a new calendar year in the sorted list. */
internal fun calendarYearHeadings(cards: List<SchoolYearCard>): Map<Int, Int> = buildMap {
    cards.forEachIndexed { index, card ->
        // Holidays follow their school-holiday card, so a year heading only ever moves forward.
        val shown = keys.maxOrNull()?.let { get(it) }
        if (shown == null || card.first.year > shown) put(index, card.first.year)
    }
}

data class SchoolDayStatus(val publicHoliday: Boolean, val vacation: SchoolPeriod?) {
    fun isOff(day: LocalDate): Boolean = publicHoliday || vacation != null ||
        day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
}

class SchoolHolidays private constructor(
    val periods: List<SchoolPeriod>,
    val stand: Map<Int, String>,
    val foreignStand: Map<Pair<String, Int>, String>,
) {
    val schoolYears: IntRange = (stand.keys + foreignStand.keys.map { it.second }).let { it.min()..it.max() }

    fun periods(state: Bundesland): List<SchoolPeriod> = periods(state.region)
    fun periods(region: Region): List<SchoolPeriod> = periods.filter { it.region == region }
    /** KMK PDF grouping: its summer column can extend into August or September. */
    fun periods(state: Bundesland, schoolYear: Int): List<SchoolPeriod> = periods(state.region, schoolYear)
    fun periods(region: Region, schoolYear: Int): List<SchoolPeriod> = periods(region).filter { period ->
        val pdfYear = period.sourceYear ?: if (period.kind == SchoolKind.summer) period.first.year - 1
        else if (period.first.monthValue >= 8) period.first.year else period.first.year - 1
        pdfYear == schoolYear
    }
    fun hasData(region: Region?, schoolYear: Int): Boolean = region != null && periods(region, schoolYear).isNotEmpty()
    /** Summer holidays ending just before this school year starts, for the month strip only. */
    fun previousSummer(state: Bundesland, schoolYear: Int): List<SchoolPeriod> = previousSummer(state.region, schoolYear)
    fun previousSummer(region: Region, schoolYear: Int): List<SchoolPeriod> =
        periods(region, schoolYear - 1).filter { it.kind == SchoolKind.summer }
    fun next(state: Bundesland, date: LocalDate): SchoolPeriod? =
        next(state.region, date)
    fun next(region: Region, date: LocalDate): SchoolPeriod? =
        periods(region).firstOrNull { it.last >= date }

    /** First day of a state's school year: the day after the summer holidays that end the year before (else 1 August). */
    fun start(state: Bundesland, schoolYear: Int): LocalDate = start(state.region, schoolYear)
    fun start(region: Region, schoolYear: Int): LocalDate =
        periods(region, schoolYear - 1).lastOrNull { it.kind == SchoolKind.summer }?.last?.plusDays(1) ?: LocalDate.of(schoolYear, 8, 1)
    /** Last day of a state's school year, its summer holidays included. */
    fun end(state: Bundesland, schoolYear: Int): LocalDate = end(state.region, schoolYear)
    fun end(region: Region, schoolYear: Int): LocalDate = start(region, schoolYear + 1).minusDays(1)

    /** The days the strip shows: from the earlier start to the later end of the chosen states. */
    fun span(states: List<HolidayPlace>, schoolYear: Int): Pair<LocalDate, LocalDate> =
        if (states.isEmpty()) LocalDate.of(schoolYear, 8, 1) to LocalDate.of(schoolYear + 1, 7, 31)
        else states.minOf { start(it.region, schoolYear) } to states.maxOf { end(it.region, schoolYear) }

    /** The school year a date falls in for a state; in its summer holidays that is still the year they end. */
    fun yearOf(state: Bundesland?, date: LocalDate): Int = yearOfRegion(state?.region, date)
    fun yearOfRegion(state: Region?, date: LocalDate): Int {
        val year = yearOf(date)
        return when {
            state == null -> year
            date < start(state, year) -> year - 1
            date > end(state, year) -> year + 1
            else -> year
        }
    }

    /** School periods overlap, including BY's school-free Buß- und Bettag with SN's public holiday. */
    fun bothOff(first: Bundesland, second: Bundesland, schoolYear: Int): Int {
        return bothOff(first.region, second.region, schoolYear)
    }
    fun bothOff(first: Region, second: Region, schoolYear: Int): Int {
        val (from, to) = span(listOf(first, second), schoolYear)
        return (0..ChronoUnit.DAYS.between(from, to)).count { offset ->
            val day = from.plusDays(offset)
            offTogether(first, second, schoolYear, day) && offTogether(second, first, schoolYear, day)
        }
    }

    internal fun offTogether(state: Bundesland, other: Bundesland, schoolYear: Int, day: LocalDate): Boolean =
        offTogether(state.region, other.region, schoolYear, day)
    internal fun offTogether(state: Region, other: Region, schoolYear: Int, day: LocalDate): Boolean =
        periods(state, schoolYear).any { it.contains(day) } ||
            (state.country == "DE" && other == Bundesland.BY.region && periods(other, schoolYear).any { it.kind == SchoolKind.repentance && it.contains(day) } &&
                Holidays.of(day.year, state).containsKey(day))

    fun status(state: Bundesland, day: LocalDate): SchoolDayStatus = status(state.region, day)
    fun status(region: Region, day: LocalDate): SchoolDayStatus = SchoolDayStatus(
        Holidays.of(day.year, region).containsKey(day),
        periods(region).firstOrNull { it.contains(day) },
    )

    /** First-state names head cards; overlapping dates pair before names and kinds. */
    fun cards(a: Bundesland?, b: Bundesland?, year: Int): List<SchoolYearCard> = cards(a?.region, b?.region, year)
    fun cards(a: Region?, b: Region?, year: Int): List<SchoolYearCard> {
        data class Group(val name: SchoolName, val kind: SchoolKind, val a: List<SchoolPeriod>, val b: MutableList<SchoolPeriod>)
        // Buß- und Bettag has its own holiday card, including BY's school-free status.
        val firstPeriods = a?.let { periods(it, year) }.orEmpty().filter { it.kind != SchoolKind.repentance }
        val secondPeriods = b?.let { periods(it, year) }.orEmpty().filter { it.kind != SchoolKind.repentance }
        val groups = firstPeriods.groupBy { it.name }.map { (name, rows) ->
            Group(name, rows.first().kind, rows, mutableListOf())
        }.toMutableList()
        for (period in secondPeriods) {
            val overlapping = groups.filter { group -> group.a.any { it.overlaps(period.first, period.last) } }
                .minWithOrNull(compareByDescending<Group> { overlapDays(it.a, listOf(period)) }
                    .thenBy { it.a.minOf { row -> row.first } })
            val sameName = groups.firstOrNull { it.name == period.name }
            val target = overlapping ?: sameName ?: groups.filter { it.kind == period.kind && it.a.isNotEmpty() }.minWithOrNull(
                compareBy<Group> { group -> group.a.minOf { row ->
                    when {
                        period.last < row.first -> ChronoUnit.DAYS.between(period.last, row.first)
                        row.last < period.first -> ChronoUnit.DAYS.between(row.last, period.first)
                        else -> 0L
                    }
                } }.thenBy { it.a.minOf { row -> row.first } },
            )
            if (target != null) target.b += period
            else groups += Group(period.name, period.kind, emptyList(), mutableListOf(period))
        }
        val vacationCards = groups.map { SchoolYearCard.Vacation(it.name, it.a, it.b.sortedBy { row -> row.first }) }
        val (from, to) = span(listOfNotNull(a, b).distinct(), year)
        // Both states' holidays on one date share a card, as school holidays pair by dates.
        val entries = listOfNotNull(a, b).distinct().flatMap { region ->
            Holidays.listedBetween(from, to, region).map { (date, holiday) -> Triple(date, region, holiday) } +
                if (region == Bundesland.BY.region) (from.year..to.year).map { Holiday.Repentance.on(it) }
                    .filter { it in from..to }.map { Triple(it, region, Holiday.Repentance as HolidayEntry) } else emptyList()
        }
        val holidays = entries.groupBy { it.first }.map { (date, rows) ->
            val byRegion = rows.associate { it.second to it.third }
            SchoolYearCard.PublicHoliday(date, byRegion[a] ?: byRegion.getValue(b!!), byRegion)
        }
        // The first state sets the order: a holiday inside its school holidays follows that card.
        val home = vacationCards.filter { it.a.isNotEmpty() }
        fun key(card: SchoolYearCard): LocalDate = when (card) {
            is SchoolYearCard.Vacation -> card.first
            is SchoolYearCard.PublicHoliday -> home.firstOrNull { v -> v.a.any { it.contains(card.date) } }?.first ?: card.date
        }
        return (vacationCards + holidays).sortedWith(compareBy<SchoolYearCard> { key(it) }
            .thenBy { if (it is SchoolYearCard.PublicHoliday) 1 else 0 }
            .thenBy { it.first })
    }

    /** One state's school year in numbers: its statewide public holidays and its school-holiday days. */
    data class YearSummary(val holidays: Int, val onSaturday: Int, val onSunday: Int, val vacationDays: Int)

    fun summary(region: Region, schoolYear: Int): YearSummary {
        val days = Holidays.between(start(region, schoolYear), end(region, schoolYear), region).map { it.first }.distinct()
        return YearSummary(
            holidays = days.size,
            onSaturday = days.count { it.dayOfWeek == DayOfWeek.SATURDAY },
            onSunday = days.count { it.dayOfWeek == DayOfWeek.SUNDAY },
            // Bayern's Buß- und Bettag is unterrichtsfrei, not a school holiday.
            vacationDays = periods(region, schoolYear).filter { it.kind != SchoolKind.repentance }.sumOf { it.days }.toInt(),
        )
    }

    companion object {
        fun overlapDays(a: List<SchoolPeriod>, b: List<SchoolPeriod>): Int = a.sumOf { x -> b.sumOf { y ->
            val lo = maxOf(x.first, y.first); val hi = minOf(x.last, y.last)
            if (lo <= hi) ChronoUnit.DAYS.between(lo, hi).toInt() + 1 else 0
        } }

        @Volatile private var cached: SchoolHolidays? = null
        fun load(context: Context): SchoolHolidays = synchronized(this) {
            cached ?: parse(context.assets.open("dates/school_holidays.tsv").bufferedReader().use { it.readText() },
                context.assets.open("dates/school_holidays_world.tsv").bufferedReader().use { it.readText() }).also { cached = it }
        }
        fun yearOf(date: LocalDate): Int = if (date.monthValue >= 8) date.year else date.year - 1
        fun parse(tsv: String, world: String = ""): SchoolHolidays {
            val stand = mutableMapOf<Int, String>()
            val foreignStand = mutableMapOf<Pair<String, Int>, String>()
            val rows = mutableListOf<SchoolPeriod>()
            tsv.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                if (line.startsWith("#")) {
                    Regex("# (\\d{4})/\\d{2} Stand: (\\d{2}\\.\\d{2}\\.\\d{4})").matchEntire(line)?.let {
                        stand[it.groupValues[1].toInt()] = it.groupValues[2]
                    }
                } else if (!line.startsWith("state\t")) {
                    val fields = line.split('\t')
                    require(fields.size == 5) { "Bad school holidays row: $line" }
                    val a = LocalDate.parse(fields[2]); val b = LocalDate.parse(fields[3])
                    require(a <= b)
                    rows += SchoolPeriod(Bundesland.valueOf(fields[0]), SchoolKind.valueOf(fields[1]), a, b, fields[4] == "1")
                }
            }
            world.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                if (line.startsWith("#")) {
                    Regex("# (FR|NL|AT|PT) (\\d{4})/\\d{2} Stand: ([^ ]+) source: https://.+").matchEntire(line)?.let {
                        foreignStand[it.groupValues[1] to it.groupValues[2].toInt()] = it.groupValues[3]
                    }
                } else if (line != "region\tschool_year\tkind\tfirst\tlast\tname") {
                    val fields = line.split('\t')
                    require(fields.size == 6) { "Bad foreign school holidays row: $line" }
                    val region = requireNotNull(Region.parse(fields[0]))
                    val year = fields[1].toInt()
                    require(region.country to year in foreignStand)
                    rows += SchoolPeriod(region, SchoolKind.valueOf(fields[2]), LocalDate.parse(fields[3]),
                        LocalDate.parse(fields[4]), false, fields[5].also { require(it.isNotBlank()) }, year)
                }
            }
            require(stand.isNotEmpty())
            // BayFTG Art. 4 Nr. 3: "Es werden das Fest Mariä Himmelfahrt in den Gemeinden, in denen es nicht gesetzlicher Feiertag ist, und der Buß- und Bettag wie folgt geschützt: … 3. An den Schulen aller Gattungen entfällt der Unterricht."
            // https://www.gesetze-bayern.de/Content/Document/BayFTG-4 (last amended by VO of 26 March 2019)
            // Mariä Himmelfahrt already lies in BY's summer holidays. Skip Buß- und Bettag
            // when a KMK period already covers it so the overlap check stays valid.
            for (year in stand.keys) {
                val day = Holiday.Repentance.on(year)
                if (rows.none { it.state == Bundesland.BY && it.contains(day) }) {
                    rows += SchoolPeriod(Bundesland.BY, SchoolKind.repentance, day, day, true)
                }
            }
            val sorted = rows.sortedWith(compareBy<SchoolPeriod> { it.region.code }.thenBy { it.first })
            sorted.groupBy { it.region }.values.forEach { list ->
                list.zipWithNext().forEach { (a, b) -> require(a.last < b.first) { "Overlapping school holidays: $a, $b" } }
            }
            return SchoolHolidays(sorted, stand, foreignStand)
        }
    }
}
