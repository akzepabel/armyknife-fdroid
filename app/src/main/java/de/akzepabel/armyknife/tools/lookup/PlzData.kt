package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.ui.map.MapShape
import java.io.DataInputStream
import java.text.Normalizer
import java.util.Locale

/**
 * German Gemeinden, PLZ and Vorwahlen, which belong together, and a spot inside each (OpenStreetMap,
 * the Bundesnetzagentur's Vorwahlen; data/plz/build_plz.py). Indices point into the other tables.
 */
class PlzPlaces(
    val date: String,
    val landName: Map<String, String>,
    val kreisKey: Array<String>,
    val kreisName: Array<String>,
    val gemAgs: Array<String>,
    val gemName: Array<String>,
    val gemKreis: IntArray,
    val gemLat: IntArray,
    val gemLon: IntArray,
    val gemPlz: Array<IntArray>,
    val gemOnb: Array<IntArray>,
    val plzCode: IntArray,
    val plzOrt: Array<String>,
    val plzLat: IntArray,
    val plzLon: IntArray,
    val plzGem: Array<IntArray>,
    val plzOnb: Array<IntArray>,
    val onbCode: Array<String>,
    val onbName: Array<String>,
    val onbGem: Array<IntArray>,
    val onbPlz: Array<IntArray>,
) {
    /** "85435" with its leading zero kept: "01067". */
    fun plz(i: Int) = plzCode[i].toString().padStart(5, '0')

    /** "08122" */
    fun vorwahl(i: Int) = "0" + onbCode[i]

    fun land(gem: Int) = landName[gemAgs[gem].take(2)].orEmpty()

    fun kreis(gem: Int) = kreisName[gemKreis[gem]]

    /** A city that is its own district (München, Berlin): its Kreis is itself. */
    fun kreisfrei(gem: Int) = gemAgs[gem].endsWith("000")

    fun plzIndex(code: String): Int = code.toIntOrNull()?.let { java.util.Arrays.binarySearch(plzCode, it) }?.takeIf { it >= 0 } ?: -1

    fun onbIndex(digits: String): Int = onbCode.indexOf(digits.removePrefix("0"))

    /** The post's place name of a PLZ ("Erding"), else its first Gemeinde's. */
    fun plzPlace(i: Int) = plzOrt[i].ifEmpty { plzGem[i].firstOrNull()?.let { gemName[it] }.orEmpty() }

    companion object {
        fun parse(input: java.io.InputStream): PlzPlaces {
            val d = DataInputStream(input.buffered(1 shl 16))
            check(String(ByteArray(4).also(d::readFully)) == "PLZ1")
            val date = d.readUTF()
            fun ints(n: Int, read: () -> Int) = IntArray(n) { read() }
            val lands = LinkedHashMap<String, String>()
            repeat(d.readUnsignedByte()) { lands[d.readUTF()] = d.readUTF() }
            val nk = d.readUnsignedShort()
            val kKey = arrayOfNulls<String>(nk)
            val kName = arrayOfNulls<String>(nk)
            for (i in 0 until nk) { kKey[i] = d.readUTF(); kName[i] = d.readUTF() }
            val ng = d.readUnsignedShort()
            val ags = arrayOfNulls<String>(ng)
            val gName = arrayOfNulls<String>(ng)
            val gKreis = IntArray(ng)
            val gLat = IntArray(ng)
            val gLon = IntArray(ng)
            val gPlz = arrayOfNulls<IntArray>(ng)
            val gOnb = arrayOfNulls<IntArray>(ng)
            for (i in 0 until ng) {
                ags[i] = d.readUTF(); gName[i] = d.readUTF(); gKreis[i] = d.readUnsignedShort()
                gLat[i] = d.readInt(); gLon[i] = d.readInt()
                gPlz[i] = ints(d.readUnsignedByte(), d::readUnsignedShort)
                gOnb[i] = ints(d.readUnsignedByte(), d::readUnsignedShort)
            }
            val np = d.readUnsignedShort()
            val pCode = IntArray(np)
            val pOrt = arrayOfNulls<String>(np)
            val pLat = IntArray(np)
            val pLon = IntArray(np)
            val pGem = arrayOfNulls<IntArray>(np)
            val pOnb = arrayOfNulls<IntArray>(np)
            for (i in 0 until np) {
                pCode[i] = d.readInt(); pOrt[i] = d.readUTF(); pLat[i] = d.readInt(); pLon[i] = d.readInt()
                pGem[i] = ints(d.readUnsignedByte(), d::readUnsignedShort)
                pOnb[i] = ints(d.readUnsignedByte(), d::readUnsignedShort)
            }
            val no = d.readUnsignedShort()
            val oCode = arrayOfNulls<String>(no)
            val oName = arrayOfNulls<String>(no)
            val oGem = arrayOfNulls<IntArray>(no)
            val oPlz = arrayOfNulls<IntArray>(no)
            for (i in 0 until no) {
                oCode[i] = d.readUTF(); oName[i] = d.readUTF()
                oGem[i] = ints(d.readUnsignedShort(), d::readUnsignedShort)
                oPlz[i] = ints(d.readUnsignedShort(), d::readUnsignedShort)
            }
            @Suppress("UNCHECKED_CAST")
            return PlzPlaces(
                date, lands, kKey as Array<String>, kName as Array<String>, ags as Array<String>, gName as Array<String>, gKreis, gLat, gLon,
                gPlz as Array<IntArray>, gOnb as Array<IntArray>, pCode, pOrt as Array<String>, pLat, pLon, pGem as Array<IntArray>, pOnb as Array<IntArray>,
                oCode as Array<String>, oName as Array<String>, oGem as Array<IntArray>, oPlz as Array<IntArray>,
            )
        }

        @Volatile private var cached: PlzPlaces? = null

        fun get(context: Context): PlzPlaces = cached ?: synchronized(this) {
            cached ?: context.assets.open("plz/places.bin").use(::parse).also { cached = it }
        }
    }
}

