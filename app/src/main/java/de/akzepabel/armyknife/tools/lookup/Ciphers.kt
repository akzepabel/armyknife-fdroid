package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Base64
import kotlin.math.ln

/** What a cipher needs besides the text: nothing, a shift, a keyword, or a number of rails. */
enum class CipherKey { NONE, SHIFT, KEYWORD, RAILS }

/**
 * The simple ciphers riddles, escape rooms and geocaches use. Letter ciphers work on A–Z and keep
 * case; anything else (digits, umlauts, punctuation) goes through as it is, except where a cipher
 * writes letters as numbers or symbols, which leave out what they can't write.
 */
enum class Cipher(val id: String, val key: CipherKey) {
    CAESAR("caesar", CipherKey.SHIFT),
    ROT13("rot13", CipherKey.NONE),
    ATBASH("atbash", CipherKey.NONE),
    VIGENERE("vigenere", CipherKey.KEYWORD),
    A1Z26("a1z26", CipherKey.NONE),
    KEYPAD("keypad", CipherKey.NONE),
    POLYBIUS("polybius", CipherKey.NONE),
    TAP("tap", CipherKey.NONE),
    BACON("bacon", CipherKey.NONE),
    PIGPEN("pigpen", CipherKey.NONE),
    RUNES("runes", CipherKey.NONE),
    OGHAM("ogham", CipherKey.NONE),
    HIEROGLYPHS("hieroglyphs", CipherKey.NONE),
    RAIL_FENCE("railfence", CipherKey.RAILS),
    REVERSE("reverse", CipherKey.NONE),
    ROT47("rot47", CipherKey.NONE),
    BASE64("base64", CipherKey.NONE),
    BINARY("binary", CipherKey.NONE),
    HEX("hex", CipherKey.NONE),
    DECIMAL("decimal", CipherKey.NONE),
    ;

    /** The old script it is written in, for the ones that are. */
    val script: OldScript?
        get() = when (this) {
            RUNES -> OldScript.RUNES
            OGHAM -> OldScript.OGHAM
            HIEROGLYPHS -> OldScript.HIEROGLYPHS
            else -> null
        }

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

object Ciphers {
    /** [text] in [c]; [shift] for Caesar (1–25), [keyword] for Vigenère, [rails] for the rail fence (2–10). */
    fun encode(c: Cipher, text: String, shift: Int = 3, keyword: String = "", rails: Int = 3): String = when (c) {
        Cipher.CAESAR -> shift(text, shift)
        Cipher.ROT13 -> shift(text, 13)
        Cipher.ATBASH -> atbash(text)
        Cipher.VIGENERE -> vigenere(text, keyword, 1)
        Cipher.A1Z26 -> words(text).joinToString(" ") { w -> w.mapNotNull(::index).joinToString("-") { (it + 1).toString() } }
        Cipher.KEYPAD -> words(text).joinToString(" 0 ") { w -> w.mapNotNull(::keypad).joinToString(" ") }
        Cipher.POLYBIUS -> words(text).joinToString(" / ") { w -> w.mapNotNull { square(it, POLYBIUS) }.joinToString(" ") { (r, k) -> "$r$k" } }
        Cipher.TAP -> words(text).joinToString(" / ") { w -> w.mapNotNull { square(it, TAP) }.joinToString("  ") { (r, k) -> "·".repeat(r) + " " + "·".repeat(k) } }
        Cipher.BACON -> words(text).joinToString(" / ") { w -> w.mapNotNull(::index).joinToString(" ") { bacon(it) } }
        Cipher.PIGPEN -> words(text).joinToString(" ") { w -> w.filter { index(it) != null }.uppercase() }
        Cipher.RUNES, Cipher.OGHAM, Cipher.HIEROGLYPHS -> c.script!!.write(text)
        Cipher.RAIL_FENCE -> railFence(text, rails.coerceIn(2, 10))
        Cipher.REVERSE -> reverse(text)
        Cipher.ROT47 -> rot47(text)
        Cipher.BASE64 -> Base64.getEncoder().encodeToString(text.toByteArray())
        Cipher.BINARY -> text.toByteArray().joinToString(" ") { (it.toInt() and 0xFF).toString(2).padStart(8, '0') }
        Cipher.HEX -> text.toByteArray().joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
        Cipher.DECIMAL -> text.toByteArray().joinToString(" ") { (it.toInt() and 0xFF).toString() }
    }

