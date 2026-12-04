package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import java.util.Locale

/** One row of signal_code.tsv, built from NGA Pub. 102 by data/lookup/build_signal_code.py. */
internal data class CodeEntry(val kind: String, val code: String, val text: String)

/** A meaning for the decoded group; [complement] is the digits and the table row they pick, if any. */
internal data class CodeReading(val entry: CodeEntry, val complement: Pair<String, String>? = null)

internal class SignalCodeBook(val entries: List<CodeEntry>) {
    // the appendix also holds notes and headings: only its signal groups decode
    private val groups = entries.filter { it.kind in GROUP_KINDS && GROUP.matches(it.code) }
    private val byCode = groups.groupBy { it.code }
    private val singleLetter = entries.filter { it.kind == "complement" }.groupBy { it.code }
    private val tables = entries.filter { it.kind == "table" }
        .groupBy({ it.code.substringBefore(':') }, { it.code.substringAfter(':') to it.text })
        .mapValues { it.value.toMap() }

    val size get() = groups.size

    /** Meanings of a group such as "AE1", "MAA", "CD5" (CD with complement 5) or "A045". */
    fun decode(group: String): List<CodeReading> {
        val code = normalise(group)
        if (code.isEmpty()) return emptyList()
        byCode[code]?.let { found -> return found.sortedBy { GROUP_KINDS.indexOf(it.kind) }.map { CodeReading(it) } }
        val letters = code.takeWhile { it.isLetter() }
        val digits = code.drop(letters.length)
        if (digits.isEmpty() || !digits.all { it.isDigit() || it == '.' }) return emptyList()
        if (letters.length == 1) return singleLetter[letters].orEmpty()
            .filter { digits.count(Char::isDigit) in numerals(it.text) }
            .map { entry -> CodeReading(entry, complementRow(entry, digits)?.let { digits to it } ?: (digits to "")) }
        // A group followed by complement digits: the longest listed group wins (UV4 before UV).
        for (cut in 1..digits.length) {
            val base = letters + digits.dropLast(cut)
            val rest = digits.takeLast(cut)
            val readings = byCode[base].orEmpty().mapNotNull { entry -> complementRow(entry, rest)?.let { CodeReading(entry, rest to it) } }
            if (readings.isNotEmpty()) return readings
        }
        return emptyList()
    }

    /** Groups whose English meaning holds every word of [query]. */
    fun search(query: String, limit: Int = 60): List<CodeEntry> {
        val words = query.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}-]+")).filter { it.length > 1 }
        if (words.isEmpty()) return emptyList()
        return groups.asSequence()
            .filter { entry -> entry.text.lowercase(Locale.ROOT).let { text -> words.all { it in text } } }
            .take(limit).toList()
    }

    private fun complementRow(entry: CodeEntry, digits: String): String? {
        val text = entry.text
        val table = Regex("Complements Table (\\d)").find(text)?.groupValues?.get(1)
            ?: Regex("Table (M-\\d)").find(text)?.groupValues?.get(1)
            ?: if ("table of complements below" in text) "UV" else null
        if (table != null) return tables[table]?.get(if (table.startsWith("M")) digits.trimStart('0') else digits)
        val rows = when {
            "\n" in text -> text
            "as in the table above" in text -> groups.lastOrNull { it.code < entry.code && "\n" in it.text && it.code.length == entry.code.length }?.text
            else -> null
        } ?: return null
        return rows.lines().drop(1).firstOrNull { it.startsWith("$digits ") }?.removePrefix("$digits ")
    }

    companion object {
        private val GROUP_KINDS = listOf("procedure", "general", "medical", "appendix")
        private val GROUP = Regex("[A-Z]{2,3}\\d{0,2}")

        /** Titles of the tables that aren't numbered, as Pub. 102 prints them. */
        val TABLE_TITLES = mapOf(
            "M-1" to "Regions of the body",
            "M-2" to "List of common diseases",
            "M-3" to "List of medicaments",
            "UV" to "Conditions of innocent passage",
        )

        fun parse(tsv: String): SignalCodeBook {
            val lines = tsv.lineSequence().filter(String::isNotBlank).toList()
            require(lines.first() == "kind\tcode\ttext")
            return SignalCodeBook(lines.drop(1).map { line ->
                val cells = line.split('\t', limit = 3)
                require(cells.size == 3)
                CodeEntry(cells[0], cells[1], cells[2].replace("\\n", "\n"))
            })
        }

        fun load(context: Context): SignalCodeBook =
            context.assets.open("lookup/signal_code.tsv").bufferedReader().use { parse(it.readText()) }

        fun normalise(group: String) = group.uppercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '.' }

        /** Numeral counts named by a single-letter complement line, e.g. "with two, four, or six numerals". */
        internal fun numerals(text: String): Set<Int> {
            val spec = text.substringAfter(" with ").substringBefore(':')
            if ("one or more" in spec) return (1..12).toSet()
            val words = listOf("one", "two", "three", "four", "five", "six")
            return words.withIndex().filter { (_, word) -> Regex("\\b$word\\b").containsMatchIn(spec) }.map { it.index + 1 }.toSet()
        }
    }
}

/**
 * Substitutes after Pub. 102, chapter 1, section 5, paragraph 6: the n-th substitute repeats the n-th flag
 * of the run of the same class (letters or numerals) just before it; each substitute at most once per group.
 */
internal object Substitutes {
    private fun classOf(key: String) = if (key.first().isDigit()) 'n' else 'a'

    /** Replaces repeated flags in each group by substitutes, where the rule allows it. */
    fun apply(keys: List<String>): List<String> {
        val out = mutableListOf<String>()
        var run = mutableListOf<String>()
        var used = mutableSetOf<String>()
        for (key in keys) {
            if (key == " ") { out += key; run = mutableListOf(); used = mutableSetOf(); continue }
            if (key == "AP") { out += key; continue } // a decimal point is disregarded
            if (run.isNotEmpty() && classOf(run.first()) != classOf(key)) run = mutableListOf()
            val index = run.indexOf(key)
            val substitute = "S${index + 1}"
            out += if (index in 0..2 && substitute !in used) { used += substitute; substitute } else key
            run += key
        }
        return out
    }

    /** The flags a hoist stands for; null when a substitute has nothing to repeat. */
    fun resolve(keys: List<String>): List<String>? {
        val out = mutableListOf<String>()
        var run = mutableListOf<String>()
        for (key in keys) {
            when {
                key == " " -> { out += key; run = mutableListOf() }
                key == "AP" -> out += key
                key.length == 2 && key[0] == 'S' -> {
                    val flag = run.getOrNull(key[1].digitToInt() - 1) ?: return null
                    out += flag; run += flag
                }
                else -> {
                    if (run.isNotEmpty() && classOf(run.first()) != classOf(key)) run = mutableListOf()
                    out += key; run += key
                }
            }
        }
        return out
    }
}
