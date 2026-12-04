package de.akzepabel.armyknife.tools.calculator.school

import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.Functions
import de.akzepabel.armyknife.tools.calculator.math.MathError
import de.akzepabel.armyknife.tools.calculator.math.Tok
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import java.math.BigInteger

/** The School page's modes, opened from its "Modes" pill. */
enum class SchoolMode { Equations, Statistics, Binomial, Table, Primes }

/** A field typed on the everyday keypad that also takes a minus sign first: "−3", "1÷6". */
object FieldInput {
    fun press(text: String, key: Char): String = when {
        key == '±' -> sign(text)
        key == '−' && (text.isEmpty() || text == "0") -> "−"
        else -> ExprInput.press(text, key)
    }

    /** ± flips the sign of the number being typed, the last one in a sum: "3" ↔ "−3", "1÷6" ↔ "1÷−6". */
    fun sign(text: String): String {
        val number = text.takeLastWhile { it.isDigit() || it == '.' || it == '%' }
        val head = text.dropLast(number.length)
        val signed = head.endsWith('−') && (head.length == 1 || head[head.length - 2] in "+−×÷")
        return when {
            signed -> head.dropLast(1) + number
            number.isEmpty() -> if (head.isEmpty()) "−" else text
            else -> "$head−$number"
        }
    }

    /** The field's exact value; empty is null so a result waits for it. */
    fun value(text: String): Exact? =
        text.trimEnd { it in "+−×÷" }.takeIf { it.isNotEmpty() && it != "−" }?.let { ExpressionEvaluator.tryExact(it)?.value }
}

/** Fields typed in turn, "Next" moving to the following one. */
interface Fields<T : Fields<T>> {
    val texts: List<String>
    val active: Int
    fun with(texts: List<String>, active: Int): T

    fun press(key: Char): T = if (key == NEXT_KEY) with(texts, (active + 1) % texts.size)
    else with(texts.toMutableList().also { it[active] = FieldInput.press(it[active], key) }, active)

    fun pick(i: Int): T = with(texts, i)

    fun values(): List<Exact?> = texts.map(FieldInput::value)
}

// --- Equations ---

enum class EquationKind(val unknowns: Int) { Quadratic(1), Linear2(2), Linear3(3) }

/** The answer to an equation: its solutions, or why there is none. */
sealed interface Solution {
    data class Values(val values: List<Exact>) : Solution
    data object NoReal : Solution
    data object NoUnique : Solution
    data object Waiting : Solution
}

/**
 * ax² + bx + c = 0, or a system of linear equations a·x + b·y (+ c·z) = d. Coefficients are typed
 * row by row; a quadratic with a = 0 is solved as the linear equation it is.
 */
data class EquationState(
    val kind: EquationKind = EquationKind.Quadratic,
    override val texts: List<String> = List(3) { "" },
    override val active: Int = 0,
) : Fields<EquationState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    fun withKind(k: EquationKind) = if (k == kind) this else copy(kind = k, texts = List(fieldCount(k)) { "" }, active = 0)

    val solution: Solution
        get() {
            val v = values()
            if (v.any { it == null }) return Solution.Waiting
            return try {
                if (kind == EquationKind.Quadratic) quadratic(v[0]!!, v[1]!!, v[2]!!)
                else linear(kind.unknowns, v.map { it!! })
            } catch (_: MathError) {
                Solution.NoUnique
            }
        }

    companion object {
        fun fieldCount(k: EquationKind) = if (k == EquationKind.Quadratic) 3 else k.unknowns * (k.unknowns + 1)

        fun quadratic(a: Exact, b: Exact, c: Exact): Solution {
            if (a.isZero) {
                if (b.isZero) return Solution.NoUnique
                return Solution.Values(listOf(-c / b))
            }
            val d = b * b - Exact.of(4) * a * c
            val two = Exact.of(2) * a
            return when (d.sign) {
                -1 -> Solution.NoReal
                0 -> Solution.Values(listOf(-b / two))
                else -> {
                    val r = Functions.sqrt(d)
                    val x1 = (-b + r) / two
                    val x2 = (-b - r) / two
                    // Larger first, as school books write x₁ and x₂.
                    Solution.Values(if (x1.toDouble() >= x2.toDouble()) listOf(x1, x2) else listOf(x2, x1))
                }
            }
        }

        /** Gaussian elimination over exact numbers; [v] holds the rows a b (c) | d. */
        fun linear(n: Int, v: List<Exact>): Solution {
            val m = Array(n) { r -> Array(n + 1) { c -> v[r * (n + 1) + c] } }
            for (col in 0 until n) {
                val pivot = (col until n).firstOrNull { !m[it][col].isZero && m[it][col].sign != 0 } ?: return Solution.NoUnique
                m[col] = m[pivot].also { m[pivot] = m[col] }
                for (r in 0 until n) {
                    if (r == col || m[r][col].isZero) continue
                    val f = m[r][col] / m[col][col]
                    for (c in col..n) m[r][c] = m[r][c] - f * m[col][c]
                }
            }
            return Solution.Values(List(n) { m[it][n] / m[it][it] })
        }
    }
}

