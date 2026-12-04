package de.akzepabel.armyknife.tools.lookup

import kotlin.math.cos
import kotlin.math.hypot

/** What a search in PLZ und Vorwahlen finds: a PLZ, a Vorwahl, a Gemeinde or a street in one. */
sealed interface PlzHit {
    data class Code(val plz: Int) : PlzHit
    data class Vorwahl(val onb: Int) : PlzHit
    data class Place(val gem: Int) : PlzHit
    class Street(val street: PlzStreet) : PlzHit
}

/**
 * The answer to a query: a [card] when it names one thing (a whole PLZ or Vorwahl), and [rows] to
 * pick from; [streetName] heads a list of one street's towns, [inPlz] a PLZ's own streets; [total]
 * counts them all, though only the first rows are listed.
 */
class PlzResult(val card: PlzHit?, val rows: List<PlzHit>, val streetName: String? = null, val inPlz: Int = -1, val total: Int = rows.size)

/** Which streets each Gemeinde has, built once on the first PLZ that lists its streets. */
class PlzStreetsByPlace(val start: IntArray, val names: IntArray) {
    companion object {
        @Volatile private var cached: PlzStreetsByPlace? = null

        fun get(places: PlzPlaces, streets: PlzStreets): PlzStreetsByPlace = cached ?: synchronized(this) {
            cached ?: build(places.gemName.size, streets).also { cached = it }
        }

        /** Two passes over the Gemeinde numbers only: count per Gemeinde, then fill; no streets or boxed pairs built. */
        internal fun build(gemCount: Int, streets: PlzStreets): PlzStreetsByPlace {
            val start = IntArray(gemCount + 1)
            val buf = IntArray((0 until streets.size).maxOfOrNull(streets::streetCount) ?: 0)
            for (i in 0 until streets.size) {
                val n = streets.gems(i, buf)
                for (k in 0 until n) start[buf[k] + 1]++
            }
            for (g in 0 until gemCount) start[g + 1] += start[g]
            val fill = start.copyOf()
            val names = IntArray(start[gemCount])
            for (i in 0 until streets.size) {
                val n = streets.gems(i, buf)
                for (k in 0 until n) names[fill[buf[k]]++] = i
            }
            return PlzStreetsByPlace(start, names)
        }
    }
}

private const val MAX_ROWS = 500

/** Kilometres between two spots, near enough for ordering towns. */
internal fun roughKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
    hypot((lon2 - lon1) * cos(Math.toRadians((lat1 + lat2) / 2)), lat2 - lat1) * 111.2

/** A PLZ's card, with its streets in the Gemeinden it reaches. */
private fun plzWithStreets(p: Int, places: PlzPlaces, streets: PlzStreets?): PlzResult {
    val rows = if (streets == null) emptyList() else {
        val byPlace = PlzStreetsByPlace.get(places, streets)
        places.plzGem[p].flatMap { g ->
            (byPlace.start[g] until byPlace.start[g + 1]).flatMap { k -> streets.streets(byPlace.names[k]).filter { it.gem == g && p in it.plz } }
        }.sortedBy { plzFold(it.name) }.map { PlzHit.Street(it) }
    }
    return PlzResult(PlzHit.Code(p), rows, inPlz = p)
}

/**
 * Reads [query]: five digits are a PLZ (with its streets), fewer the PLZ starting so; a leading 0 a
 * Vorwahl (a whole phone number finds its Vorwahl); words a Gemeinde or a street, "Lindenweg Erding"
 * or "Lindenweg 85435" a street in a place. Streets come nearest first when [near] (lat, lon) is known.
 */
