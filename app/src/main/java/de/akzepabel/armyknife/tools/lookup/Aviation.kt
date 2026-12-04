package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/**
 * An airline: its IATA codes (the two characters before a flight number: LH 400), ICAO codes
 * (three letters, for air traffic control), its English name and the German one where that differs,
 * its radio callsigns, countries, and in how many languages Wikipedia has it, which says how well
 * known it is. From Wikidata (CC0), see data/lookup.
 */
data class Airline(val iata: List<String>, val icao: List<String>, val name: String, val nameDe: String, val callsigns: List<String>, val iso: List<String>, val known: Int) {
    fun name(german: Boolean) = if (german && nameDe.isNotEmpty()) nameDe else name

    fun country(locale: Locale): String = iso.joinToString(", ") { Locale.Builder().setRegion(it).build().getDisplayCountry(locale).ifEmpty { it } }

    /** The code it is known by: IATA, else ICAO. */
    val key: String get() = iata.firstOrNull() ?: icao.first()
}

class AirlineIndex(val all: List<Airline>) {
    private val folded = all.map { fold(it.name) to fold(it.nameDe) }

    /** The airlines with [code] as their IATA or ICAO code, the best known first (codes are passed on, and shared). */
    fun find(code: String): List<Airline> {
        val c = code.trim().uppercase()
        if (c.length !in 2..3) return emptyList()
        return all.filter { c in it.iata || c in it.icao }.sortedByDescending { it.known }
    }

    /** By code, then by a name or a word in it that starts with the query. */
    fun search(query: String, limit: Int = 20): List<Airline> {
        val f = fold(query.trim())
        val exact = find(query)
        if (f.length < 3) return exact
        val named = all.indices.filter { i ->
            val (en, de) = folded[i]
            listOf(en, de).any { n -> n.startsWith(f) || n.split(' ', '-').any { it.startsWith(f) } }
        }.map { all[it] }.sortedByDescending { it.known }
        return (exact + named).distinct().take(limit)
    }

    companion object {
        fun parse(lines: Sequence<String>) = AirlineIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(7) { "" }
                fun list(s: String, sep: Char = ' ') = s.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
                Airline(list(f[0]), list(f[1]), f[2], f[3], list(f[4], ';'), list(f[5]), f[6].toIntOrNull() ?: 0)
            }.toList(),
        )

        @Volatile private var cached: AirlineIndex? = null

        fun get(context: Context): AirlineIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/airlines.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/** An aircraft type: its ICAO designator (A20N, in flight plans), IATA code (32N, in timetables; may be empty) and model. From English Wikipedia. */
data class AircraftType(val icao: String, val iata: String, val model: String)

class AircraftIndex(val all: List<AircraftType>) {
    /** The types with [code] as their ICAO or IATA designator. */
    fun find(code: String): List<AircraftType> {
        val c = code.trim().uppercase()
        if (c.length !in 2..4) return emptyList()
        return all.filter { it.icao == c || it.iata == c }
    }

    /** By code, then those whose code starts with the query, then by a part of the model ("neo", "737", "Dash"). */
    fun search(query: String, limit: Int = 20): List<AircraftType> {
        val q = query.trim().uppercase()
        if (q.isEmpty()) return emptyList()
        val f = fold(q)
        val starts = if (q.length >= 2) all.filter { it.icao.startsWith(q) || it.iata.startsWith(q) } else emptyList()
        val named = if (f.length >= 3) all.filter { t -> fold(t.model).contains(f) } else emptyList()
        return (find(q) + starts + named).distinct().take(limit)
    }

    companion object {
        fun parse(lines: Sequence<String>) = AircraftIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(3) { "" }
                AircraftType(f[0], f[1], f[2])
            }.toList(),
        )

        @Volatile private var cached: AircraftIndex? = null

        fun get(context: Context): AircraftIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/aircraft.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/**
 * An aircraft nationality mark (ICAO Annex 7): the letters before the hyphen of a registration (D-AIMA, HB-JNA, N12345),
 * the country or region it stands for ([iso] may be empty for a region without one), and the list's lines for it as
 * they stand, in English (D-EAAA to D-EZZZ (single-engine aircraft up to 2 t MTOW)). From English Wikipedia.
 */
data class NationalityMark(val iso: String, val country: String, val prefix: String, val lines: List<String>) {
    fun country(locale: Locale): String =
        if (iso.isEmpty()) country else Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { country }

    /** The lines whose ranges hold [registration], the narrowest first. */
    fun linesFor(registration: String): List<String> {
        val r = normalRegistration(registration)
        return lines.mapNotNull { l -> rangeSize(l, r)?.let { l to it } }.sortedBy { it.second }.map { it.first }
    }