// --- Statistics ---

/**
 * A list of values and the usual figures about them; "Next" adds the value being typed. "6 × 3" adds
 * the value 6 three times, so a table of marks goes in at once: in this mode × gives a count.
 */
data class StatsState(val values: List<String> = emptyList(), val input: String = "") {
    fun press(key: Char): StatsState = when {
        key == NEXT_KEY -> if (entry(input) != null) copy(values = values + input, input = "") else this
        key == '<' && input.isEmpty() -> copy(values = values.dropLast(1))
        key == 'C' -> if (input.isEmpty()) copy(values = emptyList()) else copy(input = "")
        key == '×' -> if (TIMES !in input && FieldInput.value(input) != null) copy(input = input + TIMES) else this
        TIMES in input -> when {
            key == '<' -> copy(input = input.dropLast(1))
            key in '0'..'9' && input.substringAfterLast(TIMES).length < 5 -> copy(input = input + key)
            else -> this
        }
        else -> copy(input = FieldInput.press(input, key))
    }

    fun remove(i: Int) = copy(values = values.filterIndexed { j, _ -> j != i })

    /** Each value with how often it was typed, as entered. */
    val entries: List<Pair<Exact, Int>> get() = values.mapNotNull(::entry)

    val summary: Summary? get() = summarize(entries)

    data class Summary(
        val n: Int, val sum: Exact, val mean: Exact, val median: Exact, val q1: Exact, val q3: Exact,
        val sigma: Exact, val s: Exact?, val min: Exact, val max: Exact,
    )

    companion object {
        const val TIMES = '×'
        private const val MAX_N = 1_000_000

        /** "6" is 6 once, "6×3" is 6 three times; a count of 0 or one not yet typed is no entry. */
        fun entry(text: String): Pair<Exact, Int>? {
            val head = text.substringBeforeLast(TIMES)
            val count = if (TIMES in text) text.substringAfterLast(TIMES).toIntOrNull()?.takeIf { it > 0 } ?: return null else 1
            return FieldInput.value(head)?.let { it to count }
        }

        /** Count and value: "6", "6 ×3". */
        fun parts(text: String): Pair<String, String> =
            if (TIMES in text) text.substringBeforeLast(TIMES) to TIMES + text.substringAfterLast(TIMES) else text to ""

        fun summarize(xs: List<Exact>): Summary? = summarize(xs.map { it to 1 })

        /**
         * Quartiles are the medians of the lower and upper halves; with an odd count the median itself
         * belongs to neither half.
         */
        @JvmName("summarizeCounted")
        fun summarize(entries: List<Pair<Exact, Int>>): Summary? {
            if (entries.isEmpty()) return null
            val total = entries.sumOf { it.second.toLong() }
            if (total > MAX_N) return null
            val count = total.toInt()
            val n = Exact.of(total)
            val sum = entries.fold(Exact.ZERO) { a, (x, c) -> a + x * Exact.of(c.toLong()) }
            val mean = sum / n
            val sorted = entries.sortedBy { it.first.toDouble() }
            val ends = sorted.runningFold(0) { a, (_, c) -> a + c }.drop(1)
            fun at(i: Int) = sorted[ends.indexOfFirst { it > i }].first
            fun median(lo: Int, hi: Int): Exact {
                val m = hi - lo
                return if (m % 2 == 1) at(lo + m / 2) else (at(lo + m / 2 - 1) + at(lo + m / 2)) / Exact.of(2)
            }
            val half = count / 2
            val q1 = if (half == 0) at(0) else median(0, half)
            val q3 = if (half == 0) at(0) else median(count - half, count)
            val sq = entries.fold(Exact.ZERO) { a, (x, c) -> (x - mean).let { d -> a + d * d * Exact.of(c.toLong()) } }
            val sigma = Functions.sqrt(sq / n)
            val s = if (count > 1) Functions.sqrt(sq / Exact.of(total - 1)) else null
            return Summary(count, sum, mean, median(0, count), q1, q3, sigma, s, sorted.first().first, sorted.last().first)
        }
    }
}

