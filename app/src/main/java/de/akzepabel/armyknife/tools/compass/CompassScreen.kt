package de.akzepabel.armyknife.tools.compass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.tools.lookup.PlaceLines
import androidx.compose.ui.text.style.TextAlign
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.tools.sun.SunStore
import de.akzepabel.armyknife.tools.angleDelta
import de.akzepabel.armyknife.tools.sensorReadings
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.roundToInt
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.tools.LockOrientation
import android.content.pm.ActivityInfo

private val CompassRed get() = ToolPalettes.Compass.accent

@Composable
fun CompassScreen(onBack: () -> Unit) {
    KeepScreenOn()
    // Portrait only: held sideways the heading jumped about.
    LockOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
    val context = LocalContext.current
    val view = LocalView.current

    var heading by remember { mutableFloatStateOf(0f) }
    var shownDegrees by remember { mutableIntStateOf(0) }
    var shownCardinal by remember { mutableIntStateOf(0) }
    // Unwrapped dial angle, so the dial never spins the long way round at north.
    var dialAngle by remember { mutableFloatStateOf(0f) }
    var hasReading by remember { mutableStateOf(false) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    var locked by rememberSaveable { mutableStateOf<Int?>(null) }

    // One location fix for the position card; it also becomes the Sun tool's "Here".
    val access = rememberLocationAccess()
    val fix = rememberGpsFix(access)
    LaunchedEffect(fix?.latitude, fix?.longitude, fix?.time) { fix?.let { SunStore.rememberHere(it.latitude, it.longitude, it.time) } }

    LaunchedEffect(Unit) {
        headingReadings(context) { view.display?.rotation ?: 0 }.collect { (h, a) ->
            accuracy = a
            dialAngle += angleDelta(h, heading)
            heading = h
            if (!hasReading || kotlin.math.abs(angleDelta(h, shownDegrees.toFloat())) >= 1f) {
                shownDegrees = h.roundToInt() % 360
            }
            // Cross a compass-point boundary by 3° before changing its name.
            if (!hasReading || kotlin.math.abs(angleDelta(h, shownCardinal * 45f)) >= 25.5f) {
                shownCardinal = cardinalIndex(h)
            }
            hasReading = true
        }
    }

    val animatedDial by animateFloatAsState(dialAngle, spring(stiffness = Spring.StiffnessLow), label = "dial")
    val deg = shownDegrees
    val cardinals = stringArrayResource(R.array.compass_cardinals)
    val headingLabel = stringResource(R.string.compass_heading, deg, cardinals[shownCardinal])
    val (accuracyLabel, accuracyDot) = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> stringResource(R.string.compass_high) to (if (appColors.isDark) Color(0xFF8FDB92) else Color(0xFF43A047))
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> stringResource(R.string.compass_medium) to Color(0xFFF5B323)
        else -> stringResource(R.string.compass_low) to CompassRed
    }
    // The reading: big degrees and the direction's name.
    val degreesBlock = @Composable { align: Alignment.Horizontal ->
        Column(
            horizontalAlignment = align,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = headingLabel },
        ) {
            Text(if (hasReading) "$deg°" else "—", style = AppType.numeric.copy(fontSize = 56.sp, lineHeight = 62.sp), color = appColors.text, maxLines = 1)
            FitText(if (hasReading) cardinals[shownCardinal] else stringResource(R.string.compass_waiting), style = AppType.title.copy(fontSize = 18.sp), color = appColors.muted, minSize = 12.sp)
        }
    }
    // Calibration in one quiet line, plus how to fix it when it's low.
    val accuracyBlock = @Composable { align: Alignment.Horizontal ->
        Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accuracyDot))
                Text(stringResource(R.string.compass_accuracy_line, accuracyLabel), style = AppType.small, color = appColors.muted, maxLines = 1)
            }
            if (accuracy != SensorManager.SENSOR_STATUS_ACCURACY_HIGH && accuracy != SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
                Text(
                    stringResource(R.string.compass_calibrate), style = AppType.small, color = ToolPalettes.Compass.ink(appColors.isDark),
                    textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Center,
                )
            }
        }
    }
    // Coordinates, the nearest town and, on request, the address: the same card as in Emergency.
    val position = @Composable { modifier: Modifier ->
        PositionCard(
            access, fix, modifier,
            collapsible = true,
        ) { PlaceLines(it, ToolPalettes.Compass) }
    }
    ToolScaffold(stringResource(R.string.tool_compass), onBack, header = { HeaderTitle(stringResource(R.string.tool_compass)) }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > maxHeight) {
                // Landscape: the dial on the left, everything else beside it.
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dial(animatedDial, locked, Modifier.fillMaxHeight().aspectRatio(1f))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    ) {
                        degreesBlock(Alignment.CenterHorizontally)
                        accuracyBlock(Alignment.CenterHorizontally)
                        position(Modifier)
                        LockButton(heading, deg, locked) { locked = it }
                    }
                }
            } else {
                // Portrait: the degrees on the left, accuracy on the right, so the dial gets all the height that's left.
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // The degrees are measured first and keep their width; accuracy and the calibrate line wrap in what's left.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box { degreesBlock(Alignment.Start) }
                        Box(Modifier.weight(1f).padding(top = 8.dp), contentAlignment = Alignment.TopEnd) { accuracyBlock(Alignment.End) }
                    }
                    // The position card sits at the bottom and opens upwards over the dial, so the dial keeps the size
                    // it has with the card folded (the smallest the card has been).
                    val density = LocalDensity.current
                    var folded by remember { mutableIntStateOf(Int.MAX_VALUE) }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val reserve = with(density) { (if (folded == Int.MAX_VALUE) 0 else folded).toDp() }
                        Box(Modifier.fillMaxSize().padding(top = 8.dp, bottom = reserve + 8.dp), contentAlignment = Alignment.Center) {
                            Dial(animatedDial, locked, Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true))
                        }
                        position(Modifier.align(Alignment.BottomCenter).shadow(12.dp, RoundedCornerShape(28.dp)).onSizeChanged { if (it.height < folded) folded = it.height })
                    }
                    LockButton(heading, deg, locked, Modifier.padding(top = 12.dp)) { locked = it }
                }
            }
        }
    }
}

