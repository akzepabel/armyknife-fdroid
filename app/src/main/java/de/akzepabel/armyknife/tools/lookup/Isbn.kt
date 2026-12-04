package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** A registration group from the International ISBN Agency's range file (data/lookup/build_isbn.py). */
data class IsbnGroup(val prefix: String, val agency: String, val rules: List<IsbnRule>)

/** Seven digits after the prefix from [first] to [last] mean a publisher's part of [length] digits; 0 isn't given out. */
data class IsbnRule(val first: String, val last: String, val length: Int)

/** An ISBN taken apart. [group] is null when the file doesn't know it; then [group] to [title] aren't split. */
data class IsbnReading(
    val isbn13: String,
    val ok: Boolean,
    val typedCheck: Char,
    val computedCheck: Char,
    val fromTen: Boolean,
    val group: IsbnGroup?,
    val publisher: String?,
    val title: String?,
    val publisherName: IsbnPublisher? = null,
) {
    /** "978-3-16-148410-0"; unsplit if the file doesn't know its parts. */
    val hyphenated: String
        get() = if (group != null && publisher != null) listOf(isbn13.take(3), group.prefix.drop(3), publisher, title, isbn13.last()).joinToString("-") else isbn13

    /** Only 978 has one. */
    val isbn10: String?
        get() {
            if (!isbn13.startsWith("978")) return null
            val check = Isbns.tenCheck(isbn13.substring(3, 12))
            return if (group != null && publisher != null) listOf(group.prefix.drop(3), publisher, title, check).joinToString("-") else isbn13.substring(3, 12) + check
        }

    /** The library to look it up in, in the browser. */
    val library: IsbnLibrary get() = IsbnLibrary.of(isbn13)

    val libraryUrl: String get() = library.url(isbn13)
}

/** A catalogue that finds a book from its ISBN: [search] with the number in place of "{}". */
class IsbnLibrary private constructor(val name: String, private val search: String, private val prefixes: List<String>) {
    fun url(isbn13: String) = search.replace("{}", isbn13)

    companion object {
        private val WORLDCAT = IsbnLibrary("WorldCat", "https://search.worldcat.org/search?q=bn:{}", emptyList())

        /** The national library of a group's country or language, where its search takes a link; these were opened and tried. */
        private val NATIONAL = listOf(
            IsbnLibrary("Deutsche Nationalbibliothek", "https://portal.dnb.de/opac.htm?method=simpleSearch&query={}", listOf("9783")),
            IsbnLibrary("Library of Congress", "https://search.catalog.loc.gov/search?option=keyword&query={}", listOf("9780", "9781", "9798")),
            IsbnLibrary("Bibliothèque nationale de France", "https://catalogue.bnf.fr/rechercher.do?motRecherche={}&critereRecherche=0&depart=0&facetteModifiee=ok", listOf("9782", "97910")),
            IsbnLibrary("Biblioteca Nacional de España", "https://catalogo.bne.es/discovery/search?query=any,contains,{}&vid=34BNE_INST:CATALOGO", listOf("97884")),
            IsbnLibrary("OPAC SBN", "https://opac.sbn.it/risultati-ricerca-avanzata?monocampo={}", listOf("97888", "97912")),
            IsbnLibrary("Libris", "https://libris.kb.se/hitlist?d=libris&q={}", listOf("97891")),
            IsbnLibrary("Kansalliskirjasto", "https://kansalliskirjasto.finna.fi/Search/Results?lookfor={}&type=AllFields", listOf("978951", "978952")),
            IsbnLibrary("bibliotek.dk", "https://bibliotek.dk/find?q.all={}", listOf("97887")),
            IsbnLibrary("Biblioteka Narodowa", "https://katalogi.bn.org.pl/discovery/search?query=any,contains,{}&vid=48OMNIS_NLOP:48OMNIS_NLOP", listOf("97883")),
        )

        fun of(isbn13: String) = NATIONAL.firstOrNull { l -> l.prefixes.any(isbn13::startsWith) } ?: WORLDCAT
    }
}

