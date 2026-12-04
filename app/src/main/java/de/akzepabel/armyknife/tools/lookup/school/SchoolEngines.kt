package de.akzepabel.armyknife.tools.lookup.school

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlin.math.sqrt

enum class CalcKeyboard { Decimal, Text }
data class CalcField(val key: String, val label: LocalText, val default: String, val keyboard: CalcKeyboard = CalcKeyboard.Decimal,
    val optional: Boolean = false)
data class CalcStep(val label: String, val lines: List<String>)
sealed interface CalcOutcome {
    data object Empty : CalcOutcome
    data class Invalid(val fields: Set<String>, val message: String?) : CalcOutcome
    data class Done(val headline: String, val results: List<String>, val steps: List<CalcStep>) : CalcOutcome
}
interface SchoolEngine {
    val id: String
    val fields: List<CalcField>
    val equation: String?
    fun solve(values: Map<String, String>, german: Boolean): CalcOutcome
}

private val zero = Rational.of(BigInteger.ZERO)
private val one = Rational.of(BigInteger.ONE)
private val two = Rational.of(BigInteger.valueOf(2))
private val four = Rational.of(BigInteger.valueOf(4))
private fun fields(vararg values: Pair<String, String>) = values.map { (key, default) -> CalcField(key, LocalText("$key =", "$key ="), default) }
private fun invalidA(german: Boolean) = CalcOutcome.Invalid(setOf("a"), if (german) "a darf nicht 0 sein" else "a must not be 0")
private fun headline(count: Int, german: Boolean) = when (count) {
    0 -> if (german) "Keine reelle Lösung" else "No real solutions"
    1 -> if (german) "1 Lösung" else "1 solution"
    else -> "$count ${if (german) "Lösungen" else "solutions"}"
}
/** A substituted number: negatives in brackets, which grow with a fraction. */
private fun signed(x: Rational, german: Boolean) = x.number(german).let { n -> if (x >= zero) n else if ("\\frac" in n) "\\left($n\\right)" else "($n)" }
private fun decimal(x: Double, german: Boolean) = BigDecimal.valueOf(x).setScale(3, RoundingMode.HALF_UP).toPlainString().replace('-', '−').let { if (german) it.replace(".", "{,}") else it }
private fun squareRoot(x: Rational): Rational? {
    if (x < zero) return null
    val n = x.n.floorSqrt()
    val d = x.d.floorSqrt()
    return if (n * n == x.n && d * d == x.d) Rational.of(n, d) else null
}

/** A polynomial as a textbook writes it: "z^2 − 5z + 4" (coefficient 1 left out, zero terms dropped, signs folded). */
internal fun polyTex(terms: List<Pair<Int, Rational>>, variable: String, german: Boolean): String {
    val out = StringBuilder()
    terms.filter { it.second != zero }.forEach { (power, c) ->
        val negative = c < zero
        val abs = c.abs()
        val coeff = if (abs == one && power > 0) "" else abs.number(german)
        val v = when (power) { 0 -> ""; 1 -> variable; else -> "$variable^{$power}" }
        if (out.isEmpty()) out.append(if (negative) "−" else "") else out.append(if (negative) " − " else " + ")
        out.append(coeff).append(v)
    }
    return if (out.isEmpty()) "0" else out.toString()
}

object SchoolEngines {
    val byId: Map<String, SchoolEngine> = listOf(AbcEngine, BiquadEngine, VertexEngine, DeriveEngine, CurveEngine,
        DotEngine, BalanceEngine, MolarEngine).associateBy { it.id }
    private val fallback = mapOf("quadrat" to "abc", "biquad" to "biquad", "quadfkt" to "vertex",
        "ableitregeln" to "derive", "kurven" to "curve", "skalar" to "dot", "gleichung" to "balance", "stoffmenge" to "molar")
    fun forTopic(topic: SchoolTopic): SchoolEngine? = byId[topic.calc] ?: fallback[topic.id]?.let(byId::get)
}

private object AbcEngine : SchoolEngine {
    override val id = "abc"
    override val fields = fields("a" to "1", "b" to "−1", "c" to "−2")
    override val equation = "ax^2+bx+c=0"
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome = when (val result = Quadratic.solve(values["a"].orEmpty(), values["b"].orEmpty(), values["c"].orEmpty(), german)) {
        QuadraticResult.Empty -> CalcOutcome.Empty
        QuadraticResult.AZero -> invalidA(german)
        is QuadraticResult.Solved -> CalcOutcome.Done(headline(result.count, german), result.roots.mapIndexed { i, root ->
            "${if (result.count == 1) "x" else "x_${i + 1}"} = $root"
        }, result.steps.map { CalcStep(it.label, it.lines) })
    }
}

