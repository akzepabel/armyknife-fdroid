package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** A piece of a sea sign's entry as ELWIS prints it: lines of the wording, or pictures side by side. */
sealed interface SeeBlock {
    data class Lines(val lines: List<String>) : SeeBlock
    data class Pictures(val assets: List<String>) : SeeBlock
}

/**
 * A sign of the Seeschifffahrtsstraßen-Ordnung, Anlage I (data/lookup/build_see_signs.py, from ELWIS): its [code]
 * (B.15), group A–C, title and the wording and pictures in the page's order.
 */
data class SeeSign(val code: String, val group: Char, val title: String, val blocks: List<SeeBlock>) {
    val firstPicture: String? get() = blocks.firstNotNullOfOrNull { (it as? SeeBlock.Pictures)?.assets?.firstOrNull() }
}

class SeeSigns(val groups: Map<Char, String>, val all: List<SeeSign>) {
    private val folded = all.map { s -> fold(s.title + " " + s.blocks.filterIsInstance<SeeBlock.Lines>().joinToString(" ") { it.lines.joinToString(" ") }) }

    /** By code ("B.15", "b15"), then by a word of the title or wording ("Kardinal", "Reede"). */
    fun search(query: String): List<SeeSign> {
        val q = query.trim()
        if (q.isEmpty()) return all
        val code = q.uppercase().replace(" ", "").let { if (it.length >= 2 && it[0] in 'A'..'C' && it[1].isDigit()) it[0] + "." + it.drop(1) else it }
        val byCode = all.filter { it.code.uppercase() == code }
        val f = fold(q)
        val named = if (f.length >= 3) all.indices.filter { folded[it].contains(f) }.map { all[it] } else emptyList()
        return (byCode + named).distinct()
    }

    companion object {
        fun parse(lines: Sequence<String>): SeeSigns {
            val groups = linkedMapOf<Char, String>()
            val signs = mutableListOf<SeeSign>()
            var group = 'A'
            lines.filter { it.isNotBlank() }.forEach { line ->
                val (kind, key, value) = (line.split('\t', limit = 3) + List(3) { "" }).let { Triple(it[0], it[1], it[2]) }
                when (kind) {
                    "group" -> { group = key.first(); groups[group] = value }
                    "sign" -> signs += SeeSign(key, group, value, emptyList())
                    "text", "pic" -> {
                        val last = signs.removeAt(signs.lastIndex)
                        val blocks = last.blocks.toMutableList()
                        if (kind == "text") blocks += SeeBlock.Lines(value.split(" / "))
                        else if (blocks.lastOrNull() is SeeBlock.Pictures) blocks[blocks.lastIndex] = SeeBlock.Pictures((blocks.last() as SeeBlock.Pictures).assets + value)
                        else blocks += SeeBlock.Pictures(listOf(value))
                        signs += last.copy(blocks = blocks)
                    }
                }
            }
            return SeeSigns(groups, signs)
        }

        @Volatile private var cached: SeeSigns? = null

        fun get(context: Context): SeeSigns = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/see_signs.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