/** A publisher's name for its prefix, from Wikidata or the German National Library (data/lookup/build_isbn_publishers.py). */
data class IsbnPublisher(val nameDe: String, val nameEn: String) {
    fun name(german: Boolean) = if (german || nameEn.isEmpty()) nameDe else nameEn
}

/**
 * The start of an ISBN, taken as far as it goes. [lead] is 978 or 979, empty when typed as an ISBN-10. [group] is null until
 * its prefix is whole. [publisher] is null until its part is whole; then [rest] is the title's digits so far, else whatever
 * follows the group, with [publisherOpen] saying a publisher's part can still come of it.
 */
data class IsbnPartial(
    val digits: String,
    val lead: String,
    val group: IsbnGroup?,
    val publisher: String?,
    val rest: String,
    val publisherOpen: Boolean,
    val publisherName: IsbnPublisher?,
) {
    /** "978-3-16-148", as far as it goes. */
    val hyphenated: String
        get() = listOf(lead, group?.prefix?.drop(3).orEmpty(), publisher.orEmpty(), rest).filter { it.isNotEmpty() }.joinToString("-")
}

/** A prefix found by name: a [publisherName] with its part, or only a [group]. [prefix] is its digits. */
data class IsbnHit(val prefix: String, val group: IsbnGroup?, val publisher: String?, val publisherName: IsbnPublisher?) {
    /** "978-3-87707". */
    val hyphenated: String
        get() = listOfNotNull(prefix.take(3), group?.prefix?.drop(3), publisher).joinToString("-")
}

/** What the ISBN field holds: an ISBN, its start, a number that can't be one, a name, or something it can't read yet. */
sealed interface IsbnQuery {
    data class Read(val reading: IsbnReading) : IsbnQuery
    data class Partial(val partial: IsbnPartial) : IsbnQuery
    data object NotBook : IsbnQuery
    data class Named(val hits: List<IsbnHit>, val total: Int) : IsbnQuery
    data class Typing(val digits: String) : IsbnQuery
}

object Isbns {
    fun normal(text: String): String = text.uppercase().filter { it.isDigit() || it == 'X' }

    fun thirteenCheck(first12: String): Char {
        val sum = first12.mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
        return ((10 - sum % 10) % 10).digitToChar()
    }

    fun tenCheck(first9: String): Char {
        val sum = first9.mapIndexed { i, c -> c.digitToInt() * (10 - i) }.sum()
        val c = (11 - sum % 11) % 11
        return if (c == 10) 'X' else c.digitToChar()
    }

    /** The X of an ISBN-10 is the one letter that isn't a name. */
    fun isName(text: String) = text.any { it.isLetter() && it != 'x' && it != 'X' }

    fun read(text: String, index: IsbnIndex, locale: Locale = Locale.ENGLISH): IsbnQuery {
        if (isName(text)) return index.search(text, locale)
        val n = normal(text)
        val lead = n.startsWith("978") || n.startsWith("979")
        return when {
            n.length == 13 && 'X' !in n && (n.startsWith("978") || n.startsWith("979")) -> {
                val computed = thirteenCheck(n.take(12))
                IsbnQuery.Read(index.split(n, n.last() == computed, n.last(), computed, fromTen = false))
            }
            n.length == 13 -> IsbnQuery.NotBook
            // 978… can be an ISBN-10 too, from Nigeria; only its check digit tells it from an ISBN-13 being typed
            n.length == 10 && lead && 'X' !in n && n.last() != tenCheck(n.take(9)) -> IsbnQuery.Partial(index.partial(n))
            n.length == 10 && 'X' !in n.dropLast(1) -> {
                val computed = tenCheck(n.take(9))
                val body = "978" + n.take(9)
                IsbnQuery.Read(index.split(body + thirteenCheck(body), n.last() == computed, n.last(), computed, fromTen = true))
            }
            n.length in 11..12 && !lead -> IsbnQuery.NotBook
            n.length < 13 && n.length >= 3 && 'X' !in n -> IsbnQuery.Partial(index.partial(n))
            n.length in 1..2 && 'X' !in n && n != "9" && n != "97" -> IsbnQuery.Partial(index.partial(n))
            else -> IsbnQuery.Typing(n)
        }
    }

