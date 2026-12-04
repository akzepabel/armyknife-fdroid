package de.akzepabel.armyknife.home

import de.akzepabel.armyknife.tools.converter.MeasureUnit
import de.akzepabel.armyknife.tools.converter.NumberSystem
import de.akzepabel.armyknife.tools.converter.NumberSystems
import de.akzepabel.armyknife.tools.converter.UnitCategory
import de.akzepabel.armyknife.tools.converter.UnitGroup
import de.akzepabel.armyknife.tools.converter.Units
import de.akzepabel.armyknife.tools.lookup.Cipher
import de.akzepabel.armyknife.tools.colour.ColourNames
import de.akzepabel.armyknife.tools.colour.Rgb
import de.akzepabel.armyknife.tools.worldclock.fold

/** Where a search hit leads: a navigation route, once [prepare] has set the tool up (a tab, a sum). */
class SearchTarget(val route: String, val prepare: () -> Unit = {})

/** A conversion typed on home: "5 ft in cm", "180 lb", "350 °F". [targets] has the asked-for unit first. */
data class TypedConversion(val value: Double, val from: MeasureUnit, val targets: List<MeasureUnit>, val category: UnitCategory)

/** An amount typed on home in a currency: "100 USD". [targets] has the asked-for currency first. */
data class TypedCurrency(val amount: Double, val from: String, val targets: List<String>)

/** A whole number typed on home in a number system: "255 in hex", "0xFF", "MCMXCIV". [targets] has the asked-for system first. */
data class TypedNumber(val value: Long, val from: NumberSystem, val targets: List<NumberSystem>)

/** A text to read in a cipher, typed on home: "rot13 uryyb", "caesar 3 khoor", "atbash svool". */
data class CipherCommand(val cipher: Cipher, val shift: Int, val text: String)

/** What home's search understands besides names: sums and unit conversions. Pure, so it is unit-tested. */
object HomeSearch {
    /** #BB1E10, rgb(187,30,16) or a RAL number: unmistakably colours. */
    fun colour(query: String, names: ColourNames): Rgb? =
        Rgb.parseSearch(query) ?: names.ral(query)?.rgb

    private val cipherQuery = Regex("^(rot ?13|rot ?47|atbash|caesar|cäsar|caesar-?chiffre)(?:\\s+(\\d{1,2}))?\\s+(.+)$", RegexOption.IGNORE_CASE)

    /** The cipher's name first, a shift for Caesar (3 if none), then the text. */
    fun cipher(query: String): CipherCommand? {
        val m = cipherQuery.matchEntire(query.trim()) ?: return null
        val name = m.groupValues[1].lowercase().replace(" ", "")
        val c = when {
            name == "rot13" -> Cipher.ROT13
            name == "rot47" -> Cipher.ROT47
            name == "atbash" -> Cipher.ATBASH
            else -> Cipher.CAESAR
        }
        val shift = m.groupValues[2].toIntOrNull()
        if (c != Cipher.CAESAR && shift != null) return null
        if (shift != null && shift !in 1..25) return null
        return CipherCommand(c, shift ?: 3, m.groupValues[3])
    }

    private val conversion = Regex("^([-−]?[0-9][0-9.,]*)\\s*(.+?)(?:\\s+(?:in|to|into|nach|zu|→|->|=)\\s+(.+))?$")
    private val sumChars = Regex("^[0-9.,\\s+\\-−*×xX÷/()%]+$")
    // an operator between two numbers, so "+43" or "-5" alone is no sum
    private val binary = Regex("[0-9)%]\\s*[+\\-−*×xX÷/]\\s*[0-9(]")

    /** Units people write in words, beyond the symbols and the units' own names. */
    private val aliases = mapOf(
        "c" to "c", "°c" to "c", "f" to "f", "°f" to "f",
        "inches" to "in", "feet" to "ft", "miles" to "mi", "pounds" to "lb", "lbs" to "lb", "kph" to "kmh",
        "pitches" to "pitch", "fussballfeld" to "pitch", "fussballfelder" to "pitch", "fußballfeld" to "pitch", "fußballfelder" to "pitch",
        "football pitch" to "pitch", "football pitches" to "pitch",
    )

    /** Where a unit has none of the category's default pair as its counterpart: the units people convert it to. */
    private val common = mapOf(
        "ft" to listOf("cm", "m"), "in" to listOf("cm"), "yd" to listOf("m"), "mi" to listOf("km"), "m" to listOf("ft"), "cm" to listOf("in"),
        "lb" to listOf("kg"), "oz" to listOf("g"), "g" to listOf("oz"),
        "mph" to listOf("kmh"), "kn" to listOf("kmh"), "gal" to listOf("l"), "floz" to listOf("ml"), "cup" to listOf("ml"),
        "psi" to listOf("bar"), "bar" to listOf("psi"), "hp" to listOf("kw"), "ps" to listOf("kw"), "kw" to listOf("ps"),
        "pitch" to listOf("m2", "ha"), "saarland" to listOf("km2", "pitch"), "km2" to listOf("mi2", "saarland"),
    )

