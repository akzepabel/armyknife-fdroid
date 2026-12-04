package de.akzepabel.armyknife.tools.level

import de.akzepabel.armyknife.ui.components.HeaderTitle
import androidx.activity.compose.BackHandler
import kotlin.math.roundToInt
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import java.util.Locale
import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.tools.LockOrientation
import de.akzepabel.armyknife.tools.hasSensor
import de.akzepabel.armyknife.tools.sensorReadings
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.abs
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import de.akzepabel.armyknife.ui.components.Vibration

private enum class LevelMode(@param:StringRes val label: Int) { Surface(R.string.level_surface), Edge(R.string.level_edge), Angle(R.string.level_angle) }

private const val LEVEL_THRESHOLD = 0.3f
private const val SMOOTHING = 0.12f
private const val SETTLE_MS = 500L
private const val SAMPLE_MS = 1500L

@Composable
fun LevelScreen(onBack: () -> Unit) {
    KeepScreenOn()
    LockOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("level", Context.MODE_PRIVATE) }

    var ax by remember { mutableFloatStateOf(0f) }
    var ay by remember { mutableFloatStateOf(0f) }
    var az by remember { mutableFloatStateOf(9.81f) }
    var mode by rememberSaveable { mutableStateOf<LevelMode?>(null) }
    var zeroX by remember { mutableFloatStateOf(prefs.getFloat("zx", 0f)) }
    var zeroY by remember { mutableFloatStateOf(prefs.getFloat("zy", 0f)) }
    var zeroEdge by remember { mutableFloatStateOf(prefs.getFloat("ze", 0f)) }
    // Calibrating: the step (1 or 2, 0 when not), the first step's reading (x, y, edge), and while
    // a step is being read, how far along it is.
    var calStep by rememberSaveable { mutableIntStateOf(0) }
    var calFirst by remember { mutableStateOf<FloatArray?>(null) }
    var sampling by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    // Angle mode: the marked edge's rotation (none: measure from horizontal), and a held reading.
    var mark by rememberSaveable { mutableStateOf<Float?>(null) }
    var held by rememberSaveable { mutableStateOf<Float?>(null) }
    // Surface and edge: Hold freezes the reading, for reading it off where the screen can't be seen.
    var frozen by rememberSaveable { mutableStateOf(false) }
    // The camera picture with the level and plumb line, over whichever mode is chosen.
    var camera by rememberSaveable { mutableStateOf(false) }
    // Camera: an edge laid along a frame or shelf on the held picture.
    var measuring by rememberSaveable { mutableStateOf(false) }
    BackHandler(measuring) { measuring = false; frozen = false }
    BackHandler(calStep != 0) { calStep = 0; sampling = false }

    LaunchedEffect(Unit) {
        val type = if (hasSensor(context, Sensor.TYPE_GRAVITY)) Sensor.TYPE_GRAVITY else Sensor.TYPE_ACCELEROMETER
        var first = true
        sensorReadings(context, type).collect { r ->
            if (frozen && !first) return@collect
            val k = if (first) 1f else SMOOTHING
            ax += (r.values[0] - ax) * k
            ay += (r.values[1] - ay) * k
            az += (r.values[2] - az) * k
            // Pick the mode from how the phone is held when the tool opens.
            if (first && mode == null) mode = if (LevelMath.isFlat(ax, ay, az)) LevelMode.Surface else LevelMode.Edge
            first = false
        }
    }

    val current = mode ?: LevelMode.Surface
    val (sx, sy) = LevelMath.surface(ax, ay, az)
    // while calibrating, the phone's own reading
    val cal = calStep == 0
    val x = sx - if (cal) zeroX else 0f
    val y = sy - if (cal) zeroY else 0f
    val edge = LevelMath.edge(ax, ay) - if (cal) zeroEdge else 0f
    val calibrated = if (current == LevelMode.Surface) zeroX != 0f || zeroY != 0f else zeroEdge != 0f

    // A step's reading: the average over a second, after half a second for the phone to settle.
    LaunchedEffect(sampling) {
        if (!sampling) return@LaunchedEffect
        val sum = FloatArray(3)
        var n = 0
        val start = System.currentTimeMillis()
        while (true) {
            val t = System.currentTimeMillis() - start
            progress = (t / SAMPLE_MS.toFloat()).coerceAtMost(1f)
            if (t >= SAMPLE_MS) break
            if (t >= SETTLE_MS) {
                val (rx, ry) = LevelMath.surface(ax, ay, az)
                sum[0] += rx; sum[1] += ry; sum[2] += LevelMath.edge(ax, ay); n++
            }
            delay(20)
        }
        val reading = FloatArray(3) { sum[it] / n.coerceAtLeast(1) }
        Vibration.heavy()
        val one = calFirst
        if (calStep == 1 || one == null) {
            calFirst = reading
            calStep = 2
        } else {
            // turned round, the surface's slope reads the other way and the phone's own error the same
            if (current == LevelMode.Surface) {
                zeroX = LevelMath.offset(one[0], reading[0])
                zeroY = LevelMath.offset(one[1], reading[1])
            } else {
                zeroEdge = LevelMath.offset(one[2], reading[2])
            }
            prefs.edit { putFloat("zx", zeroX); putFloat("zy", zeroY); putFloat("ze", zeroEdge) }
            calStep = 0
            calFirst = null
        }
        sampling = false
    }
    val measured = held ?: LevelMath.angleBetween(mark ?: 0f, LevelMath.rotation(ax, ay))
    val magnitude = when (current) {
        LevelMode.Surface -> kotlin.math.sqrt(x * x + y * y)
        LevelMode.Edge -> abs(edge)
        LevelMode.Angle -> measured
    }
    val cameraTilt = LevelMath.edge(ax, ay)
    val upright = !LevelMath.isFlat(ax, ay, az)
    val level = if (camera) upright && abs(cameraTilt) < CAMERA_LEVEL else current != LevelMode.Angle && magnitude < LEVEL_THRESHOLD

    LaunchedEffect(level) { if (level && !frozen) Vibration.heavy() }

    val dark = appColors.isDark
    val green = ToolPalettes.Level.accent
    val discColor by animateColorAsState(if (level) ToolPalettes.Level.tint(dark) else appColors.surface, label = "disc")
    val bubbleColor = if (dark && !level) Color(0xFF8FDB92) else green

    val angle = localized("%.1f".format(Locale.ROOT, magnitude))
    val pill = when {
        current != LevelMode.Angle && frozen -> stringResource(R.string.level_held)
        current != LevelMode.Angle && calibrated && cal ->
            stringResource(R.string.level_calibrated, stringResource(if (level) R.string.level_level else R.string.level_tilted))
        current != LevelMode.Angle -> stringResource(if (level) R.string.level_level else R.string.level_tilted)
        held != null -> stringResource(R.string.level_held)
        mark != null -> stringResource(R.string.level_from_mark)
        else -> stringResource(R.string.level_from_horizontal)
    }
    val stateLabel = when {
        current == LevelMode.Angle -> stringResource(R.string.level_angle_reading, angle, pill)
        level -> stringResource(R.string.level_level)
        else -> stringResource(R.string.level_tilted_by, angle)
    }
    ToolScaffold(
        stringResource(if (measuring) R.string.level_edge_title else R.string.tool_level),
        { if (measuring) { measuring = false; frozen = false } else onBack() },
        header = {
            if (measuring) {
                HeaderTitle(stringResource(R.string.level_edge_title))
                return@ToolScaffold
            }
            Segmented(LevelMode.entries, current, { mode = it; camera = false; frozen = false; calStep = 0; sampling = false }, { stringResource(it.label) }, modifier = Modifier.weight(1f), height = 48.dp)
            CircleIconButton(
                AppIcons.Camera,
                stringResource(R.string.level_camera),
                { camera = !camera; frozen = false; calStep = 0; sampling = false },
                container = if (camera) green else appColors.surface2,
                content = if (camera) Color.White else appColors.text,
            )
        },
    ) {
        if (camera) {
            LevelCamera(
                ax, ay, az, frozen, measuring,
                onHold = {
                    Vibration.click()
                    frozen = !frozen
                },
                onMeasure = {
                    Vibration.click()
                    frozen = true
                    measuring = true
                },
                onLive = {
                    measuring = false
                    frozen = false
                },
            )
            return@ToolScaffold
        }
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = stateLabel
                },
            ) {
                Text(
                    "$angle°",
                    style = AppType.numeric.copy(fontSize = 72.sp),
                    color = if (level) ToolPalettes.Level.ink(dark) else appColors.text,
                )
                if (current != LevelMode.Angle) {
                    // The same tilt as a gradient, as builders give falls for drains and ramps.
                    val slope = LevelMath.slopePercent(magnitude)
                    Text(
                        stringResource(R.string.level_slope, localized("%.1f".format(Locale.ROOT, slope)), (slope * 10).roundToInt()),
                        style = AppType.title.copy(fontSize = 18.sp),
                        color = appColors.muted,
                    )
                }
                Text(
                    pill,
                    style = AppType.button,
                    color = if (level || held != null || frozen) Color.White else appColors.text,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .background(if (level || held != null || frozen) green else appColors.surface2)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            when (current) {
                LevelMode.Surface -> SurfaceDisc(x, y, discColor, bubbleColor, if (level) green else appColors.outline)
                LevelMode.Edge -> EdgeVial(edge, discColor, bubbleColor, if (level) green else appColors.outline)
                LevelMode.Angle -> Protractor(measured)
            }

            // while calibrating the card takes their room
            if (calStep == 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current == LevelMode.Surface) {
                    Chip(localized("X %+.1f°".format(Locale.ROOT, x)))
                    Chip(localized("Y %+.1f°".format(Locale.ROOT, y)))
                } else if (current == LevelMode.Angle && mark != null) {
                    Hint(stringResource(R.string.level_mark_hint))
                } else {
                    Hint(stringResource(R.string.level_stand_on_edge))
                }
            }
        }

        if (current == LevelMode.Angle) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    stringResource(R.string.level_mark),
                    onClick = {
                        Vibration.heavy()
                        mark = LevelMath.rotation(ax, ay)
                        held = null
                    },
                    container = ToolPalettes.Level.tint(dark),
                    content = ToolPalettes.Level.ink(dark),
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    stringResource(if (held != null) R.string.level_release else R.string.level_hold),
                    onClick = {
                        Vibration.click()
                        held = if (held != null) null else measured
                    },
                    container = green,
                    content = Color.White,
                    modifier = Modifier.weight(1f),
                )
            }
            return@ToolScaffold
        }
        if (calStep != 0) {
            CalibrateCard(
                calStep, current == LevelMode.Edge, if (sampling) progress else null,
                onCancel = { calStep = 0; calFirst = null; sampling = false },
                onNext = { sampling = true },
            )
            return@ToolScaffold
        }
        // Once calibrated, the same button takes it back to the phone's own level.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(
                stringResource(if (calibrated) R.string.level_reset_calibration else R.string.level_calibrate),
                onClick = {
                    Vibration.click()
                    if (!calibrated) {
                        frozen = false
                        calFirst = null
                        calStep = 1
                        return@PillButton
                    }
                    if (current == LevelMode.Surface) { zeroX = 0f; zeroY = 0f } else zeroEdge = 0f
                    prefs.edit { putFloat("zx", zeroX); putFloat("zy", zeroY); putFloat("ze", zeroEdge) }
                },
                container = ToolPalettes.Level.tint(dark),
                content = ToolPalettes.Level.ink(dark),
                modifier = Modifier.weight(1f),
            )
            PillButton(
                stringResource(if (frozen) R.string.level_release else R.string.level_hold),
                onClick = {
                    Vibration.click()
                    frozen = !frozen
                },
                container = green,
                content = Color.White,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The phone before and after the turn, with the turn between: lying flat seen from above (a green
 * band marks the top end), or standing on an edge seen from the front (the screen, then the back).
 */
@Composable
private fun CalibrateFigure(turned: Boolean, edge: Boolean, description: String) {
    val dark = appColors.isDark
    val green = ToolPalettes.Level.accent
    val ink = ToolPalettes.Level.ink(dark)
    val tint = ToolPalettes.Level.tint(dark)
    val face = appColors.surface
    Box(Modifier.size(132.dp, 80.dp).semantics { contentDescription = description }) {
        Canvas(Modifier.matchParentSize()) {
            val u = size.width / 132f
            fun o(x: Float, y: Float) = Offset(x * u, y * u)
            val line = Stroke(2 * u)
            drawRoundRect(tint, cornerRadius = CornerRadius(20 * u))
            if (edge) drawLine(ink.copy(alpha = 0.5f), o(8f, 68f), o(124f, 68f), 2 * u, cap = StrokeCap.Round)
            // the phone as it starts: faded once there is an after to compare it with
            val ax = if (turned) 14f else 53f
            val before = if (turned) 0.45f else 1f
            val top = if (edge) 16f else 14f
            drawRoundRect(face, o(ax, top), Size(26 * u, 52 * u), CornerRadius(5 * u), alpha = before)
            drawRoundRect(ink, o(ax, top), Size(26 * u, 52 * u), CornerRadius(5 * u), style = line, alpha = before)
            if (edge) drawRoundRect(green, o(ax + 4, 22f), Size(18 * u, 36 * u), CornerRadius(2 * u), alpha = 0.85f * before)
            else drawRoundRect(green, o(ax + 3, 17f), Size(20 * u, 7 * u), CornerRadius(3 * u), alpha = before)
            if (!turned) return@Canvas
            if (edge) {
                drawRoundRect(ink, o(92f, 16f), Size(26 * u, 52 * u), CornerRadius(5 * u))
                drawCircle(tint, 3.5f * u, o(100f, 24f))
            } else {
                drawRoundRect(face, o(92f, 14f), Size(26 * u, 52 * u), CornerRadius(5 * u))
                drawRoundRect(ink, o(92f, 14f), Size(26 * u, 52 * u), CornerRadius(5 * u), style = line)
                drawRoundRect(green, o(95f, 56f), Size(20 * u, 7 * u), CornerRadius(3 * u))
            }
            // the turn: round in the table's plane seen from above, or round an upright axis seen from the front
            val stroke = Stroke(2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val head = if (edge) {
                drawLine(ink.copy(alpha = 0.6f), o(66f, 12f), o(66f, 44f), 1.6f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 3 * u)))
                drawArc(ink, 110f, 280f, false, o(52f, 23f), Size(28 * u, 10 * u), style = stroke)
                listOf(o(83.6f, 30.8f), o(78.1f, 30.5f), o(80.3f, 25.4f))
            } else {
                drawArc(ink, -50f, 280f, false, o(55f, 18f), Size(22 * u, 22 * u), style = stroke)
                listOf(o(53.5f, 21.1f), o(58.9f, 20.6f), o(57.5f, 25.9f))
            }
            drawPath(Path().apply { moveTo(head[0].x, head[0].y); lineTo(head[1].x, head[1].y); lineTo(head[2].x, head[2].y) }, ink, style = stroke)
        }
        if (turned) Text(
            "180°",
            style = AppType.numeric.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
            color = ink,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
        )
    }
}

