package de.akzepabel.armyknife.tools.calculator.math

/**
 * The calculator's sum as text: digits, '.', + − × ÷, %, brackets, and private-use characters for
 * the structures the display draws as in a school book. A structure opens with its character and
 * closes with [END]; [OVER] and [RAD] move from a fraction's numerator to its denominator and from
 * a root's index to its radicand. Plain sums ("48.6+12.3") are the same text as before.
 */
object Tok {
    const val FRAC = ''   // FRAC numerator OVER denominator END
    const val OVER = ''
    const val MIXED = ''  // whole MIXED FRAC … : 2⅜
    const val ROOT = ''   // ROOT radicand END
    const val NROOT = ''  // NROOT index RAD radicand END
    const val RAD = ''
    const val POW = ''    // after a factor: POW exponent END
    const val END = ''

    // Finance: each takes the place of an operator and holds a percentage until END.
    const val VAT_ADD = ''  // 100 VAT_ADD 19 END = 119
    const val VAT_OFF = ''  // 119 VAT_OFF 19 END = 100
    const val DISCOUNT = '' // 1250 DISCOUNT 10 END = 1125
    const val SKONTO = ''
    const val CHANGE = 'Δ'       // 80 Δ 92 = 15 (per cent)

    // Functions open a bracket that ')' closes.
    const val SIN = ''
    const val COS = ''
    const val TAN = ''
    const val ASIN = ''
    const val ACOS = ''
    const val ATAN = ''
    const val LOG = ''
    const val LN = ''

    const val PI = 'π'
    const val E = ''
    const val X = 'x'
    const val FACT = '!'
    const val CHOOSE = '' // 5 CHOOSE 2 = 10

    const val OPERATORS = "+−×÷"
    const val FUNCTIONS = ""
    const val SLOTS = ""

    /** Characters that open something [END] or ')' closes. */
    fun opens(c: Char) = c == '(' || c in FUNCTIONS || c == FRAC || c == ROOT || c == NROOT || c == POW || c in SLOTS
}

/** A key the calculator understands beyond the everyday keypad's. */
sealed interface MathKey {
    data class Digit(val d: Char) : MathKey
    data class Op(val op: Char) : MathKey
    data class Func(val f: Char) : MathKey      // Tok.SIN …
    data class Const(val c: Char) : MathKey     // Tok.PI, Tok.E, Tok.X
    data class VatAdd(val rate: String) : MathKey
    data class VatOff(val rate: String) : MathKey
    data object Dot : MathKey
    data object Percent : MathKey
    data object Delete : MathKey
    data object Open : MathKey
    data object Close : MathKey
    data object Fraction : MathKey
    data object Mixed : MathKey
    data object Square : MathKey
    data object Cube : MathKey
    data object Power : MathKey
    data object Reciprocal : MathKey
    data object Sqrt : MathKey
    data object NthRoot : MathKey
    data object Factorial : MathKey
    data object Choose : MathKey
    data object Discount : MathKey
    data object Skonto : MathKey
    data object Change : MathKey
}

/**
 * Editing rules for the calculator's sum; a key acts on the end of [text]. With [closing] off (the
 * cursor inside the sum, the rest following it) an operator leaves no place it stands in.
 */
object MathInput {
    const val MAX_LENGTH = 80