@Composable
private fun LockButton(heading: Float, deg: Int, locked: Int?, modifier: Modifier = Modifier, onLock: (Int?) -> Unit) {
    val dark = appColors.isDark
    val lockedAt = locked
    PillButton(
        text = if (lockedAt == null) stringResource(R.string.compass_lock) else {
            // Which way to turn back onto the held bearing; within 2° counts as on course.
            val off = angleDelta(heading, lockedAt.toFloat()).roundToInt()
            stringResource(
                R.string.compass_locked, lockedAt,
                when {
                    kotlin.math.abs(off) <= 2 -> stringResource(R.string.compass_on_course)
                    off > 0 -> stringResource(R.string.compass_turn_left, off)
                    else -> stringResource(R.string.compass_turn_right, -off)
                },
            )
        },
        onClick = {
            Vibration.heavy()
            onLock(if (lockedAt == null) deg else null)
        },
        container = if (lockedAt == null) ToolPalettes.Compass.tint(dark) else CompassRed,
        content = if (lockedAt == null) ToolPalettes.Compass.ink(dark) else Color.White,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun Dial(angle: Float, locked: Int?, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val c = appColors
    val tick = if (c.isDark) Color(0xFF5A5C62) else Color(0xFFBDB7AB)
    val labels = stringArrayResource(R.array.compass_cardinals_short)
    Canvas(modifier) {
        val r = size.minDimension / 2
        val center = Offset(size.width / 2, size.height / 2)
        // Fixed lubber mark at the top.
        val lubber = Path().apply {
            moveTo(center.x - 12.dp.toPx(), 0f)
            lineTo(center.x + 12.dp.toPx(), 0f)
            lineTo(center.x, 18.dp.toPx())
            close()
        }
        val dialR = r - 14.dp.toPx()
        drawCircle(c.surface, dialR, center)
        drawPath(lubber, CompassRed)

        rotate(-angle, center) {
            for (i in 0 until 72) {
                val a = i * 5
                val major = a % 30 == 0
                val len = (if (major) 18 else 10).dp.toPx()
                val start = center + polar(dialR - 10.dp.toPx(), a)
                val end = center + polar(dialR - 10.dp.toPx() - len, a)
                drawLine(
                    if (a == 0) CompassRed else if (major) c.text else tick,
                    start, end,
                    strokeWidth = (if (major) 3 else 2).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // The held bearing: a marker on the ring that turns with the dial, to steer it back under the top mark.
            if (locked != null) {
                val tip = center + polar(dialR - 4.dp.toPx(), locked)
                val base = dialR - 30.dp.toPx()
                val marker = Path().apply {
                    moveTo(tip.x, tip.y)
                    val l = center + polar(base, locked - 4)
                    val r = center + polar(base, locked + 4)
                    lineTo(l.x, l.y)
                    lineTo(r.x, r.y)
                    close()
                }
                drawPath(marker, ToolPalettes.Compass.accent.copy(alpha = 0.55f))
            }
            labels.forEachIndexed { i, label ->
                val main = i % 2 == 0
                val style = AppType.title.copy(
                    fontSize = if (main) 21.sp else 14.sp,
                    color = if (i == 0) CompassRed else if (main) c.text else c.muted,
                )
                val layout = measurer.measure(label, style)
                val p = center + polar(dialR - 48.dp.toPx(), i * 45)
                rotate(i * 45f, p) {
                    drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
                }
            }
        }

        // The needle turns with the dial, so red always points to north.
        // The hub shrinks with a small dial (landscape), so it never covers the letters.
        val hubR = minOf(60.dp.toPx(), dialR * 0.36f)
        val needle = hubR * 2f / 3f
        val needleW = hubR / 6f
        drawCircle(if (c.isDark) c.surface2 else c.background, hubR, center)
        rotate(-angle, center) {
            val north = Path().apply {
                moveTo(center.x, center.y - needle)
                lineTo(center.x + needleW, center.y)
                lineTo(center.x - needleW, center.y)
                close()
            }
            val south = Path().apply {
                moveTo(center.x, center.y + needle)
                lineTo(center.x + needleW, center.y)
                lineTo(center.x - needleW, center.y)
                close()
            }
            drawPath(north, CompassRed)
            drawPath(south, tick)
        }
        drawCircle(if (c.isDark) c.surface2 else c.background, 4.dp.toPx(), center)
    }
}

private fun polar(radius: Float, deg: Int): Offset {
    val rad = Math.toRadians(deg.toDouble() - 90)
    return Offset((radius * kotlin.math.cos(rad)).toFloat(), (radius * kotlin.math.sin(rad)).toFloat())
}
