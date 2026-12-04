package de.akzepabel.armyknife.tools.money

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.converter.MeasureUnit
import de.akzepabel.armyknife.tools.converter.UnitCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** The euro reference rates of one day: how many of each currency one euro buys. */
data class Rates(val date: LocalDate, val perEuro: Map<String, Double>) {
    /** How many of [code] one euro buys; null for a currency without a rate. */
    fun rate(code: String): Double? = if (code == "EUR") 1.0 else perEuro[code]

    fun encode(): String = date.toString() + ";" + perEuro.entries.joinToString(",") { "${it.key}=${it.value}" }

    companion object {
        fun decode(s: String?): Rates? = runCatching {
            val (date, list) = s!!.split(';', limit = 2)
            Rates(LocalDate.parse(date), list.split(',').associate { it.substringBefore('=') to it.substringAfter('=').toDouble() })
        }.getOrNull()

        /** The ECB's daily file: `<Cube time='2026-10-09'>` holding `<Cube currency='USD' rate='1.0823'/>`. */
        fun parseEcb(xml: String): Rates? {
            val date = Regex("""time=['"](\d{4}-\d{2}-\d{2})['"]""").find(xml)?.groupValues?.get(1) ?: return null
            val rates = Regex("""currency=['"]([A-Z]{3})['"]\s+rate=['"]([0-9.]+)['"]""").findAll(xml)
                .mapNotNull { m -> m.groupValues[2].toDoubleOrNull()?.takeIf { it > 0 }?.let { m.groupValues[1] to it } }
                .toMap()
            return if (rates.isEmpty()) null else Rates(LocalDate.parse(date), rates)
        }
    }
}

object Currencies {
    /** The ones most people look for first; the rest follow by code. */
    private val first = listOf("EUR", "USD", "GBP", "CHF", "JPY")

    /** The currencies of [rates] as units (for the picker), with the euro as base. */
    fun category(rates: Rates): UnitCategory {
        val all = rates.perEuro + ("EUR" to 1.0)
        val codes = all.keys.sortedWith(compareBy({ c -> first.indexOf(c).let { if (it < 0) first.size else it } }, { it }))
        val units = codes.map { code ->
            val currency = runCatching { java.util.Currency.getInstance(code) }.getOrNull()
            MeasureUnit(
                id = code, name = 0, symbol = code, factor = 1 / all.getValue(code),
                label = { locale -> currency?.getDisplayName(locale) ?: code },
                decimals = currency?.defaultFractionDigits?.takeIf { it >= 0 } ?: 2,
            )
        }
        return UnitCategory(ID, R.string.category_currency, units, "EUR", if ("USD" in all) "USD" else codes.first { it != "EUR" })
    }

    const val ID = "currency"
}

/**
 * The opt-in currency rates. Off by default, and while off the app makes no connection at all.
 * When on, it loads the European Central Bank's daily reference rates (one public file, no key,
 * nothing about the phone sent along), keeps the last ones for offline use, and refreshes them
 * when the currency converter opens and they are a few hours old.
 */
object CurrencyRates {
    enum class Status { Idle, Loading, Failed }

    private const val URL_ECB = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
    private const val STALE_MS = 4 * 60 * 60 * 1000L
    private const val RETRY_MS = 10 * 60 * 1000L

    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastAttempt = 0L

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _rates = MutableStateFlow<Rates?>(null)
    val rates: StateFlow<Rates?> = _rates.asStateFlow()
    private val _status = MutableStateFlow(Status.Idle)
    val status: StateFlow<Status> = _status.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("currency", Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean("enabled", false)
        _rates.value = Rates.decode(prefs.getString("rates", null))
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit { putBoolean("enabled", on) }
        if (on) refresh(force = true)
    }

    /** Loads new rates if switched on and the ones held are old (or missing); [force] skips the wait. */
    fun refresh(force: Boolean = false) {
        if (!_enabled.value || _status.value == Status.Loading) return
        val now = System.currentTimeMillis()
        val fresh = _rates.value != null && now - prefs.getLong("fetched", 0) < STALE_MS
        if (!force && (fresh || now - lastAttempt < RETRY_MS)) return
        lastAttempt = now
        _status.value = Status.Loading
        scope.launch {
            val loaded = runCatching { Rates.parseEcb(download()) }
                .onFailure { android.util.Log.w("CurrencyRates", "Could not load rates", it) }.getOrNull()
            if (loaded != null && _enabled.value) {
                _rates.value = loaded
                prefs.edit { putString("rates", loaded.encode()); putLong("fetched", System.currentTimeMillis()) }
            }
            _status.value = if (loaded != null) Status.Idle else Status.Failed
        }
    }

    private fun download(): String {
        val connection = URL(URL_ECB).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.useCaches = false
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
