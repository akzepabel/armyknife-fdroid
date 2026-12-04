package de.akzepabel.armyknife.tools.ruler

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.stringResource
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.text.localized
import java.util.Locale
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.tools.Immersive
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.tools.LockOrientation
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.abs
import kotlin.math.roundToInt
import de.akzepabel.armyknife.ui.components.Vibration

/**
 * A ruler at true physical scale, starting at the top edge of the screen: centimetres on the
 * left, inches on the right, and two draggable markers measuring the gap between them.
 */
@Composable
fun RulerScreen(onBack: () -> Unit, onCalibrate: () -> Unit) {
    LockOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
    Immersive()
    KeepScreenOn()
    val context = LocalContext.current
    val density = LocalDensity.current
    val rulerLabel = stringResource(R.string.ruler_description)
    // Read each time, so a calibration saved a moment ago applies on return.
    val scale = RulerScale.from(LocalResources.current.displayMetrics, RulerPrefs.scale(context))
    val measurer = rememberTextMeasurer()
    val pink = ToolPalettes.Ruler.accent
    val dark = appColors.isDark
    val paper = if (dark) Color(0xFF1B1C1F) else Color(0xFFFBFAF7)
    val ink = appColors.text
    val inchInk = appColors.muted

    // Marker positions in px from the top edge; default 3 cm and 9 cm.
    var a by rememberSaveable { mutableFloatStateOf(scale.px(30f)) }
    var b by rememberSaveable { mutableFloatStateOf(scale.px(90f)) }
    var lastCm by remember { mutableIntStateOf(-1) }
    // Longer than the screen: Continue carries what was measured; the phone moves on and measures the rest.
    var carriedMm by rememberSaveable { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().background(paper)) {
        val heightPx = with(density) { maxHeight.toPx() }
        val top = minOf(a, b)
        val bottom = maxOf(a, b)
        val mm = scale.mm(bottom - top)

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    var dragging = 0
                    detectDragGestures(
                        onDragStart = { p -> dragging = if (abs(p.y - a) < abs(p.y - b)) 1 else 2 },
                        onDragEnd = { dragging = 0 },
                    ) { change, drag ->
                        change.consume()
                        if (dragging == 1) a = (a + drag.y).coerceIn(0f, heightPx) else b = (b + drag.y).coerceIn(0f, heightPx)
                        val cm = (scale.mm(abs(b - a)) / 10).toInt()
                        if (cm != lastCm) {
                            Vibration.tick()
                            lastCm = cm
                        }
                    }
                }
                .semantics { contentDescription = rulerLabel },
        ) {
            drawRect(pink.copy(alpha = 0.10f), Offset(0f, top), Size(size.width, bottom - top))

            // Millimetre scale, left edge.
            var i = 0
            while (scale.px(i.toFloat()) < size.height) {
                val y = scale.px(i.toFloat())
                val len = when {
                    i % 10 == 0 -> 34.dp.toPx()
                    i % 5 == 0 -> 24.dp.toPx()
                    else -> 14.dp.toPx()
                }
                drawLine(ink, Offset(0f, y), Offset(len, y), 1.5.dp.toPx())
                if (i % 10 == 0 && i > 0) {
                    val t = measurer.measure((i / 10).toString(), AppType.label.copy(fontSize = 13.sp, color = ink))
                    drawText(t, topLeft = Offset(40.dp.toPx(), y - t.size.height / 2f))
                }
                i++
            }
            // Inch scale in eighths, right edge.
            var j = 0
            while (j * scale.pxPerInch / 8 < size.height) {
                val y = j * scale.pxPerInch / 8
                val len = when {
                    j % 8 == 0 -> 34.dp.toPx()
                    j % 4 == 0 -> 24.dp.toPx()
                    j % 2 == 0 -> 18.dp.toPx()
                    else -> 11.dp.toPx()
                }
                drawLine(inchInk, Offset(size.width - len, y), Offset(size.width, y), 1.5.dp.toPx())
                if (j % 8 == 0 && j > 0) {
                    val t = measurer.measure((j / 8).toString(), AppType.label.copy(fontSize = 13.sp, color = inchInk))
                    drawText(t, topLeft = Offset(size.width - 40.dp.toPx() - t.size.width, y - t.size.height / 2f))
                }
                j++
            }

            for (y in listOf(a, b)) {
                drawLine(pink, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                drawCircle(pink, 22.dp.toPx(), Offset(size.width / 2, y))
                drawCircle(Color.White, 22.dp.toPx(), Offset(size.width / 2, y), style = Stroke(3.dp.toPx()))
            }
        }

        // Readout between the markers (kept clear of the knobs).
        val mid = (top + bottom) / 2
        val cardTop = with(density) { (mid - 44.dp.toPx()).roundToInt() }
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, cardTop) }
                .widthIn(min = 190.dp)
                .shadow(10.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(appColors.surface)
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val total = mm + carriedMm
            if (carriedMm > 0f) {
                Text(localized("%.1f + %.1f cm".format(Locale.ROOT, carriedMm / 10, mm / 10)), style = AppType.small, color = appColors.muted)
            }
            Text(localized("%.1f cm".format(Locale.ROOT, total / 10)), style = AppType.numeric.copy(fontSize = 40.sp), color = appColors.text)
            Text(localized("%.2f in".format(Locale.ROOT, total / 25.4f)), style = AppType.button, color = ToolPalettes.Ruler.ink(dark))
        }

        CircleIconButton(
            AppIcons.Back, stringResource(R.string.back), onBack,
            modifier = Modifier.align(Alignment.TopCenter).offset(x = (-64).dp, y = 24.dp),
        )
        if (carriedMm > 0f) {
            Text(
                stringResource(R.string.ruler_continue_hint),
                style = AppType.small,
                color = appColors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp, start = 64.dp, end = 64.dp)
                    .shadow(6.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(appColors.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp, start = 64.dp, end = 64.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(
                stringResource(R.string.ruler_continue),
                onClick = {
                    Vibration.heavy()
                    // The measured length is carried; the top marker goes to the edge, where the old lower line now is.
                    carriedMm += mm
                    a = 0f
                    b = minOf(bottom - top, heightPx * 0.8f)
                },
                container = ToolPalettes.Ruler.accent,
                content = Color.White,
                height = 52.dp,
                modifier = Modifier.weight(1f),
            )
            if (carriedMm > 0f) {
                PillButton(
                    stringResource(R.string.ruler_start_over),
                    onClick = { carriedMm = 0f },
                    container = ToolPalettes.Ruler.tint(dark),
                    content = ToolPalettes.Ruler.ink(dark),
                    height = 52.dp,
                    sidePadding = 14.dp,
                )
            } else {
                CircleIconButton(
                    AppIcons.Card, stringResource(R.string.ruler_calibrate), onCalibrate,
                    size = 52.dp, container = ToolPalettes.Ruler.tint(dark), content = ToolPalettes.Ruler.ink(dark),
                )
            }
        }
    }
}

