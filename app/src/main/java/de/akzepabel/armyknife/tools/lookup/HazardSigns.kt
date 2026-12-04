package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.fold

/** A hazard (H, EUH) or precautionary (P) statement from a chemical's label, as the EU's CLP regulation words it. */
data class GhsStatement(val code: String, val en: String, val de: String, val pictograms: List<String>) {
    fun text(german: Boolean) = if (german) de else en

    val kind: Kind get() = when {
        code.startsWith("EUH") -> Kind.EUH
        code.startsWith("H") -> Kind.H
        else -> Kind.P
    }

    enum class Kind { H, EUH, P }
}

private val CODE_PREFIX = Regex("""^(EUH|H|P)""", RegexOption.IGNORE_CASE)

class GhsIndex(val all: List<GhsStatement>) {
    private val byCode = all.associateBy { key(it.code) }

    /**
     * The statements a label's codes stand for: "H319", "P305+P351+P338" (the combination, which has a
     * text of its own), "H315 H319 P280" (each one). Empty when any part isn't a code.
     */
    fun find(query: String): List<GhsStatement> {
        // not upper-cased: H360Fd and H360FD are different statements
        val codes = Codes.findAll(query).map { key(it.value) }.toList()
        if (codes.isEmpty() || Codes.replace(query, "").any { it.isLetterOrDigit() }) return emptyList()
        val out = mutableListOf<GhsStatement>()
        var i = 0
        while (i < codes.size) {
            // the longest combination from here that the regulation has ("P301 + P330 + P331"), else the one code
            val combo = (codes.size downTo i + 2).firstNotNullOfOrNull { j ->
                if (query.contains('+')) byCode[codes.subList(i, j).joinToString("+")]?.let { it to j } else null
            }
            if (combo != null) {
                out += combo.first
                i = combo.second
            } else {
                // "h319" typed in small letters: the code's own spelling if only the case differs
                (byCode[codes[i]] ?: byCode.entries.singleOrNull { it.key.equals(codes[i], ignoreCase = true) }?.value)?.let { out += it } ?: return emptyList()
                i++
            }
        }
        return out.distinct()
    }

    /** By code as typed so far ("H3"), or by every word of the text. */
    fun search(query: String, german: Boolean): List<GhsStatement> {
        val q = query.trim()
        if (q.isEmpty()) return all
        find(q).takeIf { it.isNotEmpty() }?.let { return it }
        val compact = key(q)
        if (Regex("""^(EUH|H|P)\d*$""").matches(compact)) return all.filter { key(it.code).startsWith(compact) }
        val words = fold(q).split(' ').filter { it.length > 1 }
        if (words.isEmpty()) return emptyList()
        return all.filter { s -> fold(s.text(german)).let { t -> words.all { it in t } } }
    }

    fun withPictogram(id: String) = all.filter { id in it.pictograms }

    companion object {
        private val Codes = Regex("""(?:EUH|H|P)\s?\d{3}[A-Za-z]{0,2}""", RegexOption.IGNORE_CASE)

        // "P305 + P351", "p305+p351": the same key; "H360FD" and "H360Fd" stay apart
        private fun key(code: String) = code.replace(" ", "").let { c -> CODE_PREFIX.replace(c) { it.value.uppercase() } }

        /** Whether [query] looks like label codes, so a search can send it here. */
        fun looksLikeCodes(query: String) = Regex("""^\s*(?:EUH|H|P)\s?\d{3}""", RegexOption.IGNORE_CASE).containsMatchIn(query)

        fun parse(lines: Sequence<String>) = GhsIndex(
            lines.filter { it.isNotBlank() }.map { (it.split('\t') + "").take(4) }.map { (code, en, de, pics) ->
                GhsStatement(code, en, de, pics.split(' ').filter { it.isNotEmpty() })
            }.toList(),
        )

        @Volatile private var cached: GhsIndex? = null

        fun get(context: Context): GhsIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/ghs.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/** The nine GHS pictograms (CLP Annex V): the red diamonds on chemicals. */
enum class GhsPictogram(val id: String, @param:DrawableRes val image: Int, @param:StringRes val title: Int, @param:StringRes val meaning: Int) {
    GHS01("GHS01", R.drawable.ghs01, R.string.ghs01, R.string.ghs01_meaning),
    GHS02("GHS02", R.drawable.ghs02, R.string.ghs02, R.string.ghs02_meaning),
    GHS03("GHS03", R.drawable.ghs03, R.string.ghs03, R.string.ghs03_meaning),
    GHS04("GHS04", R.drawable.ghs04, R.string.ghs04, R.string.ghs04_meaning),
    GHS05("GHS05", R.drawable.ghs05, R.string.ghs05, R.string.ghs05_meaning),
    GHS06("GHS06", R.drawable.ghs06, R.string.ghs06, R.string.ghs06_meaning),
    GHS07("GHS07", R.drawable.ghs07, R.string.ghs07, R.string.ghs07_meaning),
    GHS08("GHS08", R.drawable.ghs08, R.string.ghs08, R.string.ghs08_meaning),
    GHS09("GHS09", R.drawable.ghs09, R.string.ghs09, R.string.ghs09_meaning),
}

/** The danger labels on dangerous goods' packages and vehicles (ADR 5.2.2.2.2), and the mark for environmentally hazardous substances. */
enum class DangerLabel(val mark: String, @param:DrawableRes val image: Int, @param:StringRes val title: Int) {
    C1("1", R.drawable.adr_1, R.string.adr_1),
    C1_4("1.4", R.drawable.adr_1_4, R.string.adr_1_4),
    C1_5("1.5", R.drawable.adr_1_5, R.string.adr_1_5),
    C1_6("1.6", R.drawable.adr_1_6, R.string.adr_1_6),
    C2_1("2.1", R.drawable.adr_2_1, R.string.adr_2_1),
    C2_2("2.2", R.drawable.adr_2_2, R.string.adr_2_2),
    C2_3("2.3", R.drawable.adr_2_3, R.string.adr_2_3),
    C3("3", R.drawable.adr_3, R.string.adr_3),
    C4_1("4.1", R.drawable.adr_4_1, R.string.adr_4_1),
    C4_2("4.2", R.drawable.adr_4_2, R.string.adr_4_2),
    C4_3("4.3", R.drawable.adr_4_3, R.string.adr_4_3),
    C5_1("5.1", R.drawable.adr_5_1, R.string.adr_5_1),
    C5_2("5.2", R.drawable.adr_5_2, R.string.adr_5_2),
    C6_1("6.1", R.drawable.adr_6_1, R.string.adr_6_1),
    C6_2("6.2", R.drawable.adr_6_2, R.string.adr_6_2),
    C7A("7A", R.drawable.adr_7a, R.string.adr_7a),
    C7B("7B", R.drawable.adr_7b, R.string.adr_7b),
    C7C("7C", R.drawable.adr_7c, R.string.adr_7c),
    C7E("7E", R.drawable.adr_7e, R.string.adr_7e),
    C8("8", R.drawable.adr_8, R.string.adr_8),
    C9("9", R.drawable.adr_9, R.string.adr_9),
    C9A("9A", R.drawable.adr_9a, R.string.adr_9a),
    ENV("", R.drawable.adr_env, R.string.adr_env),
}
