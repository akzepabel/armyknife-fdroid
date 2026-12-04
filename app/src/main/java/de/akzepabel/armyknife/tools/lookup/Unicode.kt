package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.home.SearchMatch
import java.util.Locale

/**
 * One Unicode character: its official name (English only; Unicode has no other), its general
 * category ("Sc": currency symbol), an abbreviation for the invisible ones (LF, NBSP, ZWJ), other
 * names, its HTML entity, CLDR's short names and keywords in English and German where it has
 * them (emoji, arrows, currency, maths …), and German Wikipedia's name from its "Unicodeblock …" pages.
 */
data class UniChar(
    val cp: Int,
    val name: String,
    val category: String,
    val abbr: String = "",
    val aliases: String = "",
    val entity: String = "",
    val enName: String = "",
    val enWords: String = "",
    val deName: String = "",
    val deWords: String = "",
    val deWiki: String = "",
) {
    val text: String get() = String(Character.toChars(cp))

    /** The everyday name: in German Wikipedia's where it has one ("Eurozeichen"), else CLDR's ("Euro"); else null. */
    fun shortName(german: Boolean): String? = (if (german) deWiki.ifEmpty { deName } else enName).ifEmpty { null }

    /** "U+20AC" */
    val code: String get() = Uni.code(cp)

    /** Combining marks, shown on a dotted circle. */
    val combining: Boolean get() = category in setOf("Mn", "Mc", "Me")

    /** Controls, spaces and format characters: nothing to see, so their abbreviation is shown. */
    val invisible: Boolean get() = category in setOf("Cc", "Cf", "Zs", "Zl", "Zp")
}

data class UniBlock(val first: Int, val last: Int, val name: String) {
    operator fun contains(cp: Int) = cp in first..last
}

class UnicodeIndex(private val named: List<UniChar>, private val runs: List<Run>, val blocks: List<UniBlock>) {
    /** Code points first..last named prefix + their hex (CJK UNIFIED IDEOGRAPH-4E00), or Hangul syllables. */
    data class Run(val first: Int, val last: Int, val prefix: String, val category: String)

    private val cps = IntArray(named.size) { named[it].cp }
    private val byEntity = named.filter { it.entity.isNotEmpty() }.associate { it.entity to it.cp }

    // what a search looks through: every name, folded, words apart (" right pointing arrow ")
    private val haystacks: Array<String> by lazy {
        Array(named.size) { i ->
            val c = named[i]
            " " + words(listOf(c.name, c.abbr, c.aliases, c.enName, c.enWords, c.deName, c.deWords, c.deWiki).filter { it.isNotEmpty() }.joinToString(" ")) + " "
        }
    }
    private val searchable: Array<SearchMatch.Text> by lazy { Array(named.size) { SearchMatch.text(haystacks[it]) } }

    // the names a hit counts as exact by
    private fun exactNames(c: UniChar) = listOf(c.name, c.enName, c.deName, c.deWiki, c.abbr).filter { it.isNotEmpty() }.map { words(it) }

    /** Gets the names ready to search, which takes a moment. */
    fun warm() {
        haystacks
        searchable
    }

    val size: Int get() = named.size + runs.sumOf { it.last - it.first + 1 }

    /** The character at [cp], or null where nothing is assigned (or it's a surrogate or for private use). */
    operator fun get(cp: Int): UniChar? {
        val i = cps.binarySearch(cp)
        if (i >= 0) return named[i]
        val run = runs.firstOrNull { cp in it.first..it.last } ?: return null
        val name = if (run.prefix == HANGUL) HANGUL + hangul(cp) else run.prefix + "%04X".format(cp)
        return UniChar(cp, name, run.category)
    }

    /** [get], or for what has no name what it is: a surrogate, for private use, or not assigned. */
    fun describe(cp: Int): UniChar = get(cp) ?: UniChar(
        cp, "",
        when (cp) {
            in 0xD800..0xDFFF -> "Cs"
            in 0xE000..0xF8FF, in 0xF0000..0xFFFFD, in 0x100000..0x10FFFD -> "Co"
            else -> "Cn"
        },
    )

    /** The character a query names exactly ("euro", "Pfeil nach rechts"), for the look up's start. */
    fun exact(query: String): UniChar? {
        val w = words(query)
        if (w.length < 4) return null
        return byName(query, 1).firstOrNull()?.takeIf { c -> exactNames(c).any { it == w } }
    }

