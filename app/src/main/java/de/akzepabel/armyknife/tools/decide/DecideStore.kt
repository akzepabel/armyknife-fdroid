package de.akzepabel.armyknife.tools.decide

import org.json.JSONArray
import org.json.JSONObject
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers the mode, dice, number range, lists and finger chooser settings, and what a draw
 * without repeats has drawn so far (a raffle may span closing the app); results are for the moment only.
 */
object DecideStore {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(DecideState())
    val state: StateFlow<DecideState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("decide", Context.MODE_PRIVATE)
        _state.value = DecideState(mode = DecideMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: DecideMode.Coin)
            .withDiceCount(prefs.getInt("dice", 2))
            .withRange(prefs.getInt("min", 1), prefs.getInt("max", 100))
            .let { s -> s.withFingers(FingerMode.entries.firstOrNull { it.name == prefs.getString("finger_mode", null) } ?: FingerMode.Pick, prefs.getInt("finger_count", 1)) }
            .withSides(prefs.getInt("sides", 6))
            .let { s ->
                val lists = runCatching {
                    val arr = JSONArray(prefs.getString("lists", "[]"))
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val items = o.getJSONArray("items")
                        ChoiceList(o.getString("name"), (0 until items.length()).map { items.getString(it) })
                    }
                }.getOrDefault(emptyList())
                s.copy(
                    noRepeat = prefs.getBoolean("no_repeat", false),
                    drawn = prefs.getString("drawn", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { it in s.min..s.max },
                    lists = lists,
                    listIndex = prefs.getInt("list", 0).coerceIn(0, (lists.size - 1).coerceAtLeast(0)),
                    listNoRepeat = prefs.getBoolean("list_no_repeat", true),
                    listDrawn = runCatching { JSONArray(prefs.getString("list_drawn", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()),
                )
            }
    }

    fun change(f: (DecideState) -> DecideState) {
        val s = f(_state.value)
        _state.value = s
        prefs.edit {
            putString("mode", s.mode.name)
            putInt("dice", s.diceCount)
            putInt("min", s.min)
            putInt("max", s.max)
            putString("finger_mode", s.fingerMode.name)
            putInt("finger_count", s.fingerCount)
            putInt("sides", s.sides)
            putBoolean("no_repeat", s.noRepeat)
            putString("drawn", s.drawn.joinToString(","))
            putString("lists", JSONArray(s.lists.map { JSONObject().put("name", it.name).put("items", JSONArray(it.items)) }).toString())
            putInt("list", s.listIndex)
            putBoolean("list_no_repeat", s.listNoRepeat)
            putString("list_drawn", JSONArray(s.listDrawn).toString())
        }
    }
}
