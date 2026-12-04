package de.akzepabel.armyknife.tools.lookup.school

import java.math.BigInteger
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.sqrt

private val Z = Rational.of(BigInteger.ZERO)
private val O = Rational.of(BigInteger.ONE)
private fun r(n: Long) = Rational.of(BigInteger.valueOf(n))
private fun n3(x: Double, german: Boolean) = BigDecimal.valueOf(if (abs(x) < 0.0005) 0.0 else x)
    .setScale(3, RoundingMode.HALF_UP).toPlainString().replace('-', '−').let { if (german) it.replace(".", "{,}") else it }
private fun power(x: Int) = when (x) { 0 -> ""; 1 -> "x"; else -> "x^$x" }
private fun tex(p: Polynomial, german: Boolean) = polyTex(p.c.indices.reversed().map { it to p.c[it] }, "x", german)
    .replace(Regex("\\^\\{([0-4])\\}"), "^$1")
private fun substituted(x: Rational, german: Boolean): String {
    val s = x.number(german)
    return if (x < Z || "\\frac" in s) { if ("\\frac" in s) "\\left($s\\right)" else "($s)" } else s
}

/** Coefficients are exact and indexed by power. */
internal data class Polynomial(val c: List<Rational>) {
    val degree get() = c.indexOfLast { it != Z }.coerceAtLeast(0)
    fun derivative() = Polynomial((1 until c.size).map { c[it] * r(it.toLong()) }.ifEmpty { listOf(Z) })
    fun at(x: Rational): Rational = c.asReversed().fold(Z) { acc, v -> acc * x + v }
    fun at(x: Double): Double = c.asReversed().fold(0.0) { acc, v -> acc * x + v.decimal().toDouble() }
    fun divide(root: Rational): Polynomial {
        val a = MutableList(degree) { Z }
        a[degree - 1] = c[degree]
        for (i in degree - 2 downTo 0) a[i] = c[i + 1] + root * a[i + 1]
        require(c[0] + root * a[0] == Z)
        return Polynomial(a)
    }
    companion object {
        private val coefficient = Regex("(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)(?:/(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+))?|½|¼|¾")
        fun parse(input: String): Polynomial? {
            var s = input.trim().replace(" ", "").replace('−', '-').replace('·', '*')
                .replace("²", "^2").replace("³", "^3").replace("⁴", "^4")
            if (s.startsWith("f(x)=")) s = s.removePrefix("f(x)=")
            if (s.isEmpty()) return null
            val sums = MutableList(5) { Z }
            var pos = 0
            while (pos < s.length) {
                val sign = when (s[pos]) { '+' -> { pos++; 1 }; '-' -> { pos++; -1 }; else -> if (pos == 0) 1 else return null }
                if (pos >= s.length) return null
                val match = coefficient.find(s, pos)?.takeIf { it.range.first == pos }
                val raw = match?.value
                if (raw != null) pos += raw.length
                if (s.getOrNull(pos) == '*') pos++
                val x = s.getOrNull(pos) == 'x'
                var exponent = 0
                if (x) {
                    pos++
                    exponent = 1
                    if (s.getOrNull(pos) == '^') {
                        pos++
                        val start = pos
                        while (s.getOrNull(pos)?.isDigit() == true) pos++
                        exponent = s.substring(start, pos).toIntOrNull() ?: return null
                    } else if (s.getOrNull(pos)?.isDigit() == true) return null
                } else if (raw == null || s.getOrNull(pos - 1) == '*') return null
                if (exponent !in 0..4) return null
                val value = when (raw) {
                    null -> O
                    "½" -> Rational.of(BigInteger.ONE, BigInteger.valueOf(2))
                    "¼" -> Rational.of(BigInteger.ONE, BigInteger.valueOf(4))
                    "¾" -> Rational.of(BigInteger.valueOf(3), BigInteger.valueOf(4))
                    else -> if ('/' in raw) {
                        val pieces = raw.split('/')
                        val a = Rational.parse(pieces[0]) ?: return null
                        val b = Rational.parse(pieces[1]) ?: return null
                        if (b == Z) return null
                        a / b
                    } else Rational.parse(raw) ?: return null
                }
                sums[exponent] = sums[exponent] + if (sign < 0) -value else value
                if (pos < s.length && s[pos] != '+' && s[pos] != '-') return null
            }
            return Polynomial(sums)
        }
    }
}

private fun parseInput(values: Map<String, String>, german: Boolean): Pair<Polynomial?, CalcOutcome?> {
    val input = values["f"].orEmpty()
    if (input.isBlank()) return null to CalcOutcome.Empty
    val p = Polynomial.parse(input)
    return p to if (p == null) CalcOutcome.Invalid(setOf("f"), if (german) "Nur Polynome bis Grad 4" else "Only polynomials up to degree 4") else null
}
private fun term(c: Rational, exponent: Int, german: Boolean) = polyTex(listOf(exponent to c), "x", german)
    .replace(Regex("\\^\\{([0-4])\\}"), "^$1")
