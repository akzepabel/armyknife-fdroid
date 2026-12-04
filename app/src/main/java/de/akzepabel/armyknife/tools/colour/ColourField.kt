package de.akzepabel.armyknife.tools.colour

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val RingEdge = Color.Black.copy(alpha = .45f)

/** A white ring with a thin dark edge, so it shows on a white wall as well as on black. */
@Composable
private fun Ring(fill: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).border(1.dp, RingEdge, CircleShape).padding(1.dp).background(fill, CircleShape).border(3.dp, Color.White, CircleShape))
}

/** Where the camera or a photo is read. */
@Composable
fun AimRing(modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp).border(1.dp, RingEdge, CircleShape).padding(1.dp).border(3.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(6.dp).background(RingEdge, CircleShape).padding(1.dp).background(Color.White, CircleShape))
    }
}

@Composable
fun ColourField(rgb: Rgb, onChange: (Rgb) -> Unit, modifier: Modifier = Modifier) {
    // Held here rather than read back from rgb: grey has no hue and black no saturation, and whole
    // numbers would make the marks jump, so a drag through them mustn't lose what was dragged.
    var hsv by remember { mutableStateOf(rgb.hsv()) }
    LaunchedEffect(rgb) {
        if (Rgb.fromHsv(hsv) != rgb) hsv = rgb.hsv().let { if (it.s == 0.0) it.copy(h = hsv.h) else it }
    }
    val change by rememberUpdatedState(onChange)
    fun set(next: Hsv) { hsv = next; change(Rgb.fromHsv(next)) }
    val hue = Rgb.fromHsv(Hsv(hsv.h, 1.0, 1.0)).let { Color(it.r, it.g, it.b) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var fieldWidth by remember { mutableIntStateOf(1) }
        var fieldHeight by remember { mutableIntStateOf(1) }
        fun pickField(x: Float, y: Float) = set(hsv.copy(s = (x / size(fieldWidth)).coerceIn(0f, 1f).toDouble(), v = (1 - y / size(fieldHeight)).coerceIn(0f, 1f).toDouble()))
        Box(
            Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(Color.White, hue)))
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                .onSizeChanged { fieldWidth = it.width; fieldHeight = it.height }
                .pointerInput(Unit) { detectTapGestures { pickField(it.x, it.y) } }
                .pointerInput(Unit) { detectDragGestures { change, _ -> pickField(change.position.x, change.position.y); change.consume() } },
        ) {
            Ring(Color(rgb.r, rgb.g, rgb.b), Modifier.offset { IntOffset((hsv.s * fieldWidth).roundToInt() - 14.dp.roundToPx(), ((1 - hsv.v) * fieldHeight).roundToInt() - 14.dp.roundToPx()) })
        }

        var hueWidth by remember { mutableIntStateOf(1) }
        // The ring stays whole at both ends, so it travels between them less its own width.
        val inset = with(LocalDensity.current) { 14.dp.toPx() }
        fun pickHue(x: Float) = set(hsv.copy(h = ((x - inset) / size(hueWidth - 2 * inset.roundToInt())).coerceIn(0f, 1f) * 359.9))
        Box(
            Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                .onSizeChanged { hueWidth = it.width }
                .pointerInput(Unit) { detectTapGestures { pickHue(it.x) } }
                .pointerInput(Unit) { detectDragGestures { change, _ -> pickHue(change.position.x); change.consume() } },
        ) {
            Ring(hue, Modifier.offset { IntOffset((hsv.h / 360 * (hueWidth - 2 * inset)).roundToInt(), 2.dp.roundToPx()) })
        }
    }
}

private fun size(px: Int) = px.coerceAtLeast(1).toFloat()
