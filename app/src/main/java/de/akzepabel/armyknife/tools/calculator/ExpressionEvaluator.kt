package de.akzepabel.armyknife.tools.calculator

import de.akzepabel.armyknife.tools.calculator.math.Evaluation
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.MathError
import de.akzepabel.armyknife.tools.calculator.math.MathInput
import de.akzepabel.armyknife.tools.calculator.math.Parser

/**
 * Works out what the keypads type, from a bill of "48.60+12.30" to "¾ + 2² × √18" (see
 * [de.akzepabel.armyknife.tools.calculator.math.Tok] and [Parser]). Results are exact
 * ([Exact]); the Double functions are for the fields that only need a number.
 */
object ExpressionEvaluator {

    /**
     * Throws [MathError] when the sum has no answer or isn't finished. Open slots count as closed.
     * The engine's own arithmetic exceptions become [MathError] too, so no sum can crash the app.
     */
    fun evaluateExact(input: String, degrees: Boolean = true, x: Exact? = null): Evaluation =
        Exact.guard { Parser(MathInput.closed(normalize(input)), degrees, x).evaluate() }

    fun evaluate(input: String): Double = evaluateExact(input).value.toDouble()

    /** Null instead of throwing; used for the live preview. */
    fun tryEvaluate(input: String): Double? =
        try {
            evaluate(input).takeIf { it.isFinite() }
        } catch (_: MathError) {
            null
        }

    fun tryExact(input: String, degrees: Boolean = true, x: Exact? = null): Evaluation? =
        try {
            evaluateExact(input, degrees, x)
        } catch (_: MathError) {
            null
        }

    private fun normalize(s: String) = s.replace(" ", "").replace(" ", "").replace('-', '−')
}
