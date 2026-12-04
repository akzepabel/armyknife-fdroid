package de.akzepabel.armyknife.tools.dates

import android.content.Context
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale
import de.akzepabel.armyknife.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/**
 * The German states, for their public holidays. The names are the states' own, in every language;
 * [short] is the common abbreviation (NRW rather than ISO's NW), for where the name doesn't fit.
 */
enum class Bundesland(val title: String, val short: String) : HolidayPlace {
    BW("Baden-Württemberg", "BW"), BY("Bayern", "BY"), BE("Berlin", "BE"), BB("Brandenburg", "BB"), HB("Bremen", "HB"),
    HH("Hamburg", "HH"), HE("Hessen", "HE"), MV("Mecklenburg-Vorpommern", "MV"), NI("Niedersachsen", "NI"),
    NW("Nordrhein-Westfalen", "NRW"), RP("Rheinland-Pfalz", "RP"), SL("Saarland", "SL"), SN("Sachsen", "SN"),
    ST("Sachsen-Anhalt", "ST"), SH("Schleswig-Holstein", "SH"), TH("Thüringen", "TH");
    override val region: Region get() = Region("DE", name)
}

/**
 * A German public holiday: nationwide ones, and those of only some [states]. [date] gives its
 * date in a year (null for the year: none).
 */
enum class Holiday(
    @param:StringRes val title: Int,
    val states: Set<Bundesland>? = null,
    private val date: (Int) -> LocalDate,
    private val localNotes: Map<Bundesland, Int> = emptyMap(),
) : HolidayEntry {
    NewYear(R.string.holiday_new_year, date = { LocalDate.of(it, 1, 1) }),
    Epiphany(R.string.holiday_epiphany, setOf(Bundesland.BW, Bundesland.BY, Bundesland.ST), { LocalDate.of(it, 1, 6) }),
    WomensDay(R.string.holiday_womens_day, setOf(Bundesland.BE, Bundesland.MV), { LocalDate.of(it, 3, 8) }),
    GoodFriday(R.string.holiday_good_friday, date = { Holidays.easter(it).minusDays(2) }),
    EasterMonday(R.string.holiday_easter_monday, date = { Holidays.easter(it).plusDays(1) }),
    LabourDay(R.string.holiday_labour_day, date = { LocalDate.of(it, 5, 1) }),
    Ascension(R.string.holiday_ascension, date = { Holidays.easter(it).plusDays(39) }),
    WhitMonday(R.string.holiday_whit_monday, date = { Holidays.easter(it).plusDays(50) }),
    // SächsSFG § 1 Abs. 1: "Fronleichnam (nur in den vom Staatsministerium des Innern durch Rechtsverordnung bestimmten Regionen)".
    // https://www.revosax.sachsen.de/vorschrift/3997 (Stand 7 May 2025)
    // FronleichnamsVO § 1: "In den in der Anlage aufgeführten Gemeinden der Landkreise Bautzen, Hoyerswerda und Kamenz ist Fronleichnam gesetzlicher Feiertag."
    // https://www.revosax.sachsen.de/vorschrift/4142 (Stand 10 June 1995)
    // ThürFGtG § 2 Abs. 2: "…durch Rechtsverordnung für Gemeinden mit überwiegend katholischer Wohnbevölkerung den Fronleichnamstag als gesetzlichen Feiertag festzulegen."
    // § 10 Abs. 1: "Bis zum Erlass einer Rechtsverordnung nach § 2 Abs. 2 gilt der Fronleichnamstag in denjenigen Teilen Thüringens, in denen er im Jahre 1994 als gesetzlicher Feiertag begangen wurde, als solcher fort."
    // https://www.kirchenrecht-ekm.de/document/9627 (last amended 26 March 2019)
    CorpusChristi(R.string.holiday_corpus_christi, setOf(Bundesland.BW, Bundesland.BY, Bundesland.HE, Bundesland.NW, Bundesland.RP, Bundesland.SL),
        { Holidays.easter(it).plusDays(60) }, mapOf(Bundesland.SN to R.string.holiday_local_corpus_sn, Bundesland.TH to R.string.holiday_local_corpus_th)),

    // BayFTG Art. 1 Abs. 2: "In der Stadt Augsburg ist außerdem der 8. August (Friedensfest) gesetzlicher Feiertag."
    // https://www.gesetze-bayern.de/Content/Document/BayFTG-1 (last amended by VO of 26 March 2019)
    PeaceFestival(R.string.holiday_peace_festival, emptySet(), { LocalDate.of(it, 8, 8) },
        mapOf(Bundesland.BY to R.string.holiday_local_peace_festival)),
    // BayFTG Art. 1 Abs. 1 Nr. 2: "in Gemeinden mit überwiegend katholischer Bevölkerung" … "Mariä Himmelfahrt."
    // https://www.gesetze-bayern.de/Content/Document/BayFTG-1 (last amended by VO of 26 March 2019)
    // Count it for BY as before because it applies in most municipalities.
    Assumption(R.string.holiday_assumption, setOf(Bundesland.BY, Bundesland.SL), { LocalDate.of(it, 8, 15) },
        mapOf(Bundesland.BY to R.string.holiday_local_assumption_by)),
    ChildrensDay(R.string.holiday_childrens_day, setOf(Bundesland.TH), { LocalDate.of(it, 9, 20) }),
    UnityDay(R.string.holiday_unity_day, date = { LocalDate.of(it, 10, 3) }),
    Reformation(
        R.string.holiday_reformation,
        setOf(Bundesland.BB, Bundesland.HB, Bundesland.HH, Bundesland.MV, Bundesland.NI, Bundesland.SN, Bundesland.ST, Bundesland.SH, Bundesland.TH),
        { LocalDate.of(it, 10, 31) },
    ),
    AllSaints(R.string.holiday_all_saints, setOf(Bundesland.BW, Bundesland.BY, Bundesland.NW, Bundesland.RP, Bundesland.SL), { LocalDate.of(it, 11, 1) }),

    // The Wednesday before 23 November.
    Repentance(R.string.holiday_repentance, setOf(Bundesland.SN), { LocalDate.of(it, Month.NOVEMBER, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)) }),
    Christmas(R.string.holiday_christmas, date = { LocalDate.of(it, 12, 25) }),
    StStephen(R.string.holiday_st_stephen, date = { LocalDate.of(it, 12, 26) });

    fun on(year: Int): LocalDate = date(year)

    fun appliesIn(state: Bundesland) = states == null || state in states
    fun listedIn(state: Bundesland) = appliesIn(state) || state in localNotes
    @StringRes fun noteIn(state: Bundesland): Int? = localNotes[state]
    override fun name(res: Resources, locale: Locale): String = res.getString(title)
    override fun noteIn(region: Region): Int? = region.bundesland?.let(::noteIn)
    override fun appliesIn(region: Region): Boolean = region.country == "DE" && (region.bundesland?.let(::appliesIn) ?: (states == null))
}

