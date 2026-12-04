package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.map.MapShape
import de.akzepabel.armyknife.ui.map.OsmTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/** Web Mercator in units of zoom-10 tile pixels, measured from a spot north-west of Germany (floats stay exact). */
private const val WORLD = 256.0 * 1024
private val X0 = mercX(5.0)
private val Y0 = mercY(56.0)

private fun mercX(lon: Double) = (lon + 180) / 360 * WORLD
private fun mercY(lat: Double): Double {
    val r = Math.toRadians(lat)
    return (1 - ln(tan(r) + 1 / kotlin.math.cos(r)) / PI) / 2 * WORLD
}

internal fun worldX(lon: Double) = mercX(lon) - X0
internal fun worldY(lat: Double) = mercY(lat) - Y0
internal fun worldLon(x: Double) = (x + X0) / WORLD * 360 - 180
internal fun worldLat(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * (y + Y0) / WORLD))))

/** Where the map looks: its middle in world units and [scale], screen px per world unit. */
@Stable
class PlzMapState(x: Double, y: Double, scale: Double) {
    var x by mutableDoubleStateOf(x)
    var y by mutableDoubleStateOf(y)
    var scale by mutableDoubleStateOf(scale)

    fun toScreen(lat: Double, lon: Double, size: Size) =
        Offset((size.width / 2 + (worldX(lon) - x) * scale).toFloat(), (size.height / 2 + (worldY(lat) - y) * scale).toFloat())

    fun toLatLon(at: Offset, size: Size): Pair<Double, Double> =
        worldLat(y + (at.y - size.height / 2) / scale) to worldLon(x + (at.x - size.width / 2) / scale)

    fun zoom(factor: Double, at: Offset, size: Size) {
        val wx = x + (at.x - size.width / 2) / scale
        val wy = y + (at.y - size.height / 2) / scale
        scale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        x = wx - (at.x - size.width / 2) / scale
        y = wy - (at.y - size.height / 2) / scale
    }

    fun pan(by: Offset) {
        x -= by.x / scale
        y -= by.y / scale
    }

    companion object {
        const val MIN_SCALE = 0.02
        const val MAX_SCALE = 300.0

        /** Fitted to the spots south..north, west..east in a [w] × [h] px view, with [margin] around. */
        fun fit(south: Double, west: Double, north: Double, east: Double, w: Float, h: Float, margin: Float): PlzMapState {
            val x0 = worldX(west)
            val x1 = worldX(east)
            val y0 = worldY(north)
            val y1 = worldY(south)
            val s = minOf((w - 2 * margin) / (x1 - x0).coerceAtLeast(1e-3), (h - 2 * margin) / (y1 - y0).coerceAtLeast(1e-3)).coerceIn(MIN_SCALE, MAX_SCALE)
            return PlzMapState((x0 + x1) / 2, (y0 + y1) / 2, s)
        }
    }
}

/** Outlines in world units, in squares of the map, so only those in view are drawn. */
internal class OutlineCells(val cells: List<Cell>) {
    class Cell(val bounds: Rect, val path: Path)

    companion object {
        private const val CELL = 512f // world units, about a third of a degree

        fun of(shapes: Collection<MapShape>): OutlineCells {
            val paths = HashMap<Long, Path>()
            val bounds = HashMap<Long, Rect>()
            for (s in shapes) {
                val cx = floor(worldX(((s.west + s.east) / 2).toDouble()) / CELL).toInt()
                val cy = floor(worldY(((s.south + s.north) / 2).toDouble()) / CELL).toInt()
                val key = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFF)
                val p = paths.getOrPut(key) { Path() }
                for (r in s.rings) for (i in r.lon.indices) {
                    val x = worldX(r.lon[i].toDouble()).toFloat()
                    val y = worldY(r.lat[i].toDouble()).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                val b = Rect(worldX(s.west.toDouble()).toFloat(), worldY(s.north.toDouble()).toFloat(), worldX(s.east.toDouble()).toFloat(), worldY(s.south.toDouble()).toFloat())
                bounds[key] = bounds[key]?.let { Rect(minOf(it.left, b.left), minOf(it.top, b.top), maxOf(it.right, b.right), maxOf(it.bottom, b.bottom)) } ?: b
            }
            return OutlineCells(paths.map { (k, p) -> Cell(bounds.getValue(k), p) })
        }
    }
}