/** A street in a Gemeinde: its PLZ (more than one where its house numbers decide), its Vorwahl, and its middle. */
class PlzStreet(val name: String, val gem: Int, val plz: IntArray, val onb: Int, val lat: Double, val lon: Double)

/**
 * Every named street in Germany, sorted by [plzFold] for a search by the start of its name; each name
 * with the Gemeinden that have it (data/plz/build_plz.py, streets.bin).
 */
class PlzStreets(private val names: ByteArray, private val nameAt: IntArray, private val data: ByteArray, private val dataAt: IntArray, private val places: PlzPlaces) {
    val size get() = nameAt.size

    fun name(i: Int): String {
        val at = nameAt[i]
        return String(names, at + 1, names[at].toInt() and 0xFF, Charsets.UTF_8)
    }

    /** The first name whose key is not below [key]. */
    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (plzFold(name(mid)) < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** The names starting with [key] (folded), at most [limit]. */
    fun namesStarting(key: String, limit: Int): List<Int> {
        if (key.isEmpty()) return emptyList()
        val out = ArrayList<Int>()
        var i = lowerBound(key)
        while (i < size && out.size < limit && plzFold(name(i)).startsWith(key)) out += i++
        return out
    }

    /** The streets of the name [i], one per Gemeinde. */
    fun streets(i: Int): List<PlzStreet> {
        val name = name(i)
        var at = dataAt[i]
        fun varint(): Int {
            var v = 0
            var shift = 0
            while (true) {
                val b = data[at++].toInt() and 0xFF
                v = v or ((b and 0x7F) shl shift)
                if (b < 0x80) return v
                shift += 7
            }
        }
        fun zig(): Int = varint().let { (it ushr 1) xor -(it and 1) }
        val n = varint()
        var g = 0
        return List(n) {
            g += varint()
            val gp = places.gemPlz[g]
            val plz = if (gp.size > 1) IntArray(varint()) { gp[varint()] } else gp.copyOf()
            val go = places.gemOnb[g]
            val onb = if (go.size > 1) go.getOrElse(varint()) { go[0] } else go.firstOrNull() ?: -1
            val lat = places.gemLat[g] / 1e5 + zig() / 1e4
            val lon = places.gemLon[g] / 1e5 + zig() / 1e4
            PlzStreet(name, g, plz, onb, lat, lon)
        }
    }

    /** How many streets (Gemeinden) the name [i] has. */
    fun streetCount(i: Int): Int {
        var at = dataAt[i]
        var v = 0
        var shift = 0
        while (true) {
            val b = data[at++].toInt() and 0xFF
            v = v or ((b and 0x7F) shl shift)
            if (b < 0x80) return v
            shift += 7
        }
    }

    /**
     * Writes the Gemeinden of the name [i]'s streets into [out] (at least [streetCount] long) and returns
     * how many. Reads only the Gemeinde numbers, building no [PlzStreet]s.
     */
    fun gems(i: Int, out: IntArray): Int {
        var at = dataAt[i]
        fun varint(): Int {
            var v = 0
            var shift = 0
            while (true) {
                val b = data[at++].toInt() and 0xFF
                v = v or ((b and 0x7F) shl shift)
                if (b < 0x80) return v
                shift += 7
            }
        }
        val n = varint()
        var g = 0
        for (k in 0 until n) {
            g += varint()
            out[k] = g
            if (places.gemPlz[g].size > 1) repeat(varint()) { varint() }
            if (places.gemOnb[g].size > 1) varint()
            varint(); varint()
        }
        return n
    }

    companion object {
        fun parse(input: java.io.InputStream, places: PlzPlaces): PlzStreets {
            val all = input.readBytes()
            check(String(all, 0, 4) == "STR1")
            val n = ((all[4].toInt() and 0xFF) shl 24) or ((all[5].toInt() and 0xFF) shl 16) or ((all[6].toInt() and 0xFF) shl 8) or (all[7].toInt() and 0xFF)
            val nameAt = IntArray(n)
            var at = 8
            for (i in 0 until n) {
                nameAt[i] = at
                at += 1 + (all[at].toInt() and 0xFF)
            }
            // where each name's streets start: walk them once, as their length depends on the Gemeinden
            val dataAt = IntArray(n)
            fun varint(): Int {
                var v = 0
                var shift = 0
                while (true) {
                    val b = all[at++].toInt() and 0xFF
                    v = v or ((b and 0x7F) shl shift)
                    if (b < 0x80) return v
                    shift += 7
                }
            }
            for (i in 0 until n) {
                dataAt[i] = at
                var g = 0
                repeat(varint()) {
                    g += varint()
                    if (places.gemPlz[g].size > 1) repeat(varint()) { varint() }
                    if (places.gemOnb[g].size > 1) varint()
                    varint(); varint()
                }
            }
            return PlzStreets(all, nameAt, all, dataAt, places)
        }

        @Volatile private var cached: PlzStreets? = null

        fun get(context: Context): PlzStreets = cached ?: synchronized(this) {
            cached ?: context.assets.open("plz/streets.bin").use { parse(it, PlzPlaces.get(context)) }.also { cached = it }
        }
    }
}

/** The outlines of the PLZ areas and the Gemeinden, by PLZ code and AGS. */
class PlzShapes(val plz: Map<String, MapShape>, val gem: Map<String, MapShape>) {
    companion object {
        @Volatile private var cached: PlzShapes? = null

        fun get(context: Context): PlzShapes = cached ?: synchronized(this) {
            cached ?: PlzShapes(
                context.assets.open("plz/plz_shapes.bin").use(PlateAreas::parse).all,
                context.assets.open("plz/gem_shapes.bin").use(PlateAreas::parse).all,
            ).also { cached = it }
        }
    }
}

/**
 * The search key of a name, as data/plz/build_plz.py sorts by: lower case without accents, ß as ss,
 * "straße" and "str." alike, letters and digits only. "Str. des 17. Juni" → "strdes17juni".
 */
fun plzFold(s: String): String {
    val lower = s.lowercase(Locale.ROOT).replace("ß", "ss")
    val plain = Normalizer.normalize(lower, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.replace("strasse", "str")
    val out = StringBuilder(plain.length)
    for (c in plain) if (c in 'a'..'z' || c in '0'..'9') out.append(c)
    return out.toString()
}
