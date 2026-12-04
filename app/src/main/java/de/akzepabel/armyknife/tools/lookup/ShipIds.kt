package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/** A country or region a ship identity points to: its ISO code (empty for an international organisation) and English name. */
data class ShipCountry(val iso: String, val name: String) {
    fun name(locale: Locale): String =
        if (iso.isEmpty()) name else Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { name }
}

/** A call sign series of the ITU's table (RR Appendix 42): [first] to [last], one to four characters. */
data class CallSeries(val first: String, val last: String, val country: ShipCountry) {
    val label: String get() = if (first == last) first else "$first–$last"

    fun holds(call: String): Boolean = call.length >= first.length && call.substring(0, first.length) in first..last
}

/** Kinds of MMSI, by their first digits (ITU-R M.585). */
enum class MmsiKind { SHIP, GROUP, COAST, SAR_AIRCRAFT, HANDHELD, SART, MOB, EPIRB, CRAFT, ATON }

/** Where an ENI comes from: its first digit 0 is an older Rhine vessel number, 9 an IMO number. */
enum class EniKind { PLAIN, RHINE, IMO }

/** One way to read what was typed. */
sealed class ShipId {
    data class Mmsi(val number: String, val kind: MmsiKind, val mid: String?, val countries: List<ShipCountry>) : ShipId()
    data class Imo(val number: String, val check: Int) : ShipId() {
        val valid: Boolean get() = number.last().digitToInt() == check
    }
    data class Eni(val number: String, val kind: EniKind, val countries: List<ShipCountry>, val imo: Imo?) : ShipId()
    data class Call(val call: String, val series: CallSeries) : ShipId()
    data class Mid(val mid: String, val countries: List<ShipCountry>) : ShipId()
    data class Country(val country: ShipCountry, val mids: List<String>, val calls: List<CallSeries>, val enis: List<String>) : ShipId()
}

/**
 * The tables behind ship identities: maritime identification digits, call sign series and ENI prefixes,
 * from English Wikipedia (data/lookup/build_ship_ids.py), and the formats around them.
 */
