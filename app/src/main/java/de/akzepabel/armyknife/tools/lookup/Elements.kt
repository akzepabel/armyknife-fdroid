package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/** PubChem's groups of elements, which colour the table. */
enum class ElementKind(val pubchem: String) {
    ALKALI("Alkali metal"), EARTH("Alkaline earth metal"), TRANSITION("Transition metal"), POST("Post-transition metal"),
    METALLOID("Metalloid"), NONMETAL("Nonmetal"), HALOGEN("Halogen"), NOBLE("Noble gas"), LANTHANIDE("Lanthanide"), ACTINIDE("Actinide"),
}

enum class ElementState { SOLID, LIQUID, GAS }

/**
 * A chemical element as PubChem's periodic table gives it, with its German name from German
 * Wikipedia's "Liste der chemischen Elemente"; numbers are null where PubChem has none (the
 * heaviest ones). Melting and boiling points in °C, density in g/cm³, [discovered] a year or "Ancient".
 */
data class Element(
    val z: Int,
    val symbol: String,
    val nameEn: String,
    val nameDe: String,
    val mass: String,
    val kind: ElementKind,
    val state: ElementState,
    /** Only expected, for the heaviest, made a few atoms at a time. */
    val stateExpected: Boolean,
    val melts: Double?,
    val boils: Double?,
    val density: Double?,
    val electrons: String,
    val discovered: String,
    /** Pauling's, as the formula collection's table gives it ("1.8"); null for the noble gases and the heaviest. */
    val electronegativity: String? = null,
) {
    fun name(german: Boolean) = if (german) nameDe else nameEn

    /** Period (row) 1–7 and group (column) 1–18; lanthanides and actinides are in group 3. */
    val period: Int get() = Periods.indexOfFirst { z <= it } + 1
    val group: Int?
        get() = when {
            z in 58..71 || z in 90..103 -> null
            else -> {
                val start = Periods.getOrElse(period - 2) { 0 } + 1
                val k = z - start
                when (period) {
                    1 -> if (z == 1) 1 else 18
                    2, 3 -> if (k < 2) k + 1 else k + 11
                    4, 5 -> k + 1
                    else -> if (k < 2) k + 1 else if (k == 2) 3 else k - 13
                }
            }
        }

    /** Where the element sits in the drawn table: column 1–18, row 1–7, and the lanthanides and actinides in rows 9 and 10. */
    val cell: Pair<Int, Int>
        get() = when (z) {
            in 57..71 -> z - 57 + 3 to 9
            in 89..103 -> z - 89 + 3 to 10
            else -> group!! to period
        }

    /** "[Ar] 3d⁶ 4s²": PubChem's configuration with its shells in order and the counts raised. */
    val electronsShown: String
        get() {
            val parts = electrons.replace("(predicted)", "").replace("]", "] ").trim().split(' ').filter { it.isNotEmpty() }
            val core = parts.filter { it.startsWith("[") }
            val shells = parts.filterNot { it.startsWith("[") }.sortedWith(compareBy({ it.first().digitToIntOrNull() ?: 0 }, { "spdf".indexOf(it.getOrElse(1) { 's' }) }))
            val raised = shells.map { s -> s.take(2) + s.drop(2).map { Superscripts[it.digitToInt()] }.joinToString("") }
            return (core + raised).joinToString(" ")
        }

    val electronsPredicted: Boolean get() = electrons.contains("(predicted)")

    companion object {
        /** The last element of each period. */
        private val Periods = listOf(2, 10, 18, 36, 54, 86, 118)
        private val Superscripts = "⁰¹²³⁴⁵⁶⁷⁸⁹".toList()
    }
}

class ElementIndex(val all: List<Element>) {
    fun byNumber(z: Int): Element? = all.getOrNull(z - 1)

    /**
     * A number ("26") or a symbol ("Fe", any case) first, then names in either language starting
     * with the query, then containing it.
     */
    fun search(query: String): List<Element> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        q.toIntOrNull()?.let { z -> return listOfNotNull(byNumber(z)) }
        val f = fold(q)
        return all.mapNotNull { e ->
            val en = fold(e.nameEn)
            val de = fold(e.nameDe)
            when {
                e.symbol.equals(q, ignoreCase = true) -> 0
                en == f || de == f -> 1
                f.length > 1 && (en.startsWith(f) || de.startsWith(f)) -> 2
                f.length > 2 && (en.contains(f) || de.contains(f)) -> 3
                else -> null
            }?.let { it to e }
        }.sortedWith(compareBy({ it.first }, { it.second.z })).map { it.second }
    }

    companion object {
        fun parse(lines: Sequence<String>) = ElementIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(12) { "" }
                Element(
                    f[0].toInt(), f[1], f[2], f[3], f[4],
                    ElementKind.entries.first { it.pubchem == f[5] },
                    when (f[6].removeSuffix("*")) { "gas" -> ElementState.GAS; "liquid" -> ElementState.LIQUID; else -> ElementState.SOLID },
                    f[6].endsWith("*"),
                    f[7].toDoubleOrNull(), f[8].toDoubleOrNull(), f[9].toDoubleOrNull(), f[10], f[11],
                )
            }.toList(),
        )

        @Volatile private var cached: ElementIndex? = null

        fun get(context: Context): ElementIndex = cached ?: synchronized(this) {
            cached ?: run {
                val index = context.assets.open("lookup/elements.tsv").bufferedReader().useLines(::parse)
                val en = context.assets.open("lookup/electronegativity.tsv").bufferedReader().useLines(::electronegativities)
                ElementIndex(index.all.map { it.copy(electronegativity = en[it.z]) })
            }.also { cached = it }
        }

        /** "26\t1.8" lines: number → electronegativity. */
        fun electronegativities(lines: Sequence<String>): Map<Int, String> =
            lines.filter { it.isNotBlank() }.associate { l -> l.substringBefore('\t').toInt() to l.substringAfter('\t') }
    }
}
