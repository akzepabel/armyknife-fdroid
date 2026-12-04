package de.akzepabel.armyknife.tools.lookup.school

import de.akzepabel.armyknife.tools.lookup.ElementIndex
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

private val z = Rational.of(BigInteger.ZERO)
private val one = Rational.of(BigInteger.ONE)
private fun shown(value: BigDecimal, places: Int, german: Boolean) = value.setScale(places, RoundingMode.HALF_UP)
    .toPlainString().replace('-', '−').let { if (german) it.replace(".", "{,}") else it }

/** Shared formula parser for both chemistry engines. The index comes from the app's element asset. */
internal object ChemistryElements {
    var index: ElementIndex? = null
}

private sealed interface FormulaResult {
    data class Parsed(val formula: Formula) : FormulaResult
    data class Unknown(val symbol: String) : FormulaResult
    data object Ion : FormulaResult
    data object Invalid : FormulaResult
}
private data class Formula(val raw: String, val counts: LinkedHashMap<String, BigInteger>) {
    fun tex(): String = raw.split('·', '*').map { part ->
        val multiplier = part.takeWhile { it.isDigit() }
        val body = part.drop(multiplier.length)
        val formatted = body.replace(Regex("([0-9]+)")) { "_{${it.value}}" }
        (if (multiplier.isEmpty()) "" else multiplier) + "\\mathrm{$formatted}"
    }.joinToString("\\cdot")
}

private fun parseFormula(input: String, index: ElementIndex): FormulaResult {
    val raw = input.filterNot(Char::isWhitespace)
    if (raw.isEmpty()) return FormulaResult.Invalid
    if (raw.any { it == '+' || it == '-' || it == '−' || it == '^' }) return FormulaResult.Ion
    val symbols = index.all.map { it.symbol }.toSet()
    val counts = linkedMapOf<String, BigInteger>()
    for (part in raw.split('·', '*')) {
        if (part.isEmpty()) return FormulaResult.Invalid
        var pos = 0
        fun number(): BigInteger {
            val start = pos
            while (pos < part.length && part[pos].isDigit()) pos++
            return if (start == pos) BigInteger.ONE else part.substring(start, pos).toBigInteger()
        }
        val hydrate = number()
        if (hydrate == BigInteger.ZERO || pos == part.length) return FormulaResult.Invalid
        fun group(nested: Boolean): FormulaResult {
            val local = linkedMapOf<String, BigInteger>()
            var any = false
            while (pos < part.length && part[pos] != ')') {
                val symbol: String
                val sub: Map<String, BigInteger>
                if (part[pos] == '(') {
                    pos++
                    val inner = group(true)
                    if (inner !is FormulaResult.Parsed) return inner
                    sub = inner.formula.counts
                    symbol = ""
                } else {
                    if (!part[pos].isUpperCase()) return FormulaResult.Invalid
                    val start = pos++
                    while (pos < part.length && part[pos].isLowerCase()) pos++
                    symbol = part.substring(start, pos)
                    if (symbol !in symbols) return FormulaResult.Unknown(symbol)
                    sub = mapOf(symbol to BigInteger.ONE)
                }
                val count = number()
                if (count == BigInteger.ZERO) return FormulaResult.Invalid
                sub.forEach { (key, value) -> local[key] = (local[key] ?: BigInteger.ZERO) + value * count }
                any = true
            }
            if (!any || (nested && (pos == part.length || part[pos++] != ')'))) return FormulaResult.Invalid
            return FormulaResult.Parsed(Formula("", LinkedHashMap(local)))
        }
        val result = group(false)
        if (result !is FormulaResult.Parsed) return result
        if (pos != part.length) return FormulaResult.Invalid
        result.formula.counts.forEach { (key, value) -> counts[key] = (counts[key] ?: BigInteger.ZERO) + value * hydrate }
    }
    return FormulaResult.Parsed(Formula(raw, LinkedHashMap(counts)))
}

