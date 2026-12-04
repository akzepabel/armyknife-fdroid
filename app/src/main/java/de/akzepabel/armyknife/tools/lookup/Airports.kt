package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An airport or airfield: its IATA code (on tickets and bag tags; empty for those with
 * an ICAO code only), its ICAO code (pilots' and air traffic control's), its national code where
 * that is another one (the FAA's in the US: 03N), its GPS code where it has no ICAO code; name and
 * town as OurAirports writes them, country, other names, where it lies and how high, and its time
 * zone (the nearest larger place's). From OurAirports (public domain), see data/lookup.
 */
data class Airport(
    val iata: String,
    val icao: String,
    val name: String,
    val town: String,
    val iso: String,
    val other: List<String>,
    val local: String = "",
    val gps: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val elevationFt: Int? = null,
    val zone: String = "",
) {
    /** The code it goes by: IATA, else ICAO. */
    val key: String get() = iata.ifEmpty { icao }

    fun country(locale: Locale): String = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { iso }

    /** The great-circle distance to [other] in kilometres. */
    fun kmTo(other: Airport): Double {
        val r = Math.PI / 180
        val a = sin((other.lat - lat) * r / 2).let { it * it } + cos(lat * r) * cos(other.lat * r) * sin((other.lon - lon) * r / 2).let { it * it }
        return 2 * EARTH_KM * asin(sqrt(a))
    }

    companion object {
        /** The earth's mean radius. */
        const val EARTH_KM = 6371.0088
    }
}

/** A runway: its two ends' names ("07C/25C"), length and width in feet, surface (see the build script) and whether it is lit. */
data class Runway(val ends: String, val lengthFt: Int, val widthFt: Int?, val surface: String, val lit: Boolean)

/** A radio frequency: its type (TWR, ATIS, …), OurAirports' description, and MHz as written there. */
data class Frequency(val type: String, val description: String, val mhz: String)

class AirportIndex(val all: List<Airport>) {
    private val byIata = all.filter { it.iata.isNotEmpty() }.associateBy { it.iata }
    private val byIcao = all.filter { it.icao.isNotEmpty() }.associateBy { it.icao }
    private val byOther = all.flatMap { a -> listOf(a.local, a.gps).filter { it.isNotEmpty() }.map { it to a } }.toMap()
    private val folded = all.map { a -> Triple(fold(a.town), fold(a.name), a.other.map(::fold)) }

    /** By IATA, ICAO, national or GPS code. */
    fun find(code: String): Airport? = code.trim().uppercase().let { byIata[it] ?: byIcao[it] ?: byOther[it] }

    /**
     * A code first (FRA, EDDF), then airports whose town or name starts with the query, then
     * those with it in a word of their town, name or other names ("Heathrow", "München").
     */
    fun search(query: String, locale: Locale, limit: Int = 50): List<Airport> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val f = fold(q)
        val exact = find(q)
        // each country's name once, not once per airport
        val countries = HashMap<String, String>()
        val ranked = all.indices.mapNotNull { i ->
            val a = all[i]
            val (town, name, other) = folded[i]
            when {
                a === exact -> 0
                f.length < 2 -> null
                town.startsWith(f) -> 1
                name.startsWith(f) -> 2
                other.any { it.startsWith(f) } || words(town).any { it.startsWith(f) } || words(name).any { it.startsWith(f) } -> 3
                f.length > 3 && (countries.getOrPut(a.iso) { fold(a.country(locale)) } == f || other.any { it.contains(f) }) -> 4
                else -> null
            }?.let { it to a }
        }
        return ranked.sortedWith(compareBy({ it.first }, { it.second.town }, { it.second.key })).take(limit).map { it.second }
    }

    private fun words(s: String) = s.split(' ', '-', '/', '(', ',').filter { it.isNotEmpty() }

    companion object {
        fun parse(lines: Sequence<String>) = AirportIndex(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(12) { "" }
                Airport(
                    f[0], f[1], f[2], f[3], f[4], f[5].split(';').map { it.trim() }.filter { it.isNotEmpty() },
                    f[6], f[7], f[8].toDoubleOrNull() ?: 0.0, f[9].toDoubleOrNull() ?: 0.0, f[10].toIntOrNull(), f[11],
                )
            }.toList(),
        )

        @Volatile private var cached: AirportIndex? = null

        /** Read once from assets (about 11,400 airports and airfields). */
        fun get(context: Context): AirportIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/airports.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }

        /** Three or four letters, which could be a code. */
        fun looksLikeCode(q: String) = q.trim().length in 3..4 && q.trim().all { it.isLetterOrDigit() && it.code < 128 }
    }
}

/** Runways and frequencies of every airport, by its [Airport.key]; read when the first airport is opened. */
class AirportDetails(private val runways: Map<String, List<Runway>>, private val frequencies: Map<String, List<Frequency>>) {
    fun runways(a: Airport): List<Runway> = runways[a.key].orEmpty()

    /** In the order a pilot meets them: ATIS, delivery, ground, tower, then approach and the rest. */
    fun frequencies(a: Airport): List<Frequency> = frequencies[a.key].orEmpty().sortedBy { f -> Order.indexOf(f.type).let { if (it < 0) Order.size else it } }

    companion object {
        private val Order = listOf("ATIS", "CLD", "DEL", "GND", "RMP", "APRON", "TWR", "A/D", "AFIS", "CTAF", "UNIC", "APP", "DEP", "RDR")

        fun parse(lines: Sequence<String>): AirportDetails {
            val runways = HashMap<String, MutableList<Runway>>()
            val frequencies = HashMap<String, MutableList<Frequency>>()
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t') + List(7) { "" }
                when (f[1]) {
                    "R" -> f[3].toIntOrNull()?.let { runways.getOrPut(f[0]) { mutableListOf() } += Runway(f[2], it, f[4].toIntOrNull(), f[5], f[6] == "1") }
                    "F" -> frequencies.getOrPut(f[0]) { mutableListOf() } += Frequency(f[2], f[3], f[4])
                }
            }
            return AirportDetails(runways, frequencies)
        }

        @Volatile private var cached: AirportDetails? = null

        fun get(context: Context): AirportDetails = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/airport_details.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
