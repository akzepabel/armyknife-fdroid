package de.akzepabel.armyknife.tools.calculator

/**
 * Editing rules for a field that takes a sum, such as a bill of "48.60+12.30" or a pack of
 * "3×250": digits, one point per number, + − × ÷ and a trailing %, clear and delete. An empty
 * field means 0. Keys are the keypad's codes: digits, '.', '%', the operators, 'C' and '<'.
 */
object ExprInput {
    const val MAX_LENGTH = 24
    private const val OPERATORS = "+−×÷"

    fun press(text: String, key: Char): String = when {
        key == 'C' -> ""
        key == '<' -> text.dropLast(1)
        key == '%' -> if (text.lastOrNull()?.let { it.isDigit() || it == '.' } == true) text + key else text
        key in OPERATORS -> when {
            text.isEmpty() -> text
            text.last() in OPERATORS -> text.dropLast(1) + key
            else -> text + key
        }
        key == '.' -> {
            val number = currentNumber(text)
            when {
                text.endsWith('%') || '.' in number -> text
                number.isEmpty() -> append(text, "0.")
                else -> append(text, ".")
            }
        }
        key.isDigit() -> when {
            text.endsWith('%') -> text
            text == "0" -> key.toString()
            // No leading zeros inside a sum either: "5+0" then "7" makes "5+7".
            currentNumber(text) == "0" -> text.dropLast(1) + key
            else -> append(text, key.toString())
        }
        else -> text
    }

    /** The field's value, ignoring an operator still waiting for its number; null if it can't be worked out. */
    fun value(text: String): Double? {
        val complete = text.trimEnd { it in OPERATORS }
        if (complete.isEmpty()) return 0.0
        return ExpressionEvaluator.tryEvaluate(complete)?.takeIf { it.isFinite() }
    }

    /** True once the field holds more than a plain number, so its result is worth showing. */
    fun isSum(text: String): Boolean = text.any { it in OPERATORS || it == '%' }

    /** The field for display: spaces around operators and before %; a minus sign stays with its number. */
    fun pretty(text: String): String = text.replace(Regex("(?<=[0-9.%)])([+−×÷])"), " $1 ").replace("%", " %")

    private fun currentNumber(text: String) = text.takeLastWhile { it.isDigit() || it == '.' }

    private fun append(text: String, s: String) = if (text.length + s.length > MAX_LENGTH) text else text + s
}
