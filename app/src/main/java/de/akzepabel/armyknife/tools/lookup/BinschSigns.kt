package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** A picture of a sign from the regulation: its asset (lookup/binsch/NAME.webp) and what it shows where the regulation names it. */
data class BinschPicture(val asset: String, val caption: String)

/**
 * A sign of the Binnenschifffahrtsstraßen-Ordnung, Anlage 7 (data/lookup/build_binsch_signs.py): its [code]
 * (B.2; the variants B.2a and B.2b are two signs with the same code), its group A–E, the regulation's wording,
 * the paragraphs it belongs to, and its pictures.
 */
data class BinschSign(val id: String, val code: String, val group: Char, val meaning: String, val references: String, val pictures: List<BinschPicture>) {
    /** As the code is written on the sign's page: B.2a for a lettered variant, else the code. */
    val label: String get() = if (id.length > code.length && id[code.length].isLetter()) id else code

    /** The pictures by what they show: one with a caption starts a group, the unnamed ones after it are its variants. */
    fun pictureGroups(): List<List<BinschPicture>> = pictures.fold(mutableListOf<MutableList<BinschPicture>>()) { groups, p ->
        if (groups.isEmpty() || p.caption.isNotEmpty()) groups.add(mutableListOf(p)) else groups.last().add(p)
        groups
    }
}

/**
 * The signs of BinSchStrO Anlage 7, their pictures in assets lookup/[pictures]/: in German as the regulation words them,
 * in English in our translation (data/lookup/build_binsch_en.py), with the same codes and pictures.
 */
class BinschSigns(val all: List<BinschSign>) {
    val pictures = "binsch"
    private val folded = all.map { fold(it.meaning) }

    /** By code ("A.1", "e5.3", "B.2a"), then by a word in the wording ("Anker", "Fähre"). */
    fun search(query: String): List<BinschSign> {
        val q = query.trim()
        if (q.isEmpty()) return all
        val code = q.uppercase().replace(" ", "").let { if (it.length >= 2 && it[0] in 'A'..'E' && it[1].isDigit()) it[0] + "." + it.drop(1) else it }
        val byCode = all.filter { it.label.uppercase() == code || it.code.uppercase() == code }
        val starts = all.filter { it.code.uppercase().startsWith(code) && code.contains('.') }
        val f = fold(q)
        val named = if (f.length >= 3) all.indices.filter { folded[it].contains(f) }.map { all[it] } else emptyList()
        return (byCode + starts + named).distinct()
    }

    companion object {
        private val CODE = Regex("[A-Ea-e]\\.\\d{1,2}(\\.\\d{1,2})?[a-c]?")

        /** A sign's code as written, with its dot ("A.1", "E.5.3"): A1 without one stays a paper size. */
        fun looksLikeCode(query: String): Boolean = CODE.matches(query.trim())

        fun parse(lines: Sequence<String>) = BinschSigns(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(7) { "" }
                val pictures = f[5].split(';').filter { it.isNotBlank() }.map { p ->
                    val (asset, caption) = p.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                    BinschPicture(asset, caption)
                }
                BinschSign(f[0], f[1], f[2].firstOrNull() ?: 'E', f[3], f[4], pictures)
            }.toList(),
        )

        @Volatile private var cached: Pair<String, BinschSigns>? = null

        /** German: as the regulation words them; any other language: in English. */
        fun get(context: Context): BinschSigns {
            val file = if (context.resources.configuration.locales[0].language == "de") "binsch_signs" else "binsch_signs_en"
            cached?.let { if (it.first == file) return it.second }
            return synchronized(this) {
                context.assets.open("lookup/$file.tsv").bufferedReader().useLines(::parse).also { cached = file to it }
            }
        }
    }
}
