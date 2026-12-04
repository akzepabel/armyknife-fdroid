package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class SignalFlag(val key: String, val word: String, val english: String, val german: String) {
    fun meaning(germanUi: Boolean) = if (germanUi) german else english
}

/** Every name and meaning comes from the generated offline TSV. */
internal object SignalFlags {
    const val KEYS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    val extras = listOf("AP", "S1", "S2", "S3")

    fun parse(tsv: String): List<SignalFlag> {
        val lines = tsv.lineSequence().filter(String::isNotBlank).toList()
        require(lines.first() == "key\tword\ten\tde")
        val flags = lines.drop(1).map { line ->
            val cells = line.split('\t', limit = 4)
            require(cells.size == 4)
            SignalFlag(cells[0], cells[1], cells[2], cells[3])
        }
        require(flags.map { it.key } == KEYS.map(Char::toString) + extras)
        return flags
    }

    fun load(context: Context): List<SignalFlag> = context.assets.open("lookup/flags.tsv").bufferedReader().use { parse(it.readText()) }

    /** Unsupported punctuation stays out of the visual signal. Spaces separate words. */
    fun encode(text: String): List<String> = text.uppercase(Locale.ROOT).mapNotNull { c ->
        when {
            c in KEYS -> c.toString()
            c.isWhitespace() -> " "
            else -> null
        }
    }
}

/** One nautical colour palette, shared by the Compose drawings. */
internal object SignalColours {
    val red = Color(0xFFD21D2B)
    val blue = Color(0xFF164C9C)
    val yellow = Color(0xFFF8D428)
    val black = Color(0xFF151A23)
    val white = Color(0xFFF8F8F3)
}

/** Geometry follows the ICS flag blazons; all coordinates below are fractions of the flag. */
@Composable
internal fun SignalFlagPicture(key: String, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawSignalFlag(key) }
}