    fun press(text: String, key: MathKey, closing: Boolean = true): String = when (key) {
        is MathKey.Digit -> digit(text, key.d)
        MathKey.Dot -> dot(text)
        is MathKey.Op -> operator(if (closing && closesBeforeOperator(text)) close(text) else text, key.op)
        MathKey.Percent -> if (endsOperand(text) && !text.endsWith('%')) text + '%' else text
        MathKey.Delete -> delete(text)
        MathKey.Open -> append(text, "(")
        MathKey.Close -> close(text)
        MathKey.Fraction -> fraction(text)
        MathKey.Mixed -> if (text.lastOrNull()?.isDigit() == true && !inNumberWithDot(text)) append(text, "${Tok.MIXED}${Tok.FRAC}") else fraction(text)
        MathKey.Square -> afterOperand(text, "${Tok.POW}2${Tok.END}")
        MathKey.Cube -> afterOperand(text, "${Tok.POW}3${Tok.END}")
        MathKey.Reciprocal -> afterOperand(text, "${Tok.POW}−1${Tok.END}")
        MathKey.Power -> afterOperand(text, Tok.POW.toString())
        MathKey.Sqrt -> append(text, Tok.ROOT.toString())
        MathKey.NthRoot -> {
            val n = currentNumber(text)
            if (n.isNotEmpty() && '.' !in n) append(text.dropLast(n.length), "${Tok.NROOT}$n${Tok.RAD}") else append(text, Tok.NROOT.toString())
        }
        is MathKey.Func -> append(text, key.f.toString())
        is MathKey.Const -> append(text, key.c.toString())
        MathKey.Factorial -> afterOperand(text, Tok.FACT.toString())
        MathKey.Choose -> afterOperand(text, Tok.CHOOSE.toString())
        // A rate given closes the place at once; without one it stays open for the rate to be typed.
        is MathKey.VatAdd -> afterOperand(closeRates(text, closing), "${Tok.VAT_ADD}${key.rate}" + if (key.rate.isEmpty()) "" else "${Tok.END}")
        is MathKey.VatOff -> afterOperand(closeRates(text, closing), "${Tok.VAT_OFF}${key.rate}" + if (key.rate.isEmpty()) "" else "${Tok.END}")
        MathKey.Discount -> afterOperand(closeRates(text, closing), Tok.DISCOUNT.toString())
        MathKey.Skonto -> afterOperand(closeRates(text, closing), Tok.SKONTO.toString())
        MathKey.Change -> if (Tok.CHANGE in text) text else afterOperand(closeRates(text, closing), Tok.CHANGE.toString())
    }

    /**
     * The cursor one place to the left of [at] (null: the end of [text]), never between a mixed
     * number's whole and its fraction; at the start it stays.
     */
    fun left(text: String, at: Int?): Int {
        var p = (at ?: text.length) - 1
        while (p > 0 && text[p - 1] == Tok.MIXED) p--
        return p.coerceAtLeast(0)
    }

    /**
     * The cursor one place to the right of [at] (null: at the end), with the text: at the end it
     * leaves the innermost place still open, as ")" does, so the next key goes after it.
     */
    fun right(text: String, at: Int?): Pair<String, Int?> {
        if (at == null || at >= text.length) return close(text) to null
        var p = at + 1
        while (p < text.length && text[p - 1] == Tok.MIXED) p++
        return text to p.takeIf { it < text.length }
    }

    /** Whether [c] opens, divides or closes a structure, so deleting it alone would break the sum. */
    fun structural(c: Char) = Tok.opens(c) || c == Tok.OVER || c == Tok.RAD || c == Tok.END || c == ')' || c == Tok.MIXED

    /** True once the text holds more than a plain number, so a result is worth showing. */
    fun isSum(text: String): Boolean = text.any { !(it.isDigit() || it == '.') } && text != "−"

    /** What is still open at the end of [text], innermost last: '(' or a function, or a structure with its phase. */
    fun openStack(text: String): List<Char> {
        val stack = ArrayList<Char>()
        for (c in text) {
            when {
                Tok.opens(c) -> stack += c
                c == Tok.OVER || c == Tok.RAD -> if (stack.isNotEmpty()) stack[stack.lastIndex] = c
                c == ')' || c == Tok.END -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            }
        }
        return stack
    }

    /** The text with everything still open closed, as "=" works it out. */
    fun closed(text: String): String = text + openStack(text).reversed().joinToString("") { closer(it) }

    private fun closer(open: Char) = when (open) {
        '(' -> ")"
        in Tok.FUNCTIONS -> ")"
        Tok.FRAC -> "${Tok.OVER}${Tok.END}"
        Tok.NROOT -> "${Tok.RAD}${Tok.END}"
        else -> Tok.END.toString()
    }

