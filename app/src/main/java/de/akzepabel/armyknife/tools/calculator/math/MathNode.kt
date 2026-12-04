package de.akzepabel.armyknife.tools.calculator.math

import de.akzepabel.armyknife.tools.calculator.groupThousands

/** What the display draws: numbers, operators, and fractions, roots and powers as in a school book. */
sealed interface MathNode {
    /** [Linked]: a result carried down from the tape; [Marked]: the number being changed. */
    enum class Role { Number, Operator, Muted, Word, Linked, Marked }

    data class Row(val items: List<MathNode>) : MathNode
    /** [src] and [srcLen]: the characters of the calculator text it shows (−1 when none, or grouped). */
    data class Text(val text: String, val role: Role = Role.Number, val src: Int = -1, val srcLen: Int = 0) : MathNode
    data class Frac(val num: Row, val den: Row, val whole: Row? = null) : MathNode
    data class Root(val radicand: Row, val index: Row? = null) : MathNode

    /** An exponent, raised after whatever comes before it. */
    data class Sup(val exp: Row) : MathNode

    /** A place still to be filled, drawn as a dashed box. */
    data object Slot : MathNode
    data object Cursor : MathNode

    // For the formula collection (see TexLayout): what a calculator never types.

    /** An index, an exponent or both, stacked after what comes before; [pre]: before what follows, as on ⁴₂He. */
    data class Scripts(val sub: Row?, val sup: Row?, val pre: Boolean = false) : MathNode

    /** A mark over [base]: a vector's arrow, a mean's bar, the dots of a time derivative. */
    data class Accent(val base: Row, val mark: Mark) : MathNode {
        enum class Mark { Arrow, Bar, Dot, DoubleDot, Hat, Tilde }
    }

    /** ∑ and lim with their limits under and over them, ∫ with its limits beside it. */
    data class BigOp(val symbol: String, val under: Row?, val over: Row?) : MathNode

    /** Brackets as tall as what they hold: ( ), [ ], { }, | |, or "." for none. */
    data class Fence(val open: String, val body: Row, val close: String) : MathNode

    /** One row over another without a bar: n over k. */
    data class Stack(val top: Row, val bottom: Row) : MathNode

    /** An equation going on over several lines, indented after the first; [flush]: rows of their own, as in a matrix. */
    data class Lines(val lines: List<Row>, val flush: Boolean = false) : MathNode
}

/** Words the sums show, in the app's language. */
data class MathWords(
    val vat: String = "VAT",
    val discount: String = "discount",
    val skonto: String = "Skonto",
    val functions: Map<Char, String> = mapOf(
        Tok.SIN to "sin", Tok.COS to "cos", Tok.TAN to "tan", Tok.ASIN to "sin⁻¹", Tok.ACOS to "cos⁻¹", Tok.ATAN to "tan⁻¹",
        Tok.LOG to "log", Tok.LN to "ln",
    ),
)

/**
 * Lays out the calculator's text (see [Tok]) for the display, also while it is still being typed:
 * an open structure shows its empty places as slots and the cursor where the next key goes.
 * Numbers are grouped in thousands when [group] is set (results), not while typing. Ungrouped,
 * each piece knows which characters it shows, for tapping into it; numbers inside [links] are
 * shown as carried down, the one starting at [mark] as being changed, and [cursorAt] puts the
 * cursor before that character.
 */
object MathLayout {
    private class Builder(val opener: Char) {
        val items = ArrayList<MathNode>()
        var first: List<MathNode>? = null // numerator or root index once OVER/RAD has been passed
        var whole: MathNode.Text? = null
    }

