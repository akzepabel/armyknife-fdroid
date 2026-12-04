package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** One hazard identification number from the upper half of an orange plate (ADR 5.3.2.3.2), in English and German. */
data class HazardNumber(val code: String, val en: String, val de: String) {
    fun meaning(german: Boolean) = if (german) de else en

    /** The main hazard, the number's first digit: 2 gases … 9 other dangerous substances. */
    val group: Int get() = code.removePrefix("X").first().digitToInt()
}

/** What each part of a number says (ADR 5.3.2.3.1): the digits, a doubled digit, the trailing 0 and a leading X. */
sealed interface HazardPart {
    val text: String

    data class Digit(override val text: String, val digit: Int) : HazardPart
    data class Doubled(override val text: String, val digit: Int) : HazardPart
    data class Zero(override val text: String) : HazardPart
    data class Water(override val text: String) : HazardPart
}

class HazardIndex(val all: List<HazardNumber>) {
    private val byCode = all.associateBy { it.code }

    /** "x 423", "X423", " 33 ": the number as plates print it, or null. */
    fun find(query: String): HazardNumber? = byCode[normal(query)]

    /** Numbers that start like [query], or whose meaning has it in it. */
    fun search(query: String, german: Boolean): List<HazardNumber> {
        val q = normal(query)
        if (q.isEmpty()) return all
        if (q.removePrefix("X").all(Char::isDigit)) return all.filter { it.code.startsWith(q) || it.code.removePrefix("X").startsWith(q) }
        val f = fold(query.trim())
        return all.filter { fold(it.meaning(german)).contains(f) }
    }

    companion object {
        /** The combinations whose meaning is not the sum of their digits (ADR 5.3.2.3.1). */
        val SPECIAL = setOf("22", "323", "333", "362", "382", "423", "44", "446", "462", "482", "539", "606", "623", "642", "823", "842", "90", "99")

        fun normal(query: String) = query.uppercase().filter { it.isLetterOrDigit() }

        fun parse(lines: Sequence<String>) = HazardIndex(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.map { (code, en, de) -> HazardNumber(code, en, de) }.toList(),
        )

        @Volatile private var cached: HazardIndex? = null

        fun get(context: Context): HazardIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/hazard.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }

        /**
         * [code] taken apart: an X, then each digit's hazard (a repeated one as the hazard greater),
         * a 0 as "nothing more". [digits] are the ten digits' meanings, [doubled] says a hazard is
         * greater, [zero] and [water] explain those marks.
         */
        fun parts(code: String, digits: List<String>, doubled: String, zero: String, water: String): List<HazardPart> = buildList {
            if (code.startsWith("X")) add(HazardPart.Water(water))
            val n = code.removePrefix("X")
            n.forEachIndexed { i, c ->
                val d = c.digitToInt()
                when {
                    d == 0 -> add(HazardPart.Zero(zero))
                    i > 0 && n[i - 1] == c -> add(HazardPart.Doubled(doubled, d))
                    else -> add(HazardPart.Digit(digits[d], d))
                }
            }
        }
    }
}

/**
 * A UN number from the lower half of an orange plate: the substance or article, its class, and the hazard
 * numbers it is carried under (several when it depends on the mixture, e.g. 30 or 33; none for class 1,
 * whose plate shows nothing above, and for what isn't carried in tanks).
 */
data class UnEntry(val un: String, val cls: String, val hazards: List<String>, val de: String, val en: String) {
    fun name(german: Boolean) = if (german) de else en
}

class UnIndex(val all: List<UnEntry>) {
    private val byNumber = all.groupBy { it.un }

    /** The entries under a UN number ("1203", "UN 1203", "un1203"); a number can stand for several. */
    fun find(query: String): List<UnEntry> = number(query)?.let { byNumber[it] }.orEmpty()

    /** By number as typed so far, or by every word of the name ("diesel", "schwefel säure"). */
    fun search(query: String, german: Boolean, limit: Int = 60): List<UnEntry> {
        val digits = query.uppercase().removePrefix("UN").trim()
        if (digits.isNotEmpty() && digits.all(Char::isDigit)) return all.filter { it.un.startsWith(digits) }.take(limit)
        val words = fold(query).split(' ').filter { it.length > 1 }
        if (words.isEmpty()) return emptyList()
        // names that start with the first word ahead of those that only have it inside
        return all.filter { e -> fold(e.name(german)).let { n -> words.all { it in n } } }
            .sortedBy { if (fold(it.name(german)).startsWith(words.first())) 0 else 1 }
            .take(limit)
    }

    companion object {
        /** "1203", "UN 1203": the four digits, else null. */
        fun number(query: String): String? = Regex("""^\s*(?:UN\s*)?(\d{4})\s*$""", RegexOption.IGNORE_CASE).find(query)?.groupValues?.get(1)

        /** Both numbers of a plate as typed ("33 1203", "33/1203", "X423 1428"): hazard number and UN number. */
        fun plate(query: String): Pair<String, String>? {
            val m = Regex("""^\s*(X?\d{2,3})\s*[ /|,;-]\s*(\d{4})\s*$""", RegexOption.IGNORE_CASE).find(query) ?: return null
            return m.groupValues[1].uppercase() to m.groupValues[2]
        }

        fun parse(lines: Sequence<String>) = UnIndex(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.map { (un, cls, hazards, de, en) ->
                UnEntry(un, cls, hazards.split('+').filter { it.isNotEmpty() }, de, en)
            }.toList(),
        )

        @Volatile private var cached: UnIndex? = null

        fun get(context: Context): UnIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/un.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