    private fun closesBeforeOperator(text: String): Boolean {
        val open = openStack(text).lastOrNull() ?: return false
        if (open != Tok.OVER && open != Tok.POW && open != Tok.ROOT && open != Tok.RAD && open !in Tok.SLOTS) return false
        val inside = text.substring(text.indexOfLast { it == open } + 1)
        return inside.isNotEmpty() && inside.all { it.isDigit() || it == '.' }
    }

    /** Closes a discount or Skonto rate still being typed, so the next one follows it instead of going inside. */
    private fun closeRates(text: String, closing: Boolean = true): String {
        if (!closing) return text
        var t = text
        while (openStack(t).lastOrNull()?.let { it in Tok.SLOTS } == true) t = close(t)
        return t
    }

    private fun close(text: String): String = when (openStack(text).lastOrNull()) {
        null -> text
        '(' -> text + ')'
        in Tok.FUNCTIONS -> text + ')'
        Tok.FRAC -> text + Tok.OVER
        Tok.NROOT -> text + Tok.RAD
        else -> text + Tok.END
    }

    private fun digit(text: String, d: Char): String {
        if (text.endsWith('%')) return text
        if (text == "0") return d.toString()
        val n = currentNumber(text)
        if (n == "0") return text.dropLast(1) + d
        // A digit straight after a bracket, π or a closed structure multiplies: (2+3)×4.
        return if (n.isEmpty() && endsOperand(text)) append(text, "×$d") else append(text, d.toString())
    }

    private fun dot(text: String): String {
        val n = currentNumber(text)
        return when {
            text.endsWith('%') || '.' in n -> text
            n.isNotEmpty() -> append(text, ".")
            endsOperand(text) -> append(text, "×0.")
            else -> append(text, "0.")
        }
    }

    // ¾ + …, 2³ × …, √2 + …: an operator after a plain number in a denominator, exponent or
    // root leaves it (see press), as the sum is meant; longer contents stay open until ")".
    private fun operator(text: String, op: Char): String {
        val last = text.lastOrNull()
        return when {
            last == null -> if (op == '−') "−" else text
            // After an opening, only a minus sign for a negative number.
            Tok.opens(last) || last == Tok.OVER || last == Tok.RAD || last == Tok.MIXED || last == Tok.CHANGE || last == Tok.CHOOSE ->
                if (op == '−') append(text, "−") else text
            last in Tok.OPERATORS -> when {
                // "×−" style negatives, but no second minus and nothing after a lone leading minus.
                op == '−' && last != '−' -> append(text, "−")
                text.length == 1 -> text
                text.length >= 2 && text[text.length - 2] in Tok.OPERATORS -> text.dropLast(2) + op
                else -> text.dropLast(1) + op
            }
            else -> append(text, op.toString())
        }
    }

    private fun fraction(text: String): String {
        val n = currentNumber(text)
        return when {
            // The number just typed becomes the numerator: 3, then the fraction key, then 4.
            n.isNotEmpty() && !text.dropLast(n.length).endsWith(Tok.MIXED) ->
                append(text.dropLast(n.length), "${Tok.FRAC}$n${Tok.OVER}")
            else -> append(text, Tok.FRAC.toString())
        }
    }

    private fun delete(text: String): String {
        if (text.isEmpty()) return text
        val cut = text.dropLast(1)
        // A fraction's opening goes together with the mixed-number mark before it.
        return if (text.last() == Tok.FRAC && cut.endsWith(Tok.MIXED)) cut.dropLast(1) else cut
    }

    private fun afterOperand(text: String, s: String) = if (endsOperand(text)) append(text, s) else text

    /** Whether the text ends with something an operator can follow. */
    fun endsOperand(text: String): Boolean {
        val c = text.lastOrNull() ?: return false
        return c.isDigit() || c == '.' || c == ')' || c == Tok.END || c == Tok.PI || c == Tok.E || c == Tok.X || c == Tok.FACT || c == '%'
    }

    private fun inNumberWithDot(text: String) = '.' in currentNumber(text)

    private fun currentNumber(text: String) = text.takeLastWhile { it.isDigit() || it == '.' }

    private fun append(text: String, s: String) = if (text.length + s.length > MAX_LENGTH) text else text + s
}