    private val languages by lazy { Locale.getISOLanguages().asList().asReversed().associateBy { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) } }
    private val regions by lazy { Locale.getISOCountries().asList().asReversed().associateBy { Locale.Builder().setRegion(it).build().getDisplayCountry(Locale.ENGLISH) } }
    private val groupNames = ConcurrentHashMap<Pair<String, Locale>, String>()

    /** The agency's English name for a group in the app's language: "German language" → Deutsch, "France" → Frankreich. */
    fun groupName(agency: String, locale: Locale): String = groupNames.getOrPut(agency to locale) {
        val code = agency.removeSuffix(" language").takeIf { it != agency }?.let { languages[it] }
        val region = regions[agency]
        when {
            code != null -> Locale.forLanguageTag(code).getDisplayLanguage(locale)
            region != null -> Locale.Builder().setRegion(region).build().getDisplayCountry(locale)
            else -> agency
        }
    }
}

class IsbnIndex(groups: List<IsbnGroup>, private val publishers: Map<String, IsbnPublisher> = emptyMap()) {
    val publisherPrefixes: Set<String> get() = publishers.keys

    private val byPrefix = groups.associateBy { it.prefix }

    /** How far the typed digits go: the group, then the publisher's part once they're enough to know its length. */
    fun partial(digits: String): IsbnPartial {
        val typedLead = digits.startsWith("978") || digits.startsWith("979")
        val body = if (typedLead) digits else "978$digits"
        val group = (minOf(9, body.length) downTo 4).firstNotNullOfOrNull { byPrefix[body.take(it)] }
        val after = if (group != null) body.drop(group.prefix.length) else body.drop(3)
        val length = group?.let { g -> (1..minOf(7, after.length)).firstOrNull { covered(g, after.take(it), it) } }
        val publisher = length?.let { after.take(it) }
        return IsbnPartial(
            digits,
            if (typedLead) body.take(3) else "",
            group,
            publisher,
            if (length != null) after.drop(length) else after,
            group != null && length == null && group.rules.any { it.length > 0 && it.first <= after.padEnd(7, '9') && it.last >= after.padEnd(7, '0') },
            if (group != null && publisher != null) publishers[group.prefix + publisher] else null,
        )
    }

    /** Whether every number starting with [head] falls under a rule giving a publisher's part of [length]. */
    private fun covered(group: IsbnGroup, head: String, length: Int) =
        group.rules.any { it.length == length && head.padEnd(7, '0') >= it.first && head.padEnd(7, '9') <= it.last }

    /** A publisher ready to search: its names without case or accents, in the order the rows are shown. */
    private class Row(val prefix: String, val publisher: IsbnPublisher, val shown: String, val other: String)

    private class Searchable(val locale: Locale, val groups: List<Pair<IsbnGroup, String>>, val rows: Array<Row>)

    @Volatile private var searchable: Searchable? = null

    /** Folds and sorts every name once, so that a search only compares. Slow: call it off the main thread. */
    private fun searchable(locale: Locale): Searchable = searchable?.takeIf { it.locale == locale } ?: run {
        val german = locale.language == "de"
        val rows = publishers.entries.map { (prefix, p) -> p.name(german).lowercase(locale) to (prefix to p) }
            .sortedWith(compareBy({ it.first }, { it.second.first }))
            .map { (_, entry) ->
                val (prefix, p) = entry
                val shown = p.name(german)
                val other = if (german) p.nameEn else p.nameDe
                Row(prefix, p, letters(shown), if (other.isEmpty() || other == shown) "" else letters(other))
            }.toTypedArray()
        val groups = byPrefix.values.sortedBy { it.prefix }.map { it to letters(Isbns.groupName(it.agency, locale)) + "\n" + letters(it.agency) }
        Searchable(locale, groups, rows).also { searchable = it }
    }

