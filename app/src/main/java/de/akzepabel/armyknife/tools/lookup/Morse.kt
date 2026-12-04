package de.akzepabel.armyknife.tools.lookup

/** International Morse code (ITU-R M.1677), plus the German umlauts and ß. */
object Morse {
    val letters: Map<Char, String> = linkedMapOf(
        'A' to "·−", 'B' to "−···", 'C' to "−·−·", 'D' to "−··", 'E' to "·", 'F' to "··−·", 'G' to "−−·", 'H' to "····",
        'I' to "··", 'J' to "·−−−", 'K' to "−·−", 'L' to "·−··", 'M' to "−−", 'N' to "−·", 'O' to "−−−", 'P' to "·−−·",
        'Q' to "−−·−", 'R' to "·−·", 'S' to "···", 'T' to "−", 'U' to "··−", 'V' to "···−", 'W' to "·−−", 'X' to "−··−",
        'Y' to "−·−−", 'Z' to "−−··",
        '1' to "·−−−−", '2' to "··−−−", '3' to "···−−", '4' to "····−", '5' to "·····",
        '6' to "−····", '7' to "−−···", '8' to "−−−··", '9' to "−−−−·", '0' to "−−−−−",
    )

    private val more: Map<Char, String> = mapOf(
        'Ä' to "·−·−", 'Ö' to "−−−·", 'Ü' to "··−−", 'ß' to "···−−··",
        '.' to "·−·−·−", ',' to "−−··−−", '?' to "··−−··", '\'' to "·−−−−·", '/' to "−··−·", '(' to "−·−−·", ')' to "−·−−·−",
        ':' to "−−−···", '=' to "−···−", '+' to "·−·−·", '-' to "−····−", '"' to "·−··−·", '@' to "·−−·−·",
    )

    fun code(c: Char): String? = if (c == 'ß') more['ß'] else c.uppercaseChar().let { letters[it] ?: more[it] }

    /** Each character with its code (null if Morse has none); spaces become word breaks (" ", ""). */
    fun encode(text: String): List<Pair<Char, String?>> =
        text.trim().replace(Regex("\\s+"), " ").map { c -> if (c == ' ') ' ' to "" else c.uppercaseChar() to code(c) }

    private val back: Map<String, Char> by lazy { (letters + more).entries.associate { (c, code) -> code to c } }

    /** The character [code] stands for ("···" → S), or null when Morse has none. */
    fun charOf(code: String): Char? = back[code]

    /**
     * Typed or pasted code as (character or null, its code): . and - count as · and −, a space ends
     * a letter, and / or more than one space a word, which comes out as (' ', "/").
     */
    fun read(code: String): List<Pair<Char?, String>> {
        val out = mutableListOf<Pair<Char?, String>>()
        val normal = code.map { c -> if (c in ".•*") '·' else if (c in "-_–—") '−' else c }.joinToString("")
        for (word in normal.trim().split(Regex("\\s*[/|]\\s*|\\s{2,}"))) {
            val letters = word.split(' ').filter { it.isNotEmpty() }
            if (letters.isEmpty()) continue
            if (out.isNotEmpty()) out += ' ' to "/"
            letters.forEach { out += charOf(it) to it }
        }
        return out
    }

    /** Milliseconds of one unit (a dit) at [wpm] words a minute ("PARIS" timing). */
    fun unitMs(wpm: Int) = 1200L / wpm.coerceIn(1, 60)

    /**
     * What to send, in order: (on, units, index of the character in [encode]). A dit is 1 unit,
     * a dah 3; gaps are 1 inside a character, 3 between characters and 7 between words.
     * Characters without a code are skipped.
     */
    fun steps(text: String): List<Triple<Boolean, Int, Int>> {
        val out = mutableListOf<Triple<Boolean, Int, Int>>()
        encode(text).forEachIndexed { i, (c, code) ->
            if (c == ' ') {
                // a word break replaces the letter gap before it
                if (out.isNotEmpty() && !out.last().first) out[out.lastIndex] = Triple(false, 7, out.last().third)
                return@forEachIndexed
            }
            if (code.isNullOrEmpty()) return@forEachIndexed
            code.forEachIndexed { j, s ->
                out += Triple(true, if (s == '·') 1 else 3, i)
                out += Triple(false, if (j < code.lastIndex) 1 else 3, i)
            }
        }
        if (out.isNotEmpty() && !out.last().first) out.removeAt(out.lastIndex)
        return out
    }
}