    /** [text] read back from [c]; null when it isn't written in it (not Base64, a byte out of range). */
    fun decode(c: Cipher, text: String, shift: Int = 3, keyword: String = "", rails: Int = 3): String? = when (c) {
        Cipher.CAESAR -> shift(text, -shift)
        Cipher.ROT13 -> shift(text, 13)
        Cipher.ATBASH -> atbash(text)
        Cipher.VIGENERE -> vigenere(text, keyword, -1)
        Cipher.A1Z26 -> numbers(text) { n -> if (n in 1..26) 'A' + (n - 1) else '?' }
        Cipher.KEYPAD -> keypadDecode(text)
        Cipher.POLYBIUS -> squareDecode(text, POLYBIUS)
        Cipher.TAP -> tapDecode(text)
        Cipher.BACON -> baconDecode(text)
        Cipher.PIGPEN -> text.uppercase()
        Cipher.RUNES, Cipher.OGHAM, Cipher.HIEROGLYPHS -> c.script!!.read(text)
        Cipher.RAIL_FENCE -> railFenceBack(text, rails.coerceIn(2, 10))
        Cipher.REVERSE -> reverse(text)
        Cipher.ROT47 -> rot47(text)
        Cipher.BASE64 -> runCatching { Base64.getDecoder().decode(text.filterNot(Char::isWhitespace)) }.getOrNull()?.let(::utf8)
        Cipher.BINARY -> bytes(text, "01", 8, 2)
        Cipher.HEX -> bytes(text.replace(Regex("0[xX]"), " "), "0123456789abcdefABCDEF", 2, 16)
        Cipher.DECIMAL -> Regex("\\d+").findAll(text).map { it.value.toIntOrNull() ?: 256 }.toList()
            .takeIf { it.isNotEmpty() && it.all { b -> b in 0..255 } }?.let { utf8(ByteArray(it.size) { i -> it[i].toByte() }) }
    }

    // --- letters ---

    private fun index(c: Char): Int? = c.uppercaseChar().takeIf { it in 'A'..'Z' }?.let { it - 'A' }

    private fun words(text: String) = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    fun shift(text: String, k: Int): String = text.map { c ->
        when (c) {
            in 'A'..'Z' -> 'A' + Math.floorMod(c - 'A' + k, 26)
            in 'a'..'z' -> 'a' + Math.floorMod(c - 'a' + k, 26)
            else -> c
        }
    }.joinToString("")

    private fun atbash(text: String) = text.map { c ->
        when (c) {
            in 'A'..'Z' -> 'Z' - (c - 'A')
            in 'a'..'z' -> 'z' - (c - 'a')
            else -> c
        }
    }.joinToString("")

    /** The keyword's letters shift the text's letters in turn; other characters don't use one up. */
    private fun vigenere(text: String, keyword: String, sign: Int): String {
        val key = keyword.uppercase().filter { it in 'A'..'Z' }
        if (key.isEmpty()) return text
        var i = 0
        return text.map { c ->
            if (index(c) == null) c else shift(c.toString(), sign * (key[i++ % key.length] - 'A'))[0]
        }.joinToString("")
    }

    private fun rot47(text: String) = text.map { c -> if (c.code in 33..126) Char(33 + (c.code - 33 + 47) % 94) else c }.joinToString("")

    private fun reverse(text: String): String = text.codePoints().toArray().reversedArray().let { String(it, 0, it.size) }

    // --- letters as numbers ---

    /** Each word's numbers as letters, words a space apart. */
    private fun numbers(text: String, letter: (Int) -> Char): String =
        words(text.replace('/', ' ')).joinToString(" ") { w -> Regex("\\d+").findAll(w).joinToString("") { letter(it.value.toIntOrNull() ?: 0).toString() } }

