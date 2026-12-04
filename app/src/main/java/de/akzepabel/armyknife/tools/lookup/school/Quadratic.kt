package de.akzepabel.armyknife.tools.lookup.school

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

private val ZERO = BigInteger.ZERO
private val ONE = BigInteger.ONE

sealed interface QuadraticResult {
    data object Empty : QuadraticResult
    data object AZero : QuadraticResult
    data class Solved(val count: Int, val roots: List<String>, val steps: List<QuadraticStep>) : QuadraticResult
}
data class QuadraticStep(val label: String, val lines: List<String>)

object Quadratic {
    fun solve(aText: String, bText: String, cText: String, german: Boolean): QuadraticResult {
        val a = Rational.parse(aText) ?: return QuadraticResult.Empty
        val b = Rational.parse(bText) ?: return QuadraticResult.Empty
        val c = Rational.parse(cText) ?: return QuadraticResult.Empty
        if (a.n == ZERO) return QuadraticResult.AZero
        val two = Rational.of(BigInteger.valueOf(2))
        val four = Rational.of(BigInteger.valueOf(4))
        val d = b * b - four * a * c
        val den = two * a
        val nb = -b
        fun par(x: Rational) = if (x.n.signum() < 0) "(${x.number(german)})" else x.number(german)
        val steps = mutableListOf(QuadraticStep(
            if (german) "Diskriminante" else "Discriminant",
            listOf("D = b^2 − 4ac", "= ${par(b)}^2 − 4\\cdot${par(a)}\\cdot${par(c)}", "= ${d.number(german)} ${when { d.n.signum() > 0 -> ">"; d.n.signum() < 0 -> "<"; else -> "=" }} 0"),
        ))
        if (d.n.signum() < 0) return QuadraticResult.Solved(0, emptyList(), steps)
        val root = sqrtRational(d)
        val bSquared = b * b
        val ac4 = four * a * c
        val op = if (ac4.n.signum() < 0) "+" else "−"
        val substitution = mutableListOf(
            "x_{1/2} = \\frac{−${par(b)} ± \\sqrt{${par(b)}^2 − 4\\cdot${par(a)}\\cdot${par(c)}}}{2\\cdot${par(a)}}",
            "= \\frac{${nb.number(german)} ± \\sqrt{${bSquared.number(german)} $op ${ac4.abs().number(german)}}}{${den.number(german)}}",
            "= \\frac{${nb.number(german)} ± \\sqrt{${d.number(german)}}}{${den.number(german)}}",
        )
        if (root != null) substitution += "= \\frac{${nb.number(german)} ± ${root.number(german)}}{${den.number(german)}}"
        steps += QuadraticStep(if (german) "Formel aufstellen" else "Substitute", substitution)
        val roots = if (d.n == ZERO) listOf((nb / den).tex(german)) else if (root != null) listOf(((nb - root) / den).tex(german), ((nb + root) / den).tex(german)) else {
            val disc = d.decimal().toDouble()
            listOf((-b.decimal().toDouble() - kotlin.math.sqrt(disc)) / den.decimal().toDouble(), (-b.decimal().toDouble() + kotlin.math.sqrt(disc)) / den.decimal().toDouble()).map {
                BigDecimal.valueOf(it).setScale(3, RoundingMode.HALF_UP).toPlainString().replace("-", "−").let { s -> if (german) s.replace(".", "{,}") else s }
            }
        }
        val lines = if (d.n == ZERO) listOf("x = \\frac{${nb.number(german)}}{${den.number(german)}} = ${roots[0]}") else listOf(0, 1).map { i ->
            val sign = if (i == 0) "−" else "+"
            val term = root?.number(german) ?: "\\sqrt{${d.number(german)}}"
            "x_${i+1} = \\frac{${nb.number(german)} $sign $term}{${den.number(german)}} ${if (root == null) "≈" else "="} ${roots[i]}"
        }
        steps += QuadraticStep(if (german) "Lösungen" else "Solutions", lines)
        return QuadraticResult.Solved(roots.size, roots, steps)
    }

    private fun sqrtRational(value: Rational): Rational? {
        fun squareRoot(n: BigInteger): BigInteger? {
            if (n.signum() < 0) return null
            val r = n.floorSqrt()
            return r.takeIf { it * it == n }
        }
        return squareRoot(value.n)?.let { n -> squareRoot(value.d)?.let { d -> Rational.of(n, d) } }
    }
}