interface HolidayPlace { val region: Region }

/** ISO country and optional subdivision suffix; school zones can use the same shape in PR 2. */
data class Region(val country: String, val subdivision: String? = null) : HolidayPlace {
    init {
        require(country.matches(Regex("[A-Z]{2}")))
        require(subdivision == null || subdivision.matches(Regex("[A-Z0-9]{1,12}")))
    }
    override val region: Region get() = this
    val code: String get() = country + (subdivision?.let { "-$it" } ?: "")
    val bundesland: Bundesland? get() = if (country == "DE") Bundesland.entries.firstOrNull { it.name == subdivision } else null
    /** German states keep their usual abbreviation (BY, NRW); elsewhere the ISO code says which country. */
    val short: String get() = bundesland?.short ?: code
    fun title(locale: Locale): String = if (subdivision == null) Locale("", country).getDisplayCountry(locale)
        else if (country == "DE") bundesland?.title ?: code
        else if (country == "FR" && subdivision in listOf("ZA", "ZB", "ZC")) "Zone ${subdivision.last()}"
        else if (country == "NL") mapOf("N" to "Noord", "M" to "Midden", "Z" to "Zuid")[subdivision] ?: code
        else Holidays.subdivisionName(this) ?: code
    companion object {
        fun parse(value: String?): Region? {
            if (value == null) return null
            val normalized = if (Bundesland.entries.any { it.name == value }) "DE-$value" else value
            val parts = normalized.split('-', limit = 2)
            if (parts.first() !in Holidays.countries) return null
            val region = runCatching { Region(parts[0], parts.getOrNull(1)) }.getOrNull() ?: return null
            return region.takeIf { it.country != "DE" || it.subdivision == null || it.bundesland != null }
        }
    }
}