private fun ruleLines(p: Polynomial, german: Boolean): List<String> = p.c.indices.reversed().filter { p.c[it] != Z }.map { exponent ->
    val c = p.c[exponent]
    val before = term(c, exponent, german)
    val wrapped = if ("\\frac" in before) "\\left($before\\right)" else "($before)"
    if (exponent == 0) "$wrapped' = 0" else {
        val result = term(c * r(exponent.toLong()), exponent - 1, german)
        val expanded = if (c.abs() == O) "" else "${if ("\\frac" in c.number(german)) substituted(c, german) else c.number(german)}\\cdot$exponent${power(exponent - 1)} = "
        "$wrapped' = $expanded$result"
    }
}.ifEmpty { listOf("(0)' = 0") }

internal object DeriveEngine : SchoolEngine {
    override val id = "derive"
    override val fields = listOf(CalcField("f", LocalText("f(x) =", "f(x) ="), "x^3 - 3x^2 + 2", CalcKeyboard.Text))
    override val equation: String? = null
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val (p, error) = parseInput(values, german)
        if (error != null) return error
        p!!
        val derived = "f'(x) = ${tex(p.derivative(), german)}"
        return CalcOutcome.Done(if (german) "Ableitung" else "Derivative", listOf(derived), listOf(
            CalcStep(if (german) "Potenzregel" else "Power rule", listOf("f(x) = ${tex(p, german)}") + ruleLines(p, german)),
            CalcStep(if (german) "Summenregel" else "Sum rule", listOf(derived)),
        ))
    }
}

