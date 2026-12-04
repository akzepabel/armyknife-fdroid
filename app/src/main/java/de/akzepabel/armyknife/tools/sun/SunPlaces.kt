package de.akzepabel.armyknife.tools.sun

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.cityById
import de.akzepabel.armyknife.tools.worldclock.fold
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A town from GeoNames (every place over 15,000 inhabitants, see data/sun): its English name, the
 * German and local ones where they differ, its state, country, position and time zone.
 */
data class Town(
    val id: Int,
    val en: String,
    val de: String,
    val local: String,
    val stateEn: String,
    val stateDe: String,
    val country: String,
    val lat: Double,
    val lon: Double,
    val zone: String,
    val population: Int,
) {
    fun name(locale: Locale): String = if (locale.language == "de" && de.isNotEmpty()) de else en
    fun state(locale: Locale): String = if (locale.language == "de" && stateDe.isNotEmpty()) stateDe else stateEn
    fun countryName(locale: Locale): String = Locale.Builder().setRegion(country).build().getDisplayCountry(locale)

    /** "Bavaria · Germany"; without the state where it's the town itself (Berlin, Hamburg). */
    fun sub(locale: Locale): String =
        listOfNotNull(state(locale).takeIf { it.isNotEmpty() && it != name(locale) }, countryName(locale)).joinToString(" · ")
}

/** Distance in km on a sphere; fine for "the nearest town". */
fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = Math.PI / 180
    var dLon = abs(lon2 - lon1)
    if (dLon > 180) dLon = 360 - dLon
    val x = dLon * r * cos((lat1 + lat2) / 2 * r)
    val y = (lat2 - lat1) * r
    return 6371 * sqrt(x * x + y * y)
}

class TownIndex(val towns: List<Town>) {
    private val byId = towns.associateBy { it.id }
    private val keys = towns.map { t -> listOf(t.en, t.de, t.local).filter { it.isNotEmpty() }.map(::fold).distinct() }

    fun byId(id: Int): Town? = byId[id]