    /**
     * "12 × 3.5" as calculator text ("12×3.5"), or null when [query] is no sum. With [decimalComma]
     * a ',' is the decimal point (German), otherwise it groups thousands and is dropped.
     */
    fun sum(query: String, decimalComma: Boolean): String? {
        val s = query.trim()
        if (!sumChars.matches(s) || !binary.containsMatchIn(s)) return null
        return buildString {
            for (c in s) when (c) {
                ' ' -> Unit
                ',' -> if (decimalComma) append('.')
                '*', 'x', 'X' -> append('×')
                '/' -> append('÷')
                '-' -> append('−')
                else -> append(c)
            }
        }
    }

    /**
     * "5 ft in cm", "180 lb", "350 °F": the value, its unit and the units to show it in, or null.
     * [names] gives each unit's names in both languages, folded ("foot", "fuß").
     */
    fun conversion(query: String, decimalComma: Boolean, names: (MeasureUnit) -> List<String> = { emptyList() }): TypedConversion? =
        // while the target is still being typed ("5 ft in", "5 ft in c"), the conversion so far
        typed(query.trim(), decimalComma, names) ?: query.trim().replace(unfinished, "").let { if (it != query.trim()) typed(it, decimalComma, names) else null }

    private val unfinished = Regex("\\s+(?:in|to|into|nach|zu|→|->|=)(?:\\s+\\S*)?$")

    private fun typed(query: String, decimalComma: Boolean, names: (MeasureUnit) -> List<String>): TypedConversion? {
        val m = conversion.matchEntire(query) ?: return null
        val value = number(m.groupValues[1], decimalComma) ?: return null
        val fromAll = units(m.groupValues[2], names)
        val toText = m.groupValues[3]
        if (toText.isNotEmpty()) {
            val toAll = units(toText, names)
            // the likeliest pair of one category: everyday units before printers' and historic ones
            val pair = fromAll.flatMap { f -> toAll.filter { it != f && category(it) == category(f) }.map { f to it } }
                .minByOrNull { (f, t) -> rank(f) + rank(t) } ?: return null
            // the asked-for unit, then the others people convert it to
            val (from, to) = pair
            return TypedConversion(value, from, (listOf(to) + usual(from)).distinct(), category(from))
        }
        val from = fromAll.minByOrNull(::rank) ?: return null
        val targets = usual(from)
        if (targets.isEmpty()) return null
        return TypedConversion(value, from, targets, category(from))
    }

    private fun usual(from: MeasureUnit): List<MeasureUnit> {
        val cat = category(from)
        return (common[from.id] ?: listOf(if (from.id == cat.defaultFrom) cat.defaultTo else cat.defaultFrom))
            .mapNotNull { cat.unit(it) }.filter { it != from }
    }

    private val money = Regex("^(?:([^\\d\\s−-]{1,3})\\s*)?([-−]?[0-9][0-9.,]*)\\s*(\\S*)(?:\\s+(?:in|to|into|nach|zu|→|->|=)\\s*(.*))?$")

    /** Currency signs and words people type for a code. */
    private val currencyWords = mapOf(
        "€" to "EUR", "euro" to "EUR", "euros" to "EUR", "$" to "USD", "us$" to "USD", "dollar" to "USD", "dollars" to "USD",
        "£" to "GBP", "¥" to "JPY", "yen" to "JPY", "fr" to "CHF", "fr." to "CHF", "franken" to "CHF", "zł" to "PLN", "kč" to "CZK",
    )

    /** The usual ones, offered after the home currency. */
    private val usualCurrencies = listOf("EUR", "USD", "GBP", "CHF", "JPY")

    /**
     * "100 USD", "100 $ in €", "€ 50", "50 chf nach eur": the amount, its currency and the ones to
     * show it in (the asked-for one, else [home]'s, then the usual ones), or null. Only the codes in
     * [known] (the stored rates) count.
     */
    fun currency(query: String, decimalComma: Boolean, known: Set<String>, home: String): TypedCurrency? {
        val m = money.matchEntire(query.trim()) ?: return null
        val (sign, num, after, target) = m.destructured
        if (sign.isNotEmpty() && after.isNotEmpty()) return null
        val from = code(sign.ifEmpty { after }, known) ?: return null
        val amount = number(num, decimalComma) ?: return null
        val asked = if (target.isBlank()) null else code(target, known)
        if (target.isNotBlank() && asked == null && target.trim().length >= 3) return null
        val targets = (listOfNotNull(asked, home.takeIf { it in known }) + usualCurrencies.filter { it in known })
            .distinct().filter { it != from }.take(3)
        return if (targets.isEmpty()) null else TypedCurrency(amount, from, targets)
    }

