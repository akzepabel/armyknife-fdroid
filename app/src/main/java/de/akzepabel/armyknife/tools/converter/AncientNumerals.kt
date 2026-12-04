package de.akzepabel.armyknife.tools.converter

/**
 * The old number systems: counting rods, Chinese numerals, Egyptian hieroglyphs, Babylonian and
 * Maya numerals. Each reads its own signs ([value]), writes a number in them ([written]) and takes
 * one keypad code at a time ([press]), keeping typed text in standard form, as Roman numerals do.
 * Keypad codes are plain characters, as the signs themselves mostly lie outside the 16-bit range:
 * - rods: '0'–'9'; Maya: '0'–'9' and 'A'–'J' for ten to nineteen
 * - Egyptian: '1'–'7' for 1, 10, 100 … 1,000,000
 * - Babylonian: '1'–'9' ones, 'a'–'e' tens (10–50), '0' an empty place, [NEXT_PLACE]
 * - Chinese: '0'–'9' (零–九), and [ZH_UNITS]' codes for 十 百 千 万 亿
 */
internal object AncientNumerals {
    const val NEXT_PLACE = ' '

    // --- counting rods ---

    /**
     * Units, hundreds… take the unit-digit rods (𝍠–𝍨), tens, thousands… the tens-digit ones (𝍩–𝍱), so
     * the forms alternate and a digit's place can be seen; an empty place is 〇. Unicode's charts and the
     * phone's font draw the unit digits lying and the tens standing.
     */
    private fun rod(d: Int, place: Int): String =
        if (d == 0) "〇" else Character.toString((if (place % 2 == 0) 0x1D360 else 0x1D369) + d - 1)

    fun rods(n: Long): String {
        val digits = n.toString()
        return digits.mapIndexed { i, c -> rod(c - '0', digits.length - 1 - i) }.joinToString("")
    }

    private fun rodDigit(cp: Int): Int? = when (cp) {
        '〇'.code -> 0
        in 0x1D360..0x1D368 -> cp - 0x1D360 + 1
        in 0x1D369..0x1D371 -> cp - 0x1D369 + 1
        else -> null
    }

    private fun rodsValue(text: String): Long? {
        if (text.isEmpty()) return null
        var v = 0L
        for (cp in text.codePoints()) v = Math.addExact(Math.multiplyExact(v, 10L), (rodDigit(cp) ?: return null).toLong())
        return v
    }

    // --- Maya ---

    /** Base 20, one sign per place (𝋠 the shell for zero to 𝋳 nineteen). */
    fun maya(n: Long): String = n.toString(20).map { Character.toString(0x1D2E0 + it.digitToInt(20)) }.joinToString("")

    private fun mayaValue(text: String): Long? {
        if (text.isEmpty()) return null
        var v = 0L
        for (cp in text.codePoints()) {
            val d = cp - 0x1D2E0
            if (d !in 0..19) return null
            v = Math.addExact(Math.multiplyExact(v, 20L), d.toLong())
        }
        return v
    }

    private fun mayaCode(code: Char): Int? = when (code) {
        in '0'..'9' -> code - '0'
        in 'A'..'J' -> code - 'A' + 10
        else -> null
    }

    // --- Egyptian ---

    /** The stroke, heel bone, coil of rope, lotus, finger, tadpole and Heh: 1 to 1,000,000. */
    val EgyptianSigns = listOf(0x133FA, 0x13386, 0x13362, 0x131BC, 0x130AD, 0x13190, 0x13068).map { Character.toString(it) }
    private val Powers = List(7) { e -> (1..e).fold(1L) { p, _ -> p * 10 } }

    fun egyptian(n: Long): String? {
        if (n !in 1..9_999_999) return null
        return (6 downTo 0).joinToString("") { e -> EgyptianSigns[e].repeat((n / Powers[e] % 10).toInt()) }
    }

    /** Each sign's power of ten, largest first; null for anything else. */
    private fun egyptianPowers(text: String): List<Int>? =
        text.codePoints().toArray().map { cp -> EgyptianSigns.indexOf(Character.toString(cp)).takeIf { it >= 0 } ?: return null }

    private fun egyptianValue(text: String): Long? {
        val powers = egyptianPowers(text)?.takeIf { it.isNotEmpty() } ?: return null
        return powers.sumOf { Powers[it] }.takeIf { egyptian(it) == text }
    }