private object BiquadEngine : SchoolEngine {
    override val id = "biquad"
    override val fields = fields("a" to "1", "b" to "−5", "c" to "4")
    override val equation = "ax^4+bx^2+c=0"
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val a = Rational.parse(values["a"].orEmpty()) ?: return CalcOutcome.Empty
        val b = Rational.parse(values["b"].orEmpty()) ?: return CalcOutcome.Empty
        val c = Rational.parse(values["c"].orEmpty()) ?: return CalcOutcome.Empty
        if (a == zero) return invalidA(german)
        val quadratic = Quadratic.solve(values["a"].orEmpty(), values["b"].orEmpty(), values["c"].orEmpty(), german) as QuadraticResult.Solved
        val substitution = CalcStep("Substitution", listOf("z = x^2", "${polyTex(listOf(2 to a, 1 to b, 0 to c), "z", german)} = 0"))
        val solve = CalcStep(if (german) "Quadratische Gleichung lösen" else "Solve the quadratic equation",
            quadratic.steps.flatMap { step -> step.lines.map { it.replace("x_", "z_").replace("x =", "z =") } })
        val d = b * b - four * a * c
        val roots = mutableListOf<Pair<Double, String>>()
        val back = mutableListOf<String>()
        if (d >= zero) {
            val exact = squareRoot(d)
            val zValues = if (d == zero) listOf(0) else listOf(-1, 1)
            zValues.forEachIndexed { index, sign ->
                val z = exact?.let { (-b + Rational.of(BigInteger.valueOf(sign.toLong())) * it) / (two * a) }
                val zDouble = z?.decimal()?.toDouble() ?: ((-b).decimal().toDouble() + sign * sqrt(d.decimal().toDouble())) / (two * a).decimal().toDouble()
                val zText = z?.number(german) ?: "\\frac{${(-b).number(german)} ${if (sign < 0) "−" else "+"} \\sqrt{${d.number(german)}}}{${(two * a).number(german)}}"
                val sub = if (zValues.size == 1) "z" else "z_${index + 1}"
                if (zDouble < -1e-10) {
                    back += "x^2 = $sub = $zText < 0"
                } else if (zDouble <= 1e-10) {
                    back += "x^2 = $sub = 0"
                    back += "x = 0"
                    roots += 0.0 to "0"
                } else {
                    back += "x^2 = $sub = $zText"
                    val root = z?.let(::squareRoot)
                    val positive = root?.number(german) ?: "\\sqrt{$zText}"
                    val negative = root?.let { (-it).number(german) } ?: "−\\sqrt{$zText}"
                    val approximation = if (root == null) " ≈ ${decimal(sqrt(zDouble), german)}" else ""
                    back += if (root == null) "x = ±\\sqrt{$zText} ≈ ±${decimal(sqrt(zDouble), german)}" else "x = ±\\sqrt{$zText} = ±$positive"
                    roots += -sqrt(zDouble) to (if (root == null) "$negative ≈ ${decimal(-sqrt(zDouble), german)}" else negative)
                    roots += sqrt(zDouble) to (if (root == null) "$positive ≈ ${decimal(sqrt(zDouble), german)}" else positive)
                }
            }
        }
        val sorted = roots.distinctBy { it.first }.sortedBy { it.first }
        val results = sorted.mapIndexed { i, (_, value) -> "${if (sorted.size == 1) "x" else "x_${i + 1}"} = $value" }
        return CalcOutcome.Done(headline(results.size, german), results,
            listOf(substitution, solve, CalcStep(if (german) "Rücksubstitution" else "Substitute back", back)))
    }
}

private object VertexEngine : SchoolEngine {
    override val id = "vertex"
    override val fields = fields("a" to "2", "b" to "−8", "c" to "5")
    override val equation = "f(x)=ax^2+bx+c"
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val a = Rational.parse(values["a"].orEmpty()) ?: return CalcOutcome.Empty
        val b = Rational.parse(values["b"].orEmpty()) ?: return CalcOutcome.Empty
        val c = Rational.parse(values["c"].orEmpty()) ?: return CalcOutcome.Empty
        if (a == zero) return invalidA(german)
        val xs = -b / (two * a)
        val ys = a * xs * xs + b * xs + c
        val x = xs.number(german)
        val y = ys.number(german)
        val point = if (german) "S($x\\,|\\,$y)" else "($x, $y)"
        val form = if (xs == zero) {
            "f(x) = ${when (a) { one -> ""; -one -> "−"; else -> a.number(german) }}x^2${term(ys, german)}"
        } else {
            val inside = if (xs < zero) "x + ${(-xs).number(german)}" else "x − $x"
            "f(x) = ${when (a) { one -> ""; -one -> "−"; else -> a.number(german) }}${if ("\\frac" in inside) "\\left($inside\\right)" else "($inside)"}^2${term(ys, german)}"
        }
        val vertex = CalcStep(if (german) "Scheitelpunkt" else "Vertex", listOf(
            "x_s = −\\frac{b}{2a} = −\\frac{${signed(b, german)}}{2\\cdot${signed(a, german)}} = $x",
            "y_s = f(x_s) = ${a.number(german)}\\cdot${squared(xs, german)}${productTerm(b, xs, german)}${constantTerm(c, german)} = $y",
            point,
        ))
        return CalcOutcome.Done(if (german) "Scheitelpunkt" else "Vertex", listOf(point, form),
            listOf(vertex, CalcStep(if (german) "Scheitelpunktform" else "Vertex form", listOf(form))))
    }
    private fun squared(x: Rational, german: Boolean): String = x.number(german).let { n ->
        when { x < zero || "\\frac" in n -> if ("\\frac" in n) "\\left($n\\right)^2" else "($n)^2"; else -> "$n^2" }
    }
    private fun productTerm(value: Rational, x: Rational, german: Boolean): String =
        " ${if (value < zero) "−" else "+"} ${value.abs().number(german)}\\cdot${signed(x, german)}"
    private fun constantTerm(value: Rational, german: Boolean): String =
        " ${if (value < zero) "−" else "+"} ${value.abs().number(german)}"
    private fun term(value: Rational, german: Boolean): String = when {
        value == zero -> ""
        value < zero -> " − ${(-value).number(german)}"
        else -> " + ${value.number(german)}"
    }
}
