package de.akzepabel.armyknife.tools.calculator

import de.akzepabel.armyknife.tools.calculator.math.Evaluation
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.math.Form
import de.akzepabel.armyknife.tools.calculator.math.FormKind
import de.akzepabel.armyknife.tools.calculator.math.MathError
import de.akzepabel.armyknife.tools.calculator.math.MathInput
import de.akzepabel.armyknife.tools.calculator.math.MathKey
import de.akzepabel.armyknife.tools.calculator.math.SyntaxError
import de.akzepabel.armyknife.tools.calculator.math.Tok
import java.math.RoundingMode

/** The calculator's three pages; they share the display and the tape. */
enum class CalcPage(val default: FormKind) {
    Everyday(FormKind.Decimal),
    School(FormKind.Exact),
    Finance(FormKind.Decimal),
}

/**
 * A number on the tape being changed: entry [id], characters [start] until [end], [original] as it was, [text] as typed so far.
 * Until a key is pressed [fresh] is true and the number counts as selected: the first digit replaces it.
 */
data class TapeEdit(val id: Long, val start: Int, val end: Int, val original: String, val text: String, val fresh: Boolean = true)

sealed interface CalcKey {
    data class Digit(val d: Char) : CalcKey
    data class Op(val op: Char) : CalcKey // + − × ÷
    data class Math(val key: MathKey) : CalcKey
    data object Dot : CalcKey
    data object Percent : CalcKey
    data object Clear : CalcKey
    data object Delete : CalcKey
    data object Equals : CalcKey
    data object Second : CalcKey
    /** The cursor one place left or right in the sum being typed. */
    data object Left : CalcKey
    data object Right : CalcKey
}

/** Characters [start] until [end] of a sum are the result of the tape entry [from], carried down. */
data class Link(val start: Int, val end: Int, val from: Long)

/**
 * A finished sum on the tape: what was typed, the result as shown, and [value], calculator text
 * that reads back as the result (exact where it was), for taking it into a new sum. [links] are
 * the earlier results it uses, so changing one works this sum out again; [page] is where it was
 * worked out, which decides how its result is shown.
 */
data class HistoryEntry(
    val expression: String,
    val result: String,
    val value: String? = null,
    val id: Long = 0,
    val page: CalcPage = CalcPage.Everyday,
    val links: List<Link> = emptyList(),
) {
    /** The result as the evaluator reads it again, or null for an entry that has none. */
    val plainResult: String?
        get() = value ?: ExpressionEvaluator.tryEvaluate(expression)?.let(::plainNumber)
}

/**
 * What the calculator display shows. After "=", [shownResult] holds the answer and [expr] its
 * value, so typing an operator continues from it while typing a digit starts over; [lastExpr]
 * keeps the sum it came from, for the result's other forms and a finance sum's invoice.
 * [preferred] is the form each page shows first once picked from the chips under a result.
 * [cursor] is where typing goes in the sum (null: at its end), [links] the earlier results it
 * carries, [editing] a number on the tape being changed, and [changed] the tape entries a change
 * has just worked out again.
 */