// --- Binomial distribution ---

enum class BinomialKind { Exactly, AtMost, AtLeast, Between }

/** B(n, p): P(X = k), P(X ≤ k), P(X ≥ k) or P(a ≤ X ≤ b), exact for a fractional p. Fields: n, p, k, a, b. */
data class BinomialState(
    override val texts: List<String> = listOf("10", "0.5", "5", "3", "7"),
    override val active: Int = 2,
    val kind: BinomialKind = BinomialKind.AtMost,
) : Fields<BinomialState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    /** The fields this kind shows: n, p and k, or n, p, a and b. */
    val shown: List<Int> get() = if (kind == BinomialKind.Between) listOf(0, 1, 3, 4) else listOf(0, 1, 2)

    override fun press(key: Char): BinomialState =
        if (key == NEXT_KEY) copy(active = shown[(shown.indexOf(active) + 1) % shown.size]) else super.press(key)

    fun withKind(k: BinomialKind): BinomialState {
        val s = copy(kind = k)
        return if (s.active in s.shown) s else s.copy(active = s.shown.last())
    }

    val n: Int? get() = values()[0]?.rational?.let(Functions::wholeOrNull)?.takeIf { it.signum() >= 0 && it <= BigInteger.valueOf(MAX_N.toLong()) }?.toInt()
    val p: Exact? get() = values()[1]?.takeIf { it.rational != null && it.toDouble() in 0.0..1.0 }
    private fun whole(i: Int): Int? = values()[i]?.rational?.let(Functions::wholeOrNull)?.takeIf { it.signum() >= 0 }?.let { minOf(it, BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt() }
    val k: Int? get() = whole(2)
    val a: Int? get() = whole(3)
    val b: Int? get() = whole(4)

    private fun withText(i: Int, v: Int) = copy(texts = texts.toMutableList().also { it[i] = v.toString() })

    fun withK(k: Int) = withText(2, k)

    /** A tapped bar: k moves there, or for a ≤ X ≤ b the nearer end. */
    fun tapBar(i: Int): BinomialState {
        if (kind != BinomialKind.Between) return withK(i)
        val a = a ?: return withText(3, i)
        val b = b ?: return withText(4, maxOf(i, a))
        return if (kotlin.math.abs(i - a) <= kotlin.math.abs(i - b) && i <= b) withText(3, i) else withText(4, maxOf(i, a))
    }

    /** P(X = i) for every i from 0 to n, exactly. */
    val distribution: List<Exact>?
        get() {
            val n = n ?: return null
            val p = p ?: return null
            val q = Exact.ONE - p
            return (0..n).map { i -> Exact.of(Functions.chooseBig(n, i)) * pow(p, i) * pow(q, n - i) }
        }

    /** Whether the bar for i counts towards the probability. */
    fun counts(i: Int): Boolean = when (kind) {
        BinomialKind.Exactly -> k?.let { i == it } ?: false
        BinomialKind.AtMost -> k?.let { i <= it } ?: false
        BinomialKind.AtLeast -> k?.let { i >= it } ?: false
        BinomialKind.Between -> a?.let { a -> b?.let { b -> i in a..b } } ?: false
    }

    /** The mark under a bar: k, or a and b. */
    fun tag(i: Int): String? = when {
        kind != BinomialKind.Between -> "k".takeIf { i == k }
        i == a -> "a"
        i == b -> "b"
        else -> null
    }

    /** What is worked out, as in a school book: P(X ≤ 5), P(3 ≤ X ≤ 7). */
    val what: String?
        get() = when (kind) {
            BinomialKind.Between -> a?.let { a -> b?.let { b -> "P($a ≤ X ≤ $b)" } }
            else -> k?.let { "P(X ${when (kind) { BinomialKind.Exactly -> "="; BinomialKind.AtMost -> "≤"; else -> "≥" }} $it)" }
        }

    val probability: Exact?
        get() {
            val d = distribution ?: return null
            if (what == null) return null
            return d.indices.filter(::counts).fold(Exact.ZERO) { acc, i -> acc + d[i] }
        }

    val mean: Exact? get() = n?.let { n -> p?.let { Exact.of(n.toLong()) * it } }
    val sigma: Exact? get() = n?.let { n -> p?.let { Functions.sqrt(Exact.of(n.toLong()) * it * (Exact.ONE - it)) } }

    private fun pow(x: Exact, e: Int): Exact {
        var r = Exact.ONE
        repeat(e) { r *= x }
        return r
    }

    companion object {
        const val MAX_N = 200
    }
}

