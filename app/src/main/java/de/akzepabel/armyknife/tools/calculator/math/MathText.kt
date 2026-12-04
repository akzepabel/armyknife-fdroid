package de.akzepabel.armyknife.tools.calculator.math

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.max

/** Colours for [MathText]: numbers, operators and the "≈", and the slots and cursor. */
data class MathColors(val text: Color, val muted: Color, val accent: Color)

/**
 * Where a piece of calculator text was drawn: characters [src] until [src] + [srcLen], between
 * [left] and [right] (and [edges] between its characters, for a number), from [top] to [bottom].
 */
private class Hit(val src: Int, val srcLen: Int, val number: Boolean, val left: Float, val right: Float, val top: Float, val bottom: Float, val edges: FloatArray)

/**
 * What a touch on a [MathText] does: [onTap] a plain tap; [onCaret] a tap or drag, with the place
 * in the calculator text nearest to it; [onLongPressNumber] a long press on a number, with its
 * characters' start and end.
 */
class MathTouch(
    val onTap: (() -> Unit)? = null,
    val onCaret: ((Int) -> Unit)? = null,
    val onLongPressNumber: ((Int, Int) -> Unit)? = null,
)

/**
 * Draws a [MathNode] as in a school book, on one line: fractions stacked, roots with their bar,
 * exponents raised. It starts at [maxSize] and shrinks to fit the width (and a short height) down
 * to [minSize]; past that, [alignEnd] keeps the typed end in view. With [ellipsis], a preview
 * keeps the start and marks its missing end.
 */
@Composable
fun MathText(
    node: MathNode.Row,
    style: TextStyle,
    colors: MathColors,
    maxSize: TextUnit,
    minSize: TextUnit,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = true,
    localize: (String) -> String = { it },
    description: String? = null,
    touch: MathTouch? = null,
    italicX: Boolean = true,
    ellipsis: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val blinking = remember(node) { hasCursor(node) }
    val cursorAlpha = if (blinking) {
        val t = rememberInfiniteTransition(label = "cursor")
        val a by t.animateFloat(
            1f, 0f,
            infiniteRepeatable(keyframes { durationMillis = 1100; 1f at 0; 1f at 500 using LinearEasing; 0f at 600; 0f at 1100 }, RepeatMode.Restart),
            label = "cursor",
        )
        a
    } else 1f
    val hits = remember { ArrayList<Hit>() }
    BoxWithConstraints(
        modifier.semantics { contentDescription = description ?: MathLayout.spoken(node) },
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        val maxWidth = constraints.maxWidth.takeIf { it != Constraints.Infinity }?.toFloat()
        val maxHeight = constraints.maxHeight.takeIf { it != Constraints.Infinity }?.toFloat()
        val laid = remember(node, style, maxSize, minSize, maxWidth, maxHeight, colors, density, localize, italicX) {
            val big = Engine(measurer, style, colors, density, localize, hits, italicX).layout(node, with(density) { maxSize.toPx() })
            // Shrink to the width, and to the height where it is short (landscape), never below minSize.
            val byWidth = if (maxWidth == null || big.width <= maxWidth) 1f else maxWidth / big.width * 0.98f
            val tall = big.ascent + big.descent
            val byHeight = if (maxHeight == null || tall <= maxHeight) 1f else maxHeight / tall * 0.98f
            val scale = minOf(byWidth, byHeight)
            if (scale >= 1f) big
            else Engine(measurer, style, colors, density, localize, hits, italicX).layout(node, max(with(density) { minSize.toPx() }, with(density) { maxSize.toPx() } * scale))
        }
        val width = if (maxWidth != null) minOf(laid.width, maxWidth) else laid.width
        if (maxWidth != null && laid.width > maxWidth + 1f) mathOverflow?.invoke("cut ${(laid.width / maxWidth * 100).toInt()}%: ${MathLayout.inline(node).trim()}")
        val shift = if (alignEnd && maxWidth != null && laid.width > maxWidth) maxWidth - laid.width else 0f
        val tail = if (ellipsis && maxWidth != null && laid.width > maxWidth)
            Engine(measurer, style, colors, density, localize, ArrayList(), italicX).layout(MathNode.Text("…"), with(density) { minSize.toPx() }) else null
        with(density) {
            Canvas(Modifier.size(width.toDp(), minOf(laid.ascent + laid.descent, maxHeight ?: Float.MAX_VALUE).toDp()).touched(touch, hits)) {
                hits.clear()
                clipRect {
                    if (tail == null) laid.draw(this, Offset(shift, laid.ascent), cursorAlpha)
                    else {
                        drawContext.canvas.save()
                        drawContext.canvas.clipRect(0f, 0f, max(0f, size.width - tail.width), size.height)
                        laid.draw(this, Offset(0f, laid.ascent), cursorAlpha)
                        drawContext.canvas.restore()
                        tail.draw(this, Offset(max(0f, size.width - tail.width), laid.ascent), cursorAlpha)
                    }
                }
            }
        }
    }
}