data class CalculatorState(
    val expr: String = "",
    val done: Boolean = false,
    val shownResult: String? = null,
    val history: List<HistoryEntry> = emptyList(),
    val page: CalcPage = CalcPage.Everyday,
    val degrees: Boolean = true,
    val second: Boolean = false,
    val preferred: Map<CalcPage, FormKind> = emptyMap(),
    val lastExpr: String = "",
    val cursor: Int? = null,
    val links: List<Link> = emptyList(),
    val editing: TapeEdit? = null,
    val changed: Set<Long> = emptySet(),
) {
    /** The sum worked out, ignoring an operator still waiting for its number; null if it has no answer yet. */
    val evaluation: Evaluation? by lazy {
        val e = if (done) lastExpr else expr.trimEnd { it in Tok.OPERATORS }
        if (e.isEmpty() || (!done && !MathInput.isSum(e))) null else ExpressionEvaluator.tryExact(e, degrees)
    }

    /** Every way to write the result, the most exact first. */
    val forms: List<Form> by lazy { evaluation?.let { ExactFormat.forms(it.value) }.orEmpty() }

    /** The form shown big: the one picked for this page if the value has it, else the page's own. */
    val shownForm: Form? by lazy { forms.takeIf { it.isNotEmpty() }?.let { ExactFormat.pick(it, preferred[page], page.default) } }

    /** "15 415" while typing a sum; null for a plain number or one that doesn't evaluate yet. */
    val preview: String?
        get() = if (done) null else evaluation?.let { present(it).first }

    /** For "56 ÷ 120": what share the first number is of the second, in percent (46.67). */
    val share: Double?
        get() {
            if (done) return null
            val m = SHARE.matchEntire(expr) ?: return null
            val (a, b) = m.destructured.toList().map { it.toDoubleOrNull() ?: return null }
            return if (b == 0.0) null else a / b * 100
        }

    fun press(key: CalcKey): CalculatorState {
        if (editing != null) return pressEditing(key)
        if (key == CalcKey.Left || key == CalcKey.Right) return move(key == CalcKey.Left)
        val inside = cursor?.takeIf { !done && it < expr.length }
        if (inside != null) return pressAt(inside, key)
        val next = when (key) {
            CalcKey.Clear -> copy(expr = "", done = false, shownResult = null)
            CalcKey.Delete -> if (done) copy(expr = "", done = false, shownResult = null) else copy(expr = MathInput.press(expr, MathKey.Delete))
            CalcKey.Equals -> equals()
            CalcKey.Second -> return copy(second = !second)
            CalcKey.Left, CalcKey.Right -> return this
            is CalcKey.Op -> continued().edit(MathKey.Op(key.op))
            CalcKey.Percent -> continued().edit(MathKey.Percent)
            is CalcKey.Digit -> fresh().edit(MathKey.Digit(key.d))
            CalcKey.Dot -> fresh().edit(MathKey.Dot)
            is CalcKey.Math -> (if (continues(key.key)) continued() else fresh()).edit(key.key)
        }
        // 2nd holds for one key, as on a school calculator.
        return (if (next.second) next.copy(second = false) else next).relinked(this, key)
    }

    /**
     * The links after a key: after "=", carrying on from the result links it to its tape entry;
     * otherwise the ones whose number is still there, moved with the text.
     */
    private fun relinked(before: CalculatorState, key: CalcKey): CalculatorState = when {
        done && !before.done -> copy(links = emptyList(), cursor = null)
        before.done && !done && expr.isNotEmpty() && before.expr.isNotEmpty() && expr.startsWith(before.expr) && key !is CalcKey.Digit && key != CalcKey.Dot -> {
            val from = before.history.firstOrNull()?.takeIf { it.value == before.expr }
            copy(links = listOfNotNull(from?.let { Link(0, before.expr.length, it.id) }))
        }
        expr.isEmpty() || before.done -> copy(links = emptyList())
        else -> copy(links = moveLinks(before.expr, expr, before.links))
    }

    /**
     * A key with the cursor inside the sum: it acts on the text before the cursor, the rest follows.
     * Nothing closes a place there, as the rest still holds its end: ")" in a fraction, root or
     * power moves on instead, and ⌫ steps over the mark of one rather than breaking it.
     */
    private fun pressAt(at: Int, key: CalcKey): CalculatorState {
        val head = expr.take(at)
        val tail = expr.drop(at)
        val math = when (key) {
            CalcKey.Equals, CalcKey.Clear -> return copy(cursor = null).press(key)
            CalcKey.Second -> return copy(second = !second)
            CalcKey.Left, CalcKey.Right -> return this
            is CalcKey.Digit -> MathKey.Digit(key.d)
            is CalcKey.Op -> MathKey.Op(key.op)
            is CalcKey.Math -> key.key
            CalcKey.Dot -> MathKey.Dot
            CalcKey.Percent -> MathKey.Percent
            CalcKey.Delete -> MathKey.Delete
        }
        val last = head.lastOrNull()
        val innermost = MathInput.openStack(head).lastOrNull()
        when {
            math == MathKey.Delete && last != null && MathInput.structural(last) -> return move(left = true).copy(second = false)
            math == MathKey.Close && innermost != null && innermost != '(' && innermost !in Tok.FUNCTIONS -> return move(left = false).copy(second = false)
        }
        val edited = MathInput.press(head, math, closing = false)
        val text = edited + tail
        if (text.length > MathInput.MAX_LENGTH) return this
        val moved = moveLinks(expr, text, links)
        return copy(expr = text, cursor = edited.length.takeIf { it < text.length }, links = moved, second = false)
    }

    /** ◀ or ▶: the cursor one place along the sum; ▶ at its end leaves the place still open. */
    private fun move(left: Boolean): CalculatorState {
        if (done || expr.isEmpty()) return this
        if (left) return copy(cursor = MathInput.left(expr, cursor), second = false)
        val (text, at) = MathInput.right(expr, cursor)
        return copy(expr = text, cursor = at, second = false)
    }

    /** Puts the cursor before character [at] of the sum; at its end it types on as usual. */
    fun withCursor(at: Int): CalculatorState =
        if (done || editing != null) this else copy(cursor = at.coerceIn(0, expr.length).takeIf { it < expr.length })

    /** Starts changing the number at [start] until [end] in the tape entry [id]. */
    fun startEdit(id: Long, start: Int, end: Int): CalculatorState {
        val entry = history.firstOrNull { it.id == id } ?: return this
        if (start < 0 || end > entry.expression.length || start >= end) return this
        val number = entry.expression.substring(start, end)
        if (!number.all { it.isDigit() || it == '.' }) return this
        return copy(editing = TapeEdit(id, start, end, number, number), cursor = null)
    }

    /** While a tape number is being changed: digits and the point replace it (then add to it), ⌫ trims it, "=" keeps it, AC puts it back. */
    private fun pressEditing(key: CalcKey): CalculatorState {
        val e = editing ?: return this
        val text = if (e.fresh && (key is CalcKey.Digit || key == CalcKey.Dot)) "" else e.text
        return when (key) {
            is CalcKey.Digit -> copy(editing = e.copy(text = if (text == "0") key.d.toString() else if (text.length < 15) text + key.d else text, fresh = false))
            CalcKey.Dot -> copy(editing = e.copy(text = if ('.' in text) text else text.ifEmpty { "0" } + ".", fresh = false))
            CalcKey.Delete -> copy(editing = e.copy(text = text.dropLast(1), fresh = false))
            CalcKey.Equals -> live.copy(editing = null)
            CalcKey.Clear -> copy(editing = null)
            else -> this
        }
    }

    /** Leaves a change of a tape number without keeping it. */
    fun cancelEdit() = copy(editing = null)

    /**
     * The calculator as it would be with the number being changed: that entry, every later one
     * that carries its result on, and the sum below, worked out again. Without a change, itself.
     */
    val live: CalculatorState by lazy {
        val e = editing ?: return@lazy this
        val number = e.text.trimEnd('.').ifEmpty { "0" }
        val entry = history.firstOrNull { it.id == e.id } ?: return@lazy this
        val expr = entry.expression.replaceRange(e.start, e.end, number)
        val links = entry.links.mapNotNull { l ->
            when {
                l.end <= e.start -> l
                l.start >= e.end -> l.copy(start = l.start + number.length - (e.end - e.start), end = l.end + number.length - (e.end - e.start))
                else -> null
            }
        }
        rework(entry.id, expr, links)
    }

    /**
     * Works out tape entry [id] again as [expr], then every later entry and the sum below that carry
     * a changed result on. [changed] names the entries whose result is now different.
     */
    private fun rework(id: Long, expr: String, newLinks: List<Link>): CalculatorState {
        val values = HashMap<Long, String?>()
        val changedIds = LinkedHashSet<Long>()
        val out = history.toMutableList()
        for (i in out.indices.reversed()) {
            val old = out[i]
            val (text, links) = if (old.id == id) expr to newLinks else carried(old.expression, old.links, values) ?: continue
            val again = workOut(text, old.page)
            out[i] = old.copy(expression = text, result = again.result, value = again.value, links = links)
            if (again.value != old.value) { values[old.id] = again.value; changedIds += old.id }
            if (old.id == id) changedIds += old.id
        }
        var next = copy(history = out, changed = changedIds)
        val newest = out.firstOrNull()
        if (done && newest != null && newest.id in changedIds && newest.id == history.firstOrNull()?.id) {
            next = next.copy(
                expr = if (newest.result == ERROR) "" else newest.value.orEmpty(),
                shownResult = newest.result,
                lastExpr = newest.expression,
            )
        } else if (!done) {
            carried(this.expr, this.links, values)?.let { (text, links) -> next = next.copy(expr = text, links = links, cursor = null) }
        }
        return next
    }

    /** [expr] with the results in [values] put in where [links] carry them; null when none of them changed. */
    private fun carried(expr: String, links: List<Link>, values: Map<Long, String?>): Pair<String, List<Link>>? {
        if (links.none { it.from in values && values[it.from] != null }) return null
        var text = expr
        var out = links
        for (l in links.sortedByDescending { it.start }) {
            val v = values[l.from] ?: continue
            text = text.replaceRange(l.start, l.end, v)
            val delta = v.length - (l.end - l.start)
            out = out.map { o ->
                when {
                    o == l -> o.copy(end = o.start + v.length)
                    o.start >= l.end -> o.copy(start = o.start + delta, end = o.end + delta)
                    else -> o
                }
            }
        }
        return text to out
    }

    /** A tape sum worked out again as on its own page. */
    private fun workOut(text: String, page: CalcPage): HistoryEntry {
        val s = CalculatorState(expr = text, page = page, degrees = degrees, preferred = preferred).press(CalcKey.Equals)
        return s.history.firstOrNull() ?: HistoryEntry(text, ERROR)
    }

    fun withPage(p: CalcPage) = copy(page = p, second = false)

    fun withDegrees(d: Boolean) = copy(degrees = d)

    /** Picks [kind] as how this page shows results from now on. */
    fun prefer(kind: FormKind) = copy(preferred = preferred + (page to kind), shownResult = if (done) forms.firstOrNull { it.kind == kind }?.shown ?: shownResult else shownResult)

    /** Takes an earlier result from the tape: after an operator it continues the sum, otherwise it replaces it. */
    fun use(entry: HistoryEntry): CalculatorState {
        val n = entry.plainResult ?: return this
        val e = if (done) "" else expr
        val last = e.lastOrNull()
        val append = last == null || last in OPERATORS || Tok.opens(last) || last == Tok.OVER || last == Tok.RAD || last == Tok.CHANGE
        if (editing != null) return this
        val link = Link(if (append) e.length else 0, (if (append) e.length else 0) + n.length, entry.id)
        return copy(
            expr = if (append) e + n else n, done = false, shownResult = null, cursor = null,
            links = (if (append && !done) links else emptyList()) + link,
        )
    }

    private fun edit(k: MathKey) = copy(expr = MathInput.press(expr, k))

    private val nextId: Long get() = (history.maxOfOrNull { it.id } ?: 0) + 1

    private fun equals(): CalculatorState {
        if (done || !MathInput.isSum(expr)) return this
        val eval = try {
            ExpressionEvaluator.evaluateExact(expr, degrees)
        } catch (_: SyntaxError) {
            return this
        } catch (_: MathError) {
            return copy(done = true, shownResult = ERROR, expr = "", lastExpr = expr, history = (listOf(HistoryEntry(expr, ERROR, null, nextId, page, links)) + history).take(MAX_HISTORY))
        }
        val (shown, value) = present(eval)
        return copy(
            expr = value,
            done = true,
            shownResult = shown,
            lastExpr = expr,
            history = (listOf(HistoryEntry(expr, shown, value, nextId, page, links)) + history).take(MAX_HISTORY),
        )
    }

    /**
     * The result as shown and as calculator text to carry on with. School carries on with the exact
     * value, Everyday with the number as shown; Finance shows cents, and a change in per cent.
     */
    private fun present(eval: Evaluation): Pair<String, String> {
        val v = eval.value
        return when {
            page == CalcPage.Finance && eval.change -> {
                val pct = v.toBigDecimal(16).setScale(2, RoundingMode.HALF_UP)
                (if (pct.signum() > 0) "+" else "") + ExactFormat.display(pct) + "%" to ExactFormat.plain(pct)
            }
            page == CalcPage.Finance -> ExactFormat.cents(v).let { formatMoney(it) to ExactFormat.plain(it) }
            else -> {
                val shown = ExactFormat.pick(ExactFormat.forms(v), preferred[page], page.default)
                shown.shown to if (page == CalcPage.School) bracketed(ExactFormat.tokens(v)) else plainNumber(v.toDouble()).replace('-', '−')
            }
        }
    }

    /** "(¾+12√2)" and "(−3)", so a square or power taken next applies to all of it. */
    private fun bracketed(t: String) = if (t.startsWith('−') || t.drop(1).any { it == '+' || it == '−' }) "($t)" else t

    /** Keys that work on the result after "=": operators, %, powers, !, VAT and the like. */
    private fun continues(k: MathKey) = when (k) {
        is MathKey.Op, MathKey.Percent, MathKey.Square, MathKey.Cube, MathKey.Power, MathKey.Reciprocal, MathKey.Factorial, MathKey.Choose,
        is MathKey.VatAdd, is MathKey.VatOff, MathKey.Discount, MathKey.Skonto, MathKey.Change -> true
        else -> false
    }

    /** After "=", an operator or % carries on from the result. */
    private fun continued() = if (done) copy(done = false, shownResult = null) else this

    /** After "=", a digit starts a new sum. */
    private fun fresh() = if (done) copy(expr = "", done = false, shownResult = null) else this

    companion object {
        const val OPERATORS = "+−×÷"
        const val MAX_HISTORY = 50

        /** [shownResult] when there is no answer (1 ÷ 0); the screen shows it in words. */
        const val ERROR = "error"

        /**
         * [links] of [old] as they are in [new]: moved with the text around them, and dropped where
         * their number was changed or now runs on into digits next to it.
         */
        fun moveLinks(old: String, new: String, links: List<Link>): List<Link> {
            if (links.isEmpty() || old == new) return links
            var pre = 0
            while (pre < old.length && pre < new.length && old[pre] == new[pre]) pre++
            var suf = 0
            while (suf < old.length - pre && suf < new.length - pre && old[old.length - 1 - suf] == new[new.length - 1 - suf]) suf++
            val delta = new.length - old.length
            return links.mapNotNull { l ->
                val moved = when {
                    l.end <= pre -> l
                    l.start >= old.length - suf -> l.copy(start = l.start + delta, end = l.end + delta)
                    else -> return@mapNotNull null
                }
                val before = new.getOrNull(moved.start - 1)
                val after = new.getOrNull(moved.end)
                fun number(c: Char?) = c != null && (c.isDigit() || c == '.')
                moved.takeIf { !number(before) && !number(after) && new.substring(moved.start, moved.end) == old.substring(l.start, l.end) }
            }
        }

        private val SHARE = Regex("""(\d+\.?\d*)÷(\d+\.?\d*)""")
    }
}
