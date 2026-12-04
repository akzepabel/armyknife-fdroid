package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * A few facts about a country for its card: capital (several for Bolivia, South Africa) with its
 * position and time zone, inhabitants and their year, area, currencies, official languages and the
 * side of the road. From Wikidata (CC0), see data/lookup/build_almanac.py.
 */
data class CountryFacts(
    val iso: String,
    val capitalEn: String,
    val capitalDe: String,
    val lat: Double?,
    val lon: Double?,
    val zone: String,
    val population: Long?,
    val year: String,
    val km2: Double?,
    val currencies: List<String>,
    val languagesEn: List<String>,
    val languagesDe: List<String>,
    /** 'L' or 'R'; null where Wikidata has none. */
    val drive: Char?,
) {
    fun capital(locale: Locale) = if (locale.language == "de") capitalDe else capitalEn
    fun languages(locale: Locale) = if (locale.language == "de") languagesDe else languagesEn
}

/** What sizes are compared with: Berlin, Saarland, Bavaria, Germany and the EU. */
data class SizeRef(val key: String, val km2: Double, val population: Long)

/** How a value stands to its reference: about the same, n times, a simple fraction (⅔), or one n-th. */
sealed interface Ratio {
    data object About : Ratio
    data class Times(val n: String) : Ratio
    data class Part(val glyph: String) : Ratio
    data class OneIn(val n: String) : Ratio
}

data class Comparison(val ref: SizeRef, val ratio: Ratio)

class Almanac(val facts: Map<String, CountryFacts>, val refs: List<SizeRef>) {
    operator fun get(iso: String) = facts[iso]

    /** The country whose capital is [query] (folded, as typed), for "Tokio" → Japan. */
    fun byCapital(query: String, fold: (String) -> String): List<CountryFacts> {
        val q = fold(query.trim())
        if (q.length < 3) return emptyList()
        return facts.values.filter { f -> (f.capitalEn.split(" · ") + f.capitalDe.split(" · ")).any { fold(it) == q } }
    }

    companion object {
        fun parse(lines: Sequence<String>): Almanac {
            val facts = mutableMapOf<String, CountryFacts>()
            val refs = mutableListOf<SizeRef>()
            for (line in lines) {
                if (line.isBlank()) continue
                val f = line.split('\t') + List(12) { "" }
                fun list(s: String) = s.split('|').filter { it.isNotEmpty() }
                if (f[0].startsWith("*")) {
                    refs += SizeRef(f[0].drop(1), f[3].toDouble(), f[4].toLong())
                    continue
                }
                val capital = f[1].split('|')
                facts[f[0]] = CountryFacts(
                    f[0], capital[0], capital.getOrElse(1) { capital[0] }, f[2].toDoubleOrNull(), f[3].toDoubleOrNull(), f[4],
                    f[5].toLongOrNull(), f[6], f[7].toDoubleOrNull(), f[8].split(' ').filter { it.isNotEmpty() },
                    list(f[9]), list(f[10]), f[11].singleOrNull(),
                )
            }
            return Almanac(facts, refs)
        }

        @Volatile private var cached: Almanac? = null

        /** Read once from assets (about 250 countries). */
        fun get(context: Context): Almanac = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/countries.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }

        /** [n] rounded to [digits] significant digits. */
        fun significant(n: Double, digits: Int): Double {
            if (n == 0.0) return 0.0
            val scale = 10.0.pow(digits - ceil(log10(abs(n))))
            return (n * scale).roundToLong() / scale
        }

        /** A number as the locale writes it, at most two decimals: "1,800", "0,49". */
        fun number(n: Double, locale: Locale): String = NumberFormat.getInstance(locale).apply { maximumFractionDigits = 2 }.format(n)

        private val Parts = listOf(0.5 to "½", 1.0 / 3 to "⅓", 0.25 to "¼", 2.0 / 3 to "⅔", 0.75 to "¾")

        /**
         * [value] against the nearest reference on a log scale: within 15 % it's "about" that,
         * above it n times (two digits), below it a simple fraction where one is within 8 %,
         * else a decimal, and under a tenth one n-th.
         */
        fun compare(value: Double, refs: List<SizeRef>, of: (SizeRef) -> Double, locale: Locale): Comparison? {
            if (value <= 0 || refs.isEmpty()) return null
            val ref = refs.minBy { abs(ln(value / of(it))) }
            val r = value / of(ref)
            val ratio = when {
                abs(ln(r)) <= ln(1.15) -> Ratio.About
                r >= 1 -> Ratio.Times(number(significant(r, 2), locale))
                r < 0.1 -> Ratio.OneIn(number(significant(1 / r, 2), locale))
                else -> Parts.firstOrNull { abs(r / it.first - 1) < 0.08 }?.let { Ratio.Part(it.second) }
                    ?: Ratio.Times(number(significant(r, 1), locale))
            }
            return Comparison(ref, ratio)
        }
    }
}