/** How much room a formula takes at a size in px: its width, and how far it reaches above and below its baseline. */
class MathMetrics(val width: Float, val ascent: Float, val descent: Float)

/** Measures formulas as [MathInline] draws them, so text can leave them room among its words. */
@Composable
fun rememberMathMeasure(style: TextStyle, localize: (String) -> String = { it }): (MathNode, Float) -> MathMetrics {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, style, density, localize) {
        { node, size ->
            val p = Engine(measurer, style, MathColors(Color.Black, Color.Black, Color.Black), density, localize, ArrayList(), italicX = false).layout(node, size)
            MathMetrics(p.width, p.ascent, p.descent)
        }
    }
}

/** A formula drawn at [size] with its baseline [baseline] below the top: a formula placed among words. */
@Composable
fun MathInline(
    node: MathNode,
    style: TextStyle,
    colors: MathColors,
    size: TextUnit,
    baseline: Float,
    modifier: Modifier = Modifier,
    localize: (String) -> String = { it },
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val laid = remember(node, style, size, colors, density, localize) {
        Engine(measurer, style, colors, density, localize, ArrayList(), italicX = false).layout(node, with(density) { size.toPx() })
    }
    Canvas(modifier) { laid.draw(this, Offset(0f, baseline), 1f) }
}

/** Told whenever a formula has to shrink a lot, or doesn't fit at all; for the on-device layout test. */
internal var mathOverflow: ((String) -> Unit)? = null

/**
 * A formula in as many lines as it needs, breaking at relations and sums, including inside long
 * brackets. Continuations align with the relation sign. An indivisible piece scales to its space.
 */