    // --- Babylonian ---

    private val Ones = listOf(0x12415, 0x12416, 0x12417, 0x12418, 0x12419, 0x1241A, 0x12442, 0x12444, 0x12446).map { Character.toString(it) }
    private val Ten = Character.toString(0x1230B)

    /** 10 to 50; twenty is two tens, as the phone's cuneiform font has no sign of its own for it. */
    val BabylonianTens = listOf(Ten, Ten + Ten, Character.toString(0x1230D), Character.toString(0x1240F), Character.toString(0x12410))

    /** The late Babylonian sign for an empty place. */
    val Placeholder: String = Character.toString(0x12472)

    fun babylonianOnes(d: Int) = Ones[d - 1]

    private fun place(d: Int): String = if (d == 0) Placeholder else (if (d >= 10) BabylonianTens[d / 10 - 1] else "") + (if (d % 10 > 0) Ones[d % 10 - 1] else "")

    /** Base 60, places apart by a space; 1994 is 𒌍𒐗 𒌋𒐘 (33;14). */
    fun babylonian(n: Long): String? = if (n < 1) null else sexagesimal(n).joinToString(" ") { place(it) }

    fun sexagesimal(n: Long): List<Int> = digitsBase(n, 60)

    private fun digitsBase(n: Long, base: Int): List<Int> {
        val out = ArrayList<Int>()
        var left = n
        do {
            out.add(0, (left % base).toInt())
            left /= base
        } while (left > 0)
        return out
    }

    /** One place's value (0 for the empty-place sign), or null when it is no place written in order. */
    private fun placeValue(text: String): Int? {
        if (text == Placeholder) return 0
        val signs = text.codePoints().toArray().map { Character.toString(it) }
        var tens = 0
        var i = 0
        while (i < signs.size && (signs[i] == Ten || signs[i] in BabylonianTens)) {
            tens += if (signs[i] == Ten) 1 else BabylonianTens.indexOf(signs[i]) + 1
            i++
        }
        val ones = when (signs.size - i) {
            0 -> 0
            1 -> Ones.indexOf(signs[i]).takeIf { it >= 0 }?.plus(1) ?: return null
            else -> return null
        }
        return (tens * 10 + ones).takeIf { it in 1..59 && tens <= 5 }
    }

    /** The places typed so far; a place begun with "next place" and still empty doesn't count yet. */
    private fun babylonianValue(text: String): Long? {
        val places = text.trimEnd().split(' ').takeIf { it.first().isNotEmpty() } ?: return null
        var v = 0L
        places.forEachIndexed { i, p ->
            val d = placeValue(p) ?: return null
            if (i == 0 && d == 0) return null
            v = Math.addExact(Math.multiplyExact(v, 60L), d.toLong())
        }
        return v
    }

    private fun babylonianCanType(text: String, code: Char): Boolean {
        val current = text.substringAfterLast(' ')
        val first = ' ' !in text
        val d = if (current.isEmpty()) 0 else placeValue(current) ?: return false
        val full = current == Placeholder || d % 10 > 0
        return when (code) {
            in '1'..'9' -> !full
            in 'a'..'e' -> current.isEmpty()
            '0' -> current.isEmpty() && !first
            // no more places than a whole number holds
            NEXT_PLACE -> current.isNotEmpty() && (babylonianValue(text) ?: 0) < Long.MAX_VALUE / 60
            else -> false
        }
    }

    private fun babylonianToken(code: Char): String = when (code) {
        in '1'..'9' -> Ones[code - '1']
        in 'a'..'e' -> BabylonianTens[code - 'a']
        '0' -> Placeholder
        else -> " "
    }

    // --- Chinese ---

    private const val ZH_DIGITS = "零一二三四五六七八九"
    private val SectionUnits = listOf("千", "百", "十", "")

    /** The codes for 十 百 千 万 亿. */
    val ZH_UNITS = mapOf('s' to "十", 'b' to "百", 'q' to "千", 'w' to "万", 'y' to "亿")

    /** 1 to 9999 with its place words: 一千九百九十四, 一千零五, 一十 (the leading 一 is dropped only at the start). */
    private fun section(n: Int): String = buildString {
        val digits = n.toString().padStart(4, '0')
        var zero = false
        digits.forEachIndexed { i, c ->
            val d = c - '0'
            if (d == 0) {
                if (isNotEmpty()) zero = true
            } else {
                if (zero) append('零')
                zero = false
                append(ZH_DIGITS[d]).append(SectionUnits[i])
            }
        }
    }