/**
 * Two readings 180° apart: the surface's slope reads opposite ways, the phone's own error the same
 * both times, so their average is that error. [progress] is set while a step is being read.
 */
@Composable
private fun CalibrateCard(step: Int, edge: Boolean, progress: Float?, onCancel: () -> Unit, onNext: () -> Unit) {
    val dark = appColors.isDark
    val green = ToolPalettes.Level.accent
    val ink = ToolPalettes.Level.ink(dark)
    val turned = step == 2
    val figure = stringResource(
        when {
            edge && turned -> R.string.level_calibrate_figure_standing_turned
            edge -> R.string.level_calibrate_figure_standing
            turned -> R.string.level_calibrate_figure_turned
            else -> R.string.level_calibrate_figure_flat
        },
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CalibrateFigure(turned, edge, figure)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.level_calibrate_step, step).uppercase(), style = AppType.overline, color = ink)
                Text(
                    stringResource(
                        when {
                            edge && turned -> R.string.level_calibrate_turn_edge
                            edge -> R.string.level_calibrate_edge
                            turned -> R.string.level_calibrate_turn_flat
                            else -> R.string.level_calibrate_flat
                        },
                    ),
                    style = AppType.body.copy(fontWeight = FontWeight.Bold),
                    color = appColors.text,
                )
            }
        }
        if (progress != null) {
            val track = appColors.surface2
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = r)
                drawRoundRect(green, size = Size(size.width * progress, size.height), cornerRadius = r)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(
                stringResource(R.string.timer_cancel),
                onClick = onCancel,
                container = appColors.surface2,
                content = appColors.text,
                height = 52.dp,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                stringResource(if (turned) R.string.action_done else R.string.key_next),
                onClick = onNext,
                container = green,
                content = Color.White,
                height = 52.dp,
                enabled = progress == null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center)
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = AppType.label,
        color = appColors.text,
        modifier = Modifier.clip(CircleShape).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * A half protractor: the dashed line is the marked edge (or horizontal), the needle the current
 * one, [angle] degrees round from it.
 */