@Composable
fun MathBlock(
    node: MathNode.Row,
    style: TextStyle,
    colors: MathColors,
    size: TextUnit,
    minSize: TextUnit,
    modifier: Modifier = Modifier,
    localize: (String) -> String = { it },
    description: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.semantics { contentDescription = description ?: MathLayout.spoken(node) }) {
        val maxWidth = constraints.maxWidth.takeIf { it != Constraints.Infinity }?.toFloat() ?: Float.MAX_VALUE
        val laid = remember(node, style, size, minSize, maxWidth, colors, density, localize) {
            val rows = (node.items.singleOrNull() as? MathNode.Lines)?.lines ?: listOf(node)
            val small = with(density) { minSize.toPx() }
            val big = with(density) { size.toPx() }
            // a little smaller on one line reads better than "y(t)" alone above the rest
            var px = big
            val singleMin = max(small, big * 0.75f)
            while (true) {
                val engine = Engine(measurer, style, colors, density, localize, ArrayList(), italicX = false)
                val whole = rows.map { engine.layout(it, px) }
                val unbroken = engine.lines(whole, px)
                if (unbroken.width <= maxWidth) return@remember unbroken
                if (px <= singleMin) break
                px = max(singleMin, px * 0.92f)
            }
            var result: Piece
            while (true) {
                val engine = Engine(measurer, style, colors, density, localize, ArrayList(), italicX = false)
                val flow = rows.flatMap { formulaLines(it, maxWidth, px * 0.8f) { r -> engine.layout(r, px).width } }
                val lines = flow.map { engine.layout(it.row, px) }
                val widest = lines.indices.maxOfOrNull { lines[it].width + flow[it].indent } ?: 0f
                result = engine.lines(lines.mapIndexed { i, p -> p.fit(maxWidth - flow[i].indent) }, px, flow.map { it.indent })
                if (widest <= maxWidth || px <= small) {
                    if (widest > maxWidth) mathOverflow?.invoke("squeezed ${(widest / maxWidth * 100).toInt()}%: ${MathLayout.inline(node).trim()}")
                    break
                }
                px = max(small, px * 0.9f)
            }
            if (px < big * 0.75f) mathOverflow?.invoke("shrunk to ${(px / big * 100).toInt()}%: ${MathLayout.inline(node).trim()}")
            result
        }
        with(density) {
            Canvas(
                Modifier.size(laid.width.toDp(), (laid.ascent + laid.descent).toDp()),
            ) { laid.draw(this, Offset(0f, laid.ascent), 1f) }
        }
    }
}

private fun Modifier.touched(touch: MathTouch?, hits: List<Hit>): Modifier {
    if (touch == null) return this
    // the place between characters nearest the touch, weighing height less than width
    fun caret(p: Offset): Int? = hits.flatMap { h ->
        if (h.number) h.edges.mapIndexed { k, x -> x to h.src + k } else listOf(h.left to h.src, h.right to h.src + h.srcLen)
    }.map { (x, i) -> i to kotlin.math.abs(x - p.x) }.minByOrNull { it.second }?.first
    fun number(p: Offset): Hit? = hits.filter { it.number && p.y in it.top - 40f..it.bottom + 40f }
        .minByOrNull { h -> if (p.x in h.left..h.right) 0f else minOf(kotlin.math.abs(p.x - h.left), kotlin.math.abs(p.x - h.right)) }
        ?.takeIf { h -> p.x in h.left - 60f..h.right + 60f }
    var m = pointerInput(touch) {
        detectTapGestures(
            onTap = { p -> touch.onCaret?.let { f -> caret(p)?.let(f) } ?: touch.onTap?.invoke() },
            onLongPress = touch.onLongPressNumber?.let { f -> { p: Offset -> number(p)?.let { f(it.src, it.src + it.srcLen) } ?: touch.onTap?.invoke() } },
        )
    }
    touch.onCaret?.let { f ->
        m = m.pointerInput(touch) { detectHorizontalDragGestures { change, _ -> caret(change.position)?.let(f) } }
    }
    return m
}

private fun hasCursor(n: MathNode): Boolean = when (n) {
    MathNode.Cursor -> true
    is MathNode.Row -> n.items.any { hasCursor(it) }
    is MathNode.Frac -> hasCursor(n.num) || hasCursor(n.den)
    is MathNode.Root -> hasCursor(n.radicand) || (n.index?.let { hasCursor(it) } ?: false)
    is MathNode.Sup -> hasCursor(n.exp)
    else -> false
}

private inline fun DrawScope.clipRect(block: DrawScope.() -> Unit) =
    drawContext.canvas.let { c ->
        c.save()
        c.clipRect(0f, 0f, size.width, size.height)
        block()
        c.restore()
    }

/** A laid-out piece: its size around the baseline, and how to draw it with the baseline at y. */
private class Piece(val width: Float, val ascent: Float, val descent: Float, val painter: DrawScope.(origin: Offset, cursorAlpha: Float) -> Unit) {
    fun draw(scope: DrawScope, origin: Offset, cursorAlpha: Float) = painter.invoke(scope, origin, cursorAlpha)

