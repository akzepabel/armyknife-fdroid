package de.akzepabel.armyknife.tools.calculator.school

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.palette
import de.akzepabel.armyknife.tools.calculator.rememberLocalize
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** g(x)'s colour beside f's calculator blue, as on the board. */
@Composable
internal fun gColor(): Color = if (appColors.isDark) Color(0xFFE0A066) else Color(0xFFB5651D)

/** What the graph shows: x from [x0] to [x1], y from [y0] to [y1]. */
private data class Viewport(val x0: Double, val x1: Double, val y0: Double, val y1: Double) {
    val w get() = x1 - x0
    val h get() = y1 - y0

    fun zoom(factor: Double, cx: Double = (x0 + x1) / 2, cy: Double = (y0 + y1) / 2) =
        Viewport(cx - (cx - x0) * factor, cx + (x1 - cx) * factor, cy - (cy - y0) * factor, cy + (y1 - cy) * factor)
}

/** The curves sampled over three screens' width, so a drag shows them at once, and what was found in them. */
private data class Sampled(
    val key: Triple<String, String?, Boolean>,
    val x0: Double, val x1: Double,
    val f: List<Pair<Double, Double?>>, val g: List<Pair<Double, Double?>>?,
    val zeros: List<GraphMath.Point>, val turning: List<GraphMath.Point>, val crossings: List<GraphMath.Point>,
)

private const val SAMPLES = 720

private fun sampleAll(f: String, g: String?, degrees: Boolean, x0: Double, x1: Double): Sampled {
    val ff = { x: Double -> GraphMath.eval(f, x, degrees) }
    val fs = GraphMath.sample(ff, x0, x1, SAMPLES)
    val turning = GraphMath.turningPoints(ff, fs)
    val zeros = GraphMath.zeros(ff, fs, turning)
    val gf = g?.takeIf { it.isNotEmpty() }?.let { gt -> { x: Double -> GraphMath.eval(gt, x, degrees) } }
    val gs = gf?.let { GraphMath.sample(it, x0, x1, SAMPLES) }
    val crossings = if (gf != null && gs != null) {
        val d = { x: Double -> ff(x)?.let { a -> gf(x)?.let { b -> a - b } } }
        val ds = fs.zip(gs) { (x, a), (_, b) -> x to (if (a != null && b != null) a - b else null) }
        GraphMath.zeros(d, ds, GraphMath.turningPoints(d, ds)).mapNotNull { z -> ff(z.x)?.let { GraphMath.Point(z.x, it, GraphMath.Kind.Crossing) } }
    } else emptyList()
    return Sampled(Triple(f, g, degrees), x0, x1, fs, gs, zeros, turning, crossings)
}

/** A first view: the table's range with a margin, and y fitted to f (and g) over it. */
private fun fit(f: String, g: String?, degrees: Boolean, a: Double, b: Double): Viewport {
    val margin = ((b - a) * 0.25).takeIf { it > 0 } ?: 2.0
    val x0 = a - margin
    val x1 = b + margin
    val ys = (GraphMath.sample({ GraphMath.eval(f, it, degrees) }, x0, x1, 80) +
        (g?.takeIf { it.isNotEmpty() }?.let { gt -> GraphMath.sample({ GraphMath.eval(gt, it, degrees) }, x0, x1, 80) } ?: emptyList()))
        .mapNotNull { it.second }.sorted()
    if (ys.isEmpty()) return Viewport(x0, x1, -5.0, 5.0)
    // Ignore the far ends near a pole (1 ÷ x): the middle 90 % sets the height.
    val lo = minOf(ys[(ys.size * 0.05).toInt()], 0.0)
    val hi = maxOf(ys[((ys.size - 1) * 0.95).toInt()], 0.0)
    val span = (hi - lo).takeIf { it > 1e-9 } ?: 2.0
    return Viewport(x0, x1, lo - span * 0.15, hi + span * 0.15)
}

/**
 * The Wertetabelle's graph: grid, axes, f (and g), zeros as open rings, turning points and
 * crossings filled; + / − and pinch zoom, drag pans, a tap shows the values at that x.
 */