private data class Root(val value: Double, val exact: Rational? = null, val radical: String? = null) {
    fun display(german: Boolean) = exact?.number(german) ?: radical?.let { "$it ≈ ${n3(value, german)}" } ?: "≈ ${n3(value, german)}"
    /** "x_1 = …", or "x_1 ≈ …" for a value known only numerically. */
    fun line(lhs: String, german: Boolean) = if (exact == null && radical == null) "$lhs ≈ ${n3(value, german)}" else "$lhs = ${display(german)}"
    fun coordinate(german: Boolean) = exact?.number(german) ?: radical ?: "≈ ${n3(value, german)}"
}
private fun sqrtExact(x: Rational): Rational? {
    if (x < Z) return null
    val a = x.n.floorSqrt(); val b = x.d.floorSqrt()
    return if (a * a == x.n && b * b == x.d) Rational.of(a, b) else null
}
private fun radical(x: Rational, negative: Boolean, german: Boolean): String {
    val prefix = if (negative) "−" else ""
    if (x.n == BigInteger.ONE && x.d > BigInteger.ONE) return "$prefix\\frac{1}{\\sqrt{${x.d}}}"
    return "$prefix\\sqrt{${x.number(german)}}"
}
private fun divisors(x: BigInteger): List<BigInteger> {
    if (x == BigInteger.ZERO) return listOf(BigInteger.ZERO)
    val out = mutableSetOf<BigInteger>()
    val limit = x.abs().floorSqrt().min(BigInteger.valueOf(100000))
    var i = BigInteger.ONE
    while (i <= limit) { if (x.abs() % i == BigInteger.ZERO) { out += i; out += x.abs() / i }; i++ }
    return out.sorted()
}
private fun rationalCandidates(p: Polynomial): List<Rational> {
    val scale = p.c.take(p.degree + 1).fold(BigInteger.ONE) { acc, c -> acc / acc.gcd(c.d) * c.d }
    val integers = p.c.map { it.n * (scale / it.d) }
    return divisors(integers[0]).flatMap { numerator ->
        divisors(integers[p.degree]).flatMap { denominator ->
            if (denominator == BigInteger.ZERO) emptyList() else listOf(Rational.of(numerator, denominator), Rational.of(-numerator, denominator))
        }
    }.distinct().sorted()
}
private fun quadraticRoots(p: Polynomial, german: Boolean): List<Root> {
    val a = p.c[2]; val b = p.c[1]; val c = p.c[0]
    val d = b * b - r(4) * a * c
    if (d < Z) return emptyList()
    val sq = sqrtExact(d)
    if (sq != null) return listOf(Root(((-b - sq) / (r(2) * a)).decimal().toDouble(), (-b - sq) / (r(2) * a)),
        Root(((-b + sq) / (r(2) * a)).decimal().toDouble(), (-b + sq) / (r(2) * a))).distinctBy { it.exact }.sortedBy { it.value }
    if (b == Z) {
        val rad = -c / a
        if (rad > Z) return listOf(Root(-sqrt(rad.decimal().toDouble()), radical = radical(rad, true, german)), Root(sqrt(rad.decimal().toDouble()), radical = radical(rad, false, german)))
    }
    val denominator = (r(2) * a).decimal().toDouble()
    return listOf(-1, 1).map { sign ->
        val v = (-b.decimal().toDouble() + sign * sqrt(d.decimal().toDouble())) / denominator
        val expression = "\\frac{${(-b).number(german)} ${if (sign < 0) "−" else "+"} \\sqrt{${d.number(german)}}}{${(r(2) * a).number(german)}}"
        Root(v, radical = expression)
    }.sortedBy { it.value }
}
private fun numericalRoots(p: Polynomial): List<Root> {
    if (p.degree == 0) return emptyList()
    if (p.degree == 1) {
        val x = -p.c[0] / p.c[1]
        return listOf(Root(x.decimal().toDouble(), x))
    }
    val bound = 1.0 + (0 until p.degree).maxOf { abs((p.c[it] / p.c[p.degree]).decimal().toDouble()) }
    val cuts = (listOf(-bound) + numericalRoots(p.derivative()).map { it.value } + bound).distinct().sorted()
    val roots = mutableListOf<Double>()
    for (x in cuts.drop(1).dropLast(1)) if (abs(p.at(x)) < 1e-7) roots += x
    for ((l, h) in cuts.zipWithNext()) {
        var low = l; var high = h
        val left = p.at(low); val right = p.at(high)
        if (left * right >= 0) continue
        repeat(90) { val mid = (low + high) / 2; if (p.at(mid) * left > 0) low = mid else high = mid }
        roots += (low + high) / 2
    }
    return roots.sorted().distinctBy { (it * 1e7).toLong() }.map { Root(it) }
}
private data class SolvedRoots(val roots: List<Root>, val steps: List<String>)
private fun solveRoots(p: Polynomial, german: Boolean, factor: Boolean = false): SolvedRoots {
    if (p.degree == 0) return SolvedRoots(emptyList(), emptyList())
    var rest = p
    val roots = mutableListOf<Root>()
    val steps = mutableListOf<String>()
    val multiplicity = linkedMapOf<Rational, Int>()
    while (rest.degree > 0) {
        val rational = rationalCandidates(rest).firstOrNull { rest.at(it) == Z } ?: break
        multiplicity[rational] = (multiplicity[rational] ?: 0) + 1
        rest = rest.divide(rational)
    }
    multiplicity.keys.forEach { roots += Root(it.decimal().toDouble(), it) }
    if (factor && multiplicity.isNotEmpty()) {
        // one line: f(x) = (x − r)^k·…·(rest); a constant rest stands in front, 1 is left out
        val factors = multiplicity.entries.sortedBy { it.key }.joinToString("\\cdot") { (r, k) ->
            val base = if (r == Z) "x" else "(x ${if (r < Z) "+" else "−"} ${r.abs().number(german)})"
            if (k == 1) base else "$base^$k"
        }
        val line = when {
            rest.degree == 0 && rest.c[0] == O -> factors
            rest.degree == 0 -> rest.c[0].number(german).let { if ("\\frac" in it || rest.c[0] < Z) "\\left($it\\right)\\cdot$factors" else "$it\\cdot$factors" }
            else -> "$factors\\cdot(${tex(rest, german)})"
        }
        steps += "f(x) = $line"
    }
    when (rest.degree) {
        1 -> roots += numericalRoots(rest)
        2 -> {
            if (factor) {
                if (rest.c[1] == Z) {
                    // no x term: x² = −c/a directly
                    val q = -rest.c[0] / rest.c[2]
                    steps += "${tex(rest, german)} = 0"
                    steps += "x^2 = ${q.number(german)}"
                    if (q > Z) steps += "x = ±${sqrtExact(q)?.number(german) ?: "\\sqrt{${q.number(german)}}"}"
                } else {
                    val scale = rest.c.take(3).fold(BigInteger.ONE) { acc, c -> acc / acc.gcd(c.d) * c.d }
                    val coefficients = (0..2).map { (rest.c[it].n * (scale / rest.c[it].d)).toString() }
                    val q = Quadratic.solve(coefficients[2], coefficients[1], coefficients[0], german) as QuadraticResult.Solved
                    steps += q.steps.flatMap { it.lines }
                }
            }
            roots += quadraticRoots(rest, german)
        }
        3, 4 -> roots += numericalRoots(rest)
    }
    return SolvedRoots(roots.sortedBy { it.value }.distinctBy { (it.value * 1e7).toLong() }, steps)
}
private fun point(kind: String, root: Root, y: String, german: Boolean) = if (german) "$kind(${root.coordinate(german)}\\,|\\,$y)" else "$kind(${root.coordinate(german)}, $y)"
private fun yAt(p: Polynomial, root: Root, german: Boolean) = root.exact?.let { p.at(it).number(german) } ?: "≈ ${n3(p.at(root.value), german)}"

