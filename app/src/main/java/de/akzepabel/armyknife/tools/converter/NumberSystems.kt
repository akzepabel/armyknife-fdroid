package de.akzepabel.armyknife.tools.converter

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import androidx.compose.ui.text.font.FontFamily
import de.akzepabel.armyknife.tools.calculator.groupThousands
import de.akzepabel.armyknife.ui.theme.MayanNumerals
import kotlin.math.abs

/**
 * A way of writing whole numbers. Duodecimal writes ten and eleven as A and B, hexadecimal ten to
 * fifteen as A–F; binary and hexadecimal come in groups of four digits, as programmers read them.
 * The ones with a [radix] are written in digits (with a sign and their [short] name after them);
 * Roman numerals and the old systems after them in their own signs ([AncientNumerals]).
 */
enum class NumberSystem(val id: String, val radix: Int, @param:StringRes val label: Int, @param:StringRes val short: Int) {
    BIN("bin", 2, R.string.base_bin, R.string.base_bin_short),
    OCT("oct", 8, R.string.base_oct, R.string.base_oct_short),
    DEC("dec", 10, R.string.base_dec, R.string.base_dec_short),
    DUO("duo", 12, R.string.base_duo, R.string.base_duo_short),
    HEX("hex", 16, R.string.base_hex, R.string.base_hex_short),
    ROMAN("roman", 0, R.string.base_roman, R.string.base_roman_short),
    CHINESE("chinese", 0, R.string.base_chinese, R.string.base_chinese_short),
    RODS("rods", 0, R.string.base_rods, R.string.base_rods_short),
    EGYPTIAN("egyptian", 0, R.string.base_egyptian, R.string.base_egyptian_short),
    BABYLONIAN("babylonian", 0, R.string.base_babylonian, R.string.base_babylonian_short),
    MAYA("maya", 0, R.string.base_maya, R.string.base_maya_short),
    ;

    /** Written in digits, with a sign; the others are signs of their own and have no negative numbers. */
    val digits: Boolean get() = radix > 0

    /** The font for signs the app's fonts lack; the system's fonts have all others. */
    val font: FontFamily? get() = if (this == MAYA) MayanNumerals else null

    /** Counting rods, Chinese, Egyptian, Babylonian and Maya numerals. */
    val ancient: Boolean get() = radix == 0 && this != ROMAN

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

/**
 * Whole numbers typed in one system and read in another. Typed text has no grouping ("7CA",
 * "−1010"); Roman numerals are typed in their standard form only, the thousands from 4000 on with
 * a bar over them (a combining overline after the letter): I̅V̅ is 4000, M̅ a million.
 */
object NumberSystems {
    /** The keypad's codes beyond digits and A–F. Roman letters are lower case, barred ones upper case. */
    const val CLEAR = '∅'
    const val DELETE = '<'
    const val SIGN = '±'
    const val SWAP = 'S'
    const val BAR = '̅'

    /** What a cleared input reads: the systems in signs start empty. */
    fun empty(s: NumberSystem) = if (s.digits) "0" else ""

    /** The number [text] stands for, or null when it is no number yet (a Roman numeral half typed). */
    fun value(text: String, s: NumberSystem): Long? {
        if (s == NumberSystem.ROMAN) return romanValue(text)
        if (s.ancient) return AncientNumerals.value(text, s)
        val neg = text.startsWith('−')
        val digits = text.removePrefix("−")
        if (digits.isEmpty()) return null
        return digits.toLongOrNull(s.radix)?.let { if (neg) -it else it }
    }

    /** [n] as typed text in [s]; "" where [s] can't write it (Roman numerals outside 1 to 3,999,999). */
    fun typed(n: Long?, s: NumberSystem): String = when {
        n == null -> empty(s)
        s == NumberSystem.ROMAN -> roman(n) ?: ""
        s.ancient -> AncientNumerals.written(n, s) ?: ""
        else -> (if (n < 0) "−" else "") + abs(n).toString(s.radix).uppercase()
    }

