package de.akzepabel.armyknife.tools.calculator.math

import com.android.calculator2.BoundedRational
import com.android.calculator2.UnifiedReal
import com.hp.creals.CR
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/** A sum that has no answer: 1 ÷ 0, √−1, ln 0, 0.5!. */
open class MathError(message: String) : Exception(message)

/** A sum that isn't finished or can't be read: "3 +", an empty fraction. */
class SyntaxError(message: String) : MathError(message)

/**
 * A value kept exact where it can be: a short sum of terms such as ¾ + 12√2, each term a rational
 * times one named number (1, √n, π, e, ln n) as AOSP's [UnifiedReal] knows them. Anything else
 * (sin 1, 2^0.3) becomes one unnamed term that is only known to as many digits as asked for.
 */
class Exact private constructor(val terms: List<UnifiedReal>) {

    /** The value as a single real; exact sums of several terms lose their names here. */
    val real: UnifiedReal by lazy { terms.fold(UnifiedReal.ZERO) { a, t -> a.add(t) } }

    /** True when every term has a name, so the value can be written down exactly. */
    val isExact: Boolean get() = terms.all { it.crFactorName() != null }

    /** The value as a fraction, or null when it isn't (known to be) rational. */
    val rational: BoundedRational?
        get() = when {
            terms.isEmpty() -> BoundedRational.ZERO
            terms.size == 1 && terms[0].crFactorName() == "" -> terms[0].ratFactor()
            else -> null
        }

    val isZero: Boolean get() = terms.isEmpty()

    /** The value's sign, or 0 when it is too close to zero to tell. */
    val sign: Int get() = if (terms.isEmpty()) 0 else real.signum(TOLERANCE)

    fun toDouble(): Double = if (terms.isEmpty()) 0.0 else guard { real.doubleValue() }

    /** [digits] decimals, cut off (not rounded) for a rational, correctly to within one unit otherwise. */
    fun decimals(digits: Int): BigDecimal = guard { BigDecimal(real.toStringTruncated(digits)) }

    /** About [significant] significant digits, for display; exact for a terminating fraction. */
    fun toBigDecimal(significant: Int = 16): BigDecimal {
        rational?.let { r -> return divide(r, significant) }
        // Enough decimals for the significant digits wanted, from the size of the number.
        val d = toDouble()
        val log10 = if (d == 0.0 || !d.isFinite()) 0 else kotlin.math.floor(kotlin.math.log10(kotlin.math.abs(d))).toInt()
        val n = (significant - log10 + 2).coerceIn(0, 2000)
        return decimals(n).round(MathContext(significant))
    }

    operator fun plus(o: Exact): Exact = of(terms + o.terms)
    operator fun minus(o: Exact): Exact = this + (-o)
    operator fun unaryMinus(): Exact = Exact(terms.map { it.negate() })

    operator fun times(o: Exact): Exact {
        if (isZero || o.isZero) return ZERO
        if (terms.size * o.terms.size > MAX_TERMS * MAX_TERMS) return single(real.multiply(o.real))
        return of(terms.flatMap { a -> o.terms.map { b -> a.multiply(b) } })
    }

    operator fun div(o: Exact): Exact {
        if (o.isZero || o.sign == 0) throw MathError("division by zero")
        if (isZero) return ZERO
        return if (o.terms.size == 1) of(terms.map { guard { it.divide(o.terms[0]) } }) else single(guard { real.divide(o.real) })
    }

    /** One of UnifiedReal's functions on the whole value. */
    fun map(f: (UnifiedReal) -> UnifiedReal): Exact = single(guard { f(real) })

    override fun equals(other: Any?) = other is Exact && terms.size == other.terms.size && terms.zip(other.terms).all { (a, b) -> a.definitelyEquals(b) }
    override fun hashCode() = terms.size
    override fun toString() = terms.joinToString(" + ") { it.toNiceString() }.ifEmpty { "0" }

