package de.akzepabel.armyknife.tools.calculator

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.tools.calculator.math.FormKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** App-wide calculator state; the display survives leaving the tool, history and settings survive restarts. */
object CalculatorStore {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(CalculatorState())
    val state: StateFlow<CalculatorState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)
        // Lines are "sum<TAB>result<TAB>value<TAB>id<TAB>page<TAB>links", links as "start:end:id" joined
        // by ';'. Older lines without a value are worked out again, so results saved in an older format
        // ("1.5e13") show as today's; ones that no longer evaluate drop out. Lines without an id get one.
        val loaded = prefs.getString("history", null).orEmpty().lines().mapNotNull { line ->
            val parts = line.split('\t')
            when {
                parts.size >= 6 -> HistoryEntry(
                    parts[0], parts[1], parts[2].ifEmpty { null },
                    parts[3].toLongOrNull() ?: 0,
                    CalcPage.entries.firstOrNull { it.name == parts[4] } ?: CalcPage.Everyday,
                    parts[5].split(';').mapNotNull { l ->
                        val (a, b, from) = l.split(':').takeIf { it.size == 3 } ?: return@mapNotNull null
                        Link(a.toIntOrNull() ?: return@mapNotNull null, b.toIntOrNull() ?: return@mapNotNull null, from.toLongOrNull() ?: return@mapNotNull null)
                    },
                )
                parts.size == 3 -> HistoryEntry(parts[0], parts[1], parts[2].ifEmpty { null })
                parts.size == 2 -> {
                    val v = ExpressionEvaluator.tryEvaluate(parts[0]) ?: return@mapNotNull null
                    HistoryEntry(parts[0], formatNumber(v) ?: return@mapNotNull null)
                }
                else -> null
            }
        }
        val history = if (loaded.all { it.id > 0 }) loaded else loaded.mapIndexed { i, e -> e.copy(id = (loaded.size - i).toLong(), links = emptyList()) }
        _state.value = CalculatorState(
            history = history,
            page = CalcPage.entries.firstOrNull { it.name == prefs.getString("page", null) } ?: CalcPage.Everyday,
            degrees = prefs.getBoolean("angle_degrees", true),
            preferred = CalcPage.entries.mapNotNull { p ->
                FormKind.entries.firstOrNull { it.name == prefs.getString("form_${p.name}", null) }?.let { p to it }
            }.toMap(),
        )
        // Keys of modes that have moved (tip, unit price: see MoneyStore) or gone (percent, the old degrees switch, one VAT rate).
        prefs.edit { remove("mode"); remove("pct_a"); remove("pct_b"); remove("degrees"); remove("vat_rate") }
    }

    fun press(key: CalcKey) {
        val before = _state.value
        _state.update { it.press(key) }
        val after = _state.value
        if (after.history != before.history) save(after)
    }

    /** A sum typed into home's search, on the Everyday page, ready for "=". */
    fun load(expr: String) {
        setPage(CalcPage.Everyday)
        _state.update { it.copy(expr = expr, done = false, shownResult = null, cursor = null, links = emptyList(), editing = null) }
    }

    /** Takes a result from the tape into the sum. */
    fun use(entry: HistoryEntry) = _state.update { it.use(entry) }

    /** Puts the cursor before character [at] of the sum. */
    fun cursor(at: Int) = _state.update { it.withCursor(at) }

    /** Starts changing a number on the tape: characters [start] until [end] of entry [id]. */
    fun startEdit(id: Long, start: Int, end: Int) = _state.update { it.startEdit(id, start, end) }

    fun cancelEdit() = _state.update { it.cancelEdit() }

    /** Ends the tint on the tape entries a change worked out again. */
    fun settle() = _state.update { it.copy(changed = emptySet()) }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList(), editing = null, links = emptyList(), changed = emptySet()) }
        save(_state.value)
    }

    fun setPage(page: CalcPage) {
        if (_state.value.page == page) return
        _state.update { it.withPage(page) }
        prefs.edit { putString("page", page.name) }
    }

    fun setDegrees(degrees: Boolean) {
        _state.update { it.withDegrees(degrees) }
        prefs.edit { putBoolean("angle_degrees", degrees) }
    }

    /** Shows results on the current page as [kind] from now on. */
    fun prefer(kind: FormKind) {
        _state.update { it.prefer(kind) }
        val s = _state.value
        prefs.edit { putString("form_${s.page.name}", kind.name) }
    }

    private fun save(s: CalculatorState) = prefs.edit {
        putString(
            "history",
            s.history.joinToString("\n") { e ->
                "${e.expression}\t${e.result}\t${e.value.orEmpty()}\t${e.id}\t${e.page.name}\t" + e.links.joinToString(";") { "${it.start}:${it.end}:${it.from}" }
            },
        )
    }
}