    private fun chineseFull(n: Long): String {
        if (n == 0L) return "零"
        val sections = listOf(n % 10_000, n / 10_000 % 10_000, n / 100_000_000)
        val units = listOf("", "万", "亿")
        val out = StringBuilder()
        var gap = false
        for (i in 2 downTo 0) {
            val s = sections[i].toInt()
            if (s == 0) {
                if (out.isNotEmpty()) gap = true
                continue
            }
            if (out.isNotEmpty() && (gap || s < 1000)) out.append('零')
            out.append(section(s)).append(units[i])
            gap = false
        }
        return out.toString()
    }

    /** 0 to 999,999,999,999 in Chinese numerals (一千九百九十四, 十万零一十); null beyond. */
    fun chinese(n: Long): String? {
        if (n !in 0..999_999_999_999) return null
        return chineseFull(n).let { if (it.startsWith("一十")) it.drop(1) else it }
    }

    /** The financial form banks write against tampering: 壹仟玖佰玖拾肆. */
    fun financial(n: Long): String? = if (n !in 0..999_999_999_999) null
    else chineseFull(n).map { c -> "一二三四五六七八九十百千".indexOf(c).let { if (it < 0) c else "壹贰叁肆伍陆柒捌玖拾佰仟"[it] } }.joinToString("")

    private fun chineseValue(text: String): Long? {
        if (text.isEmpty()) return null
        var result = 0L
        var section = 0L
        var digit = 0L
        for (c in text) when (c) {
            in ZH_DIGITS -> digit = ZH_DIGITS.indexOf(c).toLong()
            '十', '百', '千' -> {
                section += (if (digit == 0L && c == '十') 1 else digit) * when (c) { '十' -> 10; '百' -> 100; else -> 1000 }
                digit = 0
            }
            '万' -> { section = (section + digit) * 10_000; digit = 0 }
            '亿' -> { result = (result + section + digit) * 100_000_000; section = 0; digit = 0 }
            else -> return null
        }
        // only the standard form: what the number is written as must be what was typed
        return (result + section + digit).takeIf { chinese(it) == text }
    }

    /** Every start of a section's standard form, as it opens a number and after 万 or 亿 (with 零 where a place is skipped). */
    private val Leading: Set<String> by lazy { prefixes((1..9999).map { chinese(it.toLong())!! }) + "零" }
    private val LeadingWhole: Set<String> by lazy { (1..9999).map { chinese(it.toLong())!! }.toSet() }
    private val SectionValues: Map<String, Int> by lazy { (1..9999).associateBy(::section) }
    private val Inner: Set<String> by lazy { prefixes((1..9999).flatMap { listOf(section(it), "零" + section(it)) }) }

    private fun prefixes(words: List<String>) = words.flatMap { w -> (1..w.length).map { w.take(it) } }.toSet()

    /** True when [text] followed by [token] is the start of a standard numeral. */
    private fun chineseCanType(text: String, token: String): Boolean {
        if (text == "零") return false
        val cut = maxOf(text.lastIndexOf('万'), text.lastIndexOf('亿'))
        val seg = text.substring(cut + 1)
        return when (token) {
            "万", "亿" -> {
                if (token == "亿" && cut >= 0 || token == "万" && text.getOrNull(cut) == '万') return false
                if (cut < 0) seg in LeadingWhole
                else {
                    // after 亿: a 万 section of a thousand or more stands as it is, a smaller one after 零
                    val s = SectionValues[seg.removePrefix("零")] ?: return false
                    if (seg.startsWith("零")) s < 1000 else s >= 1000
                }
            }
            else -> (seg + token) in if (cut < 0) Leading else Inner
        }
    }

    // --- one entry point per operation ---

    fun value(text: String, s: NumberSystem): Long? = when (s) {
        NumberSystem.RODS -> rodsValue(text)
        NumberSystem.MAYA -> mayaValue(text)
        NumberSystem.EGYPTIAN -> egyptianValue(text)
        NumberSystem.BABYLONIAN -> babylonianValue(text)
        NumberSystem.CHINESE -> chineseValue(text)
        else -> null
    }

