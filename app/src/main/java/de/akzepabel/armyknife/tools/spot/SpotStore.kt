package de.akzepabel.armyknife.tools.spot

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.widgets.SpotWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * A saved place. [savedAt] (epoch millis) doubles as its id; [number] names it ("Spot 3") until
 * it gets a [note]. [accuracy] is the fix's radius in metres.
 */
data class Spot(
    val savedAt: Long,
    val number: Int,
    val lat: Double,
    val lon: Double,
    val accuracy: Float,
    val note: String = "",
)

/** The user's spots, newest first; saved on every change and only ever on the phone. */
object SpotStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val _spots = MutableStateFlow<List<Spot>>(emptyList())
    val spots: StateFlow<List<Spot>> = _spots.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("spots", Context.MODE_PRIVATE)
        _spots.value = runCatching { decode(prefs.getString("spots", null) ?: "[]") }.getOrDefault(emptyList())
    }

    fun byId(savedAt: Long): Spot? = _spots.value.firstOrNull { it.savedAt == savedAt }

    /** Saves a new spot here and returns it; numbers keep counting up, so names never repeat. */
    fun add(lat: Double, lon: Double, accuracy: Float, now: Long = System.currentTimeMillis()): Spot {
        val number = prefs.getInt("next", 1)
        prefs.edit { putInt("next", number + 1) }
        val spot = Spot(now, number, lat, lon, accuracy)
        save(listOf(spot) + _spots.value)
        return spot
    }

    fun setNote(savedAt: Long, note: String) =
        save(_spots.value.map { if (it.savedAt == savedAt) it.copy(note = note) else it })

    fun remove(savedAt: Long) = save(_spots.value.filter { it.savedAt != savedAt })

    private fun save(list: List<Spot>) {
        _spots.value = list
        prefs.edit { putString("spots", encode(list)) }
        SpotWidget.refresh(app)
    }

    internal fun encode(list: List<Spot>): String = JSONArray(list.map {
        JSONObject().put("t", it.savedAt).put("n", it.number).put("lat", it.lat).put("lon", it.lon).put("acc", it.accuracy.toDouble()).put("note", it.note)
    }).toString()

    internal fun decode(json: String): List<Spot> {
        val a = JSONArray(json)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Spot(o.getLong("t"), o.getInt("n"), o.getDouble("lat"), o.getDouble("lon"), o.getDouble("acc").toFloat(), o.optString("note"))
        }
    }
}
