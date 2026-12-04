package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold
import java.util.Locale

/**
 * A bank from a national list (data/lookup/build_banks.py): [list] is DE (Bundesbank), AT (OeNB) or
 * CH (SIX, which has Liechtenstein's too), [code] that list's number, [country] where its address is.
 */
data class Bank(val list: String, val code: String, val name: String, val postcode: String, val place: String, val country: String, val bics: List<String>) {
    val bic: String? get() = bics.firstOrNull()
    val town: String get() = "$postcode $place".trim()
    internal val foldedName = fold(name).replace(" ", "")
    internal val foldedPlace = fold(place).replace(" ", "")
}

/** One field of an IBAN after its check digits; [kind] is b bank, s branch, c account, x national check, o other. */
data class IbanField(val kind: Char, val length: Int)

data class IbanFormat(val country: String, val length: Int, val fields: List<IbanField>)

/** What a typed IBAN says; [complete] is false while it is shorter or longer than its country's. */
data class IbanReading(val iban: String, val format: IbanFormat, val complete: Boolean, val checkDigits: String, val computed: String, val parts: List<Pair<IbanField, String>>, val bank: Bank?) {
    val country: String get() = format.country
    val ok: Boolean get() = complete && checkDigits == computed
    val listed: Boolean get() = Iban.listOf(country) != null
    val grouped: String get() = iban.chunked(4).joinToString(" ")
}

/** What a typed BIC says: bank, country, place and, if given, branch; [banks] hold it in their list. */
data class BicReading(val bic: String, val banks: List<Bank>) {
    val bank: String get() = bic.take(4)
    val country: String get() = bic.substring(4, 6)
    val place: String get() = bic.substring(6, 8)
    val branch: String? get() = bic.drop(8).takeIf { it.isNotEmpty() }
}

object Iban {
    /** As a person types or pastes it, without what separates the groups. */
    fun normal(text: String): String = text.uppercase().filter { it.isLetterOrDigit() }

    /** Two letters and two digits start one; a name ("AB12") only if its country has IBANs at all. */
    fun looksLike(normal: String): Boolean = normal.length >= 4 && normal[0] in 'A'..'Z' && normal[1] in 'A'..'Z' && normal[2].isDigit() && normal[3].isDigit()

    /** The check digits ISO 13616 gives this IBAN, whatever it has in their place. */
    fun computeCheck(normal: String): String {
        val r = mod97(normal.drop(4) + normal.take(2) + "00")
        return (98 - r).toString().padStart(2, '0')
    }

    private fun mod97(s: String): Int {
        var r = 0
        for (c in s) {
            val v = Character.digit(c, 36)
            r = if (v > 9) (r * 100 + v) % 97 else (r * 10 + v) % 97
        }
        return r
    }

    /** Which bank list has this country's banks. */
    fun listOf(country: String): String? = when (country) {
        "DE" -> "DE"
        "AT" -> "AT"
        "CH", "LI" -> "CH"
        else -> null
    }

    fun read(normal: String, format: IbanFormat, banks: BankIndex): IbanReading {
        val complete = normal.length == format.length
        val parts = mutableListOf<Pair<IbanField, String>>()
        if (complete) {
            var at = 4
            for (f in format.fields) {
                parts += f to normal.substring(at, at + f.length)
                at += f.length
            }
        }
        val list = listOf(format.country)
        val code = parts.firstOrNull { it.first.kind == 'b' }?.second
        return IbanReading(normal, format, complete, normal.substring(2, 4), computeCheck(normal), parts, if (list != null && code != null) banks.find(list, code) else null)
    }
}

object Bic {
    private val SHAPE = Regex("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?")
    private val COUNTRIES by lazy { Locale.getISOCountries().toSet() }

    /** Four letters for the bank, a country that exists, two for the place, three for a branch. */
    fun looksLike(normal: String): Boolean = SHAPE.matches(normal) && normal.substring(4, 6) in COUNTRIES
}

class BankIndex(val all: List<Bank>) {
    private val byCode = all.associateBy { it.list + ":" + key(it.list, it.code) }
    private val byBic = HashMap<String, MutableList<Bank>>().also { map ->
        for (b in all) for (bic in b.bics) map.getOrPut(bic) { mutableListOf() } += b
    }

    /** The bank with this list's number; an IBAN pads Austrian and Swiss numbers to five digits. */
    fun find(list: String, code: String): Bank? = byCode["$list:" + key(list, code)]

    /** Who holds this BIC, several when a bank shares one; eight letters also find its branches' BICs. */
    fun byBic(bic: String): List<Bank> {
        if (bic.length == 11) return byBic[bic].orEmpty()
        byBic[bic + "XXX"]?.let { return it }
        return all.filter { b -> b.bics.any { it.startsWith(bic) } }
    }

    /** Banks by name or place, a list's number or a BIC's start: names that start with it first. */
    fun search(query: String, limit: Int = 200): List<Bank> {
        val f = fold(query.trim()).replace(" ", "")
        if (f.isEmpty()) return all
        val digits = f.all(Char::isDigit)
        val upper = query.trim().uppercase().replace(" ", "")
        val found = all.filter { b ->
            if (digits) key(b.list, b.code).startsWith(f.trimStart('0').ifEmpty { "0" }) || b.code.startsWith(f) || b.postcode.startsWith(f)
            else b.foldedName.contains(f) || b.foldedPlace.startsWith(f) || (upper.length >= 4 && b.bics.any { it.startsWith(upper) })
        }
        return found.sortedBy { if (it.code == f || it.foldedName.startsWith(f)) 0 else 1 }.take(limit)
    }

    private fun key(list: String, code: String) = if (list == "DE") code else code.trimStart('0')

    companion object {
        fun parse(lines: Sequence<String>) = BankIndex(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.map { c ->
                Bank(c[0], c[1], c[2], c[3], c[4], c[5], c[6].split(',').filter { it.isNotEmpty() })
            }.sortedBy { it.foldedName }.toList(),
        )

        @Volatile private var cached: BankIndex? = null

        fun get(context: Context): BankIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/banks.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

class IbanFormats(private val byCountry: Map<String, IbanFormat>) {
    operator fun get(country: String): IbanFormat? = byCountry[country]

    companion object {
        fun parse(lines: Sequence<String>) = IbanFormats(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.associate { c ->
                c[0] to IbanFormat(c[0], c[1].toInt(), c[2].split(' ').map { IbanField(it[0], it.drop(1).toInt()) })
            },
        )

        @Volatile private var cached: IbanFormats? = null

        fun get(context: Context): IbanFormats = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/iban_formats.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/** What the Banks field holds: an IBAN, a BIC, or a search over the banks. */
sealed interface BankQuery {
    data class IbanQuery(val reading: IbanReading) : BankQuery
    data class BicQuery(val reading: BicReading) : BankQuery
    data class Found(val banks: List<Bank>) : BankQuery
}

fun readBankQuery(text: String, banks: BankIndex, formats: IbanFormats): BankQuery {
    val n = Iban.normal(text)
    if (Iban.looksLike(n)) formats[n.take(2)]?.let { return BankQuery.IbanQuery(Iban.read(n, it, banks)) }
    // a word can have a BIC's shape ("BERLINER"): a held BIC wins, then the names, then the shape alone
    if (Bic.looksLike(n)) {
        val holders = banks.byBic(n)
        if (holders.isNotEmpty()) return BankQuery.BicQuery(BicReading(n, holders))
    }
    val found = banks.search(text)
    if (found.isEmpty() && Bic.looksLike(n)) return BankQuery.BicQuery(BicReading(n, emptyList()))
    return BankQuery.Found(found)
}
