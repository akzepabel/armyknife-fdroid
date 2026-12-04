package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import kotlin.math.ceil
import kotlin.math.expm1
import kotlin.math.ln1p
import kotlin.math.roundToInt

enum class InterestKind { Save, Borrow }

enum class InterestField { Start, Monthly, Amount, Rate, Years, Goal }

/**
 * What the interest pane works out: the kind's default (the balance when saving, the instalment
 * when borrowing) or one of the other values, which the [InterestField.Goal] field then stands for.
 */
enum class InterestSolve { Balance, Monthly, Years, Rate, Instalment, Amount;

    companion object {
        fun options(kind: InterestKind) = when (kind) {
            InterestKind.Save -> listOf(Balance, Monthly, Years, Rate)
            InterestKind.Borrow -> listOf(Instalment, Amount, Years, Rate)
        }

        fun default(kind: InterestKind) = if (kind == InterestKind.Save) Balance else Instalment
    }
}

/**
 * Interest: saving (a [start] sum plus a [monthly] payment) or borrowing (an [amount] paid back in
 * equal monthly instalments), at a yearly [rate] over [years]. Each field is typed on the keypad
 * and may be a sum. Payments fall at the end of each month. Interest is added monthly (the yearly
 * rate split into twelve), or with [yearly] once a year: savings paid in during a year then earn
 * simple interest for the months left, and a loan uses the monthly rate that compounds to the
 * yearly one. [solve] picks the value to work out; everything is then computed with it filled in.
 */
