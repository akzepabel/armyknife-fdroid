package de.akzepabel.armyknife.tools.counter

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import de.akzepabel.armyknife.R
import org.json.JSONObject

/** Counters survive restarts: saved on every change. */
object CounterStore {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(CounterState())
    val state: StateFlow<CounterState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("counter", Context.MODE_PRIVATE)
        _state.value = runCatching {
            val arr = JSONArray(prefs.getString("counters", null) ?: return@runCatching null)
            val list = (0 until arr.length()).map { arr.getJSONObject(it).let { o -> Tally(o.getString("name"), o.getInt("count"), o.optInt("step", 1), o.optInt("target", 0), o.optBoolean("negative", false)) } }
            if (list.isEmpty()) null else CounterState(list, prefs.getInt("active", 0).coerceIn(0, list.lastIndex))
        }.getOrNull() ?: CounterState(listOf(Tally(context.getString(R.string.counter_name, 1))))
    }

    fun change(f: (CounterState) -> CounterState) {
        val s = f(_state.value)
        _state.value = s
        prefs.edit {
            putString("counters", JSONArray(s.counters.map { JSONObject().put("name", it.name).put("count", it.count).put("step", it.step).put("target", it.target).put("negative", it.negative) }).toString())
            putInt("active", s.active)
        }
    }
}
