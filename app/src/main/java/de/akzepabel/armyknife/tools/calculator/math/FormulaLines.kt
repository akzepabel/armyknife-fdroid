package de.akzepabel.armyknife.tools.calculator.math

internal val FormulaRelations = setOf("=", "≈", "→", "⇌", "≤", "≥", "<", ">", "≠", "∼")

internal data class FormulaLine(val row: MathNode.Row, val indent: Float)

/** Break at operators, keeping scripts, fractions and roots attached to their bases. */
internal fun formulaLines(
    row: MathNode.Row,
    width: Float,
    fallbackIndent: Float,
    measure: (MathNode.Row) -> Float,
): List<FormulaLine> {
    fun flatten(row: MathNode.Row): List<MathNode> = row.items.flatMapIndexed { i, n ->
        val scripted = row.items.getOrNull(i + 1).let { it is MathNode.Scripts || it is MathNode.Sup }
        when {
            n is MathNode.Row -> flatten(n)
            n is MathNode.Fence && !scripted && measure(MathNode.Row(listOf(n))) > width * 0.6f ->
                listOfNotNull(n.open.takeUnless { it == "." }?.let { MathNode.Text(it) }) + flatten(n.body) +
                    listOfNotNull(n.close.takeUnless { it == "." }?.let { MathNode.Text(it) })
            else -> listOf(n)
        }
    }
    val items = flatten(row)
    val relation = items.indexOfFirst { it is MathNode.Text && it.role == MathNode.Role.Operator && it.text in FormulaRelations }
    val leftWidth = if (relation > 0) measure(MathNode.Row(items.take(relation))) else fallbackIndent
    val indent = leftWidth.takeIf { it <= width * 0.4f } ?: fallbackIndent.coerceAtMost(width * 0.2f)
    val runs = ArrayList<List<MathNode>>()
    var run = ArrayList<MathNode>()
    for (item in items) {
        val breakBefore = item is MathNode.Text && item.role == MathNode.Role.Operator && (item.text in FormulaRelations || item.text in setOf("+", "−", "±"))
        if (breakBefore && run.isNotEmpty()) { runs += run; run = ArrayList() }
        run += item
        if (item is MathNode.Text && item.text == ";") { runs += run; run = ArrayList() }
    }
    if (run.isNotEmpty()) runs += run
    // a product too long for a line of its own breaks before its dots as well
    val pieces = runs.flatMap { r ->
        if (measure(MathNode.Row(r)) <= width - indent) listOf(r)
        else r.fold(listOf(emptyList<MathNode>())) { acc, n ->
            if (n is MathNode.Text && n.role == MathNode.Role.Operator && n.text == "·" && acc.last().isNotEmpty()) acc + listOf(listOf(n))
            else acc.dropLast(1) + listOf(acc.last() + n)
        }
    }
    val lines = ArrayList<FormulaLine>()
    var line = emptyList<MathNode>()
    for (r in pieces) {
        val room = width - if (lines.isEmpty()) 0f else indent
        if (line.isNotEmpty() && measure(MathNode.Row(line + r)) > room) {
            lines += FormulaLine(MathNode.Row(line), if (lines.isEmpty()) 0f else indent)
            line = emptyList()
        }
        line = line + r
    }
    if (line.isNotEmpty()) lines += FormulaLine(MathNode.Row(line), if (lines.isEmpty()) 0f else indent)
    return lines
}
