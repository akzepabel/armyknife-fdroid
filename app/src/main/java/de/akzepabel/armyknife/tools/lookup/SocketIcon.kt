package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp

/** One opening of a socket on a 24 × 24 face: a round hole, a slot (turned by [angle]), or an earth pin standing out. */
private sealed interface Opening
private data class Hole(val x: Float, val y: Float, val r: Float) : Opening
private data class Slot(val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float = 0f) : Opening
private data class Pin(val x: Float, val y: Float, val r: Float) : Opening

/** The sockets' faces, simplified: where their holes, slots and earth contacts are. */
private val Faces: Map<Char, List<Opening>> = mapOf(
    'A' to listOf(Slot(9f, 12f, 1.7f, 6f), Slot(15f, 12f, 1.7f, 6f)),
    'B' to listOf(Slot(9f, 10f, 1.7f, 5f), Slot(15f, 10f, 1.7f, 5f), Hole(12f, 16.5f, 1.5f)),
    'C' to listOf(Hole(8.5f, 12f, 1.7f), Hole(15.5f, 12f, 1.7f)),
    'D' to listOf(Hole(8.5f, 9.5f, 1.4f), Hole(15.5f, 9.5f, 1.4f), Hole(12f, 16.5f, 2.1f)),
    'E' to listOf(Hole(8.5f, 13f, 1.7f), Hole(15.5f, 13f, 1.7f), Pin(12f, 7.5f, 1.4f)),
    'F' to listOf(Hole(8.5f, 12f, 1.7f), Hole(15.5f, 12f, 1.7f), Slot(12f, 4.6f, 4.5f, 1.3f), Slot(12f, 19.4f, 4.5f, 1.3f)),
    'G' to listOf(Slot(12f, 8f, 1.8f, 5f), Slot(7.5f, 15.5f, 4.5f, 1.8f), Slot(16.5f, 15.5f, 4.5f, 1.8f)),
    'H' to listOf(Slot(8.5f, 10f, 1.5f, 5f, -25f), Slot(15.5f, 10f, 1.5f, 5f, 25f), Slot(12f, 17f, 1.5f, 4.5f)),
    'I' to listOf(Slot(8.5f, 10.5f, 1.5f, 5f, 30f), Slot(15.5f, 10.5f, 1.5f, 5f, -30f), Slot(12f, 17f, 1.5f, 4.5f)),
    'J' to listOf(Hole(7.5f, 10.5f, 1.4f), Hole(16.5f, 10.5f, 1.4f), Hole(12f, 15f, 1.4f)),
    'K' to listOf(Hole(8.5f, 10f, 1.7f), Hole(15.5f, 10f, 1.7f), Slot(12f, 16.5f, 3.8f, 2.6f)),
    'L' to listOf(Hole(7f, 12f, 1.4f), Hole(12f, 12f, 1.4f), Hole(17f, 12f, 1.4f)),
    'M' to listOf(Hole(8f, 9.5f, 1.7f), Hole(16f, 9.5f, 1.7f), Hole(12f, 17f, 2.5f)),
    'N' to listOf(Hole(8f, 13f, 1.5f), Hole(16f, 13f, 1.5f), Hole(12f, 8.5f, 1.5f)),
    'O' to listOf(Hole(8f, 9.5f, 1.5f), Hole(16f, 9.5f, 1.5f), Hole(12f, 15.5f, 1.5f)),
)

/** Socket [type]'s face, [size] square: a rounded plate in [face], its openings in [ink]. */
@Composable
fun SocketIcon(type: Char, size: Dp, face: Color, ink: Color) {
    val openings = Faces[type].orEmpty()
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        drawRoundRect(face, Offset(1f * k, 1f * k), Size(22f * k, 22f * k), CornerRadius(6f * k))
        openings.forEach { draw(it, k, ink) }
    }
}

private fun DrawScope.draw(o: Opening, k: Float, ink: Color) {
    when (o) {
        is Hole -> drawCircle(ink, o.r * k, Offset(o.x * k, o.y * k))
        is Pin -> drawCircle(ink.copy(alpha = 0.45f), o.r * k, Offset(o.x * k, o.y * k))
        is Slot -> rotate(o.angle, Offset(o.x * k, o.y * k)) {
            drawRoundRect(ink, Offset((o.x - o.w / 2) * k, (o.y - o.h / 2) * k), Size(o.w * k, o.h * k), CornerRadius(minOf(o.w, o.h) / 2 * k))
        }
    }
}
