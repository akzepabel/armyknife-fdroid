package de.akzepabel.armyknife.ui.map

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.DataInputStream
import kotlin.math.cos

/**
 * Every country's outline (Natural Earth 1:50m, simplified; see data/sun): rings of longitude and
 * latitude, each with its country's ISO code ("--" where it has none).
 */
class LandShapes(val rings: List<Ring>) {
    class Ring(val iso: String, val lon: FloatArray, val lat: FloatArray)

    companion object {
        fun parse(input: java.io.InputStream): LandShapes {
            val data = DataInputStream(input.buffered())
            val rings = ArrayList<Ring>(1500)
            while (data.available() > 0) {
                val iso = String(byteArrayOf(data.readByte(), data.readByte()), Charsets.US_ASCII)
                val n = data.readUnsignedShort()
                val lon = FloatArray(n)
                val lat = FloatArray(n)
                for (i in 0 until n) {
                    lon[i] = data.readShort() / 100f
                    lat[i] = data.readShort() / 100f
                }
                rings += Ring(iso, lon, lat)
            }
            return LandShapes(rings)
        }

        @Volatile private var cached: LandShapes? = null

        fun get(context: Context): LandShapes = cached ?: synchronized(this) {
            cached ?: context.assets.open("sun/land.bin").use(::parse).also { cached = it }
        }
    }
}

/**
 * Where a map looks: the centre ([lon], [lat]) and [scale] px per degree of longitude. Latitude is
 * stretched by 1/cos of [refLat], so a country keeps its shape (0 for the plain world map).
 */
@Stable
class MapState(lon: Double, lat: Double, scale: Float, val refLat: Double = 0.0) {
    var lon by mutableDoubleStateOf(lon)
    var lat by mutableDoubleStateOf(lat)
    var scale by mutableFloatStateOf(scale)
    private val stretch = (1 / cos(Math.toRadians(refLat))).toFloat()

    fun toScreen(lat: Double, lon: Double, size: Size): Offset =
        Offset(size.width / 2 + ((lon - this.lon) * scale).toFloat(), size.height / 2 - ((lat - this.lat) * scale * stretch).toFloat())

    /** Latitude and longitude at a point of the map. */
    fun toLatLon(at: Offset, size: Size): Pair<Double, Double> =
        (this.lat - (at.y - size.height / 2) / (scale * stretch)) to (this.lon + (at.x - size.width / 2) / scale)

    /** Zoom by [factor] keeping the spot under [at] where it is. */
    fun zoom(factor: Float, at: Offset, size: Size, minScale: Float) {
        val (la, lo) = toLatLon(at, size)
        scale = (scale * factor).coerceIn(minScale, 600f)
        val after = toScreen(la, lo, size)
        pan(at - after)
    }

    fun pan(by: Offset) {
        lon = (lon - by.x / scale).coerceIn(-180.0, 180.0)
        lat = (lat + by.y / (scale * stretch)).coerceIn(-85.0, 85.0)
    }
}

@Composable
fun rememberMapState(lon: Double, lat: Double, scale: Float, refLat: Double = 0.0) = remember { MapState(lon, lat, scale, refLat) }

/**
 * A dot on the map, e.g. a plate code's region; [key] comes back when it's tapped. A [label] is
 * drawn above it (skipped where it would cover another); [strong] dots use the mark colour.
 */
data class MapDot(val key: String, val lat: Double, val lon: Double, val label: String? = null, val strong: Boolean = false)

/**
 * An area drawn on the map (a district, a département): rings of longitude and latitude, holes
 * included, filled even-odd. [key] identifies it, e.g. "D:05570".
 */
class MapShape(val key: String, val rings: List<Ring>) {
    class Ring(val lon: FloatArray, val lat: FloatArray)

    val south = rings.minOf { it.lat.min() }
    val north = rings.maxOf { it.lat.max() }
    val west = rings.minOf { it.lon.min() }
    val east = rings.maxOf { it.lon.max() }

    /** Whether the spot lies inside (even-odd, so not in a hole). */
    fun contains(lat: Double, lon: Double): Boolean {
        if (lat < south || lat > north || lon < west || lon > east) return false
        var hit = false
        for (r in rings) {
            var j = r.lon.size - 1
            for (i in r.lon.indices) {
                val yi = r.lat[i].toDouble()
                val yj = r.lat[j].toDouble()
                if ((yi > lat) != (yj > lat) && lon < r.lon[i] + (lat - yi) * (r.lon[j] - r.lon[i]) / (yj - yi)) hit = !hit
                j = i
            }
        }
        return hit
    }
}