private fun DrawScope.drawSignalFlag(key: String) {
    val r = SignalColours.red; val b = SignalColours.blue; val y = SignalColours.yellow
    val k = SignalColours.black; val w = SignalColours.white
    val pennant = key.firstOrNull()?.isDigit() == true || key == "AP"
    val substitute = key in listOf("S1", "S2", "S3")
    val swallow = key == "A" || key == "B"
    val outline = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, if (pennant) size.height * .25f else if (substitute) size.height / 2f else 0f)
        if (pennant) { lineTo(size.width, size.height * .75f); lineTo(0f, size.height) }
        else if (substitute) lineTo(0f, size.height)
        else {
            if (swallow) lineTo(size.width * .76f, size.height / 2f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
        }
        close()
    }
    clipPath(outline) {
        fun rect(color: Color, x: Float, yy: Float, width: Float, height: Float) =
            drawRect(color, Offset(size.width * x, size.height * yy), Size(size.width * width, size.height * height))
        fun poly(color: Color, vararg points: Float) {
            val p = Path().apply {
                moveTo(size.width * points[0], size.height * points[1])
                for (i in 2 until points.size step 2) lineTo(size.width * points[i], size.height * points[i + 1])
                close()
            }
            drawPath(p, color)
        }
        fun cross(color: Color, thick: Float = .22f) {
            rect(color, .5f - thick / 2f, 0f, thick, 1f)
            rect(color, 0f, .5f - thick / 2f, 1f, thick)
        }
        fun saltire(color: Color, thick: Float = .16f) {
            poly(color, 0f, 0f, thick, 0f, 1f, 1f - thick, 1f, 1f, 1f, 1f, 1f - thick, 1f, 0f, thick)
            poly(color, 1f, 0f, 1f, thick, thick, 1f, 0f, 1f, 0f, 1f - thick, 1f - thick, 0f)
        }
        val base = when (key) {
            "A", "F", "H", "N", "S", "V", "X", "1", "3", "8", "S2", "S3" -> w
            "B", "R", "T", "U", "Y", "4" -> r
            "C", "E", "J", "M", "O", "P", "W", "2" -> b
            "L", "6", "9" -> k
            else -> y
        }
        drawRect(base)
        when (key) {
            "A" -> rect(b, .5f, 0f, .5f, 1f)
            "C" -> { rect(w, 0f, .2f, 1f, .6f); rect(r, 0f, .4f, 1f, .2f) }
            "D" -> rect(b, 0f, .25f, 1f, .5f)
            "E" -> rect(r, 0f, .5f, 1f, .5f)
            "F" -> poly(r, .5f, 0f, 1f, .5f, .5f, 1f, 0f, .5f)
            "G" -> repeat(6) { if (it % 2 == 1) rect(b, it / 6f, 0f, 1f / 6, 1f) }
            "H" -> rect(r, .5f, 0f, .5f, 1f)
            "I" -> drawCircle(k, size.minDimension * .23f)
            "J" -> rect(w, 0f, .34f, 1f, .32f)
            "K" -> rect(b, .5f, 0f, .5f, 1f)
            "L" -> { rect(y, 0f, 0f, .5f, .5f); rect(y, .5f, .5f, .5f, .5f) }
            "M" -> saltire(w)
            "N" -> repeat(4) { row -> repeat(4) { col -> if ((row + col) % 2 == 0) rect(b, col / 4f, row / 4f, .25f, .25f) } }
            "O" -> { drawRect(y); poly(r, 0f, 0f, 1f, 0f, 1f, 1f) }
            "P" -> rect(w, .25f, .25f, .5f, .5f)
            "R" -> cross(y)
            "S" -> rect(b, .25f, .25f, .5f, .5f)
            "T" -> { rect(w, 1f / 3, 0f, 1f / 3, 1f); rect(b, 2f / 3, 0f, 1f / 3, 1f) }
            "U" -> { rect(w, .5f, 0f, .5f, .5f); rect(w, 0f, .5f, .5f, .5f) }
            "V" -> saltire(r)
            "W" -> { rect(w, .25f, .25f, .5f, .5f); rect(r, .39f, .39f, .22f, .22f) }
            "X" -> cross(b)
            "Y" -> repeat(20) { i -> poly(if (i % 2 == 0) y else r, i / 10f, 0f, (i + 1) / 10f, 0f, (i + 1) / 10f - 1f, 1f, i / 10f - 1f, 1f) }
            "Z" -> {
                poly(k, 0f, 0f, .5f, .5f, 0f, 1f)
                poly(r, 0f, 1f, .5f, .5f, 1f, 1f)
                poly(b, 1f, 0f, .5f, .5f, 1f, 1f)
            }
            "0" -> rect(r, .34f, 0f, .33f, 1f)
            "1" -> drawCircle(r, size.minDimension * .22f, Offset(size.width * .25f, size.height * .5f))
            "2" -> drawCircle(w, size.minDimension * .22f, Offset(size.width * .25f, size.height * .5f))
            "3" -> { drawRect(w); rect(r, 0f, 0f, 1f / 3, 1f); rect(b, 2f / 3, 0f, 1f / 3, 1f) }
            "4" -> { rect(w, .2f, 0f, .14f, 1f); rect(w, 0f, .43f, 1f, .14f) }
            "5" -> rect(b, .5f, 0f, .5f, 1f)
            "6" -> rect(w, 0f, .5f, 1f, .5f)
            "7" -> rect(r, 0f, .5f, 1f, .5f)
            "8" -> { rect(r, .2f, 0f, .14f, 1f); rect(r, 0f, .43f, 1f, .14f) }
            "9" -> { rect(w, 0f, 0f, .5f, .5f); rect(r, 0f, .5f, .5f, .5f); rect(y, .5f, .5f, .5f, .5f) }
            "AP" -> repeat(5) { if (it % 2 == 0) rect(r, it / 5f, 0f, .2f, 1f) else rect(w, it / 5f, 0f, .2f, 1f) }
            "S1" -> { drawRect(b); poly(y, .12f, .12f, .82f, .5f, .12f, .88f) }
            "S2" -> rect(b, 0f, 0f, .5f, 1f)
            "S3" -> rect(k, 0f, .38f, 1f, .24f)
        }
    }
    drawPath(outline, k.copy(alpha = .5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
}

/** Eight directions in the viewer's frame: N, NE, E, SE, S, SW, W, NW. */
internal object Semaphore {
    // Generated from Michi83's Commons chart; cross-checked with the 2020 Scouts chart.
    val positions = semaphorePositions
    const val NUMERALS = '#'
    const val REST = ' '
    const val CANCEL = '×'
    /** Both arms raised and lowered together, between the upper and the lower diagonals (Commons "Semaphore Error.svg"; anbg.gov.au). */
    const val ERROR = '!'
    fun position(sign: Char): Pair<Int, Int>? = when (sign) {
        '#' -> 0 to 1
        ' ' -> 4 to 4
        '×' -> 7 to 3
        else -> positions[sign]
    }

    /** The arms' directions to draw; a moving sign has two positions, drawn with arrows between them. */
    fun arms(sign: Char): List<Int>? = if (sign == ERROR) listOf(7, 1, 5, 3) else position(sign)?.toList()

    /** Enter digit mode once per run; J returns to letters after a numeric run. */
    fun encode(text: String): List<Char> {
        val output = mutableListOf<Char>()
        var numbers = false
        for (char in text.uppercase(Locale.ROOT)) {
            when {
                char in '0'..'9' -> {
                    if (!numbers) { output += NUMERALS; numbers = true }
                    output += if (char == '0') 'K' else ('A' + char.digitToInt() - 1)
                }
                char in 'A'..'Z' -> {
                    if (numbers) { output += 'J'; numbers = false }
                    output += char
                }
                char.isWhitespace() -> output += REST
            }
        }
        return output
    }
}

@Composable
internal fun SemaphorePicture(sign: Char, modifier: Modifier = Modifier, ink: Color) {
    val arms = Semaphore.arms(sign) ?: return
    Canvas(modifier) {
        val unit = size.minDimension / 100f
        val shoulder = Offset(size.width / 2f, size.height * .44f)
        val body = Offset(size.width / 2f, size.height * .69f)
        drawCircle(ink, 5f * unit, Offset(size.width / 2f, size.height * .29f))
        drawLine(ink, shoulder, body, 8f * unit)
        drawLine(ink, body, body + Offset(-5f * unit, 18f * unit), 4f * unit)
        drawLine(ink, body, body + Offset(5f * unit, 18f * unit), 4f * unit)
        arms.forEach { direction ->
            val angle = (direction * 45.0 - 90.0) * PI / 180.0
            val vector = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            val hand = shoulder + vector * (27f * unit)
            drawLine(ink, shoulder, hand, 5f * unit)
            val far = shoulder + vector * (47f * unit)
            drawLine(ink, hand, far, 2f * unit)
            val side = Offset(-vector.y, vector.x) * (11f * unit)
            val back = hand + vector * (4f * unit)
            val flag = Path().apply {
                moveTo(back.x, back.y); lineTo(far.x, far.y)
                lineTo(far.x + side.x, far.y + side.y)
                lineTo(back.x + side.x, back.y + side.y); close()
            }
            drawPath(flag, SignalColours.yellow)
            val red = Path().apply {
                moveTo(back.x, back.y); lineTo(far.x, far.y)
                lineTo(far.x + side.x, far.y + side.y); close()
            }
            drawPath(red, SignalColours.red)
        }
        if (sign == Semaphore.ERROR) {
            // up and down, as the Commons figure shows: a dashed double arrow outside each pair of flags
            val dash = PathEffect.dashPathEffect(floatArrayOf(4f * unit, 3f * unit))
            listOf(-1f, 1f).forEach { side ->
                val top = shoulder + Offset(side * 46f * unit, -26f * unit)
                val bottom = shoulder + Offset(side * 46f * unit, 26f * unit)
                val bulge = shoulder + Offset(side * 56f * unit, 0f)
                val arc = Path().apply { moveTo(top.x, top.y); quadraticTo(bulge.x, bulge.y, bottom.x, bottom.y) }
                drawPath(arc, ink, style = Stroke(width = 2f * unit, pathEffect = dash))
                listOf(top to (bulge - top), bottom to (bulge - bottom)).forEach { (tip, toward) ->
                    val d = toward / toward.getDistance()
                    val n = Offset(-d.y, d.x)
                    val head = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(tip.x + (d.x * 6f + n.x * 3.5f) * unit, tip.y + (d.y * 6f + n.y * 3.5f) * unit)
                        lineTo(tip.x + (d.x * 6f - n.x * 3.5f) * unit, tip.y + (d.y * 6f - n.y * 3.5f) * unit)
                        close()
                    }
                    drawPath(head, ink)
                }
            }
        }
    }
}