@Composable
private fun Protractor(angle: Float) {
    val dark = appColors.isDark
    val green = ToolPalettes.Level.accent
    val face = ToolPalettes.Level.tint(dark)
    val ticks = appColors.outline
    val muted = appColors.muted
    Canvas(Modifier.widthIn(max = 360.dp).fillMaxWidth(0.9f).aspectRatio(1.8f)) {
        val r = size.width / 2 * 0.94f
        val c = Offset(size.width / 2, size.height - 8.dp.toPx())
        fun at(deg: Float, radius: Float): Offset {
            val a = Math.toRadians(deg.toDouble())
            return Offset(c.x + radius * kotlin.math.cos(a).toFloat(), c.y - radius * kotlin.math.sin(a).toFloat())
        }
        drawArc(face, 180f, 180f, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2))
        for (deg in 0..180 step 10) {
            drawLine(ticks, at(deg.toFloat(), if (deg % 30 == 0) r * 0.8f else r * 0.88f), at(deg.toFloat(), r * 0.96f), 2.dp.toPx(), cap = StrokeCap.Round)
        }
        val inner = r * 0.42f
        drawArc(green, -angle, angle, useCenter = false, topLeft = Offset(c.x - inner, c.y - inner), size = Size(inner * 2, inner * 2), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
        drawLine(muted, c, at(0f, r), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
        drawLine(green, c, at(angle, r), 5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(green, 9.dp.toPx(), c)
    }
}

/** Bubble rises toward the high side; 3° of tilt reaches the rim. */
@Composable
private fun SurfaceDisc(x: Float, y: Float, disc: Color, bubble: Color, target: Color) {
    val ring = appColors.outline.copy(alpha = 0.6f)
    Canvas(Modifier.widthIn(max = 320.dp).fillMaxWidth(0.82f).aspectRatio(1f)) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        val bubbleR = r * 0.21f
        drawCircle(disc, r, c)
        drawCircle(ring, r * 0.64f, c, style = Stroke(2.dp.toPx()))
        drawLine(ring, Offset(c.x, c.y - r * 0.84f), Offset(c.x, c.y + r * 0.84f), 2.dp.toPx())
        drawLine(ring, Offset(c.x - r * 0.84f, c.y), Offset(c.x + r * 0.84f, c.y), 2.dp.toPx())
        drawCircle(target, bubbleR + 6.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        val reach = r - bubbleR - 8.dp.toPx()
        var dx = -x / 3f * reach
        var dy = y / 3f * reach
        val len = kotlin.math.sqrt(dx * dx + dy * dy)
        if (len > reach) { dx *= reach / len; dy *= reach / len }
        drawCircle(bubble, bubbleR, Offset(c.x + dx, c.y + dy))
    }
}

@Composable
private fun EdgeVial(angle: Float, disc: Color, bubble: Color, target: Color) {
    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            val h = size.height
            drawRoundRect(disc, cornerRadius = CornerRadius(h / 2))
            val bw = h * 1.5f
            val bh = h * 0.62f
            val targetW = bw + 12.dp.toPx()
            drawRoundRect(
                target,
                topLeft = Offset((size.width - targetW) / 2, (h - bh) / 2 - 6.dp.toPx()),
                size = Size(targetW, bh + 12.dp.toPx()),
                cornerRadius = CornerRadius((bh + 12.dp.toPx()) / 2),
                style = Stroke(3.dp.toPx()),
            )
            val reach = (size.width - bw) / 2 - 8.dp.toPx()
            val dx = (-angle / 5f).coerceIn(-1f, 1f) * reach
            drawRoundRect(
                bubble,
                topLeft = Offset((size.width - bw) / 2 + dx, (h - bh) / 2),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(bh / 2),
            )
        }
    }
}
