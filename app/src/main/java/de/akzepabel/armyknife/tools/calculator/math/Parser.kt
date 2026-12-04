package de.akzepabel.armyknife.tools.calculator.math

import com.android.calculator2.BoundedRational
import java.math.BigInteger

/** One line of a finance sum's invoice: 1 250 − 10 % discount = 1 125. */
data class InvoiceStep(val kind: Char, val rate: Exact, val amount: Exact, val after: Exact)

/** What a sum works out to, plus the invoice lines for finance sums. */
data class Evaluation(val value: Exact, val steps: List<InvoiceStep>, val start: Exact?, val change: Boolean)

/**
 * Recursive-descent evaluator for the calculator's text (see [Tok]); missing closers at the end
 * count as closed, as "=" works it out. Percent works the way a shop calculator does: "200 − 15 %"
 * takes 15 % of 200 off (170), "200 × 15 %" is 15 % of 200 (30) and a lone "15 %" is 0.15.
 *
 * Grammar:
 *   change  = sum ('Δ' sum)?                      a Δ b = (b − a) ÷ a × 100
 *   sum     = term (('+'|'−') term | slot)*       slot = VAT_ADD/VAT_OFF/DISCOUNT/SKONTO sum END
 *   term    = choose (('×'|'÷')? choose)*         no operator = implicit ×: 2π, 3(4+1)
 *   choose  = unary (CHOOSE unary)*
 *   unary   = '−' unary | postfix
 *   postfix = primary ('!' | '%' | POW change END)*
 *   primary = number (MIXED fraction)? | '(' change ')' | function change ')' | fraction
 *           | ROOT change END | NROOT change RAD change END | π | e | x
 */
class Parser(
    private val s: String,
    private val degrees: Boolean = true,
    private val x: Exact? = null,
) {
    private var i = 0

    /** Whether the term just parsed was a lone percentage ("15 %"). */
    private var percent = false
    private var depth = 0
    private val steps = ArrayList<InvoiceStep>()
    private var start: Exact? = null

    fun evaluate(): Evaluation {
        if (s.isEmpty()) throw SyntaxError("empty")
        val left = sum()
        var change = false
        val v = if (peek() == Tok.CHANGE) {
            i++
            val right = sum()
            change = true
            if (left.isZero) throw MathError("change from zero")
            (right - left) / left * Exact.HUNDRED
        } else left
        if (i < s.length) throw SyntaxError("unexpected '${s[i]}'")
        return Evaluation(v, steps.toList(), start, change)
    }

    private fun peek(): Char? = s.getOrNull(i)

    /** Steps past [c] if it is next, or does nothing at the end of the text (closed by "="). */
    private fun expectClose(c: Char) {
        when (peek()) {
            c -> i++
            null -> {}
            else -> throw SyntaxError("expected close")
        }
    }

    private fun sum(): Exact {
        val top = depth == 0
        depth++
        var v = term()
        val first = v
        while (true) {
            val op = peek() ?: break
            when (op) {
                '+', '−' -> {
                    i++
                    var r = term()
                    if (percent) {
                        val rate = r
                        r *= v
                        if (top) steps += InvoiceStep(if (op == '+') '+' else '-', rate * Exact.HUNDRED, if (op == '+') r else -r, v + if (op == '+') r else -r)
                    }
                    v = if (op == '+') v + r else v - r
                }
                Tok.VAT_ADD, Tok.VAT_OFF, Tok.DISCOUNT, Tok.SKONTO -> {
                    i++
                    val rate = sum()
                    expectClose(Tok.END)
                    val share = rate / Exact.HUNDRED
                    val next = when (op) {
                        Tok.VAT_ADD -> v * (Exact.ONE + share)
                        Tok.VAT_OFF -> v / (Exact.ONE + share)
                        else -> v * (Exact.ONE - share)
                    }
                    if (top) steps += InvoiceStep(op, rate, next - v, next)
                    v = next
                }
                else -> break
            }
        }
        depth--
        if (top && steps.isNotEmpty()) start = first
        percent = false
        return v
    }

    private fun term(): Exact {
        var v = choose()
        var lone = percent
        while (true) {
            val c = peek()
            v = when {
                c == '×' -> { i++; v * choose() }
                c == '÷' -> { i++; v / choose() }
                c != null && startsFactor(c) -> v * choose()
                else -> {
                    percent = lone
                    return v
                }
            }
            lone = false
        }
    }

    private fun startsFactor(c: Char) = c.isDigit() || c == '.' || c == '(' || c in Tok.FUNCTIONS || c == Tok.FRAC ||
        c == Tok.ROOT || c == Tok.NROOT || c == Tok.PI || c == Tok.E || c == Tok.X

    private fun choose(): Exact {
        var v = unary()
        while (peek() == Tok.CHOOSE) {
            i++
            v = Functions.choose(v, unary())
            percent = false
        }
        return v
    }

    private fun unary(): Exact {
        if (peek() == '−') {
            i++
            return -unary()
        }
        return postfix()
    }

    private fun postfix(): Exact {
        var v = primary()
        percent = false
        while (true) {
            when (peek()) {
                Tok.FACT -> { i++; v = Functions.factorial(v); percent = false }
                '%' -> { i++; v /= Exact.HUNDRED; percent = true }
                Tok.POW -> {
                    i++
                    val e = inner()
                    expectClose(Tok.END)
                    v = Functions.pow(v, e)
                    percent = false
                }
                else -> return v
            }
        }
    }

    /** A whole sub-sum inside a bracket or slot; its percentages and invoice don't leak out. */
    private fun inner(): Exact {
        depth++
        val left = sum()
        depth--
        percent = false
        return left
    }

    private fun primary(): Exact {
        val c = peek() ?: throw SyntaxError("unexpected end")
        return when {
            c.isDigit() || c == '.' -> {
                val n = number()
                if (peek() == Tok.MIXED) {
                    i++
                    if (peek() != Tok.FRAC) throw SyntaxError("mixed number")
                    i++
                    val f = fraction()
                    if (n.sign < 0 || f.sign < 0) throw SyntaxError("mixed number")
                    n + f
                } else n
            }
            c == '(' -> { i++; val v = inner(); expectClose(')'); v }
            c in Tok.FUNCTIONS -> { i++; val v = inner(); expectClose(')'); Functions.apply(c, v, degrees) }
            c == Tok.FRAC -> { i++; fraction() }
            c == Tok.ROOT -> { i++; val v = inner(); expectClose(Tok.END); Functions.sqrt(v) }
            c == Tok.NROOT -> {
                i++
                val n = inner()
                if (peek() != Tok.RAD) throw SyntaxError("root needs its number")
                i++
                val v = inner()
                expectClose(Tok.END)
                Functions.root(v, n)
            }
            c == Tok.PI -> { i++; Exact.PI }
            c == Tok.E -> { i++; Exact.E }
            c == Tok.X -> { i++; x ?: throw SyntaxError("no x here") }
            else -> throw SyntaxError("unexpected '$c'")
        }
    }

    /** After FRAC: numerator OVER denominator END. */
    private fun fraction(): Exact {
        val num = inner()
        if (peek() != Tok.OVER) throw SyntaxError("fraction needs its denominator")
        i++
        val den = inner()
        expectClose(Tok.END)
        return num / den
    }

    private fun number(): Exact {
        val start = i
        while (peek()?.let { it.isDigit() || it == '.' } == true) i++
        val text = s.substring(start, i)
        if (text == ".") throw SyntaxError("bad number")
        return Exact.parse(if (text.endsWith('.')) text.dropLast(1) else text)
    }
}