    /** [n] for reading: grouped, "—" where [s] can't write it. */
    fun shown(n: Long?, s: NumberSystem): String {
        if (n == null) return "—"
        if (s == NumberSystem.ROMAN) return roman(n) ?: "—"
        if (s.ancient) return AncientNumerals.written(n, s) ?: "—"
        val digits = abs(n).toString(s.radix).uppercase()
        val grouped = when (s) {
            NumberSystem.BIN, NumberSystem.HEX -> digits.reversed().chunked(4).joinToString(" ").reversed()
            NumberSystem.DEC -> groupThousands(digits)
            else -> digits
        }
        return (if (n < 0) "−" else "") + grouped
    }

    /** True when [code] is a digit or letter [s] has and, for the systems in signs, one that can come next. */
    fun canType(text: String, s: NumberSystem, code: Char): Boolean = when {
        s == NumberSystem.ROMAN -> romanToken(code)?.let { romanPrefix(text + it) } ?: false
        s.ancient -> AncientNumerals.canType(text, s, code)
        else -> digitOf(code)?.let { it < s.radix } ?: false
    }

    /** One keypad press; a key that can't be typed leaves the text as it is. */
    fun press(text: String, s: NumberSystem, code: Char): String = when (code) {
        CLEAR -> empty(s)
        DELETE -> when {
            s.ancient -> AncientNumerals.delete(text, s)
            text.endsWith(BAR) -> text.dropLast(2)
            else -> text.dropLast(1).let { if (s.digits && (it.isEmpty() || it == "−")) "0" else it }
        }
        SIGN -> when {
            !s.digits || text == "0" -> text
            text.startsWith('−') -> text.drop(1)
            else -> "−$text"
        }
        else -> when {
            !canType(text, s, code) -> text
            s == NumberSystem.ROMAN -> text + romanToken(code)
            s.ancient -> AncientNumerals.press(text, s, code)
            text == "0" -> code.toString()
            text == "−0" -> "−$code"
            // no more digits than a whole number holds
            else -> (text + code).takeIf { value(it, s) != null } ?: text
        }
    }

    /**
     * How [n] is made up in [s]: "7·16² + 12·16 + 10", or the Roman numeral's parts
     * "M + CM + XC + IV = 1000 + 900 + 90 + 4". Empty for decimal, and where it would run too long.
     */
    fun spelled(n: Long, s: NumberSystem): String {
        if (s == NumberSystem.DEC) return ""
        if (s.ancient) return AncientNumerals.spelled(n, s) { v, base -> placeValues(v, base) }
        if (s == NumberSystem.ROMAN) {
            if (roman(n) == null) return ""
            // the barred thousands as one part, and a letter written over again as one (CCC = 300)
            val bar = if (n >= 4000) listOf(roman(n)!!.let { r -> r.substring(0, r.lastIndexOf(BAR) + 1) } to n / 1000 * 1000) else emptyList()
            val parts = bar + romanParts(if (n >= 4000) n % 1000 else n)
            return parts.joinToString(" + ") { it.first } + " = " + parts.joinToString(" + ") { groupThousands(it.second.toString()).replace('\u2009', '\u202F') }
        }
        val sum = placeValues(abs(n), s.radix)
        return if (n < 0 && sum.isNotEmpty()) "−($sum)" else sum
    }

    /** "7·16² + 12·16 + 10": each digit of [n] (not negative) at its place; empty for 0 and where it runs too long. */
    private fun placeValues(n: Long, radix: Int): String {
        val ds = ArrayList<Int>()
        var left = n
        do {
            ds.add(0, (left % radix).toInt())
            left /= radix
        } while (left > 0)
        val terms = ds.mapIndexedNotNull { i, d ->
            val e = ds.size - 1 - i
            when {
                d == 0 -> null
                e == 0 -> d.toString()
                else -> (if (d == 1) "" else "$d·") + radix + (if (e > 1) superscript(e) else "")
            }
        }
        return if (terms.isEmpty() || terms.size > 8) "" else terms.joinToString(" + ")
    }