    fun of(
        text: String,
        words: MathWords = MathWords(),
        group: Boolean = false,
        cursor: Boolean = true,
        links: List<IntRange> = emptyList(),
        mark: Int? = null,
        cursorAt: Int? = null,
    ): MathNode.Row {
        val stack = ArrayList<Builder>()
        stack += Builder(' ')
        val number = StringBuilder()
        var numberAt = 0
        var at = 0
        fun top() = stack.last()
        fun src(i: Int) = if (group) -1 else i
        fun flush() {
            if (number.isEmpty()) return
            val n = number.toString()
            val end = numberAt + n.length - 1
            val role = when {
                group -> MathNode.Role.Number
                mark == numberAt -> MathNode.Role.Marked
                links.any { numberAt in it && end in it } -> MathNode.Role.Linked
                else -> MathNode.Role.Number
            }
            top().items += MathNode.Text(if (group) groupNumber(n) else n, role, src(numberAt), n.length)
            number.clear()
        }
        fun word(s: String) { flush(); top().items += MathNode.Text(s, MathNode.Role.Word, src(at), 1) }
        fun op(s: String) { flush(); top().items += MathNode.Text(s, MathNode.Role.Operator, src(at), 1) }
        fun plain(s: String) { flush(); top().items += MathNode.Text(s, MathNode.Role.Number, src(at), 1) }
        fun row(items: List<MathNode>) = MathNode.Row(items.ifEmpty { listOf(MathNode.Slot) })
        fun closeTop() {
            flush()
            if (stack.size == 1) return
            val b = stack.removeAt(stack.lastIndex)
            val parent = top().items
            when (b.opener) {
                Tok.FRAC -> parent += MathNode.Frac(
                    row(b.first ?: b.items), if (b.first == null) row(emptyList()) else row(b.items),
                    b.whole?.let { MathNode.Row(listOf(it)) },
                )
                Tok.ROOT -> parent += MathNode.Root(row(b.items))
                Tok.NROOT -> parent += if (b.first == null) MathNode.Root(row(emptyList()), row(b.items)) else MathNode.Root(row(b.items), row(b.first!!))
                Tok.POW -> parent += MathNode.Sup(row(b.items))
                '(' -> { parent += MathNode.Text("("); parent.addAll(b.items); parent += MathNode.Text(")") }
                in Tok.FUNCTIONS -> {
                    parent += MathNode.Text(words.functions[b.opener].orEmpty(), MathNode.Role.Word)
                    parent += MathNode.Text("("); parent.addAll(b.items); parent += MathNode.Text(")")
                }
                else -> { // finance slots: + 19 % VAT
                    val (sign, label) = when (b.opener) {
                        Tok.VAT_ADD -> "+" to words.vat
                        Tok.VAT_OFF -> "−" to words.vat
                        Tok.DISCOUNT -> "−" to words.discount
                        else -> "−" to words.skonto
                    }
                    parent += MathNode.Text(sign, MathNode.Role.Operator)
                    parent.addAll(b.items.ifEmpty { listOf(MathNode.Slot) })
                    parent += MathNode.Text(" % $label", MathNode.Role.Muted)
                }
            }
        }

        for ((i, c) in text.withIndex()) {
            at = i
            if (i == cursorAt) { flush(); top().items += MathNode.Cursor }
            when {
                c.isDigit() || c == '.' -> { if (number.isEmpty()) numberAt = i; number.append(c) }
                // A minus with nothing to subtract from is a sign and sits against its number.
                c == '−' && number.isEmpty() && top().items.lastOrNull().let { it == null || (it is MathNode.Text && it.role == MathNode.Role.Operator) || it == MIXED_MARK } -> plain("−")
                c in Tok.OPERATORS -> op(c.toString())
                c == '%' -> plain(" %")
                c == '(' || c in Tok.FUNCTIONS || c == Tok.ROOT || c == Tok.NROOT || c == Tok.POW || c in Tok.SLOTS -> {
                    flush(); stack += Builder(c)
                }
                c == Tok.FRAC -> {
                    flush()
                    val b = Builder(c)
                    // 2⅜: the whole number typed before the mark goes with the fraction.
                    val prev = top().items
                    if (prev.size >= 2 && prev.last() == MIXED_MARK) {
                        prev.removeAt(prev.lastIndex)
                        b.whole = prev.removeAt(prev.lastIndex) as? MathNode.Text
                    }
                    stack += b
                }
                c == Tok.MIXED -> { flush(); top().items += MIXED_MARK }
                c == Tok.OVER || c == Tok.RAD -> {
                    flush()
                    if (stack.size > 1) { top().first = top().items.toList(); top().items.clear() }
                }
                c == ')' || c == Tok.END -> closeTop()
                c == Tok.PI -> plain("π")
                c == Tok.E -> plain("e")
                c == Tok.X -> word("x")
                c == Tok.FACT -> plain("!")
                c == Tok.CHOOSE -> op("C")
                c == Tok.CHANGE -> op("Δ%")
                c == '≈' -> { flush(); top().items += MathNode.Text("≈ ", MathNode.Role.Muted) }
                else -> plain(c.toString())
            }
        }
        flush()
        if (cursorAt != null && cursorAt >= text.length) top().items += MathNode.Cursor
        // Whatever is still open: the cursor goes in the innermost place, and the rest closes around it.
        if (stack.size > 1 && cursor && cursorAt == null) {
            val b = top()
            b.items += MathNode.Cursor
        }
        while (stack.size > 1) closeTop()
        return MathNode.Row(stack[0].items.filter { it != MIXED_MARK })
    }

