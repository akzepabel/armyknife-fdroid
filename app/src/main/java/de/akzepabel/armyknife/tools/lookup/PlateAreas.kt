package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.ui.map.MapShape
import java.io.DataInputStream

/**
 * The outlines of German districts and French départements (BKG VG2500, IGN Admin Express; see
 * data/lookup/plate_areas.py), by key: "D:05570", "F:40". [far] areas (overseas) aren't used to
 * fit the country's map.
 */
class PlateAreas(val all: Map<String, MapShape>, val far: Set<String>) {
    /** The area under a spot of the map, among [keys]. */
    fun at(lat: Double, lon: Double, keys: Collection<String>): String? = keys.firstOrNull { all[it]?.contains(lat, lon) == true }

    companion object {
        fun parse(input: java.io.InputStream): PlateAreas {
            val data = DataInputStream(input.buffered())
            val all = LinkedHashMap<String, MapShape>()
            val far = HashSet<String>()
            while (data.available() > 0) {
                val key = ByteArray(data.readUnsignedByte()).also(data::readFully).toString(Charsets.UTF_8)
                if (data.readUnsignedByte() and 1 != 0) far += key
                val rings = List(data.readUnsignedShort()) {
                    val n = data.readUnsignedShort()
                    val lon = FloatArray(n)
                    val lat = FloatArray(n)
                    var x = data.readInt()
                    var y = data.readInt()
                    for (i in 0 until n) {
                        if (i > 0) {
                            x += data.readShort()
                            y += data.readShort()
                        }
                        lon[i] = x / 1e4f
                        lat[i] = y / 1e4f
                    }
                    MapShape.Ring(lon, lat)
                }
                all[key] = MapShape(key, rings)
            }
            return PlateAreas(all, far)
        }

        @Volatile private var cached: PlateAreas? = null

        fun get(context: Context): PlateAreas = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/areas.bin").use(::parse).also { cached = it }
        }
    }
}

/**
 * The few facts shown with a German or French code's area, from Wikidata (data/lookup/plate_areas.py):
 * its name, capital, inhabitants and km² (0 when unknown), and its Wikipedia articles' titles.
 */
data class AreaFacts(val key: String, val name: String, val capital: String, val people: Long, val km2: Long, val wikiDe: String, val wikiEn: String) {
    /** The article in German when [german] and there is one, else in English. */
    fun wikipedia(german: Boolean): String? = when {
        german && wikiDe.isNotEmpty() -> "de" to wikiDe
        wikiEn.isNotEmpty() -> "en" to wikiEn
        wikiDe.isNotEmpty() -> "de" to wikiDe
        else -> null
    }?.let { (lang, title) -> "https://$lang.wikipedia.org/wiki/" + java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8") }

    companion object {
        @Volatile private var cached: Map<String, AreaFacts>? = null

        fun all(context: Context): Map<String, AreaFacts> = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/areas.tsv").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.map { line ->
                    val f = line.split('\t') + List(7) { "" }
                    AreaFacts(f[0], f[1], f[2], f[3].toLongOrNull() ?: 0, f[4].toLongOrNull() ?: 0, f[5], f[6])
                }.associateBy { it.key }
            }.also { cached = it }
        }
    }
}
