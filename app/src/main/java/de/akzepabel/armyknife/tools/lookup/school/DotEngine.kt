package de.akzepabel.armyknife.tools.lookup.school

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlin.math.acos
import kotlin.math.sqrt

private val zeroDot = Rational.of(BigInteger.ZERO)
private fun dotNumber(value: Double, places: Int, german: Boolean) = BigDecimal.valueOf(value)
    .setScale(places, RoundingMode.HALF_UP).toPlainString().replace('-', '−')
    .let { if (german) it.replace(".", "{,}") else it }
private fun wrapped(value: Rational, german: Boolean) = value.number(german).let { if (value < zeroDot) "($it)" else it }

internal object DotEngine : SchoolEngine {
    override val id = "dot"
    override val fields = listOf("a1" to "3", "a2" to "−2", "a3" to "", "b1" to "−1", "b2" to "−5", "b3" to "")
        .map { (key, default) -> CalcField(key, LocalText("${key.first()}${"₁₂₃"[key.last().digitToInt() - 1]} =", "${key.first()}${"₁₂₃"[key.last().digitToInt() - 1]} ="), default) }
    override val equation: String? = null
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val a3 = values["a3"].orEmpty().isNotBlank()
        val b3 = values["b3"].orEmpty().isNotBlank()
        if (a3 != b3) return CalcOutcome.Invalid(setOf(if (a3) "b3" else "a3"), null)
        val keys = if (a3) listOf("a1", "a2", "a3", "b1", "b2", "b3") else listOf("a1", "a2", "b1", "b2")
        val numbers = keys.map { Rational.parse(values[it].orEmpty()) ?: return CalcOutcome.Empty }
        val dimension = numbers.size / 2
        val a = numbers.take(dimension)
        val b = numbers.drop(dimension)
        val dot = a.zip(b).fold(zeroDot) { sum, (x, y) -> sum + x * y }
        val aSquare = a.fold(zeroDot) { sum, x -> sum + x * x }
        val bSquare = b.fold(zeroDot) { sum, x -> sum + x * x }
        if (aSquare == zeroDot || bSquare == zeroDot) {
            val bad = if (aSquare == zeroDot) (1..dimension).map { "a$it" } else (1..dimension).map { "b$it" }
            return CalcOutcome.Invalid(bad.toSet(), if (german) "Nullvektor: kein Winkel" else "Zero vector: no angle")
        }
        val products = a.zip(b).map { (x, y) -> "${wrapped(x, german)}\\cdot${wrapped(y, german)}" }
                // the products as a sum with folded signs: "−3 + 10", "2 + 2 − 4"
        val sum = a.zip(b).map { (x, y) -> x * y }.mapIndexed { i, v ->
            val n = v.abs().number(german)
            when { i == 0 -> v.number(german); v < zeroDot -> " − $n"; else -> " + $n" }
        }.joinToString("")
        val productLine = "\\vec a \\circ \\vec b = ${products.joinToString(" + ")} = $sum = ${dot.number(german)}"
        fun magnitude(vector: List<Rational>, square: Rational, name: String): String {
            val terms = vector.joinToString(" + ") { "${wrapped(it, german)}^2" }
            val exact = square.n.floorSqrt().let { n -> square.d.floorSqrt().let { d -> if (n * n == square.n && d * d == square.d) Rational.of(n, d) else null } }
            return "|\\vec $name| = \\sqrt{$terms} = \\sqrt{${square.number(german)}}" +
                (exact?.let { " = ${it.number(german)}" } ?: " ≈ ${dotNumber(sqrt(square.decimal().toDouble()), 3, german)}")
        }
        val angle = if (dot == zeroDot) 90.0 else Math.toDegrees(acos((dot.decimal().toDouble() /
            sqrt(aSquare.decimal().toDouble() * bSquare.decimal().toDouble())).coerceIn(-1.0, 1.0)))
        val angleText = when {
            dot == zeroDot -> "\\varphi = 90^\\circ"
            angle < 1e-8 -> "\\varphi = 0^\\circ"
            180.0 - angle < 1e-8 -> "\\varphi = 180^\\circ"
            else -> "\\varphi ≈ ${dotNumber(angle, 1, german)}^\\circ"
        }
        // magnitudes written as in the step above (3, not √9); an exact cosine stays exact
        fun root(square: Rational) = square.n.floorSqrt().let { n -> square.d.floorSqrt().let { d -> if (n * n == square.n && d * d == square.d) Rational.of(n, d) else null } }
        val ra = root(aSquare); val rb = root(bSquare)
        val den = "${ra?.number(german) ?: "\\sqrt{${aSquare.number(german)}}"}\\cdot${rb?.number(german) ?: "\\sqrt{${bSquare.number(german)}}"}"
        val cosValue = when {
            dot == zeroDot -> "= 0"
            ra != null && rb != null -> "= ${(dot / (ra * rb)).number(german)}"
            else -> "≈ ${dotNumber(dot.decimal().toDouble() / sqrt(aSquare.decimal().toDouble() * bSquare.decimal().toDouble()), 3, german)}"
        }
        val cosLine = "\\cos\\varphi = \\frac{${dot.number(german)}}{$den} $cosValue"
        return CalcOutcome.Done(if (german) "Skalarprodukt" else "Dot product",
            listOf("\\vec a \\circ \\vec b = ${dot.number(german)}", angleText),
            listOf(CalcStep(if (german) "Skalarprodukt" else "Dot product", listOf(productLine)),
                CalcStep(if (german) "Beträge" else "Magnitudes", listOf(magnitude(a, aSquare, "a"), magnitude(b, bSquare, "b"))),
                CalcStep(if (german) "Winkel" else "Angle", listOf(cosLine, angleText) + if (dot == zeroDot) listOf("\\text{orthogonal}") else emptyList())))
    }
}
