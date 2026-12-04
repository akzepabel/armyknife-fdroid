package de.akzepabel.armyknife.tools.worldclock

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import de.akzepabel.armyknife.ui.map.MapState
import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the sun stands overhead at [at]: latitude (its declination) and longitude, in degrees. */
fun subsolarPoint(at: Instant): Pair<Double, Double> {
    // the usual low-precision solar position (Astronomical Almanac), well under a degree off
    val d = (at.toEpochMilli() - 946_728_000_000L) / 86_400_000.0 // days since J2000.0
    val r = Math.PI / 180
    val g = (357.529 + 0.98560028 * d) * r
    val q = 280.459 + 0.98564736 * d
    val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * r
    val e = (23.439 - 0.00000036 * d) * r
    val ra = atan2(cos(e) * sin(l), cos(l)) / r
    val decl = asin(sin(e) * sin(l)) / r
    val gmst = (280.46061837 + 360.98564736629 * d) % 360
    var lon = ra - gmst
    while (lon > 180) lon -= 360
    while (lon < -180) lon += 360
    return decl to lon
}

/** The sun's height in degrees at a place, with the subsolar point [sun] from [subsolarPoint]. */
fun sunAltitude(lat: Double, lon: Double, sun: Pair<Double, Double>): Double {
    val r = Math.PI / 180
    return asin(sin(lat * r) * sin(sun.first * r) + cos(lat * r) * cos(sun.first * r) * cos((lon - sun.second) * r)) / r
}

/**
 * The night over the whole world at [at], one pixel per 2°: clear by day, then darker through the
 * three twilights (to −18°) in [rgb], up to [maxAlpha]. Drawn stretched, so the edge stays soft.
 */
fun nightImage(at: Instant, rgb: Int, maxAlpha: Float = 0.55f): ImageBitmap {
    val sun = subsolarPoint(at)
    val w = 180
    val h = 90
    val pixels = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val alt = sunAltitude(89.0 - y * 2, -179.0 + x * 2, sun)
        val dark = ((0.5 - alt) / 18.5).coerceIn(0.0, 1.0)
        pixels[y * w + x] = ((dark * maxAlpha * 255).roundToInt() shl 24) or (rgb and 0xFFFFFF)
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Draws [night] over the world as [state] shows it. */
fun DrawScope.drawNight(night: ImageBitmap, state: MapState) {
    val topLeft = state.toScreen(90.0, -180.0, size)
    val bottomRight = state.toScreen(-90.0, 180.0, size)
    drawImage(
        night,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize((bottomRight - topLeft).x.roundToInt(), (bottomRight - topLeft).y.roundToInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
    )
}

/** Sun marker: the subsolar point at [at]. */
fun DrawScope.drawSun(at: Instant, state: MapState, color: androidx.compose.ui.graphics.Color) {
    val (lat, lon) = subsolarPoint(at)
    val c: Offset = state.toScreen(lat, lon, size)
    drawCircle(androidx.compose.ui.graphics.Color.White, 9f * density, c)
    drawCircle(color, 7f * density, c)
}
