package de.akzepabel.armyknife.ui.text

/**
 * Typing a plain number on the app's keypads: digits, one '.', delete and clear, at most
 * [MAX_DIGITS] digits. The text keeps a '.' point and a real minus sign (see [localizeDecimal]).
 */
object NumberInput {
    const val MAX_DIGITS = 12

    /** Appends a digit; a lone "0" (or "−0") is replaced rather than extended. */
    fun digit(text: String, d: Char, maxDigits: Int = MAX_DIGITS): String = when {
        text.count { it.isDigit() } >= maxDigits -> text
        text == "0" || text == "−0" -> text.dropLast(1) + d
        else -> text + d
    }

    /** Adds the decimal point once; with no digits yet it starts "0.". */
    fun point(text: String): String = when {
        '.' in text -> text
        text.isEmpty() || text == "−" -> text + "0."
        else -> "$text."
    }

    /** Drops the last character; with nothing left (or a lone minus) the number reads 0. */
    fun delete(text: String): String = text.dropLast(1).let { if (it.isEmpty() || it == "−") "0" else it }

    /** One keypad key: a digit, '.', '<' (delete) or 'C' (clear); any other key leaves the text as it is. */
    fun press(text: String, key: Char, maxDigits: Int = MAX_DIGITS): String = when {
        key.isDigit() -> digit(text, key, maxDigits)
        key == '.' -> point(text)
        key == '<' -> delete(text)
        key == 'C' -> "0"
        else -> text
    }

    /** The typed number's value; 0 while it reads nothing yet. */
    fun value(text: String): Double = text.replace('−', '-').toDoubleOrNull() ?: 0.0
}
