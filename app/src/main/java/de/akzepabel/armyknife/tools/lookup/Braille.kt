package de.akzepabel.armyknife.tools.lookup

/**
 * Uncontracted braille both ways, as Unicode braille cells: German Vollschrift (the code table in
 * German Wikipedia's "Brailleschrift", after the DBSV's "Das System der deutschen Blindenschrift")
 * with its own cells for ä ö ü ß and the sound groups au eu ei äu ie ch sch st, and Unified English
 * Braille grade 1 (English Wikipedia's "English Braille", after the ICEB's rules). Numbers are the
 * number sign and a–j; German leaves capitals unmarked, English marks them with dot 6.
 */
object Braille {
    /** The cell with these dots ("145" is d). */
    fun cell(dots: String): Char = (0x2800 + dots.sumOf { 1 shl (it - '1') }).toChar()

    /** A cell's dots, "145"; empty for the blank cell. */
    fun dots(cell: Char): String = (1..6).filter { (cell.code - 0x2800) and (1 shl (it - 1)) != 0 }.joinToString("")

    fun isCell(c: Char) = c in '⠀'..'⣿'

    private val Letters = mapOf(
        "a" to "1", "b" to "12", "c" to "14", "d" to "145", "e" to "15", "f" to "124", "g" to "1245", "h" to "125", "i" to "24", "j" to "245",
        "k" to "13", "l" to "123", "m" to "134", "n" to "1345", "o" to "135", "p" to "1234", "q" to "12345", "r" to "1235", "s" to "234",
        "t" to "2345", "u" to "136", "v" to "1236", "w" to "2456", "x" to "1346", "y" to "13456", "z" to "1356",
    )

    /** German's own: the umlauts, ß and the sound groups, longest first so "sch" wins over "ch". */
    private val German = linkedMapOf(
        "sch" to "156", "ch" to "1456", "st" to "23456", "äu" to "34", "au" to "16", "eu" to "126", "ei" to "146", "ie" to "346",
        "ä" to "345", "ö" to "246", "ü" to "1256", "ß" to "2346",
    )

    /** The tiles to type with, in order: a–z, and in German its own letters after them. */
    fun letters(german: Boolean): List<String> =
        Letters.keys.toList() + if (german) listOf("ä", "ö", "ü", "ß", "au", "eu", "ei", "äu", "ie", "ch", "sch", "st") else emptyList()

    fun cellOf(letter: String, german: Boolean): Char? = (if (german) German[letter] else null)?.let(::cell) ?: Letters[letter]?.let(::cell)

    private val PunctDe = mapOf(',' to "2", ';' to "23", ':' to "25", '.' to "3", '?' to "26", '!' to "235", '-' to "36", '(' to "2356", ')' to "2356", '„' to "236", '“' to "356", '"' to "236", '\'' to "6")
    private val PunctEn = mapOf(',' to "2", ';' to "23", ':' to "25", '.' to "256", '?' to "236", '!' to "235", '-' to "36", '\'' to "3")

    const val NUMBER = "3456"
    private const val CAPITAL = "6"

    /** After a number, a letter a–j would read as a digit: German puts the apostrophe (dot 6) between, English the letter sign. */
    private fun letterSign(german: Boolean) = if (german) "6" else "56"

    private val Digits = "1234567890"
    private val DigitCells = Digits.map { Letters.getValue("abcdefghij"[Digits.indexOf(it)].toString()) }

    /** Latin [text] in braille cells; a space stays a space, anything braille has no cell for stays as it is. */
    fun fromLatin(text: String, german: Boolean): String = buildString {
        var number = false
        var i = 0
        val punct = if (german) PunctDe else PunctEn
        while (i < text.length) {
            val c = text[i]
            if (c.isDigit()) {
                if (!number) append(cell(NUMBER))
                append(cell(DigitCells[Digits.indexOf(c)]))
                number = true
                i++
                continue
            }
            // a decimal comma or point, or a thousands point, keeps the number going
            if (number && (c == ',' || c == '.') && text.getOrNull(i + 1)?.isDigit() == true) {
                append(cell(if (c == ',') "2" else if (german) "3" else "256"))
                i++
                continue
            }
            if (c.isLetter()) {
                // German: the longest of its own groups that starts here
                val lower = text.substring(i).lowercase()
                val group = (if (german) German.keys.firstOrNull { lower.startsWith(it) } else null)
                val key = group ?: lower.take(1)
                val dots = (if (german) German[key] else null) ?: Letters[key]
                if (dots == null) {
                    append(c); number = false; i++
                    continue
                }
                if (number && dots in DigitCells) append(cell(letterSign(german)))
                if (!german && c.isUpperCase()) {
                    // a word in capitals takes two signs at its start, a single capital one
                    val start = text.lastIndexOfAny(charArrayOf(' ', '\n', '\t', '-'), i).let { it + 1 }
                    val word = text.substring(start).takeWhile { it.isLetter() }
                    val wordStart = i == start
                    if (word.length > 1 && word.all { it.isUpperCase() }) {
                        if (wordStart) append(cell(CAPITAL)).append(cell(CAPITAL))
                    } else {
                        append(cell(CAPITAL))
                    }
                }
                append(cell(dots))
                number = false
                i += key.length
                continue
            }
            number = false
            append(punct[c]?.let(::cell) ?: c)
            i++
        }
    }

    /** Braille cells back in Latin letters by the same rules; anything else stays as it is. */
    fun toLatin(text: String, german: Boolean): String = buildString {
        val back = (Letters + if (german) German else emptyMap()).entries.associate { cell(it.value) to it.key }
        val punct = (if (german) PunctDe else PunctEn).entries.filter { it.key !in "()\"'" || (!german && it.key == '\'') }
            .associate { cell(it.value) to it.key.toString() }
        var number = false
        var capital = false
        var capsWord = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val d = if (isCell(c)) dots(c) else null
            when {
                c == '⠀' || c == ' ' -> { append(' '); number = false; capsWord = false }
                d == null -> { append(c); number = false }
                d == NUMBER -> number = true
                number && d in DigitCells -> append(Digits[DigitCells.indexOf(d)])
                number && d == "2" && text.getOrNull(i + 1)?.let { isCell(it) && dots(it) in DigitCells } == true -> append(',')
                number && d == (if (german) "3" else "256") && text.getOrNull(i + 1)?.let { isCell(it) && dots(it) in DigitCells } == true -> append('.')
                d == letterSign(german) && number -> number = false
                !german && d == CAPITAL -> {
                    if (text.getOrNull(i + 1)?.let { isCell(it) && dots(it) == CAPITAL } == true) { capsWord = true; i++ } else capital = true
                }
                german && d == "6" -> append('\'')
                // German brackets are one cell both ways: after a word it closes
                german && d == "2356" -> append(if (lastOrNull()?.isLetterOrDigit() == true) ')' else '(')
                back[c] != null -> {
                    val l = back.getValue(c)
                    append(if (capital || capsWord) l.uppercase() else l)
                    capital = false
                    number = false
                }
                punct[c] != null -> { append(punct.getValue(c)); number = false }
                else -> append(c)
            }
            i++
        }
    }
}