    /**
     * Towns for [query]: a name that is the query, then names starting with it, then a word of the
     * name starting with it ("Frankfurt" finds "Frankfurt am Main"), then names containing it; the
     * bigger town first within each (the list is sorted by population).
     */
    fun search(query: String, limit: Int = 100): List<Town> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        val buckets = List(4) { mutableListOf<Town>() }
        for (i in towns.indices) {
            val rank = keys[i].minOfOrNull { k ->
                when {
                    k == q -> 0
                    k.startsWith(q) -> 1
                    k.split(' ', '-').any { it.startsWith(q) } -> 2
                    q.length > 2 && k.contains(q) -> 3
                    else -> 9
                }
            } ?: 9
            if (rank < 4 && buckets[rank].size < limit) buckets[rank].add(towns[i])
        }
        return buckets.flatten().take(limit)
    }

    /** The nearest town and its distance in km. */
    fun nearest(lat: Double, lon: Double): Pair<Town, Double> =
        towns.map { it to distanceKm(lat, lon, it.lat, it.lon) }.minBy { it.second }

    /**
     * The time zone at a spot: the nearest town's. Out at sea (more than 300 km from any town), the
     * nautical zone from the longitude (Etc/GMT-1 is UTC+1).
     */
    fun zoneAt(lat: Double, lon: Double): String {
        val (town, km) = nearest(lat, lon)
        if (km <= 300) return town.zone
        val hours = (lon / 15).roundToInt().coerceIn(-12, 12)
        return if (hours == 0) "Etc/GMT" else "Etc/GMT" + (if (hours > 0) "-" else "+") + abs(hours)
    }

    companion object {
        fun parse(lines: Sequence<String>): TownIndex {
            var zones = emptyList<String>()
            var states = emptyList<Pair<String, String>>()
            val towns = ArrayList<Town>(32_000)
            for (line in lines) {
                if (line.isBlank()) continue
                val f = line.split('\t')
                when (f[0]) {
                    "#zones" -> zones = f.drop(1)
                    "#states" -> states = f.drop(1).map { it.substringBefore('|') to it.substringAfter('|', "") }
                    else -> {
                        val state = states.getOrNull(f[4].toInt()) ?: ("" to "")
                        towns += Town(f[0].toInt(), f[1], f[2], f[3], state.first, state.second, f[5], f[6].toDouble(), f[7].toDouble(), zones[f[8].toInt()], f[9].toInt())
                    }
                }
            }
            return TownIndex(towns)
        }

        @Volatile private var cached: TownIndex? = null

        /** Read once from assets (about 32,000 towns). */
        fun get(context: Context): TownIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("sun/places.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/**
 * Where the Sun tool can look, by stored id: [SunStore.HERE], a world clock city id (as before),
 * "gn:<GeoNames id>" for a town from the list, or "pt:<lat>,<lon>,<zone>" for a spot on the map.
 */
object SunPlaces {
    private const val TOWN = "gn:"
    private const val POINT = "pt:"

    fun townId(town: Town) = TOWN + town.id
    fun pointId(lat: Double, lon: Double, zone: String) = POINT + "%.2f,%.2f,%s".format(Locale.ROOT, lat, lon, zone)

    /** Whether [id] can be a place at all, without reading the town list. */
    fun isValid(id: String): Boolean = id == SunStore.HERE || id in CityCoordinates || id.startsWith(TOWN) || point(id) != null

    private fun point(id: String): Triple<Double, Double, String>? {
        if (!id.startsWith(POINT)) return null
        val p = id.removePrefix(POINT).split(',', limit = 3)
        val lat = p.getOrNull(0)?.toDoubleOrNull() ?: return null
        val lon = p.getOrNull(1)?.toDoubleOrNull() ?: return null
        val zone = p.getOrNull(2)?.takeIf { runCatching { ZoneId.of(it) }.isSuccess } ?: return null
        return Triple(lat, lon, zone)
    }

    /** Whether [id] needs the town list to be found (read it off the main thread). */
    fun needsTowns(id: String) = id.startsWith(TOWN)

    /** Latitude, longitude and zone of a world clock city or a spot; null for towns and "here". */
    fun quickPosition(id: String): Triple<Double, Double, ZoneId>? {
        cityById(id)?.let { c -> CityCoordinates[c.id]?.let { return Triple(it.first, it.second, ZoneId.of(c.zone)) } }
        point(id)?.let { return Triple(it.first, it.second, ZoneId.of(it.third)) }
        return null
    }

    /** Latitude, longitude and zone of [id] (not "here"); null when unknown. */
    fun position(context: Context, id: String): Triple<Double, Double, ZoneId>? {
        quickPosition(id)?.let { return it }
        if (id.startsWith(TOWN)) {
            val town = id.removePrefix(TOWN).toIntOrNull()?.let { TownIndex.get(context).byId(it) } ?: return null
            return Triple(town.lat, town.lon, ZoneId.of(town.zone))
        }
        return null
    }

    /** A spot's name: "near Dortmund" within 50 km of a town, else its coordinates in short. */
    fun spotName(context: Context, lat: Double, lon: Double, locale: Locale, near: (String) -> String): String {
        val (town, km) = TownIndex.get(context).nearest(lat, lon)
        return if (km <= 50) near(town.name(locale)) else shortCoordinates(lat, lon)
    }

    /** "75.5°N 19.8°E", short enough for the place chip. */
    fun shortCoordinates(lat: Double, lon: Double): String =
        "%.1f°%s %.1f°%s".format(Locale.ROOT, abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W")

    /** "51.51° N, 7.47° E" */
    fun coordinates(lat: Double, lon: Double): String =
        "%.2f° %s, %.2f° %s".format(Locale.ROOT, abs(lat), if (lat >= 0) "N" else "S", abs(lon), if (lon >= 0) "E" else "W")

    /** The name shown for [id] (not "here"), in [locale]. */
    fun name(context: Context, id: String, locale: Locale, near: (String) -> String): String {
        cityById(id)?.let { return it.name(locale) }
        point(id)?.let { return spotName(context, it.first, it.second, locale, near) }
        if (id.startsWith(TOWN)) return id.removePrefix(TOWN).toIntOrNull()?.let { TownIndex.get(context).byId(it) }?.name(locale).orEmpty()
        return ""
    }
}