    private fun code(text: String, known: Set<String>): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val c = currencyWords[t.lowercase()] ?: t.uppercase()
        return c.takeIf { it.length == 3 && it in known }
    }

    private fun number(text: String, decimalComma: Boolean): Double? {
        val t = text.replace('−', '-').let { if (decimalComma) it.replace(',', '.') else it.replace(",", "") }
        return t.toDoubleOrNull()
    }

    private val systemWords = mapOf(
        NumberSystem.BIN to listOf("bin", "binary", "binar", "dual"),
        NumberSystem.OCT to listOf("oct", "octal", "okt", "oktal"),
        NumberSystem.DEC to listOf("dec", "decimal", "dez", "dezimal"),
        NumberSystem.DUO to listOf("duo", "duodecimal", "duodezimal"),
        NumberSystem.HEX to listOf("hex", "hexadecimal", "hexadezimal"),
        NumberSystem.ROMAN to listOf("roman", "romisch", "rom", "roman numerals", "romische zahlen", "romische zahl"),
        NumberSystem.CHINESE to listOf("chinese", "chinesisch", "chinese numerals", "chinesische zahlen"),
        NumberSystem.RODS to listOf("rods", "counting rods", "stabchen", "zahlstabchen"),
        NumberSystem.EGYPTIAN to listOf("egyptian", "agyptisch", "hieroglyphs", "hieroglyphen", "egyptian numerals", "agyptische zahlen"),
        NumberSystem.BABYLONIAN to listOf("babylonian", "babylonisch", "babylonian numerals", "babylonische zahlen", "sumerian", "sumerisch"),
        NumberSystem.MAYA to listOf("maya", "mayan", "maya numerals", "maya-zahlen", "mayazahlen"),
    )
    private val numberQuery = Regex("^(0[xbo])?([-−]?[0-9a-zA-Z]+)(?:\\s+([a-zA-ZäöüÄÖÜ]+))?(?:\\s+(?:in|to|into|nach|als|→|->|=)\\s+(.+))?$")
    private val romanCapitals = Regex("^[MDCLXVI]{3,}$")

    private fun system(word: String): NumberSystem? = fold(word.trim()).let { w -> systemWords.entries.firstOrNull { w in it.value }?.key }

    /**
     * "255 in hex", "ff hex in dec", "1010 bin", "0xFF", "0b1010", or a Roman numeral in capitals
     * (three letters at least, the standard form: "MCMXCIV"); null for anything else. A bare number
     * names no system, so "255" alone is none.
     */
    fun numberSystem(query: String): TypedNumber? {
        val q = query.trim()
        if (romanCapitals.matches(q)) {
            val v = NumberSystems.value(q, NumberSystem.ROMAN) ?: return null
            return TypedNumber(v, NumberSystem.ROMAN, listOf(NumberSystem.DEC, NumberSystem.HEX, NumberSystem.BIN))
        }
        val m = numberQuery.matchEntire(q) ?: return null
        val (prefix, digits, named, target) = m.destructured
        val fromPrefix = when (prefix.lowercase()) { "0x" -> NumberSystem.HEX; "0b" -> NumberSystem.BIN; "0o" -> NumberSystem.OCT; else -> null }
        val fromNamed = if (named.isEmpty()) null else system(named) ?: return null
        if (fromPrefix != null && fromNamed != null) return null
        val asked = if (target.isEmpty()) null else system(target) ?: return null
        if (fromPrefix == null && fromNamed == null && asked == null) return null
        val from = fromPrefix ?: fromNamed ?: NumberSystem.DEC
        val text = if (from == NumberSystem.ROMAN) digits.uppercase() else digits.uppercase().replace('-', '−')
        val v = NumberSystems.value(text, from) ?: return null
        val targets = (listOfNotNull(asked) + listOf(NumberSystem.DEC, NumberSystem.HEX, NumberSystem.BIN, NumberSystem.OCT, NumberSystem.ROMAN))
            .distinct().filter { it != from && NumberSystems.typed(v, it).isNotEmpty() }.take(4)
        return if (targets.isEmpty()) null else TypedNumber(v, from, targets)
    }

    /** Every plain unit [text] can mean: by symbol ("ft", "°C"), id, a word for it, or its name. */
    private fun units(text: String, names: (MeasureUnit) -> List<String>): List<MeasureUnit> {
        val raw = text.trim().replace(Regex("°\\s+"), "°")
        val f = fold(raw)
        val id = aliases[f]
        return Units.all.flatMap { it.units }.filter { u ->
            u.compound == null && (u.symbol == raw || fold(u.symbol) == f || u.id == f || u.id == id || f in names(u))
        }
    }

    private fun category(u: MeasureUnit): UnitCategory = Units.all.first { u in it.units }

    private fun rank(u: MeasureUnit): Int = when (u.group) {
        UnitGroup.Print, UnitGroup.Historic -> 1
        else -> 0
    }
}

/** True when [label] or one of its words starts with the folded query [f]. */
internal fun matchesWord(label: String, f: String): Boolean {
    return SearchMatch.rank(label, f) != SearchMatch.MISS
}
