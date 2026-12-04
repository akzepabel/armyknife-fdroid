package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/**
 * A country's calling code and the prefix dialled there for abroad ("" where it isn't a plain
 * number). From Google's libphonenumber metadata (Apache 2.0), which follows the ITU assignments.
 */
data class CallingCode(val iso: String, val code: String, val outPrefix: String) {
    fun name(locale: Locale): String = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { iso }
}

class CallingCodeIndex(val all: List<CallingCode>) {
    /** By number ("+43", "0043", "43") the codes starting with it, exact first; else by country name or ISO code. */
    fun search(query: String, locale: Locale): List<CallingCode> {
        val q = query.trim()
        val digits = q.removePrefix("+").let { if (q.startsWith("00")) q.drop(2) else it }.replace(" ", "")
        if (q.isEmpty()) return all.sortedBy { fold(it.name(locale)) }
        if (digits.isNotEmpty() && digits.all(Char::isDigit)) {
            return all.filter { it.code.startsWith(digits) }
                .sortedWith(compareBy({ if (it.code == digits) 0 else 1 }, { it.code.length }, { fold(it.name(locale)) }))
        }
        val f = fold(q)
        return all.filter { fold(it.name(locale)).contains(f) || it.iso.equals(q, ignoreCase = true) }
            .sortedWith(compareBy({ if (fold(it.name(locale)).startsWith(f) || it.iso.equals(q, ignoreCase = true)) 0 else 1 }, { fold(it.name(locale)) }))
    }

    companion object {
        fun parse(lines: Sequence<String>) = CallingCodeIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t')
                CallingCode(f[0], f[1], f.getOrNull(2)?.takeIf { p -> p.all(Char::isDigit) }.orEmpty())
            }.toList(),
        )

        @Volatile private var cached: CallingCodeIndex? = null

        fun get(context: Context): CallingCodeIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/calling_codes.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