    private val MIXED_MARK = MathNode.Text("⁣") // invisible separator, never drawn

    private fun groupNumber(n: String): String {
        val int = n.substringBefore('.')
        val frac = n.substringAfter('.', "")
        return groupThousands(int) + if ('.' in n) ".$frac" else ""
    }

    /** One line of plain text, for the home tile: "¾ + 12√2" as "3⁄4 + 12√2", "x²". */
    fun inline(node: MathNode): String = when (node) {
        is MathNode.Row -> node.items.joinToString("") { inline(it) }
        is MathNode.Text -> if (node.role == MathNode.Role.Operator) " ${node.text} " else node.text
        is MathNode.Frac -> (node.whole?.let { inline(it) + " " } ?: "") + group(node.num) + "⁄" + group(node.den)
        is MathNode.Root -> (node.index?.let { inline(it).map(::superscript).joinToString("") } ?: "") + "√" + group(node.radicand)
        is MathNode.Sup -> inline(node.exp).let { e -> if (e.all { it.isDigit() || it == '−' }) e.map(::superscript).joinToString("") else "^($e)" }
        is MathNode.Scripts -> (node.sub?.let { "_" + group(it) } ?: "") + (node.sup?.let { s -> inline(s).let { e -> if (e.all { it.isDigit() || it == '−' }) e.map(::superscript).joinToString("") else "^" + group(s) } } ?: "")
        is MathNode.Accent -> inline(node.base) + when (node.mark) {
            MathNode.Accent.Mark.Arrow -> "⃗"
            MathNode.Accent.Mark.Bar -> "̅"
            MathNode.Accent.Mark.Dot -> "̇"
            MathNode.Accent.Mark.DoubleDot -> "̈"
            MathNode.Accent.Mark.Hat -> "̂"
            MathNode.Accent.Mark.Tilde -> "̃"
        }
        is MathNode.BigOp -> node.symbol + (node.under?.let { "_" + group(it) } ?: "") + (node.over?.let { "^" + group(it) } ?: "") + " "
        is MathNode.Fence -> node.open.replace(".", "") + inline(node.body) + node.close.replace(".", "")
        is MathNode.Stack -> inline(node.top) + " | " + inline(node.bottom)
        is MathNode.Lines -> node.lines.joinToString(" ") { inline(it) }
        MathNode.Slot, MathNode.Cursor -> ""
    }

    private fun group(r: MathNode.Row) = inline(r).let { if (r.items.size > 1) "($it)" else it }

    private fun superscript(c: Char) = when (c) {
        '−' -> '⁻'
        in '0'..'9' -> "⁰¹²³⁴⁵⁶⁷⁸⁹"[c - '0']
        else -> c
    }

    /** Plain text for screen readers: "3/4 + 2^2 × √(18)". */
    fun spoken(node: MathNode): String = when (node) {
        is MathNode.Row -> node.items.joinToString("") { spoken(it) }
        is MathNode.Text -> if (node.role == MathNode.Role.Operator) " ${node.text} " else node.text
        is MathNode.Frac -> (node.whole?.let { spoken(it) + " " } ?: "") + spoken(node.num) + "/" + spoken(node.den)
        is MathNode.Root -> (node.index?.let { spoken(it) } ?: "") + "√(" + spoken(node.radicand) + ")"
        is MathNode.Sup -> "^" + spoken(node.exp)
        is MathNode.Scripts -> (node.sub?.let { " sub " + spoken(it) + " " } ?: "") + (node.sup?.let { "^" + spoken(it) } ?: "")
        is MathNode.Accent -> spoken(node.base)
        is MathNode.BigOp -> node.symbol + (node.under?.let { " " + spoken(it) } ?: "") + (node.over?.let { " " + spoken(it) } ?: "") + " "
        is MathNode.Fence -> node.open.replace(".", "") + spoken(node.body) + node.close.replace(".", "")
        is MathNode.Stack -> spoken(node.top) + " " + spoken(node.bottom)
        is MathNode.Lines -> node.lines.joinToString(" ") { spoken(it) }
        MathNode.Slot -> "…"
        MathNode.Cursor -> ""
    }
}
