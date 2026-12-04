package de.akzepabel.armyknife.tools.calculator

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.tools.calculator.finance.DayInterestState
import de.akzepabel.armyknife.tools.calculator.finance.InterestKind
import de.akzepabel.armyknife.tools.calculator.finance.InterestSolve
import de.akzepabel.armyknife.tools.calculator.finance.InterestState
import de.akzepabel.armyknife.tools.calculator.finance.MarkupPercent
import de.akzepabel.armyknife.tools.calculator.finance.MarkupSolve
import de.akzepabel.armyknife.tools.calculator.finance.MarkupState
import de.akzepabel.armyknife.tools.calculator.school.BinomialKind
import de.akzepabel.armyknife.tools.calculator.school.BinomialState
import de.akzepabel.armyknife.tools.calculator.school.EquationKind
import de.akzepabel.armyknife.tools.calculator.school.EquationState
import de.akzepabel.armyknife.tools.calculator.school.PrimesState
import de.akzepabel.armyknife.tools.calculator.school.SchoolMode
import de.akzepabel.armyknife.tools.calculator.school.StatsState
import de.akzepabel.armyknife.tools.calculator.school.TableState
import de.akzepabel.armyknife.tools.calculator.school.TableView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The Finance page's extra panes, opened from its keys. */
enum class FinanceMode { Interest, Markup, DayInterest }

/**
 * The calculator's modes: which one is open on each page and what was typed into them, all of it
 * surviving restarts. Each mode's fields are saved whenever they change, whoever changes them.
 */
object ModesStore {
    private lateinit var prefs: SharedPreferences

    private val _school = MutableStateFlow<SchoolMode?>(null)
    val school: StateFlow<SchoolMode?> = _school.asStateFlow()
    private val _finance = MutableStateFlow<FinanceMode?>(null)
    val finance: StateFlow<FinanceMode?> = _finance.asStateFlow()

    val equation = MutableStateFlow(EquationState())
    val stats = MutableStateFlow(StatsState())
    val binomial = MutableStateFlow(BinomialState())
    val table = MutableStateFlow(TableState())
    val primes = MutableStateFlow(PrimesState())
    val markup = MutableStateFlow(MarkupState())
    val dayInterest = MutableStateFlow(DayInterestState())
    private val _interest = MutableStateFlow(InterestState())
    val interest: StateFlow<InterestState> = _interest.asStateFlow()

    fun init(context: Context) {
        reloadSettings(context)
        load()
        // Saved off the main thread as they change; skipping each flow's first value, which was just loaded.
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun <T> save(flow: Flow<T>, write: SharedPreferences.Editor.(T) -> Unit) =
            scope.launch { flow.drop(1).collect { v -> prefs.edit { write(v) } } }
        save(equation) { putString("eq_kind", it.kind.name); putString("eq_texts", join(it.texts)); putInt("eq_active", it.active) }
        save(stats) { putString("st_values", join(it.values)); putString("st_input", it.input) }
        save(binomial) { putString("bin_texts", join(it.texts)); putInt("bin_active", it.active); putString("bin_kind", it.kind.name) }
        save(table) {
            putString("tab_f", it.f); putString("tab_texts", join(it.texts)); putInt("tab_active", it.active); putInt("tab_selected", it.selected)
            putString("tab_g", it.g); putString("tab_view", it.view.name)
        }
        save(primes) { putString("pr_texts", join(it.texts)); putInt("pr_active", it.active) }
        save(markup) { putString("mk_texts", join(it.texts)); putInt("mk_active", it.active); putString("mk_solve", it.solve.name); putString("mk_pct", it.percentKind.name) }
        save(dayInterest) { putInt("di_basis", it.basis); putString("di_texts", join(it.texts)); putInt("di_active", it.active) }
        save(_school) { putString("mode_school", it?.name) }
        save(_finance) { putString("mode_finance", it?.name) }
    }