    private val KEYS = listOf("ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")

    /** Pressed as on an old phone: H is 4 twice ("44"). */
    private fun keypad(c: Char): String? {
        val u = c.uppercaseChar()
        KEYS.forEachIndexed { k, letters -> letters.indexOf(u).takeIf { it >= 0 }?.let { return (k + 2).toString().repeat(it + 1) } }
        return null
    }

    /** "44 33 555 555 666 0 …": each run of one key is a letter, 0 a space. */
    private fun keypadDecode(text: String): String = buildString {
        Regex("(\\d)\\1*").findAll(text).forEach { m ->
            val d = m.value[0] - '0'
            when {
                d == 0 -> append(' ')
                d in 2..9 -> KEYS[d - 2].let { append(it[(m.value.length - 1) % it.length]) }
                else -> append('?')
            }
        }
    }.trim()

    /** 5 × 5: the Polybius square shares I and J, the tap code C and K. */
    private const val POLYBIUS = "ABCDEFGHIKLMNOPQRSTUVWXYZ"
    private const val TAP = "ABCDEFGHIJLMNOPQRSTUVWXYZ"

    private fun square(c: Char, grid: String): Pair<Int, Int>? {
        val u = c.uppercaseChar().let { if (grid == POLYBIUS && it == 'J') 'I' else if (grid == TAP && it == 'K') 'C' else it }
        val i = grid.indexOf(u).takeIf { it >= 0 } ?: return null
        return i / 5 + 1 to i % 5 + 1
    }

    /** Pairs of digits, row then column ("23 15 31 31 34"), words a slash apart. */
    private fun squareDecode(text: String, grid: String): String = text.split('/').joinToString(" ") { w ->
        w.filter { it in '1'..'5' }.chunked(2).filter { it.length == 2 }.joinToString("") { p -> grid[(p[0] - '1') * 5 + (p[1] - '1')].toString() }
    }.trim()

    /** Taps as groups of dots (or digits): row taps, then column taps. */
    private fun tapDecode(text: String): String {
        val dots = Regex("[·.•*]+").findAll(text).map { it.value.length }.toList()
        if (dots.isEmpty()) return squareDecode(text, TAP)
        return text.split('/').joinToString(" ") { w ->
            Regex("[·.•*]+").findAll(w).map { it.value.length.coerceAtMost(5) }.chunked(2).filter { it.size == 2 }
                .joinToString("") { (r, k) -> TAP[(r - 1) * 5 + (k - 1)].toString() }
        }.trim()
    }

    /** Bacon's cipher with a code of its own for every letter (I and J, U and V apart): A = AAAAA, B = AAAAB … */
    private fun bacon(i: Int) = (0 until 5).joinToString("") { b -> if (i shr (4 - b) and 1 == 1) "B" else "A" }

    private fun baconDecode(text: String): String = text.split('/').joinToString(" ") { w ->
        w.uppercase().filter { it == 'A' || it == 'B' }.chunked(5).filter { it.length == 5 }
            .joinToString("") { g -> g.fold(0) { n, c -> n * 2 + (if (c == 'B') 1 else 0) }.let { if (it < 26) ('A' + it).toString() else "?" } }
    }.trim()

    // --- the rail fence: the letters written in a zigzag over the rails, read off rail by rail ---

    private fun railOf(i: Int, rails: Int): Int {
        val cycle = 2 * (rails - 1)
        val p = i % cycle
        return if (p < rails) p else cycle - p
    }

    private fun railFence(text: String, rails: Int): String =
        (0 until rails).joinToString("") { r -> text.indices.filter { railOf(it, rails) == r }.map { text[it] }.joinToString("") }

    private fun railFenceBack(text: String, rails: Int): String {
        val order = (0 until rails).flatMap { r -> text.indices.filter { railOf(it, rails) == r } }
        val out = CharArray(text.length)
        order.forEachIndexed { k, i -> out[i] = text[k] }
        return String(out)
    }

    // --- bytes ---