class ShipIds(
    private val mids: Map<String, List<ShipCountry>>,
    private val calls: List<CallSeries>,
    private val enis: List<Triple<Int, Int, ShipCountry>>,
) {
    fun countriesOfMid(mid: String): List<ShipCountry> = mids[mid].orEmpty()

    /** The ENI's authority, by its first three digits. */
    fun eniCountries(number: String): List<ShipCountry> {
        val p = number.take(3).toIntOrNull() ?: return emptyList()
        return enis.filter { p in it.first..it.second }.map { it.third }
    }

    /** The longest series [call] begins with (Taiwan's BM–BQ before China's B). */
    fun callSeries(call: String): CallSeries? = calls.filter { it.holds(call) }.maxByOrNull { it.first.length }

    /** Everything [query] could be: by its shape a number, a call sign, or a country's name. */
    fun read(query: String, locale: Locale): List<ShipId> {
        val q = query.trim().uppercase().replace(" ", "")
        if (q.isEmpty()) return emptyList()
        val label = LABELS.firstOrNull { q.startsWith(it) && q.length > it.length && q.drop(it.length).all(Char::isDigit) }
        val n = if (label != null) q.drop(label.length) else q
        val out = mutableListOf<ShipId>()
        if (n.all(Char::isDigit)) {
            when {
                label == "IMO" -> imo(n)?.let(out::add)
                label == "ENI" -> eni(n)?.let(out::add)
                label == "MMSI" -> mmsi(n)?.let(out::add)
                n.length == 9 -> mmsi(n)?.let(out::add)
                n.length == 7 -> imo(n)?.let(out::add)
                n.length == 8 -> eni(n)?.let(out::add)
                n.length == 3 && mids.containsKey(n) -> out += ShipId.Mid(n, mids.getValue(n))
            }
            return out
        }
        if (q.length in 2..7 && q.all(Char::isLetterOrDigit) && q.any(Char::isLetter)) callSeries(q)?.let { out += ShipId.Call(q, it) }
        val f = fold(query.trim())
        if (f.length >= 4) {
            val all = (mids.values.flatten() + calls.map { it.country } + enis.map { it.third }).distinct()
            all.filter { c -> listOf(fold(c.name(locale)), fold(c.name)).any { name -> name.startsWith(f) || name.split(' ', '-').any { it.startsWith(f) } } }
                .distinctBy { it.iso.ifEmpty { it.name } }.take(5).forEach { c ->
                    fun same(o: ShipCountry) = if (c.iso.isNotEmpty()) o.iso == c.iso else o.name == c.name
                    out += ShipId.Country(
                        c,
                        mids.filterValues { cs -> cs.any(::same) }.keys.sorted(),
                        calls.filter { same(it.country) },
                        enis.filter { same(it.third) }.map { "%03d–%03d".format(it.first, it.second) },
                    )
                }
        }
        return out
    }

    /** An MMSI's kind and country, from its first digits (ITU-R M.585); null if it isn't nine digits. */
    fun mmsi(n: String): ShipId.Mmsi? {
        if (n.length != 9 || !n.all(Char::isDigit)) return null
        val (kind, at) = when {
            n.startsWith("970") -> MmsiKind.SART to -1
            n.startsWith("972") -> MmsiKind.MOB to -1
            n.startsWith("974") -> MmsiKind.EPIRB to -1
            n.startsWith("98") -> MmsiKind.CRAFT to 2
            n.startsWith("99") -> MmsiKind.ATON to 2
            n.startsWith("111") -> MmsiKind.SAR_AIRCRAFT to 3
            n.startsWith("00") -> MmsiKind.COAST to 2
            n.startsWith("0") -> MmsiKind.GROUP to 1
            n.startsWith("8") -> MmsiKind.HANDHELD to 1
            n[0] in '2'..'7' -> MmsiKind.SHIP to 0
            else -> return null
        }
        val mid = if (at >= 0) n.substring(at, at + 3) else null
        return ShipId.Mmsi(n, kind, mid, mid?.let { mids[it] }.orEmpty())
    }

    /** An ENI's authority and origin; null if it isn't eight digits. */
    fun eni(n: String): ShipId.Eni? {
        if (n.length != 8 || !n.all(Char::isDigit)) return null
        val kind = when (n[0]) { '0' -> EniKind.RHINE; '9' -> EniKind.IMO; else -> EniKind.PLAIN }
        return ShipId.Eni(n, kind, if (kind == EniKind.IMO) emptyList() else eniCountries(n), if (kind == EniKind.IMO) imo(n.drop(1)) else null)
    }

    companion object {
        private val LABELS = listOf("MMSI", "IMO", "ENI")

        /**
         * An IMO number's check digit: the first six digits times 7 down to 2, the last digit of the sum
         * (IMO 9074729: 9×7 + 0×6 + 7×5 + 4×4 + 7×3 + 2×2 = 139). Null if it isn't seven digits.
         */
        fun imo(n: String): ShipId.Imo? {
            if (n.length != 7 || !n.all(Char::isDigit)) return null
            val sum = (0 until 6).sumOf { n[it].digitToInt() * (7 - it) }
            return ShipId.Imo(n, sum % 10)
        }

        /** Whether [query] looks like a ship identity, so a search from elsewhere opens on them. */
        fun looksLikeId(query: String): Boolean {
            val q = query.trim().uppercase().replace(" ", "")
            return LABELS.any { q.startsWith(it) && q.length > it.length && q.drop(it.length).all(Char::isDigit) }
        }

        fun parse(lines: Sequence<String>): ShipIds {
            val mids = mutableMapOf<String, MutableList<ShipCountry>>()
            val calls = mutableListOf<CallSeries>()
            val enis = mutableListOf<Triple<Int, Int, ShipCountry>>()
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t') + List(5) { "" }
                val country = ShipCountry(f[3], f[4])
                when (f[0]) {
                    "mid" -> mids.getOrPut(f[1]) { mutableListOf() }.add(country)
                    "call" -> calls += CallSeries(f[1], f[2], country)
                    "eni" -> enis += Triple(f[1].toInt(), f[2].toInt(), country)
                }
            }
            return ShipIds(mids, calls, enis)
        }

        @Volatile private var cached: ShipIds? = null

        fun get(context: Context): ShipIds = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/ship_ids.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