/** The calculator's functions on exact values, keeping results exact where school expects it. */
object Functions {
    private val MAX_FACTORIAL = BigInteger.valueOf(1000)
    private val MAX_EXPONENT = BigInteger.valueOf(10_000)

    fun apply(f: Char, v: Exact, degrees: Boolean): Exact {
        val toRad = { a: Exact -> if (degrees) a * Exact.RADIANS_PER_DEGREE else a }
        val fromRad = { a: Exact -> if (degrees) a / Exact.RADIANS_PER_DEGREE else a }
        return when (f) {
            Tok.SIN -> toRad(v).map { it.sin() }
            Tok.COS -> toRad(v).map { it.cos() }
            Tok.TAN -> {
                val a = toRad(v)
                // tan 90°: the cosine is exactly zero.
                if (a.map { it.cos() }.sign == 0) throw MathError("tan of a right angle")
                a.map { it.tan() }
            }
            Tok.ASIN -> { inUnitRange(v); fromRad(v.map { it.asin() }) }
            Tok.ACOS -> { inUnitRange(v); fromRad(v.map { it.acos() }) }
            Tok.ATAN -> fromRad(v.map { it.atan() })
            Tok.LN -> { positive(v); v.map { it.ln() } }
            Tok.LOG -> { positive(v); v.map { it.ln() } / Exact.of(10).map { it.ln() } }
            else -> throw MathError("unknown function")
        }
    }

    fun sqrt(v: Exact): Exact {
        if (v.isZero) return Exact.ZERO
        if (v.sign < 0) throw MathError("root of a negative number")
        return v.map { it.sqrt() }
    }