    fun block(cp: Int): UniBlock? = blocks.firstOrNull { cp in it }

    /** The block's characters, in order. */
    fun inBlock(b: UniBlock): List<Int> = buildList {
        var i = cps.binarySearch(b.first).let { if (it < 0) -it - 1 else it }
        while (i < cps.size && cps[i] <= b.last) add(cps[i++])
        runs.filter { it.first <= b.last && it.last >= b.first }.forEach { r -> (maxOf(r.first, b.first)..minOf(r.last, b.last)).forEach(::add) }
        sort()
    }

    /**
     * What a query asks for: a code point ("U+20AC", "20ac", "&#8364;", "&euro;", "€"), the
     * characters of a pasted text ("€", "→←", "😀"), or characters by name in English or German
     * ("euro", "arrow right", "Pfeil"); the best hits first.
     */
    fun search(query: String, limit: Int = 200): List<UniChar> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        Uni.notation(q, byEntity)?.let { cp -> return listOf(describe(cp)) + byName(q, limit).filter { it.cp != cp } }
        val pasted = Uni.codePoints(q).distinct().map { describe(it) }
        if (Uni.looksPasted(q)) return pasted.take(limit)
        val found = byName(q, limit)
        // a word with letters no name has ("Привет"): its letters
        return found.ifEmpty { if (q.any { it.code > 0x7F }) pasted.take(limit) else emptyList() }
    }

    private fun byName(q: String, limit: Int): List<UniChar> {
        val ws = words(q).split(' ').filter { it.isNotEmpty() }
        if (ws.isEmpty() || ws.all { it.length < 2 }) return emptyList()
        val whole = ws.joinToString(" ")
        val hits = ArrayList<Pair<Int, UniChar>>()
        val query = SearchMatch.text(q)
        val prepared = searchable
        fun collect(fuzzy: Boolean) {
            for (i in named.indices) {
                val match = if (fuzzy) {
                    if (SearchMatch.fuzzy(prepared[i], query)) 4 else SearchMatch.MISS
                } else SearchMatch.rank(prepared[i], query, allowFuzzy = false)
                if (match == SearchMatch.MISS) continue
                val c = named[i]
                val exact = haystacks[i].contains(" $whole ") && exactNames(c).any { it == whole }
                val rank = (if (exact) 0 else match + 1) * 2 + if (c.enName.isNotEmpty()) 0 else 1
                hits += rank to c
            }
        }
        collect(false)
        if (hits.isEmpty()) collect(true)
        return hits.sortedWith(compareBy({ it.first }, { it.second.cp })).take(limit).map { it.second }
    }

    companion object {
        private const val HANGUL = "HANGUL SYLLABLE "

        /**
         * [s] in small letters without accents, words apart by single spaces ("right-pointing" → "right pointing").
         * Done for every name at the start, so by hand: most names are plain ASCII and skip the normalizer.
         */
        private fun words(s: String): String {
            val f = if (s.all { it.code < 0x80 }) s else fold(s)
            val out = StringBuilder(f.length)
            var gap = false
            for (ch in f) {
                if (ch.isLetterOrDigit()) {
                    if (gap && out.isNotEmpty()) out.append(' ')
                    out.append(ch.lowercaseChar())
                    gap = false
                } else {
                    gap = true
                }
            }
            return out.toString()
        }

        // Hangul syllables are named by their jamo (Unicode 3.12): 가 GA, 각 GAG …
        private val L = "G GG N D DD R M B BB S SS - J JJ C K T P H".split(' ').map { if (it == "-") "" else it }
        private val V = "A AE YA YAE EO E YEO YE O WA WAE OE YO U WEO WE WI YU EU YI I".split(' ')
        private val T = listOf("") + "G GG GS N NJ NH D L LG LM LB LS LT LP LH M B BS S SS NG J C K T P H".split(' ')

        fun hangul(cp: Int): String {
            val s = cp - 0xAC00
            return L[s / (21 * 28)] + V[s % (21 * 28) / 28] + T[s % 28]
        }

        fun parse(lines: Sequence<String>, blockLines: Sequence<String>): UnicodeIndex {
            val named = ArrayList<UniChar>(36_000)
            val runs = ArrayList<Run>()
            lines.filter { it.isNotEmpty() }.forEach { line ->
                val f = line.split('\t')
                if (".." in f[0]) {
                    val (a, b) = f[0].split("..").map { it.toInt(16) }
                    runs += Run(a, b, f[1], f[2])
                } else {
                    val g = f + List(11 - f.size) { "" }
                    named += UniChar(g[0].toInt(16), g[1], g[2], g[3], g[4], g[5], g[6], g[7], g[8], g[9], g[10])
                }
            }
            val blocks = blockLines.filter { it.isNotEmpty() }.map { it.split('\t') }.map { (a, b, n) -> UniBlock(a.toInt(16), b.toInt(16), n) }.toList()
            return UnicodeIndex(named, runs, blocks)
        }

        @Volatile private var cached: UnicodeIndex? = null

        /** Read once (a few hundred milliseconds), so better off the main thread the first time. */
        fun get(context: Context): UnicodeIndex = cached ?: synchronized(this) {
            cached ?: parse(
                context.assets.open("lookup/unicode.tsv").bufferedReader().readLines().asSequence(),
                context.assets.open("lookup/unicode_blocks.tsv").bufferedReader().readLines().asSequence(),
            ).also { cached = it }
        }

        val loaded: Boolean get() = cached != null
    }
}