    /** [n] in [s]'s signs, or null where it can't write it (negative numbers, Egyptian over 9,999,999). */
    fun written(n: Long, s: NumberSystem): String? = when {
        n < 0 -> null
        s == NumberSystem.RODS -> rods(n)
        s == NumberSystem.MAYA -> maya(n)
        s == NumberSystem.EGYPTIAN -> egyptian(n)
        s == NumberSystem.BABYLONIAN -> babylonian(n)
        s == NumberSystem.CHINESE -> chinese(n)
        else -> null
    }

    fun canType(text: String, s: NumberSystem, code: Char): Boolean = when (s) {
        // no leading zero; at most a whole number's worth of digits
        NumberSystem.RODS -> code in '0'..'9' && (text.isEmpty() || text != "〇" && rodsValue(text)!! <= (Long.MAX_VALUE - 9) / 10)
        NumberSystem.MAYA -> mayaCode(code) != null && (text.isEmpty() || text != maya(0) && mayaValue(text)!! <= (Long.MAX_VALUE - 19) / 20)
        NumberSystem.EGYPTIAN -> code in '1'..'7' && run {
            // largest first, each sign at most nine times
            val e = code - '1'
            val last = egyptianPowers(text)?.lastOrNull() ?: return@run true
            e < last || e == last && !text.endsWith(EgyptianSigns[e].repeat(9))
        }
        NumberSystem.BABYLONIAN -> babylonianCanType(text, code)
        NumberSystem.CHINESE -> chineseToken(code)?.let { chineseCanType(text, it) } ?: false
        else -> false
    }

    private fun chineseToken(code: Char): String? = when (code) {
        in '0'..'9' -> ZH_DIGITS[code - '0'].toString()
        else -> ZH_UNITS[code]
    }

    /** [text] with the key [code] typed, or [text] as it is when the key can't come next. */
    fun press(text: String, s: NumberSystem, code: Char): String {
        if (!canType(text, s, code)) return text
        return when (s) {
            // a rod lies down or stands up by its place, so the whole number is drawn again
            NumberSystem.RODS -> if (text.isEmpty() && code == '0') "〇" else rods((rodsValue(text) ?: 0) * 10 + (code - '0'))
            NumberSystem.MAYA -> text + Character.toString(0x1D2E0 + mayaCode(code)!!)
            NumberSystem.EGYPTIAN -> text + EgyptianSigns[code - '1']
            NumberSystem.BABYLONIAN -> text + babylonianToken(code)
            NumberSystem.CHINESE -> text + chineseToken(code)
            else -> text
        }
    }

    /** [text] with its last sign taken away (a whole number of rods drawn again). */
    fun delete(text: String, s: NumberSystem): String = when {
        text.isEmpty() -> text
        s == NumberSystem.RODS -> rodsValue(text)?.let { if (it < 10) "" else rods(it / 10) } ?: ""
        else -> text.substring(0, text.offsetByCodePoints(text.length, -1))
    }

    /**
     * How [n] is made up: "1·10³ + 9·10² + 9·10 + 4" for rods, "33 ; 14 = 33·60 + 14" for the
     * Babylonians, "𓆼 + 𓍢×9 + 𓎆×9 + 𓏺×4 = 1000 + 900 + 90 + 4" for the Egyptians, the financial
     * form for Chinese. Empty where [s] can't write [n].
     */
    fun spelled(n: Long, s: NumberSystem, placeValues: (Long, Int) -> String): String {
        if (written(n, s) == null) return ""
        return when (s) {
            NumberSystem.RODS -> placeValues(n, 10)
            NumberSystem.MAYA -> digitsBase(n, 20).joinToString(" ; ") + " = " + placeValues(n, 20)
            NumberSystem.BABYLONIAN -> sexagesimal(n).joinToString(" ; ") + " = " + placeValues(n, 60)
            NumberSystem.EGYPTIAN -> {
                val parts = (6 downTo 0).mapNotNull { e -> (n / Powers[e] % 10).toInt().takeIf { it > 0 }?.let { e to it } }
                parts.joinToString(" + ") { (e, k) -> EgyptianSigns[e] + if (k > 1) "×$k" else "" } + " = " +
                    parts.joinToString(" + ") { (e, k) -> (Powers[e] * k).toString() }
            }
            NumberSystem.CHINESE -> financial(n)!!
            else -> ""
        }
    }
}
