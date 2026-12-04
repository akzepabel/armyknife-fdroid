package de.akzepabel.armyknife.tools.spot

import kotlin.math.cos
import kotlin.math.hypot

/** A position eased over the last few fixes, for bearings that don't swing with GPS scatter. */
data class SteadyPosition(val lat: Double, val lon: Double)

/**
 * The next steady position after a fix at [lat], [lon] that is good to [accuracy] metres. A fix
 * within the scatter (1.5 × its accuracy, at least 15 m) of the last steady position only nudges it
 * a quarter of the way, so a phone standing still keeps one position; one further away is taken as
 * it is, as the phone has moved. At walking pace the eased position trails by about 4 m.
 */
fun steadyPosition(previous: SteadyPosition?, lat: Double, lon: Double, accuracy: Float): SteadyPosition {
    if (previous == null) return SteadyPosition(lat, lon)
    val north = (lat - previous.lat) * 111_195.0
    val east = (lon - previous.lon) * 111_195.0 * cos(Math.toRadians(lat))
    if (hypot(north, east) > maxOf(15f, accuracy * 1.5f)) return SteadyPosition(lat, lon)
    return SteadyPosition(previous.lat + (lat - previous.lat) * 0.25, previous.lon + (lon - previous.lon) * 0.25)
}