private val NOTATION_PREFIXED_HEX = Regex("""^(?:[Uu]\+|0[xX]|\\[uU]|&#[xX])([0-9A-Fa-f]{1,8});?$""")
private val NOTATION_DECIMAL = Regex("""^&#(\d{1,7});?$""")
private val NOTATION_ENTITY = Regex("""^&[A-Za-z][A-Za-z0-9]*;?$""")
private val NOTATION_BARE_HEX = Regex("""^[0-9A-Fa-f]{4,6}$""")

/** Writing a code point down the ways programs and pages do. */
object Uni {
    fun code(cp: Int) = "U+%04X".format(cp)

    fun codePoints(s: String): List<Int> = s.codePoints().toArray().toList()

    /** "E2 82 AC" */
    fun utf8(cp: Int) = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    /** "20AC", "D83D DE00" */
    fun utf16(cp: Int) = Character.toChars(cp).joinToString(" ") { "%04X".format(it.code) }

    /** As a Java, Kotlin, JavaScript or JSON string has it: "€", "😀". */
    fun escape(cp: Int) = Character.toChars(cp).joinToString("") { "\\u%04X".format(it.code) }

    /** "&#8364;" */
    fun htmlNumber(cp: Int) = "&#$cp;"

    /**
     * A code point written as one: "U+20AC", "u+1f600", "0x20AC", "€", "\U0001F600", "&#8364;",
     * "&#x20AC;", an entity ("&euro;"), or bare hex ("20AC", "1F600") with a digit in it, so words
     * like "face" stay words.
     */
    fun notation(q: String, entities: Map<String, Int> = emptyMap()): Int? {
        val s = q.trim()
        NOTATION_PREFIXED_HEX.find(s)?.let { return valid(it.groupValues[1].toLong(16)) }
        NOTATION_DECIMAL.find(s)?.let { return valid(it.groupValues[1].toLong()) }
        NOTATION_ENTITY.find(s)?.let { m ->
            val key = m.value.removeSuffix(";") + ";"
            // &Auml; and &auml; are different letters: the exact spelling, else any case ("&EURO;")
            return entities[key] ?: entities.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
        }
        if (NOTATION_BARE_HEX.matches(s) && s.any(Char::isDigit)) return valid(s.toLong(16))
        return null
    }

    private fun valid(n: Long) = n.takeIf { it in 0..0x10FFFF }?.toInt()

    /**
     * Whether [q] is characters to take apart rather than a name to look for: one character
     * ("a", "ß", "€"), two that aren't plain letters ("äö"), or anything with signs, emoji or punctuation in it.
     */
    fun looksPasted(q: String): Boolean {
        val cps = codePoints(q.trim())
        if (cps.size == 1 || (cps.size == 2 && cps.any { it > 0x7F })) return true
        return cps.any { !Character.isLetterOrDigit(it) && !Character.isSpaceChar(it) && it != '-'.code && it != '\''.code }
    }
}
