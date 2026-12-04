package de.akzepabel.armyknife.tools.calculator.math

import com.android.calculator2.UnifiedReal
import de.akzepabel.armyknife.tools.calculator.formatDecimal
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/** The ways a result can be shown; each page has its favourite. */
enum class FormKind { Exact, Fraction, Mixed, Decimal, Percent }

/**
 * One way of writing a result. [tokens] is calculator text ([Tok]) that reads back as the value
 * (as near as 16 digits for an approximate decimal); [shown] is what the display lays out, a
 * decimal grouped and marked "≈" when it is rounded.
 */
data class Form(val kind: FormKind, val tokens: String, val approx: Boolean, val shown: String = tokens)

object ExactFormat {
    /** Digits a decimal result shows, as on the everyday calculator. */
    const val SIGNIFICANT = 12

    /** Every useful way to write [v], the most exact first: ¾ · 0.75 · 75 %, or 2√2 · ≈ 2.82842712475. */
    fun forms(v: Exact): List<Form> {
        val out = ArrayList<Form>()
        val r = v.rational
        if (r != null) {
            val (p, q) = Exact.parts(r)
            if (q != BigInteger.ONE) {
                out += Form(FormKind.Fraction, fraction(p, q), false)
                if (p.abs() > q) out += Form(FormKind.Mixed, mixed(p, q), false)
            }
            val exact = terminating(p, q)
            out += decimal(v, exact)
            if (q != BigInteger.ONE && exact != null) {
                val pct = exact.movePointRight(2).stripTrailingZeros()
                // A share as per cent: ¾ = 75 %, up to 1 000 % (more says nothing a fraction doesn't).
                if (pct.scale() <= 4 && pct.abs() <= BigDecimal(1000)) out += Form(FormKind.Percent, plain(pct) + "%", false, display(pct) + "%")
            }
        } else {
            if (v.isExact) out += Form(FormKind.Exact, tokens(v), false)
            out += decimal(v, null)
        }
        return out
    }

    /** The form a page shows first: [preferred] if the value has one, else the page's own default. */
    fun pick(forms: List<Form>, preferred: FormKind?, default: FormKind): Form =
        forms.firstOrNull { it.kind == preferred } ?: forms.firstOrNull { it.kind == default }
            ?: if (default == FormKind.Decimal) forms.last() else forms.first()

    /** Calculator text for [v] that reads back exactly when [Exact.isExact], else a 16-digit decimal. */
    fun tokens(v: Exact): String {
        if (v.isZero) return "0"
        if (!v.isExact) return plain(v.toBigDecimal(16))
        val sb = StringBuilder()
        v.terms.forEachIndexed { i, t ->
            val neg = t.ratFactor().signum() < 0
            if (i > 0) sb.append(if (neg) '−' else '+') else if (neg) sb.append('−')
            sb.append(term(t))
        }
        return sb.toString()
    }

    /** A decimal that reads back: "0.125", "−3". */
    fun plain(d: BigDecimal): String = d.stripTrailingZeros().toPlainString().let { if (it.startsWith('-')) "−" + it.drop(1) else it }

    private fun decimal(v: Exact, exact: BigDecimal?): Form {
        if (exact != null && exact.precision() <= SIGNIFICANT + 2) {
            // Shown to 12 digits like everything else; marked ≈ only when that rounds.
            val shown = exact.round(MathContext(SIGNIFICANT))
            val approx = shown.compareTo(exact) != 0
            return Form(FormKind.Decimal, plain(exact), approx, (if (approx) "≈" else "") + display(exact))
        }
        val d = v.toBigDecimal(SIGNIFICANT + 4)
        return Form(FormKind.Decimal, plain(d), true, "≈" + display(d))
    }

    /** p/q as a finite decimal, or null when it repeats. */
    private fun terminating(p: BigInteger, q: BigInteger): BigDecimal? {
        var d = q
        for (f in listOf(2L, 5L)) {
            val b = BigInteger.valueOf(f)
            while (d.mod(b).signum() == 0) d /= b
        }
        if (d != BigInteger.ONE) return null
        return BigDecimal(p).divide(BigDecimal(q))
    }

    private fun fraction(p: BigInteger, q: BigInteger): String {
        val neg = p.signum() < 0
        return (if (neg) "−" else "") + "${Tok.FRAC}${p.abs()}${Tok.OVER}$q${Tok.END}"
    }

    private fun mixed(p: BigInteger, q: BigInteger): String {
        val neg = p.signum() < 0
        val (w, rest) = p.abs().divideAndRemainder(q)
        return (if (neg) "−" else "") + "$w${Tok.MIXED}${Tok.FRAC}$rest${Tok.OVER}$q${Tok.END}"
    }

    /** One term without its sign: "12", "3/4", "12√2", "√2/2", "π/3", "2e". */
    private fun term(t: UnifiedReal): String {
        val (p0, q) = Exact.parts(t.ratFactor())
        val p = p0.abs()
        val name = t.crFactorName() ?: return plain(BigDecimal(t.toStringTruncated(16)).abs())
        val symbol = when {
            name == "" -> ""
            name == "π" -> Tok.PI.toString()
            name == "e" -> Tok.E.toString()
            name.startsWith('√') -> "${Tok.ROOT}${name.drop(1)}${Tok.END}"
            name.startsWith("ln(") -> "${Tok.LN}${name.removePrefix("ln(").removeSuffix(")")})"
            else -> return plain(BigDecimal(t.toStringTruncated(16)).abs())
        }
        val numerator = when {
            symbol.isEmpty() -> p.toString()
            p == BigInteger.ONE -> symbol
            else -> "$p$symbol"
        }
        return if (q == BigInteger.ONE) numerator else "${Tok.FRAC}$numerator${Tok.OVER}$q${Tok.END}"
    }

    /** Money: two decimals, rounded half up. */
    fun cents(v: Exact): BigDecimal = v.toBigDecimal(30).setScale(2, java.math.RoundingMode.HALF_UP)

    /** A decimal for display: grouped, 12 digits, scientific for extremes. */
    fun display(d: BigDecimal): String = formatDecimal(d, SIGNIFICANT)
}
