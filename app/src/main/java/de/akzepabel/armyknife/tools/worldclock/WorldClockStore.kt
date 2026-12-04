package de.akzepabel.armyknife.tools.worldclock

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.widgets.WorldClockWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The user's cities, in their order; saved on every change. */
object WorldClockStore {
    private val Default = listOf("london", "new-york", "tokyo", "sydney")

    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val _cities = MutableStateFlow(Default.mapNotNull(Places::byId))
    val cities: StateFlow<List<City>> = _cities.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("worldclock", Context.MODE_PRIVATE)
        val stored = prefs.getString("cities", null)
        _cities.value = if (stored == null) Default.mapNotNull(Places::byId)
            else stored.split(',').filter { it.isNotEmpty() }.distinct().mapNotNull(Places::byId)
    }

    fun add(city: City) = save(_cities.value.filter { it != city } + city)

    fun remove(city: City) = save(_cities.value - city)

    /** Moves [city] by [by] places, clamped to the list. */
    fun move(city: City, by: Int) {
        val list = _cities.value.toMutableList()
        val from = list.indexOf(city).takeIf { it >= 0 } ?: return
        val to = (from + by).coerceIn(0, list.lastIndex)
        if (to != from) save(list.apply { add(to, removeAt(from)) })
    }

    private fun save(list: List<City>) {
        _cities.value = list
        prefs.edit { putString("cities", list.joinToString(",") { it.id }) }
        WorldClockWidget.refresh(app)
    }
}