    fun fit(room: Float): Piece {
        if (width <= room || width == 0f) return this
        val scale = room / width
        return Piece(room, ascent * scale, descent * scale) { origin, alpha ->
            withTransform({ translate(origin.x, origin.y); scale(scale, scale, pivot = Offset.Zero) }) {
                painter.invoke(this, Offset.Zero, alpha)
            }
        }
    }
}

private class Engine(
    val measurer: TextMeasurer,
    val style: TextStyle,
    val colors: MathColors,
    val density: Density,
    val localize: (String) -> String,
    val hits: MutableList<Hit>,
    /** The calculator's x is italic; a formula's letters all stand upright alike. */
    val italicX: Boolean = true,
) {
    fun layout(node: MathNode, size: Float): Piece = when (node) {
        is MathNode.Row -> row(node.items.map { layout(it, size) })
        is MathNode.Text -> text(node, size)
        is MathNode.Frac -> frac(node, size)
        is MathNode.Root -> root(node, size)
        is MathNode.Sup -> sup(node, size)
        is MathNode.Scripts -> scripts(node.sub?.let { layout(it, script(size)) }, node.sup?.let { layout(it, script(size)) }, size, node.pre)
        is MathNode.Accent -> accent(node, size)
        is MathNode.BigOp -> bigOp(node, size)
        is MathNode.Fence -> fence(node, size)
        is MathNode.Stack -> stack(node, size)
        is MathNode.Lines -> if (node.flush) lines(node.lines.map { layout(it, size) }, size, node.lines.map { 0f }) else lines(node.lines.map { layout(it, size) }, size)
        MathNode.Slot -> slot(size)
        MathNode.Cursor -> cursor(size)
    }

    private fun script(size: Float) = max(size * 0.62f, 8f)

    /** An index lowered and an exponent raised, both at the same place; right-aligned before a nuclide's symbol. */
    private fun scripts(sub: Piece?, sup: Piece?, size: Float, pre: Boolean, raise: Float = size * 0.42f, lower: Float = size * 0.22f): Piece {
        val w = max(sub?.width ?: 0f, sup?.width ?: 0f) + size * 0.06f
        val ascent = max(sup?.let { raise + it.ascent } ?: 0f, sub?.let { it.ascent - lower } ?: 0f)
        val descent = max(sub?.let { lower + it.descent } ?: 0f, sup?.let { it.descent - raise } ?: 0f)
        fun x(o: Offset, p: Piece) = o.x + if (pre) w - size * 0.04f - p.width else size * 0.02f
        return Piece(w, ascent, descent) { o, a ->
            sup?.let { it.draw(this, Offset(x(o, it), o.y - raise), a) }
            sub?.let { it.draw(this, Offset(x(o, it), o.y + lower), a) }
        }
    }

    private fun accent(n: MathNode.Accent, size: Float): Piece {
        val base = layout(n.base, size)
        val stroke = max(1.5f, size * 0.05f)
        val lift = size * 0.1f
        val room = if (n.mark == MathNode.Accent.Mark.Arrow) size * 0.24f else size * 0.16f
        val w = max(base.width, size * 0.45f)
        // over letters the mark sits on their tops, not on the font's line height; over a fraction, above it
        val top = if (base.ascent > size * 1.05f) base.ascent else size * 0.74f
        return Piece(w, max(base.ascent, top + lift + room), base.descent) { o, a ->
            val x0 = o.x + (w - base.width) / 2
            base.draw(this, Offset(x0, o.y), a)
            val y = o.y - top - lift - room / 2
            val left = o.x + size * 0.06f
            val right = o.x + w - size * 0.04f
            when (n.mark) {
                MathNode.Accent.Mark.Arrow -> {
                    drawLine(colors.text, Offset(left, y), Offset(right, y), stroke, cap = StrokeCap.Round)
                    val head = size * 0.12f
                    drawLine(colors.text, Offset(right - head, y - head * 0.75f), Offset(right, y), stroke, cap = StrokeCap.Round)
                    drawLine(colors.text, Offset(right - head, y + head * 0.75f), Offset(right, y), stroke, cap = StrokeCap.Round)
                }
                MathNode.Accent.Mark.Bar -> drawLine(colors.text, Offset(left, y), Offset(right, y), stroke, cap = StrokeCap.Round)
                MathNode.Accent.Mark.Hat -> {
                    val mid = o.x + w / 2
                    val half = minOf(w / 2, size * 0.2f)
                    drawLine(colors.text, Offset(mid - half, y + size * 0.05f), Offset(mid, y - size * 0.07f), stroke, cap = StrokeCap.Round)
                    drawLine(colors.text, Offset(mid, y - size * 0.07f), Offset(mid + half, y + size * 0.05f), stroke, cap = StrokeCap.Round)
                }
                MathNode.Accent.Mark.Tilde -> {
                    val mid = o.x + w / 2
                    val half = minOf(w / 2, size * 0.22f)
                    drawLine(colors.text, Offset(mid - half, y + size * 0.03f), Offset(mid - half / 3, y - size * 0.05f), stroke, cap = StrokeCap.Round)
                    drawLine(colors.text, Offset(mid - half / 3, y - size * 0.05f), Offset(mid + half / 3, y + size * 0.05f), stroke, cap = StrokeCap.Round)
                    drawLine(colors.text, Offset(mid + half / 3, y + size * 0.05f), Offset(mid + half, y - size * 0.03f), stroke, cap = StrokeCap.Round)
                }
                MathNode.Accent.Mark.Dot, MathNode.Accent.Mark.DoubleDot -> {
                    val r = max(1.5f, size * 0.055f)
                    val mid = o.x + w / 2
                    if (n.mark == MathNode.Accent.Mark.Dot) drawCircle(colors.text, r, Offset(mid, y))
                    else { drawCircle(colors.text, r, Offset(mid - r * 2f, y)); drawCircle(colors.text, r, Offset(mid + r * 2f, y)) }
                }
            }
        }
    }

    /** ∫ grown, with its limits beside it as an index and exponent; ∑ and lim with theirs under and over. */
    private fun bigOp(n: MathNode.BigOp, size: Float): Piece {
        val word = n.symbol.length > 1
        val sym = text(MathNode.Text(n.symbol, if (word) MathNode.Role.Word else MathNode.Role.Number), if (word) size else size * 1.35f)
        val under = n.under?.let { layout(it, script(size)) }
        val over = n.over?.let { layout(it, script(size)) }
        if (n.symbol == "∫") {
            val lim = scripts(under, over, size, pre = false, raise = sym.ascent * 0.7f, lower = sym.descent * 0.6f + size * 0.12f)
            return row(listOf(sym, lim, Piece(size * 0.08f, 0f, 0f) { _, _ -> }))
        }
        val gap = size * 0.06f
        val w = maxOf(sym.width, under?.width ?: 0f, over?.width ?: 0f) + size * 0.1f
        val ascent = sym.ascent + (over?.let { gap + it.ascent + it.descent } ?: 0f)
        val descent = sym.descent + (under?.let { gap + it.ascent + it.descent } ?: 0f)
        return Piece(w, ascent, descent) { o, a ->
            sym.draw(this, Offset(o.x + (w - sym.width) / 2, o.y), a)
            over?.draw(this, Offset(o.x + (w - over.width) / 2, o.y - sym.ascent - gap - over.descent), a)
            under?.draw(this, Offset(o.x + (w - under.width) / 2, o.y + sym.descent + gap + under.ascent), a)
        }
    }

    /** Brackets drawn as tall as what they hold; as text while that is no taller than a line. */
    private fun fence(n: MathNode.Fence, size: Float): Piece {
        val body = layout(n.body, size)
        val tall = body.ascent + body.descent > size * 1.3f
        if (!tall) {
            val parts = listOfNotNull(
                n.open.takeIf { it != "." }?.let { text(MathNode.Text(it), size) },
                body,
                n.close.takeIf { it != "." }?.let { text(MathNode.Text(it), size) },
            )
            return row(parts)
        }
        val stroke = max(1.5f, size * 0.05f)
        val pad = size * 0.06f
        val ascent = body.ascent + pad
        val descent = body.descent + pad
        fun side(s: String) = if (s == ".") 0f else size * 0.36f
        val lw = side(n.open)
        val rw = side(n.close)
        return Piece(lw + body.width + rw, ascent, descent) { o, a ->
            val top = o.y - ascent
            val bottom = o.y + descent
            bracket(n.open, o.x, lw, top, bottom, stroke, left = true)
            body.draw(this, Offset(o.x + lw, o.y), a)
            bracket(n.close, o.x + lw + body.width, rw, top, bottom, stroke, left = false)
        }
    }

    private fun DrawScope.bracket(s: String, x: Float, w: Float, top: Float, bottom: Float, stroke: Float, left: Boolean) {
        if (s == ".") return
        val inner = if (left) x + w * 0.78f else x + w * 0.22f
        val outer = if (left) x + w * 0.3f else x + w * 0.7f
        val mid = (top + bottom) / 2
        val path = Path()
        when (s) {
            "(", ")" -> { path.moveTo(inner, top); path.quadraticTo(outer - (inner - outer) * 0.35f, mid, inner, bottom) }
            "[", "]" -> { path.moveTo(inner, top); path.lineTo(outer, top); path.lineTo(outer, bottom); path.lineTo(inner, bottom) }
            "{", "}" -> {
                val tip = if (left) x + w * 0.12f else x + w * 0.88f
                val spine = (inner + outer) / 2
                path.moveTo(inner, top)
                path.quadraticTo(spine, top, spine, top + (mid - top) * 0.3f)
                path.lineTo(spine, mid - (mid - top) * 0.2f)
                path.quadraticTo(spine, mid, tip, mid)
                path.quadraticTo(spine, mid, spine, mid + (bottom - mid) * 0.2f)
                path.lineTo(spine, bottom - (bottom - mid) * 0.3f)
                path.quadraticTo(spine, bottom, inner, bottom)
            }
            else -> { path.moveTo((inner + outer) / 2, top); path.lineTo((inner + outer) / 2, bottom) } // | and ‖
        }
        drawPath(path, colors.text, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (s == "‖") {
            val dx = w * 0.18f
            drawLine(colors.text, Offset((inner + outer) / 2 + dx, top), Offset((inner + outer) / 2 + dx, bottom), stroke, cap = StrokeCap.Round)
        }
    }

    private fun stack(n: MathNode.Stack, size: Float): Piece {
        val inner = max(size * 0.8f, 9f)
        val top = layout(n.top, inner)
        val bottom = layout(n.bottom, inner)
        val gap = size * 0.12f
        val w = max(top.width, bottom.width) + size * 0.1f
        val axis = axis(size)
        val ascent = axis + gap / 2 + top.ascent + top.descent
        val descent = -axis + gap / 2 + bottom.ascent + bottom.descent
        return Piece(w, ascent, descent) { o, a ->
            top.draw(this, Offset(o.x + (w - top.width) / 2, o.y - axis - gap / 2 - top.descent), a)
            bottom.draw(this, Offset(o.x + (w - bottom.width) / 2, o.y - axis + gap / 2 + bottom.ascent), a)
        }
    }

    /** Lines one under the other, the ones that go on a little in. */
    fun lines(rows: List<Piece>, size: Float, indents: List<Float> = rows.indices.map { if (it > 0) size * 0.8f else 0f }): Piece {
        if (rows.isEmpty()) return Piece(0f, 0f, 0f) { _, _ -> }
        val gap = size * 0.35f
        val first = rows.first()
        var descent = first.descent
        for (r in rows.drop(1)) descent += gap + r.ascent + r.descent
        val w = rows.mapIndexed { i, r -> r.width + indents[i] }.max()
        return Piece(w, first.ascent, descent) { o, a ->
            var y = o.y
            rows.forEachIndexed { i, r ->
                if (i > 0) y += rows[i - 1].descent + gap + r.ascent
                r.draw(this, Offset(o.x + indents[i], y), a)
            }
        }
    }

    private fun sp(px: Float) = with(density) { px.toSp() }

    private fun measure(s: String, size: Float, color: Color, italic: Boolean = false): TextLayoutResult =
        measurer.measure(
            localize(s),
            style.copy(fontSize = sp(size), color = color, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, letterSpacing = 0.sp),
            softWrap = false,
            maxLines = 1,
        )

    private fun text(t: MathNode.Text, size: Float): Piece {
        val color = when (t.role) {
            MathNode.Role.Operator, MathNode.Role.Muted -> colors.muted
            else -> colors.text
        }
        val r = measure(t.text, size, color, italic = italicX && t.text == "x")
        val pad = when (t.role) {
            MathNode.Role.Operator -> size * 0.18f
            MathNode.Role.Word -> size * 0.04f
            MathNode.Role.Marked -> size * 0.28f
            else -> 0f
        }
        val baseline = r.firstBaseline
        val number = t.srcLen == t.text.length && t.text.all { it.isDigit() || it == '.' }
        return Piece(r.size.width + 2 * pad, baseline, r.size.height - baseline) { o, _ ->
            val x = o.x + pad
            when (t.role) {
                // the number being changed: framed
                MathNode.Role.Marked -> {
                    val box = androidx.compose.ui.geometry.Size(r.size.width + pad * 1.4f, r.size.height * 0.92f)
                    val corner = androidx.compose.ui.geometry.CornerRadius(size * 0.3f)
                    val topLeft = Offset(o.x + pad * 0.3f, o.y - baseline + r.size.height * 0.04f)
                    drawRoundRect(colors.accent.copy(alpha = 0.14f), topLeft, box, corner)
                    drawRoundRect(colors.accent, topLeft, box, corner, style = Stroke(max(1.5f, size * 0.08f)))
                }
                // a result carried down from the tape: dotted underline
                MathNode.Role.Linked -> {
                    val y = o.y + size * 0.16f
                    val dot = max(1.5f, size * 0.07f)
                    drawLine(colors.accent, Offset(x, y), Offset(x + r.size.width, y), dot, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, dot * 2.2f)))
                }
                else -> {}
            }
            drawText(r, topLeft = Offset(x, o.y - baseline))
            if (t.src >= 0) hits += Hit(
                t.src, t.srcLen, number, x, x + r.size.width, o.y - baseline, o.y - baseline + r.size.height,
                if (number) FloatArray(t.text.length + 1) { k -> x + r.getHorizontalPosition(k, true) } else FloatArray(0),
            )
        }
    }

    private fun row(items: List<Piece>): Piece {
        if (items.isEmpty()) return Piece(0f, 0f, 0f) { _, _ -> }
        val ascent = items.maxOf { it.ascent }
        val descent = items.maxOf { it.descent }
        return Piece(items.sumOf { it.width.toDouble() }.toFloat(), ascent, descent) { o, a ->
            var x = o.x
            for (b in items) {
                b.draw(this, Offset(x, o.y), a)
                x += b.width
            }
        }
    }

    /** Height of the fraction bar above the baseline: the middle of the digits. */
    private fun axis(size: Float) = size * 0.33f

    private fun frac(f: MathNode.Frac, size: Float): Piece {
        val inner = max(size * 0.72f, 9f)
        val num = layout(f.num, inner)
        val den = layout(f.den, inner)
        val whole = f.whole?.let { layout(it, size) }
        val gap = size * 0.08f
        val bar = max(1.5f, size * 0.045f)
        val pad = size * 0.08f
        val w = max(num.width, den.width) + 2 * pad
        val axis = axis(size)
        val ascent = axis + bar / 2 + gap + num.ascent + num.descent
        val descent = -axis + bar / 2 + gap + den.ascent + den.descent
        val lead = (whole?.width ?: 0f) + if (whole != null) size * 0.04f else 0f
        return Piece(lead + w + size * 0.06f, max(ascent, whole?.ascent ?: 0f), max(descent, whole?.descent ?: 0f)) { o, a ->
            whole?.draw(this, o, a)
            val x = o.x + lead
            val y = o.y - axis
            drawLine(colors.text, Offset(x + pad * 0.5f, y), Offset(x + w - pad * 0.5f, y), strokeWidth = bar, cap = StrokeCap.Round)
            num.draw(this, Offset(x + (w - num.width) / 2, y - bar / 2 - gap - num.descent), a)
            den.draw(this, Offset(x + (w - den.width) / 2, y + bar / 2 + gap + den.ascent), a)
        }
    }

    private fun root(r: MathNode.Root, size: Float): Piece {
        val rad = layout(r.radicand, size)
        val index = r.index?.let { layout(it, max(size * 0.5f, 8f)) }
        val stroke = max(1.5f, size * 0.05f)
        val top = rad.ascent + size * 0.1f
        val bottom = rad.descent
        val sign = size * 0.5f
        val lead = index?.let { max(0f, it.width - sign * 0.35f) } ?: 0f
        val w = lead + sign + rad.width + size * 0.1f
        return Piece(w, top + stroke, max(bottom, size * 0.06f)) { o, a ->
            val x0 = o.x + lead
            val yTop = o.y - top
            val yBottom = o.y + bottom
            val yMid = o.y - axis(size) + size * 0.05f
            val path = Path().apply {
                moveTo(x0 + sign * 0.02f, yMid + size * 0.04f)
                lineTo(x0 + sign * 0.22f, yMid - size * 0.04f)
                lineTo(x0 + sign * 0.52f, yBottom)
                lineTo(x0 + sign * 0.92f, yTop)
                lineTo(x0 + sign + rad.width + size * 0.06f, yTop)
            }
            drawPath(path, colors.text, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            index?.draw(this, Offset(o.x, yMid - size * 0.12f), a)
            rad.draw(this, Offset(x0 + sign, o.y), a)
        }
    }

    private fun sup(s: MathNode.Sup, size: Float): Piece {
        val exp = layout(s.exp, max(size * 0.6f, 8f))
        val raise = size * 0.42f
        return Piece(exp.width + size * 0.04f, raise + exp.ascent, max(0f, exp.descent - raise)) { o, a ->
            exp.draw(this, Offset(o.x + size * 0.02f, o.y - raise), a)
        }
    }

    private fun slot(size: Float): Piece {
        val w = size * 0.5f
        val h = size * 0.68f
        return Piece(w + size * 0.12f, h, size * 0.04f) { o, _ ->
            drawRoundRect(
                colors.accent,
                topLeft = Offset(o.x + size * 0.06f, o.y - h),
                size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size * 0.08f),
                style = Stroke(width = max(1.5f, size * 0.04f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(size * 0.08f, size * 0.06f))),
            )
        }
    }

    private fun cursor(size: Float): Piece {
        val w = max(2f, size * 0.07f)
        return Piece(w + size * 0.06f, size * 0.78f, size * 0.12f) { o, a ->
            drawRect(colors.accent.copy(alpha = colors.accent.alpha * a), topLeft = Offset(o.x + size * 0.04f, o.y - size * 0.78f), size = androidx.compose.ui.geometry.Size(w, size * 0.9f))
        }
    }
}