// --- Value table ---

enum class TableView { Table, Graph }

/**
 * f(x) from [start] to [end] in steps of [step], as a table or a graph; f and the optional second
 * function [g] are typed with the School keypad, x included.
 */
data class TableState(
    val f: String = "x${Tok.POW}2${Tok.END}−2x−3",
    override val texts: List<String> = listOf("−1", "3", "1"),
    /** 0–2 a field, [EDIT_F] f(x), [EDIT_G] g(x). */
    override val active: Int = 0,
    val selected: Int = 0,
    val g: String? = null,
    val view: TableView = TableView.Table,
) : Fields<TableState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    val editingF: Boolean get() = active == EDIT_F
    val editingG: Boolean get() = active == EDIT_G && g != null

    /** A function is being typed, so the School keys show. */
    val editingFunction: Boolean get() = editingF || editingG

    /** The keys fold away while the graph shows, unless a function is being typed. */
    val keysShown: Boolean get() = view == TableView.Table || editingFunction

    /** What is being typed, f or g. */
    val function: String get() = if (editingG) g.orEmpty() else f

    fun withFunction(text: String) = if (editingG) copy(g = text) else copy(f = text)

    /** "Next" from f goes on to g, then (in the table) to the fields; in the graph the keys fold away. */
    fun next(): TableState = when {
        editingF && g != null -> copy(active = EDIT_G)
        editingFunction -> copy(active = 0)
        active == texts.lastIndex -> copy(active = EDIT_F)
        else -> press(NEXT_KEY)
    }

    fun addG() = copy(g = "", active = EDIT_G)

    fun removeG() = copy(g = null, active = if (active == EDIT_G) 0 else active)

    data class Row(val x: Exact, val y: Exact?, val gy: Exact? = null)

    fun rows(degrees: Boolean = true): List<Row> {
        val (a, b, h) = values().let { Triple(it[0] ?: return emptyList(), it[1] ?: return emptyList(), it[2] ?: return emptyList()) }
        if (h.sign <= 0 || b.toDouble() < a.toDouble()) return emptyList()
        val count = ((b.toDouble() - a.toDouble()) / h.toDouble()).toLong() + 1
        if (count > MAX_ROWS) return emptyList()
        return (0 until count).map { i ->
            val x = a + h * Exact.of(i)
            Row(x, ExpressionEvaluator.tryExact(f, degrees, x)?.value, g?.takeIf { it.isNotEmpty() }?.let { ExpressionEvaluator.tryExact(it, degrees, x)?.value })
        }
    }

    val rows: List<Row> get() = rows()

    companion object {
        const val MAX_ROWS = 200
        const val EDIT_F = -1
        const val EDIT_G = -2
    }
}

// --- Primes ---

/** Prime factors of a whole number, and gcd and lcm of two. */
data class PrimesState(
    override val texts: List<String> = listOf("360", "84", "120"),
    override val active: Int = 0,
) : Fields<PrimesState> {
    override fun with(texts: List<String>, active: Int) = copy(texts = texts, active = active)

    private fun whole(i: Int) = values()[i]?.rational?.let(Functions::wholeOrNull)?.takeIf { it.signum() > 0 }

    /** (prime, power) pairs, smallest first; null past what trial division manages quickly. */
    val factors: List<Pair<BigInteger, Int>>? get() = whole(0)?.let(::factor)

    val divisors: BigInteger? get() = factors?.fold(BigInteger.ONE) { a, (_, e) -> a * BigInteger.valueOf(e + 1L) }

    val gcd: BigInteger? get() = whole(1)?.let { a -> whole(2)?.let { a.gcd(it) } }
    val lcm: BigInteger? get() = whole(1)?.let { a -> whole(2)?.let { b -> a / a.gcd(b) * b } }

    fun factorsOf(i: Int) = whole(i)?.let(::factor)

    companion object {
        private val LIMIT = BigInteger.valueOf(1_000_000_000_000L)

        fun factor(n0: BigInteger): List<Pair<BigInteger, Int>>? {
            if (n0 > LIMIT) return null
            var n = n0.toLong()
            val out = ArrayList<Pair<BigInteger, Int>>()
            var f = 2L
            while (f * f <= n) {
                var e = 0
                while (n % f == 0L) { n /= f; e++ }
                if (e > 0) out += BigInteger.valueOf(f) to e
                f += if (f == 2L) 1 else 2
            }
            if (n > 1) out += BigInteger.valueOf(n) to 1
            return out
        }
    }
}