sealed interface HolidayEntry {
    fun name(res: Resources, locale: Locale): String
    fun noteIn(region: Region): Int?
    fun appliesIn(region: Region): Boolean
}

data class ForeignHoliday(val localName: String, val enName: String, val deName: String?, val scope: String) : HolidayEntry {
    override fun name(res: Resources, locale: Locale): String = when (locale.language) {
        "en" -> enName
        "de" -> deName ?: localName
        else -> localName
    }
    override fun noteIn(region: Region): Int? = null
    override fun appliesIn(region: Region): Boolean = true
}

object Holidays {
    /** Easter Sunday (Gregorian), by the anonymous Gregorian algorithm (Meeus/Jones/Butcher). */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }

    val countries = listOf("DE", "FR", "ES", "PT", "DK", "SE", "NO", "FI", "IS", "AT", "CH", "IT", "NL", "BE", "HR")
    private var foreign: Map<String, Map<LocalDate, ForeignHoliday>> = emptyMap()
    private var subdivisionNames: Map<String, String> = emptyMap()

    fun install(context: Context) {
        install(context.assets.open("dates/public_holidays.tsv").bufferedReader().use { it.readText() },
            context.assets.open("dates/holiday_subdivisions.tsv").bufferedReader().use { it.readText() })
    }

    /** Public for JVM tests; app startup installs the bundled asset before any Dates screen opens. */
    fun install(tsv: String, subdivisions: String) {
        foreign = tsv.lineSequence().drop(1).filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            require(f.size == 6) { "Bad public holiday row: $line" }
            f[0] to (LocalDate.parse(f[1]) to ForeignHoliday(f[2], f[3], f[5].ifBlank { null }, f[4]))
        }.groupBy({ it.first }, { it.second }).mapValues { (_, rows) -> rows.toMap() }
        subdivisionNames = subdivisions.lineSequence().drop(1).filter { it.isNotBlank() }.associate { line ->
            val f = line.split('\t'); require(f.size == 2); f[0] to f[1]
        }
    }

    fun subdivisionName(region: Region): String? = subdivisionNames[region.code]
    fun isKnownSubdivision(region: Region): Boolean = region.code in subdivisionNames
    fun subdivisions(country: String): List<Region> = if (country == "DE") Bundesland.entries.map { it.region }
        else subdivisionNames.keys.filter { it.startsWith("$country-") }.mapNotNull(Region::parse)

    /** German rules stay in Kotlin; foreign rows come from the pinned offline asset. */
    fun of(year: Int, place: HolidayPlace): Map<LocalDate, HolidayEntry> {
        val region = place.region
        return when (region.country) {
            "DE" -> Holiday.entries.filter { h -> region.bundesland?.let(h::appliesIn) ?: (h.states == null) }.associateBy { it.on(year) }
            else -> foreign[region.code].orEmpty().filterKeys { it.year == year }.ifEmpty { foreign[region.country].orEmpty().filterKeys { it.year == year } }
        }
    }

    /** Without a selection, the existing German nationwide calendar is used. */
    fun next(from: LocalDate, place: HolidayPlace?): Pair<LocalDate, HolidayEntry>? =
        (from.year..from.year + 1).flatMap { y ->
            if (place == null) Holiday.entries.filter { it.states == null }.map { it.on(y) to it as HolidayEntry }
            else of(y, place).toList()
        }.filter { it.first >= from }.minByOrNull { it.first }

    fun between(from: LocalDate, to: LocalDate, place: HolidayPlace?): List<Pair<LocalDate, HolidayEntry>> {
        if (place == null) return emptyList()
        val (lo, hi) = if (from <= to) from to to else to to from
        return (lo.year..hi.year).flatMap { of(it, place).toList() }.filter { (d, _) -> d in lo..hi }.sortedBy { it.first }
    }

    /** German local notes remain visible, but do not count as statewide days off. */
    fun listedBetween(from: LocalDate, to: LocalDate, place: HolidayPlace?): List<Pair<LocalDate, HolidayEntry>> {
        if (place == null) return emptyList()
        val region = place.region
        if (region.country != "DE") return between(from, to, place)
        val (lo, hi) = if (from <= to) from to to else to to from
        return (lo.year..hi.year).flatMap { year ->
            Holiday.entries.filter { h -> region.bundesland?.let(h::listedIn) ?: (h.states == null) }.map { it.on(year) to it }
        }.filter { (day, _) -> day in lo..hi }.sortedBy { it.first }
    }
}
