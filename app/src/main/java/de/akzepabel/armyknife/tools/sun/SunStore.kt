package de.akzepabel.armyknife.tools.sun

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.tools.freshestKnownLocation
import de.akzepabel.armyknife.widgets.SunWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the Sun tool looks: [HERE] or a place id ([SunPlaces]); and the last place "here" was. */
object SunStore {
    const val HERE = "here"

    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val _place = MutableStateFlow(HERE)
    val place: StateFlow<String> = _place.asStateFlow()
    private val _lastHere = MutableStateFlow<Pair<Double, Double>?>(null)
    private var lastHereAt = 0L
    /** Rounded to about 1 km: enough for sun times, and no more precise than needed on the phone. */
    val lastHere: StateFlow<Pair<Double, Double>?> = _lastHere.asStateFlow()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("sun", Context.MODE_PRIVATE)
        _place.value = prefs.getString("place", HERE)?.takeIf(SunPlaces::isValid) ?: HERE
        if (prefs.contains("lat")) _lastHere.value = prefs.getFloat("lat", 0f).toDouble() to prefs.getFloat("lon", 0f).toDouble()
        lastHereAt = prefs.getLong("at", 0L)
    }

    fun choose(place: String) {
        _place.value = place
        prefs.edit { putString("place", place) }
        SunWidget.refresh(app)
    }

    @Synchronized
    fun rememberHere(lat: Double, lon: Double, time: Long) {
        if (time < lastHereAt) return
        val rounded = Math.round(lat * 100) / 100.0 to Math.round(lon * 100) / 100.0
        if (time == lastHereAt && rounded == _lastHere.value) return
        val changed = rounded != _lastHere.value
        lastHereAt = time
        _lastHere.value = rounded
        prefs.edit { putFloat("lat", rounded.first.toFloat()); putFloat("lon", rounded.second.toFloat()); putLong("at", time) }
        if (changed) SunWidget.refresh(app)
    }

    /** Move "here" to a newer cached fix, if one is available. */
    fun refreshFromCache(context: Context) {
        freshestKnownLocation(context)?.let { rememberHere(it.latitude, it.longitude, it.time) }
    }
}