    // --- Roman numerals ---

    private val Numerals = listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")

    /**
     * 1 to 3,999,999 in Roman numerals (MCMXCIV). From 4000 on, the thousands are written with a bar
     * over them, the vinculum, which takes them times 1000: 4000 is I̅V̅, 1,000,000 M̅. Null outside.
     */
    fun roman(n: Long): String? {
        if (n !in 1..3_999_999) return null
        if (n < 4000) return plainRoman(n.toInt())
        val bar = plainRoman((n / 1000).toInt()).map { "$it$BAR" }.joinToString("")
        return bar + (if (n % 1000 > 0) plainRoman((n % 1000).toInt()) else "")
    }

    private fun plainRoman(n: Int): String = buildString {
        var left = n
        for ((value, letters) in Numerals) while (left >= value) {
            append(letters)
            left -= value
        }
    }

    /** The parts a numeral adds up from, with their values: ("CCC", 300), ("XC", 90). */
    private fun romanParts(n: Long): List<Pair<String, Long>> {
        var left = n.toInt()
        val out = ArrayList<Pair<String, Long>>()
        for ((value, letters) in Numerals) {
            val times = left / value
            if (times == 0) continue
            out += letters.repeat(times) to (value * times).toLong()
            left -= value * times
        }
        return out
    }

    /** Every standard numeral up to 3999, and every start of one. */
    private val PlainValues: Map<String, Int> by lazy { (1..3999).associateBy(::plainRoman) }
    private val PlainStarts: Set<String> by lazy { PlainValues.keys.flatMap { r -> (1..r.length).map { r.take(it) } }.toSet() }
    private val SmallStarts: Set<String> by lazy { PlainValues.filterValues { it < 1000 }.keys.flatMap { r -> (1..r.length).map { r.take(it) } }.toSet() }

    private fun romanToken(code: Char): String? = when (code) {
        in "ivxlcdm" -> code.uppercaseChar().toString()
        in "IVXLCDM" -> "$code$BAR"
        else -> null
    }

    /** The barred letters at the start (without their bars) and the plain ones after; null when a bar comes after a plain letter. */
    private fun splitBars(text: String): Pair<String, String>? {
        val bar = StringBuilder()
        var i = 0
        while (i + 1 < text.length && text[i + 1] == BAR) {
            bar.append(text[i])
            i += 2
        }
        val rest = text.substring(i)
        if (BAR in rest) return null
        return bar.toString() to rest
    }

    /** True when [text] is a standard numeral, or the start of one. */
    private fun romanPrefix(text: String): Boolean {
        val (bar, plain) = splitBars(text) ?: return false
        return when {
            bar.isEmpty() -> plain in PlainStarts
            // the barred thousands start a numeral of 4000 or more; plain letters after them stay under 1000
            plain.isEmpty() -> bar in PlainStarts
            else -> (PlainValues[bar] ?: 0) >= 4 && plain in SmallStarts
        }
    }

    private fun romanValue(text: String): Long? {
        val (bar, plain) = splitBars(text) ?: return null
        if (bar.isEmpty()) return PlainValues[plain]?.toLong()
        val thousands = PlainValues[bar]?.takeIf { it >= 4 } ?: return null
        val rest = if (plain.isEmpty()) 0 else PlainValues[plain]?.takeIf { it < 1000 } ?: return null
        return thousands * 1000L + rest
    }

    private fun digitOf(code: Char): Int? = when (code) {
        in '0'..'9' -> code - '0'
        in 'A'..'F' -> code - 'A' + 10
        else -> null
    }

    private fun superscript(n: Int) = n.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
}