private fun formulaError(result: FormulaResult, field: String, german: Boolean): CalcOutcome.Invalid =
    CalcOutcome.Invalid(setOf(field), when (result) {
        is FormulaResult.Unknown -> (if (german) "Unbekanntes Element: " else "Unknown element: ") + result.symbol
        FormulaResult.Ion -> if (german) "Ionen werden nicht unterstützt" else "Ions are not supported"
        else -> if (german) "Nicht eindeutig ausgleichbar" else "Cannot be balanced uniquely"
    })

private fun positiveKernel(matrix: List<List<Rational>>): List<BigInteger>? {
    val rows = matrix.map { it.toMutableList() }.toMutableList()
    val columns = matrix.firstOrNull()?.size ?: return null
    var pivotRow = 0
    val pivots = mutableListOf<Int>()
    for (column in 0 until columns) {
        val found = (pivotRow until rows.size).firstOrNull { rows[it][column] != z } ?: continue
        val tmp = rows[pivotRow]; rows[pivotRow] = rows[found]; rows[found] = tmp
        val pivot = rows[pivotRow][column]
        for (j in column until columns) rows[pivotRow][j] = rows[pivotRow][j] / pivot
        for (i in rows.indices) if (i != pivotRow) {
            val factor = rows[i][column]
            for (j in column until columns) rows[i][j] = rows[i][j] - factor * rows[pivotRow][j]
        }
        pivots += column
        pivotRow++
        if (pivotRow == rows.size) break
    }
    if (columns - pivots.size != 1) return null
    val free = (0 until columns).first { it !in pivots }
    val solution = MutableList(columns) { z }
    solution[free] = one
    pivots.forEachIndexed { row, column -> solution[column] = -rows[row][free] }
    if (solution.any { it <= z }) return null
    val scale = solution.fold(BigInteger.ONE) { a, b -> a / a.gcd(b.d) * b.d }
    val integers = solution.map { it.n * (scale / it.d) }
    val gcd = integers.reduce(BigInteger::gcd)
    return integers.map { it / gcd }
}

internal object BalanceEngine : SchoolEngine {
    override val id = "balance"
    override val fields = listOf(CalcField("reaction", LocalText("Reaktion", "Reaction"), "H2 + O2 -> H2O", CalcKeyboard.Text))
    override val equation: String? = null
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val reaction = values["reaction"].orEmpty().trim()
        if (reaction.isEmpty()) return CalcOutcome.Empty
        val bad = { CalcOutcome.Invalid(setOf("reaction"), if (german) "Nicht eindeutig ausgleichbar" else "Cannot be balanced uniquely") }
        if (Regex("\\+\\s*\\+|[A-Za-z0-9)]-\\s*(?:->|→|=|⟶|$)|\\^").containsMatchIn(reaction))
            return CalcOutcome.Invalid(setOf("reaction"), if (german) "Ionen werden nicht unterstützt" else "Ions are not supported")
        val sides = reaction.split(Regex("->|→|=|⟶"))
        if (sides.size != 2) return bad()
        val index = ChemistryElements.index ?: return CalcOutcome.Empty
        val parsed = sides.map { side -> side.split('+').map { species ->
            val formula = species.trim().replace(Regex("^[0-9]+"), "")
            parseFormula(formula, index)
        } }
        val error = parsed.flatten().firstOrNull { it !is FormulaResult.Parsed }
        if (error != null) return formulaError(error, "reaction", german)
        val left = parsed[0].map { (it as FormulaResult.Parsed).formula }
        val right = parsed[1].map { (it as FormulaResult.Parsed).formula }
        if (left.isEmpty() || right.isEmpty()) return bad()
        val all = left + right
        val elements = all.flatMap { it.counts.keys }.distinct()
        val matrix = elements.map { element -> all.mapIndexed { i, f ->
            Rational.of((f.counts[element] ?: BigInteger.ZERO) * if (i < left.size) BigInteger.ONE else BigInteger.ONE.negate())
        } }
        val coefficients = positiveKernel(matrix) ?: return bad()
        fun species(formula: Formula, coefficient: BigInteger) =
            (if (coefficient == BigInteger.ONE) "" else "$coefficient\\,") + formula.tex()
        val equation = left.indices.joinToString(" + ") { species(left[it], coefficients[it]) } +
            " \\longrightarrow " + right.indices.joinToString(" + ") { species(right[it], coefficients[left.size + it]) }
        val atomLines = elements.map { element ->
            fun side(formulas: List<Formula>, offset: Int): String {
                val terms = formulas.mapIndexedNotNull { i, f -> f.counts[element]?.let { count ->
                    "${coefficients[offset + i]}\\cdot$count"
                } }
                return terms.joinToString(" + ")
            }
            val total = left.indices.fold(BigInteger.ZERO) { sum, i -> sum + coefficients[i] * (left[i].counts[element] ?: BigInteger.ZERO) }
            "\\mathrm{$element}:\\ ${side(left, 0)} = $total = ${side(right, left.size)}"
        }
        val label = if (german) "Ausgeglichen" else "Balanced"
        return CalcOutcome.Done(label, listOf(equation), listOf(
            CalcStep(if (german) "Atome je Element" else "Atoms per element", atomLines),
            CalcStep(label, listOf(equation)),
        ))
    }
}