    fun reloadSettings(context: Context) {
        prefs = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("interest_moved", false)) moveInterest(context)
        _interest.value = InterestState(
            kind = InterestKind.entries.firstOrNull { it.name == prefs.getString("int_kind", null) } ?: InterestKind.Save,
            start = prefs.getString("int_start", null).orEmpty(),
            monthly = prefs.getString("int_monthly", null).orEmpty(),
            amount = prefs.getString("int_amount", null).orEmpty(),
            rate = prefs.getString("int_rate", null).orEmpty(),
            years = prefs.getString("int_years", null) ?: "10",
            goal = prefs.getString("int_goal", null).orEmpty(),
            yearly = prefs.getBoolean("int_yearly", false),
            solve = InterestSolve.entries.firstOrNull { it.name == prefs.getString("int_solve", null) } ?: InterestSolve.Balance,
        ).let {
            it.copy(solve = it.solve.takeIf { s -> s in InterestSolve.options(it.kind) } ?: InterestSolve.default(it.kind))
                .let { st -> st.copy(active = st.fields.first()) }
        }
        _school.value = SchoolMode.entries.firstOrNull { it.name == prefs.getString("mode_school", null) }
        _finance.value = FinanceMode.entries.firstOrNull { it.name == prefs.getString("mode_finance", null) }
    }

    /** What was typed into the modes last time; a list that doesn't fit its mode (from an older version) is left out. */
    private fun load() {
        fun texts(key: String, size: Int) = prefs.getString(key, null)?.let(::split)?.takeIf { it.size == size }
        val kind = EquationKind.entries.firstOrNull { it.name == prefs.getString("eq_kind", null) } ?: EquationKind.Quadratic
        texts("eq_texts", EquationState.fieldCount(kind))?.let { t ->
            equation.value = EquationState(kind, t, prefs.getInt("eq_active", 0).coerceIn(0, t.lastIndex))
        }
        stats.value = StatsState(prefs.getString("st_values", null)?.let(::split)?.filter { it.isNotEmpty() }.orEmpty(), prefs.getString("st_input", null).orEmpty())
        // Before a ≤ X ≤ b there were three fields, n, p and k.
        (texts("bin_texts", 5) ?: texts("bin_texts", 3)?.let { it + BinomialState().texts.drop(3) })?.let { t ->
            val kind = BinomialKind.entries.firstOrNull { it.name == prefs.getString("bin_kind", null) } ?: BinomialKind.AtMost
            binomial.value = BinomialState(t, 2, kind).let { b -> b.copy(active = prefs.getInt("bin_active", 2).takeIf { it in b.shown } ?: b.shown.last()) }
        }
        texts("tab_texts", 3)?.let { t ->
            val g = prefs.getString("tab_g", null)
            table.value = TableState(
                prefs.getString("tab_f", null) ?: TableState().f, t,
                prefs.getInt("tab_active", 0).coerceIn(if (g != null) TableState.EDIT_G else TableState.EDIT_F, 2),
                prefs.getInt("tab_selected", 0).coerceAtLeast(0),
                g, TableView.entries.firstOrNull { it.name == prefs.getString("tab_view", null) } ?: TableView.Table,
            )
        }
        texts("pr_texts", 3)?.let { t -> primes.value = PrimesState(t, prefs.getInt("pr_active", 0).coerceIn(0, 2)) }
        texts("mk_texts", 2)?.let { t ->
            markup.value = MarkupState(
                MarkupSolve.entries.firstOrNull { it.name == prefs.getString("mk_solve", null) } ?: MarkupSolve.Margins,
                MarkupPercent.entries.firstOrNull { it.name == prefs.getString("mk_pct", null) } ?: MarkupPercent.Markup,
                t, prefs.getInt("mk_active", 0).coerceIn(0, 1),
            )
        }
        texts("di_texts", 3)?.let { t ->
            dayInterest.value = DayInterestState(
                if (prefs.getInt("di_basis", 360) == 365) 365 else 360,
                t, prefs.getInt("di_active", 0).coerceIn(0, 2),
            )
        }
    }

    /** Fields joined with the unit separator, which the keypads never type. */
    private fun join(texts: List<String>) = texts.joinToString(SEPARATOR)

    private fun split(s: String) = s.split(SEPARATOR)

    private const val SEPARATOR = "\u001F"

    /** Interest used to be a Money mode; what was typed there comes along once. */
    private fun moveInterest(context: Context) {
        val money = context.getSharedPreferences("money", Context.MODE_PRIVATE)
        val keys = listOf("int_kind", "int_start", "int_monthly", "int_amount", "int_rate", "int_years")
        prefs.edit {
            keys.forEach { k -> money.getString(k, null)?.let { putString(k, it) } }
            if (money.contains("int_yearly")) putBoolean("int_yearly", money.getBoolean("int_yearly", false))
            putBoolean("interest_moved", true)
        }
        money.edit {
            (keys + "int_yearly").forEach(::remove)
            if (money.getString("mode", null) == "Interest") remove("mode")
        }
    }

    fun openSchool(m: SchoolMode?) { _school.value = m }

    fun openFinance(m: FinanceMode?) { _finance.value = m }

    fun interest(f: (InterestState) -> InterestState) {
        val s = f(_interest.value)
        _interest.value = s
        prefs.edit {
            putString("int_kind", s.kind.name)
            putString("int_start", s.start)
            putString("int_monthly", s.monthly)
            putString("int_amount", s.amount)
            putString("int_rate", s.rate)
            putString("int_years", s.years)
            putString("int_goal", s.goal)
            putString("int_solve", s.solve.name)
            putBoolean("int_yearly", s.yearly)
        }
    }
}
