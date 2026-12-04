package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/**
 * One regional code. [sign] is the country's sign on plates (D, A, CH…); [current] is false for
 * codes no longer issued (still seen on older cars). For an old German code [region] is the
 * district that now looks after it.
 */
data class Plate(
    val sign: String,
    val code: String,
    val place: String,
    val region: String,
    val current: Boolean,
    /** From German Wikipedia, so only shown in German. */
    val note: String,
    /**
     * Where the code's place is: GeoNames (see data/sun) or, for German and French codes, inside
     * its [areas] (a département's préfecture); null for special codes.
     */
    val lat: Double? = null,
    val lon: Double? = null,
    /** The districts or département it stands for ([PlateAreas] keys), for German and French codes. */
    val areas: List<String> = emptyList(),
    /** The area's capital (Kreisstadt, préfecture) when that isn't [place]. */
    val capital: String = "",
    /** For an old German code issued again since the liberalisation of 2012: the year it came back. */
    val againSince: Int? = null,
) {
    /** A diplomat's country is stored as "@FR": the name in [locale]'s language. */
    fun placeIn(locale: Locale): String = countryOf(place)?.getDisplayCountry(locale) ?: place
}

private fun countryOf(place: String) = if (place.startsWith('@')) Locale.Builder().setRegion(place.substring(1)).build() else null

/** Country signs, their ISO codes (for names in the phone's language), in plates.tsv order. */
val PlateCountries: List<Pair<String, String>> = listOf(
    "D" to "DE", "A" to "AT", "CH" to "CH", "BG" to "BG", "F" to "FR", "GR" to "GR",
    "HR" to "HR", "I" to "IT", "IRL" to "IE", "MNE" to "ME", "NMK" to "MK", "PL" to "PL", "RKS" to "XK",
    "RO" to "RO", "SK" to "SK", "SLO" to "SI", "SRB" to "RS", "CZ" to "CZ", "UK" to "GB", "TR" to "TR", "UA" to "UA", "RUS" to "RU",
)

fun plateIso(sign: String) = PlateCountries.firstOrNull { it.first == sign }?.second

fun plateSign(iso: String) = PlateCountries.firstOrNull { it.second == iso }?.first

/** Search keys: lower case, no accents, Greek plate letters read as the Latin ones they look like, "0-18" as "0 18". */
fun plateFold(s: String): String = fold(s.translate(GreekToLatin)).replace('å', 'a').replace('-', ' ')

private fun String.translate(map: Map<Char, Char>) = String(CharArray(length) { map[this[it]] ?: this[it] })

private val GreekToLatin = "ΑΒΕΖΗΙΚΜΝΟΡΤΥΧ".zip("ABEZHIKMNOPTYX").toMap()

class PlateIndex(val all: List<Plate>) {
    private val keys = all.map { p ->
        // a diplomat's country by its German, English and the phone's name
        val place = countryOf(p.place)?.let { c -> listOf(Locale.GERMAN, Locale.ENGLISH, Locale.getDefault()).joinToString(" ") { c.getDisplayCountry(it) } } ?: p.place
        Triple(plateFold(p.code), plateFold(place), plateFold(p.region + " " + p.note))
    }

    /**
     * Matches for [query] in [sign]'s country (null: all): the code exactly, then codes starting
     * with it, then places starting with it, then containing it, then regions and notes. [home]'s
     * country comes first among equals, current codes before old ones.
     */
    fun search(query: String, sign: String? = null, home: String? = null): List<Plate> {
        val raw = plateFold(query.trim()).takeIf { it.isNotEmpty() } ?: return all.filter { sign == null || it.sign == sign }
        return all.indices.mapNotNull { i ->
            val p = all[i]
            if (sign != null && p.sign != sign) return@mapNotNull null
            val (code, place, rest) = keys[i]
            val rank = when {
                code == raw -> 0
                code.startsWith(raw) -> 1
                place.startsWith(raw) -> 2
                place.contains(raw) -> 3
                rest.contains(raw) && raw.length > 2 -> 4
                else -> return@mapNotNull null
            }
            i to rank
        }.sortedWith(
            compareBy<Pair<Int, Int>>({ it.second }, { if (all[it.first].sign == home) 0 else 1 }, { if (all[it.first].current) 0 else 1 }, { all[it.first].code.length }),
        ).map { all[it.first] }
    }

    companion object {
        fun parse(lines: Sequence<String>) = PlateIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(10) { "" }
                // status: c current, o no longer issued, r2012 issued again since 2012
                Plate(f[0], f[1], f[2], f[3], f[4] != "o", f[5], f[6].toDoubleOrNull(), f[7].toDoubleOrNull(), f[8].split(',').filter { it.isNotEmpty() }, f[9],
                    f[4].takeIf { it.startsWith("r") }?.drop(1)?.toIntOrNull())
            }.toList(),
        )

        @Volatile private var cached: PlateIndex? = null

        /** Read once from assets (about 2,700 codes). */
        fun get(context: Context): PlateIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/plates.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