@Composable
fun FunctionGraph(f: String, g: String?, degrees: Boolean, start: Double, end: Double, modifier: Modifier, facts: Boolean = true) {
    val localize = rememberLocalize()
    val dark = appColors.isDark
    val fColor = palette.accent
    val gCol = gColor()
    val ink = palette.ink(dark)
    val grid = ink.copy(alpha = if (dark) 0.16f else 0.10f)
    val surface = appColors.surface
    val muted = appColors.muted
    val measurer = rememberTextMeasurer()
    val tickStyle = TextStyle(fontFamily = AppType.numeric.fontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = muted)

    var vp by remember(f, g, degrees, start, end) { mutableStateOf(fit(f, g, degrees, start, end)) }
    var sampled by remember { mutableStateOf<Sampled?>(null) }
    var selX by remember(f, g) { mutableStateOf<Double?>(null) }
    val key = Triple(f, g, degrees)

    LaunchedEffect(key) {
        snapshotFlow { vp }.collectLatest { v ->
            val cur = sampled
            if (cur != null && cur.key == key && v.x0 >= cur.x0 && v.x1 <= cur.x1 && v.w > (cur.x1 - cur.x0) / 6) return@collectLatest
            if (cur != null && cur.key == key) delay(80)
            sampled = withContext(Dispatchers.Default) { sampleAll(f, g, degrees, v.x0 - v.w, v.x1 + v.w) }
        }
    }
    val s = sampled?.takeIf { it.key == key }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).background(surface).clipToBounds(),
        ) {
            Canvas(
                Modifier.fillMaxSize()
                    .semantics { contentDescription = "f(x)" + if (g != null) ", g(x)" else "" }
                    .pointerInput(f, g, degrees, start, end) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val v = vp
                            val dx = -pan.x / size.width * v.w
                            val dy = pan.y / size.height * v.h
                            val cx = v.x0 + centroid.x / size.width * v.w
                            val cy = v.y1 - centroid.y / size.height * v.h
                            vp = Viewport(v.x0 + dx, v.x1 + dx, v.y0 + dy, v.y1 + dy).zoom(1.0 / zoom, cx + dx, cy + dy)
                        }
                    }
                    .pointerInput(f, g, degrees, start, end) {
                        detectTapGestures { o ->
                            // To a tenth of the grid, so a tap gives x = 2,5 rather than 2,486.
                            val snap = GraphMath.niceStep(vp.w) / 10
                            selX = Math.round((vp.x0 + o.x / size.width * vp.w) / snap) * snap
                        }
                    },
            ) {
                val v = vp
                fun px(x: Double) = ((x - v.x0) / v.w * size.width).toFloat()
                fun py(y: Double) = ((v.y1 - y) / v.h * size.height).toFloat()
                drawGrid(v, ::px, ::py, grid, ink, measurer, tickStyle)
                s?.g?.let { drawCurve(it, ::px, ::py, gCol) }
                s?.f?.let { drawCurve(it, ::px, ::py, fColor) }
                s?.let { sm ->
                    val r = 5.5.dp.toPx()
                    val w = 2.5.dp.toPx()
                    sm.zeros.forEach { p -> drawCircle(surface, r, Offset(px(p.x), py(p.y))); drawCircle(fColor, r, Offset(px(p.x), py(p.y)), style = Stroke(w)) }
                    sm.turning.forEach { p -> drawCircle(fColor, r, Offset(px(p.x), py(p.y))) }
                    sm.crossings.forEach { p -> drawCircle(gCol, r, Offset(px(p.x), py(p.y))) }
                }
                selX?.let { x ->
                    val sx = px(x)
                    drawLine(fColor, Offset(sx, 0f), Offset(sx, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    GraphMath.eval(f, x, degrees)?.let { y -> drawCircle(fColor, 7.dp.toPx(), Offset(sx, py(y))); drawCircle(surface, 7.dp.toPx(), Offset(sx, py(y)), style = Stroke(2.5.dp.toPx())) }
                }
            }
            // The values at the tapped x.
            selX?.let { x ->
                Column(
                    Modifier.padding(10.dp).clip(RoundedCornerShape(14.dp)).background(appColors.background).padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val style = AppType.numeric.copy(fontSize = 15.sp, letterSpacing = 0.sp)
                    Text(localize("x = " + num(x)), style = style, color = appColors.text)
                    Text(localize("f(x) = " + (GraphMath.eval(f, x, degrees)?.let(::num) ?: "–")), style = style, color = fColor)
                    if (g != null) Text(localize("g(x) = " + (GraphMath.eval(g, x, degrees)?.let(::num) ?: "–")), style = style, color = gCol)
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoomButton(AppIcons.Plus, stringResource(R.string.calc_zoom_in)) { vp = vp.zoom(0.5) }
                ZoomButton(AppIcons.Minus, stringResource(R.string.calc_zoom_out)) { vp = vp.zoom(2.0) }
            }
        }
        // Zeros, turning points and crossings in view.
        if (s != null && facts) {
            val inView = { p: GraphMath.Point -> p.x in vp.x0..vp.x1 }
            val zeros = s.zeros.filter(inView)
            val lows = s.turning.filter { inView(it) && it.kind == GraphMath.Kind.Min }
            val highs = s.turning.filter { inView(it) && it.kind == GraphMath.Kind.Max }
            val cross = s.crossings.filter(inView)
            val facts = buildList {
                if (zeros.isNotEmpty()) add(Triple(pluralStringResource(R.plurals.calc_graph_zeros, zeros.size), list(zeros) { "x\u00A0=\u00A0" + num(it.x, 2) }, fColor))
                if (lows.isNotEmpty()) add(Triple(pluralStringResource(R.plurals.calc_graph_lows, lows.size), list(lows, ::point), fColor))
                if (highs.isNotEmpty()) add(Triple(pluralStringResource(R.plurals.calc_graph_highs, highs.size), list(highs, ::point), fColor))
                if (cross.isNotEmpty()) add(Triple(pluralStringResource(R.plurals.calc_graph_crossings, cross.size), list(cross, ::point), gCol))
            }
            if (facts.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    facts.forEachIndexed { i, (label, value, dot) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().size(1.dp).background(grid))
                        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                            Text(label, style = AppType.label, color = ink, maxLines = 1)
                            // Long lists wrap between points, never inside one.
                            Text(localize(value), style = AppType.numeric.copy(fontSize = 15.sp, letterSpacing = 0.sp), color = appColors.text, modifier = Modifier.weight(1f).padding(vertical = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 3)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(appColors.background).pressable(label = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = appColors.text, modifier = Modifier.size(20.dp)) }
}

private fun num(v: Double, decimals: Int = 3) = ExactFormat.display(GraphMath.round(v, decimals))

/** Points in the list under the graph: two decimals, as in a school book. */
private fun point(p: GraphMath.Point) = "(" + num(p.x, 2) + "\u00A0|\u00A0" + num(p.y, 2) + ")"

/** Up to three, then "…". */
private fun list(ps: List<GraphMath.Point>, show: (GraphMath.Point) -> String) =
    ps.take(3).joinToString(" · ", transform = show) + if (ps.size > 3) " · …" else ""

private fun DrawScope.drawGrid(
    v: Viewport, px: (Double) -> Float, py: (Double) -> Float, grid: Color, ink: Color,
    measurer: androidx.compose.ui.text.TextMeasurer, style: TextStyle,
) {
    val sx = GraphMath.niceStep(v.w, max(2, (size.width / 48.dp.toPx()).toInt()))
    val sy = GraphMath.niceStep(v.h, max(2, (size.height / 48.dp.toPx()).toInt()))
    val line = 1.dp.toPx()
    var x = ceil(v.x0 / sx) * sx
    while (x <= v.x1) { drawLine(grid, Offset(px(x), 0f), Offset(px(x), size.height), line); x += sx }
    var y = ceil(v.y0 / sy) * sy
    while (y <= v.y1) { drawLine(grid, Offset(0f, py(y)), Offset(size.width, py(y)), line); y += sy }
    // The axes, kept at the edge when 0 is out of view so the labels stay readable.
    val ax = px(0.0)
    val ay = py(0.0)
    if (ay in 0f..size.height) drawLine(ink, Offset(0f, ay), Offset(size.width, ay), 1.5.dp.toPx())
    if (ax in 0f..size.width) drawLine(ink, Offset(ax, 0f), Offset(ax, size.height), 1.5.dp.toPx())
    val labelY = ay.coerceIn(2.dp.toPx(), max(2.dp.toPx(), size.height - 16.dp.toPx()))
    val labelX = ax.coerceIn(28.dp.toPx(), max(28.dp.toPx(), size.width - 4.dp.toPx()))
    // Every grid line gets a number, or every second one when they are close.
    val ex = if ((px(sx) - px(0.0)) >= 44.dp.toPx()) 1 else 2
    val ey = if ((py(0.0) - py(sy)) >= 32.dp.toPx()) 1 else 2
    x = ceil(v.x0 / (ex * sx)) * ex * sx
    while (x <= v.x1) {
        if (abs(x) > sx / 2) {
            val t = measurer.measure(ExactFormat.display(GraphMath.round(x, 6)).let(::minus), style)
            val left = px(x) - t.size.width / 2f
            if (left > 0 && left + t.size.width < size.width) drawText(t, topLeft = Offset(left, labelY + 3.dp.toPx()))
        }
        x += ex * sx
    }
    y = ceil(v.y0 / (ey * sy)) * ey * sy
    while (y <= v.y1) {
        if (abs(y) > sy / 2) {
            val t = measurer.measure(ExactFormat.display(GraphMath.round(y, 6)).let(::minus), style)
            val top = py(y) - t.size.height / 2f
            if (top > 0 && top + t.size.height < size.height) drawText(t, topLeft = Offset(labelX - t.size.width - 5.dp.toPx(), top))
        }
        y += ey * sy
    }
}

private fun minus(s: String) = s.replace('-', '−')

/** The curve, broken where f has no value or jumps (a pole). */
private fun DrawScope.drawCurve(pts: List<Pair<Double, Double?>>, px: (Double) -> Float, py: (Double) -> Float, color: Color) {
    val path = Path()
    var open = false
    var lastY = 0f
    val limit = size.height * 4
    for ((x, y) in pts) {
        if (y == null) { open = false; continue }
        val X = px(x)
        if (X < -size.width || X > size.width * 2) { open = false; continue }
        val Y = py(y).coerceIn(-limit, size.height + limit)
        if (open && abs(Y - lastY) > size.height * 1.5f) open = false
        if (open) path.lineTo(X, Y) else path.moveTo(X, Y)
        open = true
        lastY = Y
    }
    drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