fun searchPlz(query: String, places: PlzPlaces, streets: PlzStreets?, near: Pair<Double, Double>?): PlzResult {
    val q = query.trim()
    if (q.isEmpty()) return PlzResult(null, emptyList())
    if (q.all { it.isDigit() || it == ' ' || it == '/' || it == '-' }) {
        val digits = q.filter(Char::isDigit)
        if (digits.isEmpty()) return PlzResult(null, emptyList())
        if (digits.startsWith("0") && digits.length >= 2) {
            val rest = digits.drop(1)
            // Vorwahlen don't start one another, so the longest that starts the number is its
            val whole = (minOf(rest.length, 5) downTo 1).firstNotNullOfOrNull { n -> places.onbIndex(rest.take(n)).takeIf { it >= 0 } }
            // PLZ in Saxony and Thuringia start with 0 too: 01067 Dresden
            val plz = if (digits.length == 5) places.plzIndex(digits) else -1
            val plzRows = if (digits.length < 5) places.plzCode.indices.filter { places.plz(it).startsWith(digits) }.map { PlzHit.Code(it) } else emptyList()
            if (whole != null && plz >= 0) {
                return if (places.vorwahl(whole) == digits) PlzResult(PlzHit.Vorwahl(whole), listOf(PlzHit.Code(plz)))
                else PlzResult(PlzHit.Code(plz), listOf(PlzHit.Vorwahl(whole)))
            }
            if (plz >= 0) return plzWithStreets(plz, places, streets)
            if (whole != null) return PlzResult(PlzHit.Vorwahl(whole), plzRows.take(MAX_ROWS))
            val rows = places.onbCode.indices.filter { places.onbCode[it].startsWith(rest) }.map { PlzHit.Vorwahl(it) } + plzRows
            return PlzResult(null, rows.take(MAX_ROWS))
        }
        if (digits.length == 5) {
            val p = places.plzIndex(digits)
            return if (p < 0) PlzResult(null, emptyList()) else plzWithStreets(p, places, streets)
        }
        if (digits.length > 5) return PlzResult(null, emptyList())
        val rows = places.plzCode.indices.filter { places.plz(it).startsWith(digits) }.take(MAX_ROWS).map { PlzHit.Code(it) }
        return PlzResult(null, rows)
    }

    val words = q.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
    val key = plzFold(q)
    if (key.isEmpty()) return PlzResult(null, emptyList())
    val placesFound = places.gemName.indices.filter { plzFold(places.gemName[it]).startsWith(key) }
        .sortedWith(compareBy({ plzFold(places.gemName[it]) != key }, { places.gemName[it].length }, { places.gemName[it] }))
        .take(100).map { PlzHit.Place(it) }

    fun order(list: List<PlzStreet>): List<PlzStreet> = if (near != null) {
        list.sortedBy { roughKm(near.first, near.second, it.lat, it.lon) }
    } else list.sortedWith(compareBy({ plzFold(it.name) }, { places.gemName[it.gem] }))

    var found: List<PlzStreet> = emptyList()
    if (streets != null) {
        // "Lindenweg Erding", "Lindenweg 85435": the street, then where
        for (k in words.size - 1 downTo 1) {
            val streetKey = plzFold(words.take(k).joinToString(" "))
            val placeWords = words.drop(k).joinToString(" ")
            if (streetKey.length < 2) continue
            val plz = placeWords.takeIf { it.length == 5 && it.all(Char::isDigit) }?.let(places::plzIndex) ?: -1
            val placeKey = plzFold(placeWords)
            if (plz < 0 && placeKey.length < 2) continue
            fun fits(s: PlzStreet) = if (plz >= 0) plz in s.plz else
                plzFold(places.gemName[s.gem]).startsWith(placeKey) || plzFold(places.kreis(s.gem)).let { it.startsWith(placeKey) || it.removePrefix("landkreis").startsWith(placeKey) } ||
                    s.plz.any { plzFold(places.plzOrt[it]).startsWith(placeKey) }
            val hits = streets.namesStarting(streetKey, 60).flatMap { streets.streets(it) }.filter(::fits)
            if (hits.isNotEmpty()) { found = hits; break }
        }
        if (found.isEmpty() && key.length >= 3) {
            val names = streets.namesStarting(key, 60)
            // "Lindenweg" is that street, not also "Lindenwegle"
            val exact = names.filter { plzFold(streets.name(it)) == key }
            found = (exact.ifEmpty { names }).flatMap { streets.streets(it) }
        }
    }
    val streetRows = order(found).take(MAX_ROWS).map { PlzHit.Street(it) }
    val rows = placesFound + streetRows
    val oneName = found.firstOrNull()?.name?.takeIf { n -> found.all { plzFold(it.name) == plzFold(n) } }
    return PlzResult(rows.singleOrNull(), rows, streetName = oneName.takeIf { placesFound.isEmpty() }, total = placesFound.size + found.size)
}
