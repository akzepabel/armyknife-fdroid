package de.akzepabel.armyknife.home

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** Lower numbers are better. Shared by home names and Look up entries. */
internal object SearchMatch {
    const val MISS = 5

    /** A label ready to rank: folded and split once, since the Unicode names are ranked by the ten thousand. */
    class Text(label: String) {
        val plain = collapse(label.lowercase(Locale.ROOT).trim())
        val plainTokens: List<String>
        val folded: String
        val tokens: List<String>
        val stems: List<String>
        val accentFolded: String
        val accentTokens: List<String>

        init {
            val ascii = label.all { it.code < 0x80 }
            plainTokens = split(words(plain))
            // plain ASCII has no umlauts or accents to fold: all three foldings are the same words
            folded = if (ascii) plainTokens.joinToString(" ") else normalize(label)
            tokens = if (ascii) plainTokens else split(folded)
            stems = tokens.map(::stem)
            accentFolded = if (ascii) folded else words(Normalizer.normalize(label.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(MARKS, "").replace("ß", "ss"))
            accentTokens = if (ascii) tokens else accentFolded.split(' ')
        }
    }

    fun text(label: String) = Text(label)

    fun rank(label: String, query: String) = rank(Text(label), Text(query))

    fun rank(label: Text, query: Text, allowFuzzy: Boolean = true): Int {
        if (query.folded.isEmpty()) return MISS
        if (label.plain == query.plain) return 0
        if (query.plain.isNotEmpty() && label.plainTokens.any { it.startsWith(query.plain) }) return 1
        if (label.folded == query.folded || label.tokens.any { it.startsWith(query.folded) } ||
            label.accentTokens.any { it.startsWith(query.accentFolded) } ||
            (query.stems.isNotEmpty() && query.stems.all { q -> q in label.stems })) return 2
        // Substrings only from three letters on, so "a" doesn't match every label containing an a.
        if (query.tokens.all { it.length >= 3 } &&
            (label.folded.contains(query.folded) || query.tokens.all { q -> label.tokens.any { it.contains(q) } })) return 3
        if (!allowFuzzy) return MISS
        return if (fuzzy(label, query)) 4 else MISS
    }

    /** Whole-token edit distance, after the caller has checked the cheaper ranks. */
    fun fuzzy(label: Text, query: Text): Boolean {
        if (query.tokens.any { it.length < 4 }) return false
        // Length and edge characters are checked before edit distance.
        return query.tokens.all { q ->
                val allowance = if (q.length >= 8) 2 else 1
                label.tokens.any { t -> abs(t.length - q.length) <= allowance &&
                    (allowance > 1 || q.first() == t.first() || q.last() == t.last()) &&
                    (if (allowance == 1) distanceOne(q, t) else distanceAtMost(q, t, allowance)) }
            }
    }

    private val MARKS = Regex("\\p{M}+")

    private fun split(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split(' ')

    private fun collapse(s: String): String = if ("  " in s) s.replace(SPACES, " ") else s
    private val SPACES = Regex(" +")

    /** Letters and digits only, words apart by single spaces: by hand, as a regex costs too much here. */
    private fun words(s: String): String {
        val out = StringBuilder(s.length)
        var gap = false
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            val keep = Character.isLetter(cp) || when (Character.getType(cp)) {
                Character.DECIMAL_DIGIT_NUMBER.toInt(), Character.LETTER_NUMBER.toInt(), Character.OTHER_NUMBER.toInt() -> true
                else -> false
            }
            if (keep) {
                if (gap && out.isNotEmpty()) out.append(' ')
                out.appendCodePoint(cp)
                gap = false
            } else gap = true
        }
        return out.toString()
    }

    private fun normalize(s: String): String {
        val umlauts = s.lowercase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe")
            .replace("ü", "ue").replace("ß", "ss")
        return words(Normalizer.normalize(umlauts, Normalizer.Form.NFD).replace(MARKS, ""))
    }

    /** Conservative noun endings only, with enough stem left to avoid short-word collisions. */
    private fun stem(s: String): String {
        if (s.length < 5) return s
        for (ending in listOf("ungen", "ung", "ern", "en", "er", "es", "s", "n", "e")) {
            if (s.endsWith(ending) && s.length - ending.length >= 4) return s.dropLast(ending.length)
        }
        return s
    }

    private fun distanceAtMost(a: String, b: String, limit: Int): Boolean {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in a.indices) {
            current[0] = i + 1
            var best = current[0]
            for (j in b.indices) {
                current[j + 1] = minOf(previous[j + 1] + 1, current[j] + 1,
                    previous[j] + if (a[i] == b[j]) 0 else 1)
                best = minOf(best, current[j + 1])
            }
            if (best > limit) return false
            val swap = previous; previous = current; current = swap
        }
        return previous[b.length] <= limit
    }

    private fun distanceOne(a: String, b: String): Boolean {
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++edits > 1) return false
            when {
                a.length > b.length -> i++
                b.length > a.length -> j++
                else -> { i++; j++ }
            }
        }
        return edits + a.length - i + b.length - j <= 1
    }
}