    /** Readies [search] for [locale]. */
    fun prepare(locale: Locale) { searchable(locale) }

    /** Groups whose name fits, then publishers: those whose shown name starts with [text] first, then by that name. */
    fun search(text: String, locale: Locale, limit: Int = 200): IsbnQuery.Named {
        val f = letters(text)
        if (f.isEmpty()) return IsbnQuery.Named(emptyList(), 0)
        val s = searchable(locale)
        val groups = s.groups.filter { it.second.contains(f) }.map { IsbnHit(it.first.prefix, it.first, null, null) }
        val first = ArrayList<Row>()
        val then = ArrayList<Row>()
        for (row in s.rows) {
            if (row.shown.startsWith(f)) first += row
            else if (row.shown.contains(f) || row.other.contains(f)) then += row
        }
        val hits = (first.asSequence() + then.asSequence()).take((limit - groups.size).coerceAtLeast(0)).map { row ->
            val p = partial(row.prefix)
            IsbnHit(row.prefix, p.group, p.publisher, row.publisher)
        }.toList()
        return IsbnQuery.Named(groups + hits, groups.size + first.size + then.size)
    }

    /** The group is the longest prefix the file has; the publisher's length comes from its rule. */
    fun split(isbn13: String, ok: Boolean, typed: Char, computed: Char, fromTen: Boolean): IsbnReading {
        val group = (9 downTo 4).firstNotNullOfOrNull { byPrefix[isbn13.take(it)] }
        var publisher: String? = null
        var title: String? = null
        if (group != null) {
            val rest = isbn13.substring(group.prefix.length, 12)
            val seven = rest.padEnd(7, '0').take(7)
            val length = group.rules.firstOrNull { seven >= it.first && seven <= it.last }?.length ?: 0
            if (length in 1 until rest.length) {
                publisher = rest.take(length)
                title = rest.drop(length)
            }
        }
        val name = if (group != null && publisher != null) publishers[group.prefix + publisher] else null
        return IsbnReading(isbn13, ok, typed, computed, fromTen, group, publisher, title, name)
    }

    companion object {
        /** Case, accents, spaces and dots don't count: "ch beck" finds "C.H. Beck". */
        private fun letters(s: String) = fold(s).filter { it.isLetterOrDigit() }

        /** The file's prefixes, each sharing its first digits with the one before, then an empty line, then their names. */
        private fun parsePublishers(lines: List<String>): Map<String, IsbnPublisher> {
            val gap = lines.indexOf("")
            var previous = ""
            return (0 until gap).associate { i ->
                previous = previous.take(lines[i][0].digitToInt(16)) + lines[i].drop(1)
                val names = lines[gap + 1 + i].split('\t')
                previous to IsbnPublisher(names[0], names.getOrElse(1) { "" })
            }
        }

        fun parse(lines: Sequence<String>, publishers: Sequence<String> = emptySequence()) = IsbnIndex(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.map { c ->
                IsbnGroup(c[0], c[1], c[2].split(',').map { r ->
                    val (range, length) = r.split(':')
                    val (first, last) = range.split('-')
                    IsbnRule(first, last, length.toInt())
                })
            }.toList(),
            parsePublishers(publishers.toList()),
        )

        @Volatile private var cached: IsbnIndex? = null

        fun get(context: Context): IsbnIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/isbn_ranges.tsv").bufferedReader().useLines { ranges ->
                context.assets.open("lookup/isbn_publishers.txt").bufferedReader().useLines { parse(ranges, it) }
            }.also { cached = it }
        }
    }
}
