package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/**
 * A country's codes: ISO 3166 with two and three letters, internet domain, and the vehicle, IOC
 * and FIFA codes (some countries have several, the UK four FIFA teams). See data/lookup.
 */
data class CountryCodes(
    val iso: String,
    val iso3: String,
    val domain: String,
    val vehicle: List<String>,
    val ioc: List<String>,
    val fifa: List<String>,
) {
    fun name(locale: Locale): String = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { iso }

    /** Every code, upper case, the domain without its dot. */
    val codes: List<String> get() = listOf(iso, iso3, domain.removePrefix(".").uppercase()) + vehicle + ioc + fifa
}

class CountryCodeIndex(val all: List<CountryCodes>) {
    /** A code of any kind ("GER", ".at", "CH") first, then names starting with the query, then containing it. */
    fun search(query: String, locale: Locale): List<CountryCodes> {
        val q = query.trim()
        if (q.isEmpty()) return all.sortedBy { fold(it.name(locale)) }
        val code = q.removePrefix(".").uppercase()
        val f = fold(q)
        return all.mapNotNull { c ->
            val name = fold(c.name(locale))
            when {
                code in c.codes -> 0
                name.startsWith(f) -> 1
                name.contains(f) -> 2
                else -> null
            }?.let { it to c }
        }.sortedWith(compareBy({ it.first }, { fold(it.second.name(locale)) })).map { it.second }
    }

    companion object {
        fun parse(lines: Sequence<String>) = CountryCodeIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(6) { "" }
                fun list(s: String) = s.split(' ').filter { it.isNotEmpty() }
                CountryCodes(f[0], f[1], f[2], list(f[3]), list(f[4]), list(f[5]))
            }.toList(),
        )

        @Volatile private var cached: CountryCodeIndex? = null

        /** Read once from assets (about 250 countries). */
        fun get(context: Context): CountryCodeIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/country_codes.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