/** Landscape: match an on-screen bank-card outline to a real card to correct the screen density. */
@Composable
fun RulerCalibrationScreen(onDone: () -> Unit) {
    LockOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    Immersive()
    val context = LocalContext.current
    val metrics = LocalResources.current.displayMetrics
    var scale by rememberSaveable { mutableFloatStateOf(RulerPrefs.scale(context)) }
    val ruler = RulerScale.from(metrics, scale)
    val pink = ToolPalettes.Ruler.accent
    val dark = appColors.isDark
    val outlineLabel = stringResource(R.string.ruler_outline_size)

    Row(
        Modifier.fillMaxSize().background(if (dark) Color(0xFF1B1C1F) else Color(0xFFFBFAF7)).padding(start = 20.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Box(Modifier.weight(1.6f).fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.fillMaxSize()) {
                val w = ruler.px(CARD_WIDTH_MM)
                val h = ruler.px(CARD_HEIGHT_MM)
                val r = ruler.px(CARD_CORNER_MM)
                val topLeft = Offset(0f, (size.height - h) / 2)
                drawRoundRect(pink.copy(alpha = 0.08f), topLeft, Size(w, h), CornerRadius(r))
                drawRoundRect(
                    pink, topLeft, Size(w, h), CornerRadius(r),
                    style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
                // Chip outline, as on a real card, to help orient it.
                drawRoundRect(
                    pink.copy(alpha = 0.5f), topLeft + Offset(ruler.px(8f), ruler.px(16f)), Size(ruler.px(11f), ruler.px(8.5f)),
                    CornerRadius(ruler.px(1.5f)), style = Stroke(2.dp.toPx()),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.ruler_calibrate_title), style = AppType.screenTitle, color = appColors.text)
            Text(
                stringResource(R.string.ruler_calibrate_hint),
                style = AppType.label.copy(fontWeight = FontWeight.SemiBold),
                color = appColors.muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(AppIcons.Minus, stringResource(R.string.ruler_smaller), { scale = normalizeScale(scale - 0.005f) }, container = ToolPalettes.Ruler.tint(dark), content = ToolPalettes.Ruler.ink(dark))
                Text(
                    localized("%.1f %%".format(Locale.ROOT, scale * 100)),
                    style = AppType.numeric.copy(fontSize = 28.sp),
                    color = appColors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                CircleIconButton(AppIcons.Plus, stringResource(R.string.ruler_larger), { scale = normalizeScale(scale + 0.005f) }, container = ToolPalettes.Ruler.tint(dark), content = ToolPalettes.Ruler.ink(dark))
            }
            Slider(
                value = scale,
                onValueChange = { scale = normalizeScale(it) },
                valueRange = MIN_SCALE..MAX_SCALE,
                colors = SliderDefaults.colors(
                    thumbColor = pink,
                    activeTrackColor = pink,
                    inactiveTrackColor = ToolPalettes.Ruler.tint(dark),
                    inactiveTickColor = pink,
                ),
                modifier = Modifier.semantics { contentDescription = outlineLabel },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.timer_cancel), onDone, container = appColors.surface2, content = appColors.text, height = 48.dp, modifier = Modifier.weight(1f))
                PillButton(
                    stringResource(R.string.action_save),
                    { RulerPrefs.setScale(context, scale); onDone() },
                    container = pink, content = Color.White, height = 48.dp, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