/** Colours of a map: sea, land, other countries' land, borders, dots, the marked dot or pin. */
data class MapColors(val sea: Color, val land: Color, val other: Color, val border: Color, val dot: Color, val mark: Color)

/**
 * The world's countries, pannable and zoomable (pinch, double tap). [highlight] countries are drawn
 * in land colour, the rest in "other" (all land when null). Dots are tapped by their key; a tap
 * elsewhere gives its latitude and longitude. [pin] marks a spot; [marked] a dot, with its [label].
 */
@Composable
fun WorldMap(
    state: MapState,
    colors: MapColors,
    modifier: Modifier = Modifier,
    highlight: Set<String>? = null,
    dots: List<MapDot> = emptyList(),
    marked: String? = null,
    label: String? = null,
    pin: Pair<Double, Double>? = null,
    /** Areas outlined over the land; the [markedShapes] among them filled in the mark colour. */
    shapes: List<MapShape> = emptyList(),
    markedShapes: Set<String> = emptySet(),
    /** How strongly the marked areas are filled: light, so dots on them stay visible, or solid when small. */
    markedFill: Float = 0.32f,
    onTap: ((Double, Double) -> Unit)? = null,
    onDot: ((String) -> Unit)? = null,
    /** False for a still thumbnail whose parent takes the taps. */
    interactive: Boolean = true,
    /** False keeps the view fixed (no pinch, drag or double tap), taps still work. */
    zoomable: Boolean = true,
    /** Drawn over the land, under the dots (e.g. the night). */
    overlay: (DrawScope.(MapState) -> Unit)? = null,
) {
    val context = LocalContext.current
    val land = remember { LandShapes.get(context) }
    // the outlines once, in degrees (x east, y north up), grouped by colour
    val paths = remember(land, highlight) {
        val own = Path()
        val others = Path()
        for (r in land.rings) {
            val p = if (highlight == null || r.iso in highlight) own else others
            for (i in r.lon.indices) {
                if (i == 0) p.moveTo(r.lon[i], -r.lat[i]) else p.lineTo(r.lon[i], -r.lat[i])
            }
            p.close()
        }
        own to others
    }
    // the areas once, all of them for the outlines and the marked ones for the fill
    val shapePaths = remember(shapes, markedShapes) {
        val all = Path()
        val marked = Path().apply { fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd }
        for (s in shapes) for (p in if (s.key in markedShapes) listOf(all, marked) else listOf(all)) for (r in s.rings) {
            for (i in r.lon.indices) {
                if (i == 0) p.moveTo(r.lon[i], -r.lat[i]) else p.lineTo(r.lon[i], -r.lat[i])
            }
            p.close()
        }
        all to marked
    }
    val measurer = rememberTextMeasurer()
    Canvas(
        (if (!interactive) modifier else modifier
            .pointerInput(state, zoomable) {
                if (!zoomable) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val s = Size(this.size.width.toFloat(), this.size.height.toFloat())
                    if (zoom != 1f) state.zoom(zoom, centroid, s, s.width / 360f)
                    state.pan(pan)
                }
            }
            .pointerInput(state, dots, onTap, onDot) {
                detectTapGestures(
                    onDoubleTap = if (!zoomable) null else { at ->
                        val s = Size(this.size.width.toFloat(), this.size.height.toFloat())
                        state.zoom(2f, at, s, s.width / 360f)
                    },
                    onTap = { at ->
                        val s = Size(this.size.width.toFloat(), this.size.height.toFloat())
                        val near = dots.minByOrNull { (state.toScreen(it.lat, it.lon, s) - at).getDistanceSquared() }
                        val reach = 24.dp.toPx()
                        if (near != null && onDot != null && (state.toScreen(near.lat, near.lon, s) - at).getDistance() < reach) {
                            onDot(near.key)
                        } else if (onTap != null) {
                            val (la, lo) = state.toLatLon(at, s)
                            onTap(la.coerceIn(-90.0, 90.0), lo.coerceIn(-180.0, 180.0))
                        }
                    },
                )
            }),
    ) {
        drawRect(colors.sea)
        val origin = state.toScreen(0.0, 0.0, this.size)
        val sy = state.toScreen(-1.0, 0.0, this.size).y - origin.y
        // across the date line (Russia's far east, Fiji) the world again, a turn east or west
        val west = state.toLatLon(Offset.Zero, this.size).second
        val east = state.toLatLon(Offset(this.size.width, 0f), this.size).second
        val turns = listOf(0f) + (if (east > 180) listOf(360f) else emptyList()) + (if (west < -180) listOf(-360f) else emptyList())
        for (turn in turns) withTransform({
            translate(origin.x + turn * state.scale, origin.y)
            scale(state.scale, sy, Offset.Zero)
        }) {
            val hair = 1.dp.toPx() / state.scale
            drawPath(paths.second, colors.other)
            drawPath(paths.first, colors.land)
            drawPath(paths.second, colors.border, style = Stroke(hair))
            drawPath(paths.first, colors.border, style = Stroke(hair))
            if (shapes.isNotEmpty()) {
                drawPath(shapePaths.first, colors.border, style = Stroke(hair))
                drawPath(shapePaths.second, colors.mark.copy(alpha = markedFill))
                drawPath(shapePaths.second, colors.mark, style = Stroke(hair * 2))
            }
        }
        overlay?.invoke(this, state)
        val small = 2.5.dp.toPx()
        for (d in dots) if (d.key != marked && !d.strong) drawCircle(colors.dot, small, state.toScreen(d.lat, d.lon, this.size))
        // labelled dots: a ringed dot and its label, unless the label would cover one already drawn
        val taken = mutableListOf<androidx.compose.ui.geometry.Rect>()
        for (d in dots) if (d.strong || d.label != null && d.key != marked) {
            val at = state.toScreen(d.lat, d.lon, this.size)
            drawCircle(Color.White, 6.dp.toPx(), at)
            drawCircle(if (d.strong) colors.mark else colors.dot, 4.5.dp.toPx(), at)
            // a label pulled in from a dot off the map would point at the wrong place
            d.label?.takeIf { at.x in 0f..this.size.width && at.y in 0f..this.size.height }?.let { text ->
                val box = labelBox(measurer, text, at)
                if (taken.none { it.overlaps(box) }) {
                    taken += box
                    drawLabel(measurer, text, at, Color(0xB8111214))
                }
            }
        }
        dots.firstOrNull { it.key == marked }?.let { d ->
            val at = state.toScreen(d.lat, d.lon, this.size)
            drawCircle(Color.White, 8.dp.toPx(), at)
            drawCircle(colors.mark, 6.dp.toPx(), at)
            if (label != null) drawLabel(measurer, label, at, colors.mark)
        }
        pin?.let { (la, lo) -> drawPin(state.toScreen(la, lo, this.size), colors.mark) }
    }
}

