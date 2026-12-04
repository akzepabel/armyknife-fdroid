package de.akzepabel.armyknife.tools.kitchen

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What was typed into each Kitchen tab, and the tab itself; all of it survives restarts. */
object KitchenStore {
    private lateinit var prefs: SharedPreferences

    private val _mode = MutableStateFlow(KitchenMode.Servings)
    val mode: StateFlow<KitchenMode> = _mode.asStateFlow()
    private val _ovenPage = MutableStateFlow(OvenPage.Temperatures)
    val ovenPage: StateFlow<OvenPage> = _ovenPage.asStateFlow()

    private val _servings = MutableStateFlow(ServingsState())
    val servings: StateFlow<ServingsState> = _servings.asStateFlow()
    private val _tin = MutableStateFlow(TinState())
    val tin: StateFlow<TinState> = _tin.asStateFlow()
    private val _cups = MutableStateFlow(CupsState())
    val cups: StateFlow<CupsState> = _cups.asStateFlow()
    private val _oven = MutableStateFlow(OvenState())
    val oven: StateFlow<OvenState> = _oven.asStateFlow()

    private inline fun <reified E : Enum<E>> enumOf(key: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == prefs.getString(key, null) } ?: default

    fun init(context: Context) {
        prefs = context.getSharedPreferences("kitchen", Context.MODE_PRIVATE)
        _mode.value = enumOf("mode", KitchenMode.Servings)
        _ovenPage.value = enumOf("oven_page", OvenPage.Temperatures)
        // Amounts are stored one per line, "amount<TAB>name".
        val amounts = prefs.getString("amounts", null).orEmpty().lines().filter { it.isNotEmpty() }.map { line ->
            line.split('\t').let { Amount(it[0], it.getOrNull(1).orEmpty()) }
        }
        _servings.value = ServingsState(
            from = prefs.getString("from", null) ?: "4",
            to = prefs.getString("to", null) ?: "4",
            amounts = amounts,
            input = prefs.getString("input", null).orEmpty(),
        )
        fun tin(prefix: String, default: Tin) = Tin(
            enumOf("${prefix}_shape", default.shape),
            prefs.getString("${prefix}_a", null) ?: default.a,
            prefs.getString("${prefix}_b", null) ?: default.b,
        )
        _tin.value = TinState(recipe = tin("tin_recipe", TinState().recipe), yours = tin("tin_yours", TinState().yours))
        _cups.value = CupsState(enumOf("cups_item", Ingredient.Flour), enumOf("cups_measure", Measure.Cup), prefs.getString("cups_input", null) ?: "1")
        _oven.value = OvenState(prefs.getString("oven_input", null) ?: "180", prefs.getBoolean("oven_f", false))
    }

    fun setMode(m: KitchenMode) { _mode.value = m; prefs.edit { putString("mode", m.name) } }
    fun setOvenPage(p: OvenPage) { _ovenPage.value = p; prefs.edit { putString("oven_page", p.name) } }

    fun servings(f: (ServingsState) -> ServingsState) {
        val s = f(_servings.value)
        _servings.value = s
        prefs.edit {
            putString("from", s.from)
            putString("to", s.to)
            putString("input", s.input)
            putString("amounts", s.amounts.joinToString("\n") { "${it.text}\t${it.name.replace('\t', ' ').replace('\n', ' ')}" })
        }
    }

    fun tin(f: (TinState) -> TinState) {
        val s = f(_tin.value)
        _tin.value = s
        prefs.edit {
            listOf("tin_recipe" to s.recipe, "tin_yours" to s.yours).forEach { (k, t) ->
                putString("${k}_shape", t.shape.name); putString("${k}_a", t.a); putString("${k}_b", t.b)
            }
        }
    }

    fun cups(f: (CupsState) -> CupsState) {
        val s = f(_cups.value)
        _cups.value = s
        prefs.edit { putString("cups_item", s.ingredient.name); putString("cups_measure", s.measure.name); putString("cups_input", s.input) }
    }

    fun oven(f: (OvenState) -> OvenState) {
        val s = f(_oven.value)
        _oven.value = s
        prefs.edit { putString("oven_input", s.input); putBoolean("oven_f", s.fahrenheit) }
    }
}