    companion object {
        /** Sums of more terms than this are kept as one number. */
        const val MAX_TERMS = 3

        /** Values closer to zero than 2⁻¹⁰⁰⁰ count as zero, which a computable real can't otherwise tell. */
        private const val TOLERANCE = -1000

        val ZERO = Exact(emptyList())
        val ONE = of(UnifiedReal.ONE)
        val HUNDRED = of(100)
        val PI = of(UnifiedReal.PI)
        val E = of(UnifiedReal.E)
        val RADIANS_PER_DEGREE = of(UnifiedReal.RADIANS_PER_DEGREE)

        fun of(n: Long) = of(UnifiedReal(n))
        fun of(n: BigInteger) = of(UnifiedReal(n))
        fun of(r: BoundedRational) = of(UnifiedReal(r))
        fun of(u: UnifiedReal) = of(listOf(u))

        /** A decimal as typed, "12.5", exactly. */
        fun parse(decimal: String): Exact {
            val bd = decimal.toBigDecimalOrNull() ?: throw SyntaxError("bad number")
            val unscaled = bd.unscaledValue()
            return if (bd.scale() <= 0) of(unscaled.multiply(BigInteger.TEN.pow(-bd.scale())))
            else of(BoundedRational(unscaled, BigInteger.TEN.pow(bd.scale())))
        }

        private fun single(u: UnifiedReal) = of(listOf(u))

        /** Adds up terms with the same name (2√3 + √3 = 3√3), drops zeros, and gives up the names past [MAX_TERMS]. */
        private fun of(list: List<UnifiedReal>): Exact {
            val out = ArrayList<UnifiedReal>(list.size)
            for (t in list) {
                if (t.definitelyZero()) continue
                val name = t.crFactorName()
                val i = if (name == null) -1 else out.indexOfFirst { it.crFactorName() == name }
                if (i >= 0) {
                    val sum = out[i].add(t)
                    if (sum.definitelyZero()) out.removeAt(i) else out[i] = sum
                } else {
                    out += t
                }
            }
            if (out.size > MAX_TERMS || (out.size > 1 && out.any { it.crFactorName() == null })) {
                return Exact(listOf(out.fold(UnifiedReal.ZERO) { a, t -> a.add(t) }))
            }
            // Rational part first, then roots, then π and the rest: ¾ + 12√2.
            out.sortBy { order(it.crFactorName()) }
            return Exact(out)
        }

        private fun order(name: String?) = when {
            name == "" -> 0
            name == null -> 4
            name.startsWith('√') -> 1
            name == "π" -> 2
            else -> 3
        }

        private fun divide(r: BoundedRational, significant: Int): BigDecimal {
            val (n, d) = parts(r)
            return BigDecimal(n).divide(BigDecimal(d), MathContext(significant))
        }

        /** Numerator and denominator of a fraction in lowest terms, denominator positive. */
        fun parts(r: BoundedRational): Pair<BigInteger, BigInteger> {
            val s = r.toNiceString() // "n/d" or "n", reduced
            val n = BigInteger(s.substringBefore('/'))
            val d = if ('/' in s) BigInteger(s.substringAfter('/')) else BigInteger.ONE
            val g = n.gcd(d).takeIf { it.signum() != 0 } ?: BigInteger.ONE
            return if (d.signum() < 0) n.negate().divide(g) to d.negate().divide(g) else n.divide(g) to d.divide(g)
        }

        /** Runs [f], turning the engine's arithmetic exceptions into [MathError]. */
        inline fun <T> guard(f: () -> T): T = try {
            f()
        } catch (e: MathError) {
            throw e
        } catch (e: ArithmeticException) {
            throw MathError(e.message ?: "no answer")
        } catch (e: CR.AbortedException) {
            throw MathError("aborted")
        } catch (e: CR.PrecisionOverflowException) {
            throw MathError("too big")
        }
    }
}