internal fun shapePath(s: MapShape) = Path().apply {
    fillType = PathFillType.EvenOdd
    for (r in s.rings) for (i in r.lon.indices) {
        val x = worldX(r.lon[i].toDouble()).toFloat()
        val y = worldY(r.lat[i].toDouble()).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
}

/** The map's colours: ground, PLZ lines, Gemeinde lines, the shown area, labels, dots. */
data class PlzMapColors(val ground: Color, val plz: Color, val gem: Color, val mark: Color, val label: Color, val dot: Color)

/** A labelled spot: a PLZ code at its middle. */
class PlzLabel(val text: String, val lat: Double, val lon: Double)

/**
 * PLZ areas and Gemeinden on a pannable map: every outline in view, the [markedPlz] filled, the
 * [markedGem] drawn bold, [dots] (street middles) and [here]. With [osm], OpenStreetMap's tiles lie
 * underneath (online). [onTap] gets the spot tapped; [interactive] false for a still thumbnail.
 */
@Composable
internal fun PlzMap(
    state: PlzMapState,
    colors: PlzMapColors,
    modifier: Modifier = Modifier,
    plzCells: OutlineCells?,
    gemCells: OutlineCells?,
    markedPlz: List<MapShape> = emptyList(),
    markedGem: MapShape? = null,
    dots: List<Pair<Double, Double>> = emptyList(),
    here: Pair<Double, Double>? = null,
    labels: List<PlzLabel> = emptyList(),
    osm: Boolean = false,
    onTilesFailed: (Boolean) -> Unit = {},
    onTap: ((Double, Double) -> Unit)? = null,
    interactive: Boolean = true,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val marked = remember(markedPlz) { markedPlz.map(::shapePath) }
    val gemPath = remember(markedGem) { markedGem?.let(::shapePath) }
    val measurer = rememberTextMeasurer()
    var size by remember { mutableStateOf(IntSize.Zero) }

    // OpenStreetMap: tiles whose pixels come out a little under the screen's density, so their text stays readable
    val tileZoom = (10 - ln(density * 0.8 / state.scale) / ln(2.0)).roundToInt().coerceIn(5, 19)
    val tiles = remember { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }
    if (osm) LaunchedEffect(tileZoom, (state.x / 256).roundToInt(), (state.y / 256).roundToInt(), size) {
        if (size == IntSize.Zero) return@LaunchedEffect
        tiles.keys.filter { it.first < tileZoom - 3 || it.first > tileZoom + 1 }.forEach { tiles.remove(it) }
        val unit = Math.pow(2.0, (tileZoom - 10).toDouble()) // tile pixels per world unit
        val left = (state.x + X0 - size.width / 2 / state.scale) * unit / OsmTiles.SIZE
        val right = (state.x + X0 + size.width / 2 / state.scale) * unit / OsmTiles.SIZE
        val top = (state.y + Y0 - size.height / 2 / state.scale) * unit / OsmTiles.SIZE
        val bottom = (state.y + Y0 + size.height / 2 / state.scale) * unit / OsmTiles.SIZE
        var failed = false
        for (tx in floor(left).toInt()..floor(right).toInt()) for (ty in floor(top).toInt()..floor(bottom).toInt()) {
            val key = Triple(tileZoom, tx, ty)
            if (key in tiles) continue
            launch { OsmTiles.tile(context, tileZoom, tx, ty)?.let { tiles[key] = it } ?: run { failed = true; onTilesFailed(true) } }
        }
        if (!failed) onTilesFailed(false)
    }

    Canvas(
        (if (!interactive) modifier else modifier
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val s = Size(this.size.width.toFloat(), this.size.height.toFloat())
                    if (zoom != 1f) state.zoom(zoom.toDouble(), centroid, s)
                    state.pan(pan)
                }
            }
            .pointerInput(state, onTap) {
                detectTapGestures(
                    onDoubleTap = { at -> state.zoom(2.0, at, Size(this.size.width.toFloat(), this.size.height.toFloat())) },
                    onTap = { at -> onTap?.let { val (la, lo) = state.toLatLon(at, Size(this.size.width.toFloat(), this.size.height.toFloat())); it(la, lo) } },
                )
            }).onSizeChanged { size = it },
    ) {
        drawRect(colors.ground)
        val s = state.scale.toFloat()
        val dx = (this.size.width / 2 - state.x * state.scale).toFloat()
        val dy = (this.size.height / 2 - state.y * state.scale).toFloat()
        if (osm) {
            tiles.entries.sortedBy { it.key.first }.forEach { (k, img) ->
                val unit = Math.pow(2.0, (10 - k.first).toDouble()) // world units per tile pixel
                val x = ((k.second * OsmTiles.SIZE * unit - X0) * state.scale + dx).roundToInt()
                val y = ((k.third * OsmTiles.SIZE * unit - Y0) * state.scale + dy).roundToInt()
                val side = (OsmTiles.SIZE * unit * state.scale).roundToInt() + 1
                drawImage(img, dstOffset = IntOffset(x, y), dstSize = IntSize(side, side), filterQuality = FilterQuality.Medium)
            }
        }
        // what of the world is in view, in world units
        val view = Rect((-dx / s), (-dy / s), (this.size.width - dx) / s, (this.size.height - dy) / s)
        withTransform({ translate(dx, dy); scale(s, s, Offset.Zero) }) {
            val hair = 1.dp.toPx() / s
            for (m in marked) drawPath(m, colors.mark.copy(alpha = if (osm) 0.12f else 0.18f))
            plzCells?.cells?.forEach { if (it.bounds.overlaps(view)) drawPath(it.path, colors.plz, style = Stroke(hair)) }
            gemCells?.cells?.forEach { if (it.bounds.overlaps(view)) drawPath(it.path, colors.gem, style = Stroke(hair * 1.4f)) }
            gemPath?.let { drawPath(it, colors.gem, style = Stroke(hair * 2.4f)) }
            for (m in marked) drawPath(m, colors.mark, style = Stroke(hair * 2.6f))
        }
        val box = Size(this.size.width, this.size.height)
        if (s > 1.2f) {
            val style = TextStyle(color = colors.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            for (l in labels) {
                val at = state.toScreen(l.lat, l.lon, box)
                if (at.x < 16 || at.y < 12 || at.x > box.width - 16 || at.y > box.height - 12) continue
                val m = measurer.measure(l.text, style)
                drawText(m, topLeft = Offset(at.x - m.size.width / 2f, at.y - m.size.height / 2f))
            }
        }
        val r = (if (interactive) 5.5f else 4f) * density
        for ((la, lo) in dots) {
            val at = state.toScreen(la, lo, box)
            drawCircle(Color.White, r + 1.5f * density, at)
            drawCircle(colors.dot, r, at)
        }
        here?.let { (la, lo) ->
            val at = state.toScreen(la, lo, box)
            drawCircle(colors.dot.copy(alpha = 0.2f), 14f * density, at)
            drawCircle(Color.White, 7.5f * density, at)
            drawCircle(Color(0xFF2F6FC4), 5.5f * density, at)
        }
    }
}

/** The outlines as cells for drawing, made once off the main thread. */
@Composable
internal fun rememberPlzOutlines(): Triple<PlzShapes, OutlineCells, OutlineCells>? {
    val context = LocalContext.current
    val got by produceState<Triple<PlzShapes, OutlineCells, OutlineCells>?>(cachedOutlines) {
        if (value == null) value = withContext(Dispatchers.Default) {
            val shapes = PlzShapes.get(context)
            Triple(shapes, OutlineCells.of(shapes.plz.values), OutlineCells.of(shapes.gem.values)).also { cachedOutlines = it }
        }
    }
    return got
}

@Volatile private var cachedOutlines: Triple<PlzShapes, OutlineCells, OutlineCells>? = null
