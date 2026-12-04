package de.akzepabel.armyknife.tools.calculator.math

/** A formula that uses something [TexLayout] doesn't know. */
class TexError(message: String) : Exception(message)

/**
 * Reads the bit of LaTeX the formula collection is written in (as pandoc gives it from Word's
 * formula editor) into what [MathText] and [MathBlock] draw: \frac, \sqrt, indices and exponents
 * (before a symbol too, as in ⁴₂He), \left( … \right), accents (\overrightarrow, \overline, \dot),
 * ∫ ∑ lim with limits, \binom, Greek letters and relation signs; "\\" starts a new line. Letters
 * and numbers are drawn upright, as the calculator draws them; "*" is a centre dot.
 */
object TexLayout {
    fun of(tex: String): MathNode.Row = Parser(tex).document()

    private val Greek = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ",
        "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ", "lambda" to "λ", "mu" to "μ", "nu" to "ν",
        "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "upsilon" to "υ", "phi" to "ϕ", "varphi" to "φ",
        "chi" to "χ", "psi" to "ψ", "omega" to "ω", "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ",
        "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
    )

    /** Signs that stand between two sides, spaced like the calculator's operators. */
    private val Relations = mapOf(
        "approx" to "≈", "rightarrow" to "→", "rightleftharpoons" to "⇌", "leq" to "≤", "geq" to "≥", "neq" to "≠", "pm" to "±",
        "in" to "∈", "notin" to "∉", "cap" to "∩", "cup" to "∪", "land" to "∧", "vee" to "∨", "smallsetminus" to "∖",
        "backslash" to "∖", "perp" to "⊥", "bot" to "⊥", "parallel" to "∥", "times" to "×", "sim" to "∼", "cdot" to "·", "circ" to "∘",
        "sdot" to "·", "equiv" to "≡", "mapsto" to "↦", "mp" to "∓", "subset" to "⊂", "to" to "→", "mid" to "∣",
    )

    private val Symbols = mapOf(
        "infty" to "∞", "partial" to "∂", "ldots" to "…", "%" to "%", "{" to "{", "}" to "}", "lbrack" to "[", "rbrack" to "]",
        "|" to "‖", "_" to "_", "#" to "#", "&" to "&", "cdots" to "⋯", "dots" to "…", "dotsc" to "…", "dotsm" to "⋯",
        "hbar" to "ħ", "imath" to "ı", "prime" to "′", "R" to "ℝ", "lfloor" to "⌊", "rfloor" to "⌋", "euro" to "€",
    )

    /** What only says how something is set, which the display decides itself: size, spacing, where limits go. */
    private val Silent = setOf("displaystyle", "textstyle", "scriptstyle", "limits", "nolimits", "quad", "qquad", "big", "Big", "bigg", "Bigg", "rm")

    private val Words = setOf("sin", "cos", "tan", "ln", "lg", "log", "max", "min", "exp", "arcsin", "arccos", "arctan")
    private val Blackboard = mapOf('R' to "ℝ", 'N' to "ℕ", 'Z' to "ℤ", 'Q' to "ℚ", 'C' to "ℂ")
    private val Accents = mapOf(
        "overrightarrow" to MathNode.Accent.Mark.Arrow, "vec" to MathNode.Accent.Mark.Arrow, "overline" to MathNode.Accent.Mark.Bar,
        "bar" to MathNode.Accent.Mark.Bar, "dot" to MathNode.Accent.Mark.Dot, "ddot" to MathNode.Accent.Mark.DoubleDot,
        "hat" to MathNode.Accent.Mark.Hat, "tilde" to MathNode.Accent.Mark.Tilde,
    )
    private const val OPERATORS = "+-=<>"

    private class Parser(val s: String) {
        var i = 0

        fun document(): MathNode.Row {
            val lines = ArrayList<MathNode.Row>()
            var line = row(stopAtBreak = true)
            while (i < s.length && s.startsWith("\\\\", i)) {
                i += 2
                lines += line
                line = row(stopAtBreak = true)
            }
            if (i < s.length) throw TexError("unexpected '${s[i]}' at $i in $s")
            lines += line
            // "{a \\ }{= b}": pandoc's lines in groups; an empty line left by a break at the end goes
            val kept = lines.filter { it.items.isNotEmpty() }
            return if (kept.size <= 1) kept.firstOrNull() ?: MathNode.Row(emptyList()) else MathNode.Row(listOf(MathNode.Lines(kept)))
        }

        private fun peek(): Char? = s.getOrNull(i)

        /** At "\\right" (and not "\\rightarrow"). */
        private fun atRight() = s.startsWith("\\right", i) && s.getOrNull(i + 6)?.isLetter() != true

        private fun skipSpace() {
            while (true) {
                if (peek()?.isWhitespace() == true) i++
                else if (peek() == '\\' && i == s.lastIndex) i++ // a space's backslash, its space trimmed off
                else if (s.startsWith("\\ ", i) || s.startsWith("\\,", i) || s.startsWith("\\;", i) || s.startsWith("\\!", i) || s.startsWith("\\:", i)) i += 2
                else return
            }
        }

        /** Items until "}" (left for the caller), \right, the end, or a line break when [stopAtBreak]. */
        fun row(stopAtBreak: Boolean = false): MathNode.Row {
            val items = ArrayList<MathNode>()
            while (true) {
                skipSpace()
                val c = peek() ?: break
                if (c == '}') {
                    if (stopAtBreak) { i++; continue } // a group's end at the top: pandoc's line groups
                    break
                }
                if (atRight()) break
                // "{a \over b}": all of the group so far over the rest of it
                if (s.startsWith("\\over", i) && s.getOrNull(i + 5)?.isLetter() != true) {
                    i += "\\over".length
                    return MathNode.Row(listOf(MathNode.Frac(MathNode.Row(merge(items)), row(stopAtBreak))))
                }
                if (s.startsWith("\\\\", i)) {
                    if (stopAtBreak) break
                    i += 2 // a break inside a group: the groups at the top carry the lines
                    continue
                }
                if (c == '{' && stopAtBreak) { i++; continue } // pandoc's "{line}{line}"
                item(items)
            }
            return MathNode.Row(merge(items))
        }

        /** One piece, added to [items]; scripts attach to what they follow. */
        private fun item(items: MutableList<MathNode>) {
            val c = s[i]
            when {
                c == '^' || c == '_' -> scripts(items)
                c == '{' -> { i++; items.addAll(row().items); expect('}') }
                c == '\\' -> command(items)
                c.isDigit() || c == '.' && s.getOrNull(i + 1)?.isDigit() == true -> {
                    val start = i
                    while (peek()?.isDigit() == true || peek() == '.' && s.getOrNull(i + 1)?.isDigit() == true) i++
                    items += MathNode.Text(s.substring(start, i))
                }
                s.startsWith("...", i) -> { i += 3; items += MathNode.Text("…") }
                c.isLetter() -> { i++; items += MathNode.Text(c.toString()) }
                c == '*' -> { i++; items += op("·") }
                c in OPERATORS -> {
                    i++
                    val sign = if (c == '-') "−" else c.toString()
                    // a minus with nothing to take from is a sign: −1, x = −b
                    val last = items.lastOrNull()
                    items += if (c == '-' && (last == null || last is MathNode.Text && last.role == MathNode.Role.Operator || last is MathNode.Text && last.text in setOf("(", "[", "{", ","))) MathNode.Text(sign) else op(sign)
                }
                c == '\'' -> { i++; items += MathNode.Text("′") }
                else -> { i++; items += MathNode.Text(c.toString()) }
            }
        }

        private fun op(sign: String) = MathNode.Text(sign, MathNode.Role.Operator)

        /** "x_0", "x^{2}", "x_{0}^{2}": stacked; "_{Z}^{A}X": before X; on ∫ ∑ lim: their limits. */
        private fun scripts(items: MutableList<MathNode>) {
            var sub: MathNode.Row? = null
            var sup: MathNode.Row? = null
            while (peek() == '^' || peek() == '_') {
                val up = s[i] == '^'
                i++
                skipSpace()
                val arg = argument()
                if (up) sup = arg else sub = arg
                skipSpace()
            }
            // S^{'}: a prime, written beside the letter as x′ is
            if (sub == null && (sup?.items?.singleOrNull() as? MathNode.Text)?.text == "′") {
                items += MathNode.Text("′")
                return
            }
            val last = items.lastOrNull()
            if (last is MathNode.BigOp && last.under == null && last.over == null) {
                items[items.lastIndex] = last.copy(under = sub, over = sup)
                return
            }
            // nothing (or an operator, an arrow) before it: an index for what follows, as on ⁴₂He
            val pre = last == null || last is MathNode.Text && last.role == MathNode.Role.Operator
            items += MathNode.Scripts(sub, sup, pre)
        }

        /** A braced group, or the single piece that follows. */
        private fun argument(): MathNode.Row {
            skipSpace()
            if (peek() == '{') {
                i++
                val r = row()
                expect('}')
                return r
            }
            val one = ArrayList<MathNode>()
            if (peek() == '\\') command(one)
            else if (peek()?.isDigit() == true) { one += MathNode.Text(s[i].toString()); i++ }
            else item(one)
            return MathNode.Row(one)
        }

        private fun expect(c: Char) {
            skipSpace()
            if (peek() != c) throw TexError("expected '$c' at $i in $s")
            i++
        }

        private fun name(): String {
            i++ // the backslash
            val start = i
            if (peek()?.isLetter() == true) while (peek()?.isLetter() == true) i++ else i++
            return s.substring(start, i)
        }

        private fun command(items: MutableList<MathNode>) {
            val n = name()
            when (n) {
                "frac", "dfrac", "tfrac" -> { val a = argument(); val b = argument(); items += MathNode.Frac(a, b) }
                in Silent -> {}
                "begin" -> items += environment()
                // the brace itself isn't drawn: what it counts stands under what it spans
                "underbrace" -> {
                    val spanned = argument()
                    skipSpace()
                    val under = if (peek() == '_') { i++; argument() } else null
                    items += if (under != null) MathNode.Stack(spanned, under) else MathNode.Row(spanned.items)
                }
                "text", "mathsf" -> words()?.let { items += MathNode.Text(it) } ?: items.addAll(argument().items)
                "sqrt" -> {
                    skipSpace()
                    val index = if (peek() == '[') { i++; val r = until(']'); r } else null
                    items += MathNode.Root(argument(), index)
                }
                "binom" -> { val a = argument(); val b = argument(); items += MathNode.Fence("(", MathNode.Row(listOf(MathNode.Stack(a, b))), ")") }
                "left" -> {
                    val open = delimiter()
                    val body = row()
                    if (!atRight()) throw TexError("\\left without \\right in $s")
                    i += "\\right".length
                    items += MathNode.Fence(open, body, delimiter())
                }
                "mathrm", "mathbf", "mathit", "operatorname" -> items.addAll(argument().items)
                "mathbb" -> {
                    // Word's editor stretches it over what follows: "\mathbb{N\ =}"; only the letter is double-struck
                    val a = argument().items
                    val first = a.firstOrNull() as? MathNode.Text
                    val letter = first?.text?.firstOrNull()
                    items += MathNode.Text(Blackboard[letter] ?: throw TexError("\\mathbb{$letter}"))
                    if (first!!.text.length > 1) items += MathNode.Text(first.text.drop(1))
                    items.addAll(a.drop(1))
                }
                "int", "sum", "lim" -> items += MathNode.BigOp(when (n) { "int" -> "∫"; "sum" -> "∑"; else -> "lim" }, null, null)
                in Accents -> items += MathNode.Accent(argument(), Accents.getValue(n))
                in Greek -> items += MathNode.Text(Greek.getValue(n))
                in Relations -> items += op(Relations.getValue(n))
                in Symbols -> items += MathNode.Text(Symbols.getValue(n))
                in Words -> items += MathNode.Text(n, MathNode.Role.Word)
                else -> throw TexError("unknown \\$n in $s")
            }
        }

        /** "{für gerades n}": words with their spaces kept, read past the braces; null when it holds anything but words. */
        private fun words(): String? {
            skipSpace()
            if (peek() != '{') return null
            val end = s.indexOf('}', i)
            if (end < 0) return null
            val inside = s.substring(i + 1, end).replace("\\;", " ").replace("\\,", " ").replace("\\ ", " ")
            if ('\\' in inside || '{' in inside || '_' in inside || '^' in inside || inside.isBlank()) return null
            // "F=D": a formula set in another typeface, read as one
            if ('=' in inside && ' ' !in inside.trim()) return null
            i = end + 1
            return inside
        }

        /** \begin{cases} and its kin: rows over each other, in the brackets the name asks for; "&" only leaves a gap. */
        private fun environment(): MathNode {
            val kind = argumentName()
            if (kind == "array") { skipSpace(); if (peek() == '{') { i = s.indexOf('}', i) + 1 } }
            val lines = ArrayList<MathNode.Row>()
            var line = ArrayList<MathNode>()
            while (true) {
                skipSpace()
                if (i >= s.length) throw TexError("\\begin{$kind} without \\end in $s")
                if (s.startsWith("\\end", i)) { i += 4; argumentName(); break }
                if (s.startsWith("\\\\", i)) { i += 2; lines += MathNode.Row(merge(line)); line = ArrayList(); continue }
                if (peek() == '&') { i++; line += MathNode.Text(" "); continue }
                item(line)
            }
            if (line.isNotEmpty()) lines += MathNode.Row(merge(line))
            val rows = MathNode.Row(listOf(MathNode.Lines(lines, flush = kind == "cases" || kind == "pmatrix")))
            return when (kind) {
                "cases" -> MathNode.Fence("{", rows, ".")
                "pmatrix" -> MathNode.Fence("(", rows, ")")
                else -> rows
            }
        }

        private fun argumentName(): String {
            expect('{')
            val end = s.indexOf('}', i)
            if (end < 0) throw TexError("unclosed name in $s")
            return s.substring(i, end).also { i = end + 1 }
        }

        /** The sign after \left or \right. */
        private fun delimiter(): String {
            skipSpace()
            if (peek() == '\\') {
                val n = name()
                return when (n) {
                    "{" -> "{"; "}" -> "}"; "lbrack" -> "["; "rbrack" -> "]"; "|" -> "‖"; "langle" -> "⟨"; "rangle" -> "⟩"
                    else -> throw TexError("delimiter \\$n in $s")
                }
            }
            val c = peek() ?: throw TexError("no delimiter in $s")
            i++
            return c.toString()
        }

        /** Items until [end], for \sqrt[n]. */
        private fun until(end: Char): MathNode.Row {
            val items = ArrayList<MathNode>()
            while (true) {
                skipSpace()
                val c = peek() ?: throw TexError("expected '$end' in $s")
                if (c == end) { i++; break }
                item(items)
            }
            return MathNode.Row(merge(items))
        }

        /** Letters next to each other drawn as one word: "pH", "Ox", "eff"; the same for numbers. */
        private fun merge(items: List<MathNode>): List<MathNode> {
            val out = ArrayList<MathNode>()
            for (x in items) {
                val last = out.lastOrNull()
                if (x is MathNode.Text && last is MathNode.Text && x.role == MathNode.Role.Number && last.role == MathNode.Role.Number &&
                    (x.text.all { it.isLetter() } && last.text.all { it.isLetter() } && last.text.length + x.text.length < 12)
                ) out[out.lastIndex] = MathNode.Text(last.text + x.text)
                else out += x
            }
            return out
        }
    }
}