    private fun bytes(text: String, digits: String, width: Int, radix: Int): String? {
        val groups = text.split(Regex("[^$digits]+")).filter { it.isNotEmpty() }
            .flatMap { if (it.length > width) it.chunked(width) else listOf(it) }
        if (groups.isEmpty()) return null
        val values = groups.map { it.toIntOrNull(radix) ?: 256 }
        if (values.any { it > 255 }) return null
        return utf8(ByteArray(values.size) { values[it].toByte() })
    }

    /** Only text that is proper UTF-8, with nothing unprintable but line breaks and tabs. */
    private fun utf8(b: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(b)).toString().takeIf { s -> s.none { it.isISOControl() && it != '\n' && it != '\t' && it != '\r' } }
    } catch (_: CharacterCodingException) {
        null
    }

    // --- guessing ---

    /** One reading of a ciphertext: how it was read, the text, how much it looks like a language (higher is more). */
    data class Reading(val cipher: Cipher, val key: Int, val text: String, val score: Double, val german: Boolean)

    /**
     * Every keyless reading of [text], and every Caesar shift and rail count up to 6, ranked by how
     * much each looks like English or German text: the average log-likelihood of its letters under
     * [freq] (letter, English %, German %). Readings with few letters, or not much more than
     * symbols, come last or not at all.
     */
    fun guess(text: String, freq: LetterFrequencies): List<Reading> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<Reading>()
        fun add(c: Cipher, key: Int, s: String?) {
            if (s.isNullOrBlank() || s.trim() == text.trim()) return
            val (score, german) = freq.score(s)
            if (score > Double.NEGATIVE_INFINITY) out += Reading(c, key, s, score, german)
        }
        for (k in 1..25) add(if (k == 13) Cipher.ROT13 else Cipher.CAESAR, k, shift(text, -k))
        for (r in 2..6) add(Cipher.RAIL_FENCE, r, railFenceBack(text, r))
        listOf(Cipher.ATBASH, Cipher.REVERSE, Cipher.ROT47, Cipher.A1Z26, Cipher.KEYPAD, Cipher.POLYBIUS, Cipher.TAP, Cipher.BACON,
            Cipher.RUNES, Cipher.OGHAM, Cipher.HIEROGLYPHS, Cipher.BASE64, Cipher.BINARY, Cipher.HEX, Cipher.DECIMAL).forEach { c -> add(c, 0, decode(c, text)) }
        return out.sortedByDescending { it.score }.distinctBy { it.text }
    }
}

/** How often each letter a–z occurs in English and German text, in percent (assets/lookup/letterfreq.tsv). */
class LetterFrequencies(private val en: DoubleArray, private val de: DoubleArray) {
    /** The better of the two languages' average log-probability per letter, and whether that's German; −∞ for too few letters. */
    fun score(s: String): Pair<Double, Boolean> {
        var n = 0
        var other = 0
        var e = 0.0
        var d = 0.0
        for (c in s) {
            val i = c.lowercaseChar() - 'a'
            when {
                i in 0..25 -> { n++; e += ln(en[i] / 100); d += ln(de[i] / 100) }
                c.isLetterOrDigit() || c in "?!.,;:-'\"()" -> other++
                !c.isWhitespace() -> other += 2
            }
        }
        if (n < 3) return Double.NEGATIVE_INFINITY to false
        // symbols and question marks in place of letters: it was no reading of this
        val penalty = 3.0 * other / (n + other)
        return (maxOf(e, d) / n - penalty) to (d > e)
    }

    companion object {
        fun parse(lines: Sequence<String>): LetterFrequencies {
            val en = DoubleArray(26) { 0.01 }
            val de = DoubleArray(26) { 0.01 }
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t')
                val i = f[0][0] - 'a'
                if (i in 0..25) { en[i] = f[1].toDouble(); de[i] = f[2].toDouble() }
            }
            return LetterFrequencies(en, de)
        }

        @Volatile private var cached: LetterFrequencies? = null

        fun get(context: Context): LetterFrequencies = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/letterfreq.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
