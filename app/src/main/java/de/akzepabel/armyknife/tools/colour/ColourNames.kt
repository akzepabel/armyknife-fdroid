package de.akzepabel.armyknife.tools.colour

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** RAL writes Blaßgrün and Nußbraun; "blassgrun" should find them. */
private fun foldName(text: String) = fold(text).replace("ß", "ss")

data class ColourName(val system: String, val code: String, val english: String, val german: String, val rgb: Rgb, val lab: Lab = rgb.lab()) {
    fun name(de: Boolean) = if (de && system == "ral") german else english
    fun title(de: Boolean) = if (system == "ral") "RAL $code · ${name(de)}" else name(de)
    val searchText = foldName("${if (system == "ral") "RAL " else ""}$code $english $german ${rgb.hex}")
}
data class ColourMatch(val name: ColourName, val delta: Double)

class ColourNames(val all: List<ColourName>) {
    fun search(query: String, system: String? = null): List<ColourName> {
        val q = foldName(query.trim())
        return all.asSequence().filter { (system == null || it.system == system) && (q.isEmpty() || q in it.searchText) }.toList()
    }
    /** A RAL number ("RAL 7016", "ral7016"). */
    fun ral(query: String): ColourName? {
        val code = Regex("ral\\s*(\\d{4})", RegexOption.IGNORE_CASE).matchEntire(query.trim())?.groupValues?.get(1) ?: return null
        return all.firstOrNull { it.system == "ral" && it.code == code }
    }
    /** A whole name in any list; RAL's come first. */
    fun named(query: String): ColourName? {
        val q = foldName(query.trim())
        return all.firstOrNull { foldName(it.english) == q || foldName(it.german) == q }
    }
    fun nearest(rgb: Rgb, system: String): ColourMatch? {
        val lab = rgb.lab()
        return all.asSequence().filter { it.system == system }.map { ColourMatch(it, ciede2000(lab, it.lab)) }.minByOrNull { it.delta }
    }
    fun nearestAll(rgb: Rgb) = listOf("ral", "css", "xkcd").mapNotNull { nearest(rgb, it) }

    companion object {
        fun parse(lines: Sequence<String>): ColourNames = ColourNames(lines.filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            require(f.size == 5 && f[0] in setOf("ral", "css", "xkcd")) { line }
            ColourName(f[0], f[1], f[2], f[3], requireNotNull(Rgb.fromHex(f[4])) { line })
        }.toList())
        @Volatile private var cached: ColourNames? = null
        /** Call from Dispatchers.IO; parsing and Lab precomputation stay off the UI thread. */
        fun get(context: Context): ColourNames = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/colours.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
