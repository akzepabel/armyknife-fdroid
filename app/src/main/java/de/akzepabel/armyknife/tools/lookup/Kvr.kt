package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** A picture from the licence catalogues: its asset (lookup/kvr/NAME.webp), the catalogue's answer, and which question. */
data class KvrPicture(val asset: String, val answer: String, val source: String)

/**
 * A rule of the collision regulations: in German the Kollisionsverhütungsregeln (data/lookup/build_kvr.py), in English
 * the COLREGs as the U.S. Coast Guard prints them (build_kvr_en.py); its number, title, paragraphs and pictures.
 */
data class KvrRule(val number: Int, val title: String, val lines: List<String>, val pictures: List<KvrPicture>)

/** The rules, their pictures in assets lookup/[pictures]/. */
class Kvr(val rules: List<KvrRule>, val pictures: String = "kvr") {
    /** A picture's file: under lookup/[pictures]/, or where its asset says ("kvr_en/…": the Coast Guard's drawing). */
    fun picturePath(asset: String): String = if ('/' in asset) "lookup/$asset.webp" else "lookup/$pictures/$asset.webp"
    private val folded = rules.map { r -> fold(r.title + " " + r.lines.joinToString(" ") + " " + r.pictures.joinToString(" ") { it.answer }) }

    /** By rule number ("27", "Regel 27"), then by a word ("Anker", "Segel"). */
    fun search(query: String): List<KvrRule> {
        val q = query.trim().removePrefix("Regel").removePrefix("regel").trim()
        if (q.isEmpty()) return rules
        val byNumber = rules.filter { it.number.toString() == q }
        val f = fold(q)
        val named = if (f.length >= 3) rules.indices.filter { folded[it].contains(f) }.map { rules[it] } else emptyList()
        return (byNumber + named).distinct()
    }

    companion object {
        /** The rules whose lines give sound signals (34 manoeuvring and warning, 35 restricted visibility). */
        val SOUND_RULES = 34..35

        private val COUNT = mapOf(
            "ein" to 1, "einen" to 1, "eine" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5,
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        )
        private val ITEM = Regex("\\b(ein|einen|eine|zwei|drei|vier|fünf|one|two|three|four|five)\\s+(?:aufeinanderfolgende\\s+)?(kurz|lang|short|prolonged)\\w*")
        private val JOIN = Regex("^[\\s,]*(?:töne|ton|blasts?)?[\\s,]*(?:und|and|followed by|gefolgt von)?[\\s,]*$")
        private val LIST = Regex("töne\\s*-\\s*((?:(?:lang|kurz)(?:,\\s*)?)+)\\s*-")

        /**
         * The blasts a rule's line gives, read from its wording (S short, L long): "zwei lange Töne und ein kurzer Ton",
         * "drei aufeinanderfolgende Töne - lang, kurz, kurz -", "two prolonged blasts followed by one short blast". Only the
         * first signal in the line; empty where the line gives none or starts with the bell (not played).
         */
        fun tones(line: String): String {
            val l = line.lowercase()
            val list = LIST.find(l)
            val first = ITEM.find(l)
            val start = listOfNotNull(list?.range?.first, first?.range?.first).minOrNull() ?: return ""
            val bell = listOf("glocke", "bell").mapNotNull { w -> l.indexOf(w).takeIf { it >= 0 } }.minOrNull()
            if (bell != null && bell < start) return ""
            if (list != null && list.range.first == start) {
                return list.groupValues[1].split(',').joinToString("") { if (it.trim() == "lang") "L" else "S" }
            }
            val out = StringBuilder()
            var m = first
            var end = -1
            while (m != null && (end < 0 || JOIN.matches(l.substring(end, m.range.first)))) {
                val kind = if (m.groupValues[2] in listOf("lang", "prolonged")) 'L' else 'S'
                repeat(COUNT.getValue(m.groupValues[1])) { out.append(kind) }
                end = m.range.last + 1
                m = m.next()
            }
            return out.toString()
        }

        fun parse(lines: Sequence<String>, pictures: String = "kvr"): Kvr {
            val rules = mutableListOf<KvrRule>()
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t') + List(5) { "" }
                val n = f[1].toIntOrNull() ?: return@forEach
                when (f[0]) {
                    "rule" -> rules += KvrRule(n, f[2], emptyList(), emptyList())
                    "text" -> rules[rules.lastIndex] = rules.last().copy(lines = rules.last().lines + f[2].split(" / "))
                    "pic" -> rules[rules.lastIndex] = rules.last().copy(pictures = rules.last().pictures + KvrPicture(f[2], f[3], f[4]))
                }
            }
            return Kvr(rules, pictures)
        }

        @Volatile private var cached: Pair<String, Kvr>? = null

        /** German: the KVR; any other language: the COLREGs in English. */
        fun get(context: Context): Kvr {
            val name = if (context.resources.configuration.locales[0].language == "de") "kvr" else "kvr_en"
            cached?.let { if (it.first == name) return it.second }
            return synchronized(this) {
                context.assets.open("lookup/$name.tsv").bufferedReader().useLines { parse(it, name) }.also { cached = name to it }
            }
        }
    }
}