internal object CurveEngine : SchoolEngine {
    override val id = "curve"
    override val fields = listOf(CalcField("f", LocalText("f(x) =", "f(x) ="), "x^3 - 3x", CalcKeyboard.Text))
    override val equation: String? = null
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val (p, error) = parseInput(values, german)
        if (error != null) return error
        p!!
        val d1 = p.derivative(); val d2 = d1.derivative(); val d3 = d2.derivative()
        val derivatives = CalcStep(if (german) "Ableitungen" else "Derivatives", listOf("f(x) = ${tex(p, german)}",
            "f'(x) = ${tex(d1, german)}", "f''(x) = ${tex(d2, german)}", "f'''(x) = ${tex(d3, german)}"))
        val powers = p.c.indices.filter { p.c[it] != Z }
        val symmetry = when {
            powers.all { it % 2 == 0 } -> listOf("f(−x) = f(x)", "\\text{${if (german) "achsensymmetrisch zur y-Achse" else "symmetric about the y-axis"}}")
            powers.all { it % 2 == 1 } -> listOf("f(−x) = −f(x)", "\\text{${if (german) "punktsymmetrisch zum Ursprung" else "symmetric about the origin"}}")
            else -> listOf("\\text{${if (german) "keine einfache Symmetrie" else "no simple symmetry"}}")
        }
        val zeros = solveRoots(p, german, factor = true)
        val zeroLines = listOf("f(x) = ${tex(p, german)} = 0") + zeros.steps + zeros.roots.mapIndexed { i, root -> root.line(if (zeros.roots.size == 1) "x" else "x_${i + 1}", german) }
        val results = mutableListOf<String>()
        results += zeros.roots.map { point("N", it, "0", german) }
        val extremaLines = mutableListOf("f'(x) = ${tex(d1, german)} = 0")
        solveRoots(d1, german).roots.forEachIndexed { i, root ->
            val second = d2.at(root.value)
            val sign = when { second > 1e-7 -> ">"; second < -1e-7 -> "<"; else -> "=" }
            val secondText = root.exact?.let { "= " + d2.at(it).number(german) } ?: "≈ ${n3(second, german)}"
            extremaLines += "f''(${root.coordinate(german)}) $secondText" + if (sign == "=" && root.exact != null) "" else " $sign 0"
            val kind = if (second > 1e-7) "T" else if (second < -1e-7) "H" else {
                val eps = 1e-5 * (1 + abs(root.value))
                val before = d1.at(root.value - eps); val after = d1.at(root.value + eps)
                if (before < 0 && after > 0) "T" else if (before > 0 && after < 0) "H" else "S"
            }
            val label = when (kind) {
                "T" -> if (german) "Tiefpunkt" else "minimum"
                "H" -> if (german) "Hochpunkt" else "maximum"
                else -> if (german) "Sattelpunkt" else "saddle point"
            }
            if (sign == "=") extremaLines += "\\text{${if (german) "kein Extremum über f''" else "f'' test fails"}}"
            extremaLines += "\\text{$label}"
            val marked = point(kind, root, yAt(p, root, german), german)
            extremaLines += marked
            results += marked
        }
        val inflectionLines = mutableListOf("f''(x) = ${tex(d2, german)} = 0")
        solveRoots(d2, german).roots.forEach { root ->
            val third = d3.at(root.value)
            val eps = 1e-5 * (1 + abs(root.value))
            if (abs(third) > 1e-7 || d2.at(root.value - eps) * d2.at(root.value + eps) < 0) {
                inflectionLines += "f'''(${root.coordinate(german)}) ${root.exact?.let { "= " + d3.at(it).number(german) } ?: "≈ ${n3(third, german)}"} ${if (third > 0) ">" else if (third < 0) "<" else "="} 0"
                val marked = point("W", root, yAt(p, root, german), german)
                inflectionLines += marked
                results += marked
            }
        }
        return CalcOutcome.Done(if (german) "Kurvendiskussion" else "Curve sketching", results,
            // a step whose equation has no x left (f, f' or f'' constant) is left out
            listOfNotNull(derivatives, CalcStep(if (german) "Symmetrie" else "Symmetry", symmetry),
                CalcStep(if (german) "Nullstellen" else "Zeros", zeroLines).takeIf { p.degree > 0 },
                CalcStep(if (german) "Extremstellen" else "Extrema", extremaLines).takeIf { d1.degree > 0 },
                CalcStep(if (german) "Wendestellen" else "Inflection points", inflectionLines).takeIf { d2.degree > 0 }))
    }
}