    /** How many registrations its narrowest range that holds [registration] spans; infinite if none does. */
    fun fit(registration: String): Double {
        val r = normalRegistration(registration)
        return lines.mapNotNull { rangeSize(it, r) }.minOrNull() ?: Double.POSITIVE_INFINITY
    }

    companion object {
        private val RANGE = Regex("""\b([A-Z0-9]+-?[A-Z0-9-]*) to ([A-Z0-9]+-?[A-Z0-9-]*)\b""")
        private val WILD = Regex("""\b([A-Z0-9]+-[A-Z0-9]*?)(x+)\b""")

        /** Capitals, no spaces: "d-eabc " → "D-EABC". */
        fun normalRegistration(s: String) = s.trim().uppercase().replace(" ", "")

        /**
         * How many registrations the narrowest range in [line] that holds [r] spans, or null if none does. "D-AUAA to
         * D-AZZZ" holds those of its length whose every character lies between the two ends' (D-AUxx…D-AZxx); "HB-Axx"
         * those starting "HB-A" with as many characters after; ranges whose ends differ in length ("N1 to N99999") are
         * looser and count as large.
         */
        fun rangeSize(line: String, r: String): Double? {
            var best: Double? = null
            fun take(size: Double) { if (best == null || size < best!!) best = size }
            RANGE.findAll(line).forEach { m ->
                val (a, b) = m.destructured
                if (a.length == b.length && r.length == a.length) {
                    var size = 1.0
                    var inside = true
                    for (i in r.indices) {
                        val lo = minOf(a[i], b[i])
                        val hi = maxOf(a[i], b[i])
                        if (r[i] !in lo..hi) { inside = false; break }
                        size *= (hi - lo + 1)
                    }
                    if (inside) take(size)
                } else if (a.length != b.length) {
                    val common = a.commonPrefixWith(b)
                    // and the first character after the common start of the kind the ends have there (N1…: a digit)
                    val next = common.length
                    val sameKind = next < r.length && next < a.length && r[next].isDigit() == a[next].isDigit()
                    if (r.startsWith(common) && sameKind && r.length in minOf(a.length, b.length)..maxOf(a.length, b.length)) take(1e12)
                }
            }
            WILD.findAll(line).forEach { m ->
                val (head, xs) = m.destructured
                if (r.length == head.length + xs.length && r.startsWith(head)) take(Math.pow(36.0, xs.length.toDouble()))
            }
            return best
        }
    }
}

class MarkIndex(val all: List<NationalityMark>) {
    /**
     * The marks [registration] could carry: with a hyphen, those whose prefix is what stands before it (or, for a
     * prefix with its own hyphen like VP-A or F-O, what it starts with); without one, those it starts with, US style
     * (N12345). The longest prefix first, and of those the one whose range that holds it is narrowest (HB-JNA:
     * Switzerland's HB-Jxx before Liechtenstein's HB-AAA to HB-ZZZ).
     */
    fun find(registration: String): List<NationalityMark> {
        val r = NationalityMark.normalRegistration(registration)
        if (r.isEmpty() || !r.all { it.isLetterOrDigit() || it == '-' }) return emptyList()
        val head = r.substringBefore('-')
        val hits = all.filter { m ->
            if ('-' in r) m.prefix == head || ('-' in m.prefix && r.startsWith(m.prefix)) else r == m.prefix || (r.length > m.prefix.length && r.startsWith(m.prefix) && '-' !in m.prefix && m.linesFor(r).isNotEmpty())
        }
        return hits.sortedWith(compareByDescending<NationalityMark> { it.prefix.length }.thenBy { it.fit(r) })
    }

    /** By a country's name in [locale] or in English, or a word in it that starts with the query; four letters at least, so airport codes (FRA) stay theirs. */
    fun search(query: String, locale: Locale, limit: Int = 10): List<NationalityMark> {
        val f = fold(query.trim())
        if (f.length < 4) return emptyList()
        return all.filter { m -> listOf(fold(m.country(locale)), fold(m.country)).any { n -> n.startsWith(f) || n.split(' ', '-').any { it.startsWith(f) } } }.take(limit)
    }

    companion object {
        fun parse(lines: Sequence<String>) = MarkIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t')
                NationalityMark(f[0], f.getOrElse(1) { "" }, f.getOrElse(2) { "" }, f.drop(3).filter { it.isNotBlank() })
            }.toList(),
        )

        @Volatile private var cached: MarkIndex? = null

        fun get(context: Context): MarkIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/marks.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
