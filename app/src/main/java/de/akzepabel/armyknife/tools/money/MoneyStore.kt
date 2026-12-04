package de.akzepabel.armyknife.tools.money

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The Money tool's modes. */
enum class MoneyMode(@param:StringRes val label: Int) {
    Price(R.string.money_mode_price),
    Currency(R.string.money_mode_currency),
    Tip(R.string.money_mode_tip),
}

/** What was typed into each Money mode, and the mode itself; all of it survives restarts. */
object MoneyStore {
    private lateinit var prefs: SharedPreferences
    private val _mode = MutableStateFlow(MoneyMode.Price)
    val mode: StateFlow<MoneyMode> = _mode.asStateFlow()
    private val _currency = MutableStateFlow(CurrencyState())
    val currency: StateFlow<CurrencyState> = _currency.asStateFlow()
    private val _tip = MutableStateFlow(TipState())
    val tip: StateFlow<TipState> = _tip.asStateFlow()
    private val _price = MutableStateFlow(UnitPrice())
    val price: StateFlow<UnitPrice> = _price.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("money", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("migrated", false)) migrate(context)
        _mode.value = MoneyMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: MoneyMode.Price
        _currency.value = CurrencyState(
            input = prefs.getString("cur_input", null) ?: "100",
            from = prefs.getString("cur_from", null) ?: "EUR",
            to = prefs.getString("cur_to", null) ?: "USD",
        )
        _tip.value = TipState(
            bill = prefs.getString("tip_bill", null).orEmpty(),
            percent = prefs.getString("tip_pct", null) ?: "10",
            people = prefs.getString("tip_ppl", null) ?: "1",
            roundUp = prefs.getBoolean("tip_round", false),
        )
        val offers = prefs.getString("offers", null).orEmpty().split(';').mapNotNull { o ->
            o.split(',').takeIf { it.size == 3 }?.let { (amount, unit, price) -> Offer(amount, unit, price) }
        }
        if (offers.size in UnitPrice.MIN_OFFERS..UnitPrice.MAX_OFFERS) _price.value = UnitPrice(offers)
    }

    /**
     * Tip and unit price used to be calculator modes, and currencies a converter category; what
     * was typed there comes along once. (Tip percent and people were whole numbers before they
     * could be sums; a stored "0" meant an empty field.)
     */
    private fun migrate(context: Context) {
        val calc = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)
        val converter = context.getSharedPreferences("converter", Context.MODE_PRIVATE)
        val pair = converter.getString("units_currency", null)?.split(',')
        prefs.edit {
            calc.getString("tip_bill", null)?.takeUnless { it == "0" }?.let { putString("tip_bill", it) }
            (calc.getString("tip_pct", null) ?: calc.getInt("tip_percent", -1).takeIf { it >= 0 }?.toString())?.let { putString("tip_pct", it) }
            (calc.getString("tip_ppl", null) ?: calc.getInt("tip_people", -1).takeIf { it >= 0 }?.toString())?.let { putString("tip_ppl", it) }
            if (calc.contains("tip_round")) putBoolean("tip_round", calc.getBoolean("tip_round", false))
            calc.getString("offers", null)?.let { stored ->
                putString("offers", stored.split(';').joinToString(";") { o -> o.split(',').joinToString(",") { it.takeUnless { v -> v == "0" }.orEmpty() } })
            }
            if (pair?.size == 2) { putString("cur_from", pair[0]); putString("cur_to", pair[1]) }
            if (calc.getString("mode", null) in listOf("Tip", "Price")) putString("mode", calc.getString("mode", null))
            putBoolean("migrated", true)
        }
        calc.edit { listOf("tip_bill", "tip_pct", "tip_ppl", "tip_percent", "tip_people", "tip_round", "offers").forEach(::remove) }
        converter.edit { remove("units_currency") }
    }

    fun setMode(m: MoneyMode) {
        _mode.value = m
        prefs.edit { putString("mode", m.name) }
    }

    fun currency(f: (CurrencyState) -> CurrencyState) {
        val c = f(_currency.value)
        _currency.value = c
        prefs.edit { putString("cur_input", c.input); putString("cur_from", c.from); putString("cur_to", c.to) }
    }

    fun tip(f: (TipState) -> TipState) {
        val t = f(_tip.value)
        _tip.value = t
        prefs.edit {
            putString("tip_bill", t.bill)
            putString("tip_pct", t.percent)
            putString("tip_ppl", t.people)
            putBoolean("tip_round", t.roundUp)
        }
    }

    fun price(f: (UnitPrice) -> UnitPrice) {
        val p = f(_price.value)
        _price.value = p
        prefs.edit { putString("offers", p.offers.joinToString(";") { "${it.amount},${it.unitId},${it.price}" }) }
    }
}