    /** The [n]th root; whole roots of fractions stay exact (∛8 = 2), odd roots of negatives work. */
    fun root(v: Exact, n: Exact): Exact {
        val k = n.rational?.let(::wholeOrNull) ?: return pow(v, Exact.ONE / n)
        if (k.signum() == 0) throw MathError("zeroth root")
        // The −nth root is one over the nth: 4^(1/−2) = ½.
        if (k.signum() < 0) return Exact.ONE / root(v, -n)
        // BigInteger.TWO needs Android 13.
        if (k == BigInteger.valueOf(2)) return sqrt(v)
        val odd = k.testBit(0)
        if (v.sign < 0 && !odd) throw MathError("even root of a negative number")
        v.rational?.let { r ->
            val (num, den) = Exact.parts(r)
            val a = exactRoot(num.abs(), k)
            val b = exactRoot(den, k)
            if (a != null && b != null) {
                val root = Exact.of(BoundedRational(a, b))
                return if (num.signum() < 0) -root else root
            }
        }
        val abs = if (v.sign < 0) -v else v
        val root = pow(abs, Exact.ONE / n)
        return if (v.sign < 0) -root else root
    }

    fun pow(base: Exact, e: Exact): Exact {
        e.rational?.let { r ->
            wholeOrNull(r)?.let { n ->
                val unit = base.isZero || base.rational?.let { b -> Exact.parts(b).let { (p, q) -> p.abs() == q } } == true
                if (n.abs() > MAX_EXPONENT && !unit) throw MathError("too big")
                if (n.signum() < 0 && base.isZero) throw MathError("division by zero")
                // Integer powers of sums multiply out, so (1 + √2)² stays exact.
                if (base.terms.size > 1 && n.signum() > 0 && n <= BigInteger.valueOf(8)) {
                    var acc = Exact.ONE
                    repeat(n.toInt()) { acc *= base }
                    return acc
                }
            }
        }
        if (base.sign < 0 && e.rational?.let(::wholeOrNull) == null) {
            // (−8)^(1/3) = −2: an odd root of a negative number.
            val r = e.rational
            if (r != null) {
                val (p, q) = Exact.parts(r)
                if (q.testBit(0)) {
                    val v = root(base, Exact.of(q))
                    return pow(v, Exact.of(p))
                }
            }
            throw MathError("negative base")
        }
        return Exact.guard { base.map { b -> b.pow(e.real) } }
    }

    fun factorial(v: Exact): Exact {
        val n = v.rational?.let(::wholeOrNull) ?: throw MathError("factorial of a fraction")
        if (n.signum() < 0) throw MathError("factorial of a negative number")
        if (n > MAX_FACTORIAL) throw MathError("too big")
        var r = BigInteger.ONE
        for (k in 2..n.toInt()) r *= BigInteger.valueOf(k.toLong())
        return Exact.of(r)
    }

    /** n choose k for whole numbers 0 ≤ k ≤ n. */
    fun choose(nv: Exact, kv: Exact): Exact {
        val n = nv.rational?.let(::wholeOrNull) ?: throw MathError("nCr of a fraction")
        val k = kv.rational?.let(::wholeOrNull) ?: throw MathError("nCr of a fraction")
        if (n.signum() < 0 || k.signum() < 0 || k > n) throw MathError("nCr out of range")
        if (n > MAX_EXPONENT) throw MathError("too big")
        return Exact.of(chooseBig(n.toInt(), k.toInt()))
    }

    fun chooseBig(n: Int, k0: Int): BigInteger {
        val k = minOf(k0, n - k0)
        var r = BigInteger.ONE
        for (j in 1..k) r = r * BigInteger.valueOf((n - k + j).toLong()) / BigInteger.valueOf(j.toLong())
        return r
    }

    private fun inUnitRange(v: Exact) {
        val d = v.toDouble()
        if (d > 1.0 + 1e-12 || d < -1.0 - 1e-12) throw MathError("outside −1 … 1")
        if ((d > 1.0 || d < -1.0) && v.rational != null) throw MathError("outside −1 … 1")
    }

    private fun positive(v: Exact) {
        if (v.sign <= 0) throw MathError("logarithm of zero or a negative number")
    }

    fun wholeOrNull(r: BoundedRational): BigInteger? = Exact.parts(r).let { (p, q) -> if (q == BigInteger.ONE) p else null }

    /** The whole [k]th root of [n] if there is one. */
    private fun exactRoot(n: BigInteger, k: BigInteger): BigInteger? {
        if (n.signum() == 0 || n == BigInteger.ONE) return n
        if (k.abs() > BigInteger.valueOf(64)) return null
        val kk = k.toInt()
        val guess = Math.round(Math.pow(n.toDouble(), 1.0 / kk))
        if (!guess.toDouble().isFinite()) return null
        for (g in (guess - 1)..(guess + 1)) {
            if (g < 0) continue
            val b = BigInteger.valueOf(g)
            if (b.pow(kk) == n) return b
        }
        return null
    }
}