internal object MolarEngine : SchoolEngine {
    override val id = "molar"
    override val fields = listOf(
        CalcField("formula", LocalText("Formel", "Formula"), "H2SO4", CalcKeyboard.Text),
        CalcField("m", LocalText("m in g", "m in g"), "", optional = true),
    )
    override val equation: String? = null
    override fun solve(values: Map<String, String>, german: Boolean): CalcOutcome {
        val input = values["formula"].orEmpty()
        if (input.isBlank()) return CalcOutcome.Empty
        val index = ChemistryElements.index ?: return CalcOutcome.Empty
        val parsed = parseFormula(input, index)
        if (parsed !is FormulaResult.Parsed) return formulaError(parsed, "formula", german)
        val mRaw = values["m"].orEmpty()
        val mass = if (mRaw.isBlank()) null else Rational.parse(mRaw) ?: return CalcOutcome.Empty
        val atoms = parsed.formula.counts
        val masses = index.all.associateBy { it.symbol }
        val terms = atoms.map { (symbol, count) ->
            val elementMass = BigDecimal(masses.getValue(symbol).mass)
            val shownMass = elementMass.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
                .toPlainString().replace(".", if (german) "{,}" else ".")
            val term = (if (count == BigInteger.ONE) "" else "$count\\cdot") + shownMass
            term to elementMass.multiply(BigDecimal(count))
        }
        val total = terms.fold(BigDecimal.ZERO) { sum, (_, value) -> sum + value }
        val rounded = shown(total, 2, german)
        val formulaTex = parsed.formula.tex()
        val molar = "M($formulaTex) = ${terms.joinToString(" + ") { it.first }} = $rounded\\ \\mathrm{g/mol}"
        val results = mutableListOf("M($formulaTex) = $rounded\\ \\mathrm{g/mol}")
        val steps = mutableListOf(CalcStep(if (german) "Molare Masse" else "Molar mass", listOf(molar)))
        if (mass != null) {
            val grams = BigDecimal(mass.n).divide(BigDecimal(mass.d), 12, RoundingMode.HALF_UP)
            val amount = grams.divide(total, 3, RoundingMode.HALF_UP)
            val line = "n = \\frac{m}{M} = \\frac{${mass.number(german)}\\ \\mathrm{g}}{$rounded\\ \\mathrm{g/mol}} ≈ ${shown(amount, 3, german)}\\ \\mathrm{mol}"
            results += "n ≈ ${shown(amount, 3, german)}\\ \\mathrm{mol}"
            steps += CalcStep(if (german) "Stoffmenge" else "Amount of substance", listOf(line))
        }
        return CalcOutcome.Done(if (german) "Molare Masse" else "Molar mass", results, steps)
    }
}