/** Where [drawLabel] puts its pill. */
private fun DrawScope.labelBox(measurer: androidx.compose.ui.text.TextMeasurer, text: String, at: Offset): androidx.compose.ui.geometry.Rect {
    val layout = measurer.measure(text, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold))
    val w = layout.size.width + 16.dp.toPx()
    val h = layout.size.height + 6.dp.toPx()
    return androidx.compose.ui.geometry.Rect(labelTopLeft(at, w, h), Size(w, h))
}

/** Above the dot, kept inside the map so a label at the edge isn't cut. */
private fun DrawScope.labelTopLeft(at: Offset, w: Float, h: Float): Offset {
    val margin = 4.dp.toPx()
    val x = (at.x - w / 2).coerceIn(margin, (size.width - w - margin).coerceAtLeast(margin))
    val y = (at.y - 12.dp.toPx() - h).coerceAtLeast(margin)
    return Offset(x, y)
}

/** A pill with [text] above [at]. */
private fun DrawScope.drawLabel(measurer: androidx.compose.ui.text.TextMeasurer, text: String, at: Offset, color: Color) {
    val layout = measurer.measure(text, TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    val w = layout.size.width + 16.dp.toPx()
    val h = layout.size.height + 6.dp.toPx()
    val topLeft = labelTopLeft(at, w, h)
    drawRoundRect(color, topLeft, Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
    drawText(layout, topLeft = topLeft + Offset(8.dp.toPx(), 3.dp.toPx()))
}

/** A map pin standing on [at]. */
private fun DrawScope.drawPin(at: Offset, color: Color) {
    val r = 11.dp.toPx()
    val head = Offset(at.x, at.y - 2.1f * r)
    val p = Path().apply {
        moveTo(at.x, at.y)
        cubicTo(at.x - 0.6f * r, at.y - 0.9f * r, head.x - r, head.y + 0.6f * r, head.x - r, head.y)
        arcTo(androidx.compose.ui.geometry.Rect(head.x - r, head.y - r, head.x + r, head.y + r), 180f, 180f, false)
        cubicTo(head.x + r, head.y + 0.6f * r, at.x + 0.6f * r, at.y - 0.9f * r, at.x, at.y)
        close()
    }
    drawPath(p, color)
    drawPath(p, Color.White, style = Stroke(2.dp.toPx()))
    drawCircle(Color.White, 0.36f * r, head)
}