data class InterestState(
    val kind: InterestKind = InterestKind.Save,
    val start: String = "",
    val monthly: String = "",
    val amount: String = "",
    val rate: String = "",
    val years: String = "10",
    val goal: String = "",
    val yearly: Boolean = false,
    val solve: InterestSolve = InterestSolve.Balance,
    val active: InterestField = InterestField.Start,
) {
    /** [solve] as far as it fits the [kind]; anything else falls back to the kind's default. */
    val solving: InterestSolve
        get() = solve.takeIf { it in InterestSolve.options(kind) } ?: InterestSolve.default(kind)

    /** The fields of the current [kind], in keypad "Next" order; the solved one's slot holds the goal. */
    val fields: List<InterestField>
        get() {
            val base = if (kind == InterestKind.Save) listOf(InterestField.Start, InterestField.Monthly, InterestField.Rate, InterestField.Years)
            else listOf(InterestField.Amount, InterestField.Rate, InterestField.Years)
            val hidden = when (solving) {
                InterestSolve.Monthly -> InterestField.Monthly
                InterestSolve.Rate -> InterestField.Rate
                InterestSolve.Years -> InterestField.Years
                InterestSolve.Amount -> InterestField.Amount
                else -> null
            }
            return if (hidden == null) base else base.map { if (it == hidden) InterestField.Goal else it }
        }

    fun text(f: InterestField): String = when (f) {
        InterestField.Start -> start
        InterestField.Monthly -> monthly
        InterestField.Amount -> amount
        InterestField.Rate -> rate
        InterestField.Years -> years
        InterestField.Goal -> goal
    }

    private fun money(s: String) = (ExprInput.value(s) ?: 0.0).coerceAtLeast(0.0)

    val startValue: Double get() = money(start)
    val monthlyValue: Double get() = money(monthly)
    val amountValue: Double get() = money(amount)
    val goalValue: Double get() = money(goal)

    /** Percent a year, 0 to [MAX_RATE]. */
    val rateValue: Double get() = (ExprInput.value(rate) ?: 0.0).coerceIn(0.0, MAX_RATE)

    val yearsCount: Int get() = (ExprInput.value(years) ?: 0.0).roundToInt().coerceIn(0, MAX_YEARS)

    private val typedMonths: Int get() = yearsCount * 12

    // --- The solved values ---

    /** Saving: the monthly payment that reaches the goal. */
    val solvedMonthly: Double?
        get() {
            if (solving != InterestSolve.Monthly) return null
            val goal = goalValue
            if (goal <= 0.0) return null
            val fromStart = balanceAt(typedMonths, startValue, 0.0, rateValue)
            if (fromStart >= goal) return 0.0
            // The balance is linear in the monthly payment, so one unit's worth tells the rest.
            val perMonth = balanceAt(typedMonths, 0.0, 1.0, rateValue)
            if (perMonth <= 0.0) return null
            return (goal - fromStart) / perMonth
        }

    /** The whole months that reach the goal (saving) or pay the loan off (borrowing). */
    val solvedMonths: Int?
        get() {
            if (solving != InterestSolve.Years) return null
            val goal = goalValue
            if (goal <= 0.0) return null
            if (kind == InterestKind.Save) {
                var n = 0
                while (n <= MAX_YEARS * 12 && balanceAt(n, startValue, monthlyValue, rateValue) < goal) n++
                return if (n > MAX_YEARS * 12) null else n
            }
            val p = amountValue
            val i = monthlyRateOf(rateValue)
            if (i > 0.0 && goal <= p * i) return null
            val n = if (i == 0.0) ceil(p / goal).toInt() else ceil(-ln1p(-p * i / goal) / ln1p(i)).toInt()
            return if (n > MAX_YEARS * 12) null else n
        }

    /** The yearly rate that reaches the goal. */
    val solvedRate: Double?
        get() {
            if (solving != InterestSolve.Rate) return null
            val goal = goalValue
            val n = typedMonths
            if (goal <= 0.0 || n <= 0) return null
            val f: (Double) -> Double = if (kind == InterestKind.Save) ({ r -> balanceAt(n, startValue, monthlyValue, r) })
            else ({ r -> instalmentOf(amountValue, n, r) ?: 0.0 })
            if (goal < f(0.0) || goal > f(MAX_RATE)) return null
            var lo = 0.0
            var hi = MAX_RATE
            while (hi - lo > RATE_TOLERANCE) {
                val mid = (lo + hi) / 2
                if (f(mid) < goal) lo = mid else hi = mid
            }
            return (lo + hi) / 2
        }

    /** Borrowing: what an instalment of the goal raises. */
    val solvedAmount: Double?
        get() {
            if (solving != InterestSolve.Amount) return null
            val goal = goalValue
            if (goal <= 0.0) return null
            val unit = instalmentOf(1.0, typedMonths, rateValue) ?: return null
            return goal / unit
        }

    /** False while the value solved for has no answer; the rest of the outcome then means nothing either. */
    val answered: Boolean
        get() = when (solving) {
            InterestSolve.Monthly -> solvedMonthly != null
            InterestSolve.Years -> solvedMonths != null
            InterestSolve.Rate -> solvedRate != null
            InterestSolve.Amount -> solvedAmount != null
            else -> true
        }

    // --- Everything below is worked out with the solved value filled in ---

    private val effMonths: Int get() = if (solving == InterestSolve.Years) solvedMonths ?: typedMonths else typedMonths
    private val effMonthly: Double get() = if (solving == InterestSolve.Monthly) solvedMonthly ?: monthlyValue else monthlyValue
    private val effRate: Double get() = solvedRate ?: rateValue
    private val effAmount: Double get() = if (solving == InterestSolve.Amount) solvedAmount ?: amountValue else amountValue

    /** The years the answers are about: the typed ones, or the solved time. */
    val yearsShown: Int get() = effMonths / 12

    /** The loan the answers are about: the typed amount, or the solved one. */
    val amountShown: Double get() = effAmount

    /** Saving: everything paid in, the start sum included. */
    val paidIn: Double get() = startValue + effMonthly * effMonths

    /** Saving: the balance after the time shown. */
    val balance: Double get() = balanceAt(effMonths, startValue, effMonthly, effRate)

    val earned: Double get() = balance - paidIn

    /** Borrowing: the monthly instalment (the goal once anything else is solved for), or null for a loan over no time at all. */
    val instalment: Double?
        get() = if (solving == InterestSolve.Instalment) instalmentOf(effAmount, effMonths, effRate)
        else goalValue.takeIf { it > 0.0 }

    /** Borrowing: all instalments together, the last one only what is still left to pay. */
    val repaid: Double?
        get() {
            val a = instalment ?: return null
            val n = effMonths
            if (n <= 0) return null
            if (solving != InterestSolve.Years) return a * n
            // After n − 1 full instalments the rest of the debt is the last, smaller one.
            val i = monthlyRateOf(effRate)
            val g = expm1((n - 1) * ln1p(i))
            val last = if (i == 0.0) effAmount - a * (n - 1) else effAmount * (1 + g) - a * g / i
            return a * (n - 1) + last
        }

    val interestOwed: Double? get() = repaid?.let { it - effAmount }

    /** The monthly rate: a twelfth of the yearly one, or the one that compounds to it with [yearly]. */
    private fun monthlyRateOf(rate: Double): Double {
        val r = rate / 100
        return if (yearly) expm1(ln1p(r) / 12) else r / 12
    }

    /** The balance after [months] months; in the yearly mode a part year's deposits wait for their interest. */
    internal fun balanceAt(months: Int, start: Double, monthly: Double, rate: Double): Double {
        val r = rate / 100
        if (!yearly) {
            val i = r / 12
            val growth = expm1(months * ln1p(i))
            return if (i == 0.0) start + monthly * months else start * (1 + growth) + monthly * growth / i
        }
        // A deposit at the end of month k earns interest for the 12 − k months left: 66/12 months a year in all.
        var b = start
        repeat(months / 12) { b = b * (1 + r) + 12 * monthly + monthly * r * 5.5 }
        return b + monthly * (months % 12)
    }

    /** The monthly instalment that clears [amount] over [months] months at [rate], or null over no time. */
    private fun instalmentOf(amount: Double, months: Int, rate: Double): Double? {
        if (months <= 0) return null
        val i = monthlyRateOf(rate)
        if (i == 0.0) return amount / months
        return amount * i / -expm1(-months * ln1p(i))
    }

    /** A keypad key into the active field; "Next" moves through [fields]. */
    fun press(key: Char): InterestState {
        if (key == NEXT_KEY) return copy(active = fields[(fields.indexOf(active) + 1).mod(fields.size)])
        val t = ExprInput.press(text(active), key)
        return when (active) {
            InterestField.Start -> copy(start = t)
            InterestField.Monthly -> copy(monthly = t)
            InterestField.Amount -> copy(amount = t)
            InterestField.Rate -> copy(rate = t)
            InterestField.Years -> copy(years = t)
            InterestField.Goal -> copy(goal = t)
        }
    }

    fun withKind(k: InterestKind): InterestState = if (k == kind) this else copy(kind = k).let {
        it.copy(solve = it.solve.takeIf { s -> s in InterestSolve.options(k) } ?: InterestSolve.default(k), active = it.fields.first())
    }

    /** Switches what is solved for, keeping the active field when it is still shown. */
    fun withSolve(s: InterestSolve): InterestState = if (s == solve) this else copy(solve = s).let {
        if (it.active in it.fields) it else it.copy(active = it.fields.first())
    }

    companion object {
        const val MAX_RATE = 100.0
        const val MAX_YEARS = 100

        /** How close the bisection comes to the rate, in per cent. */
        private const val RATE_TOLERANCE = 1e-9
    }
}
