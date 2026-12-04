package de.akzepabel.armyknife.tools.level

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.camera.BindCamera
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tan

/** Within this many degrees the lines turn green. */
internal const val CAMERA_LEVEL = 0.2f

/** The centre mark counts as on the line within this distance. */
private val ON_LINE = 4.dp

/** Grid lines, this far apart. */
private val GRID = 64.dp

private val Mark = Color(0xFFFFD54A)
private val Scrim = Color(0x8C111214)

/** Focal length over the sensor's long side, for phones that don't tell: about 64° across the long side. */
private val DEFAULT_FOCAL_RATIO = (1 / (2 * tan(Math.toRadians(32.0)))).toFloat()

/** The camera's focal length over its sensor's long side, from its characteristics. */
@OptIn(ExperimentalCamera2Interop::class)
private fun focalRatio(camera: Camera): Float? = runCatching {
    val info = Camera2CameraInfo.from(camera.cameraInfo)
    val focal = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
    val sensor = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
    if (focal == null || sensor == null) null else focal / maxOf(sensor.width, sensor.height)
}.getOrNull()

/**
 * The camera picture with the true horizontal at the phone's own height: it takes the tilt both
 * ways and the lens into account, so it stays on the same spot of the wall while the phone tilts.
 * Held at the first nail, the line shows that height all along the wall. With a grid, torch and
 * zoom. "Measure an edge" holds the picture for laying a line along a frame or shelf.
 * [ax], [ay], [az] is the gravity reading (frozen while [held]).
 */
@Composable
internal fun ColumnScope.LevelCamera(
    ax: Float,
    ay: Float,
    az: Float,
    held: Boolean,
    measuring: Boolean,
    onHold: () -> Unit,
    onMeasure: () -> Unit,
    onLive: () -> Unit,
) {
    val context = LocalContext.current
    val dark = appColors.isDark
    val green = ToolPalettes.Level.accent
    fun granted() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!allowed) launcher.launch(Manifest.permission.CAMERA) }

    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(held) { still = if (held) view.bitmap else null }
    var grid by rememberSaveable { mutableStateOf(true) }
    var torch by rememberSaveable { mutableStateOf(false) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    val maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
    val ratio = camera?.let(::focalRatio) ?: DEFAULT_FOCAL_RATIO
    LaunchedEffect(camera, zoom) { camera?.cameraControl?.setZoomRatio(zoom) }
    LaunchedEffect(camera, torch) { camera?.cameraControl?.enableTorch(torch) }

    val rotation = LevelMath.edge(ax, ay)
    val upright = !LevelMath.isFlat(ax, ay, az)
    // the edge being measured, as fractions of the picture
    var a by rememberSaveable { mutableStateOf(listOf(0.22f, 0.4f)) }
    var b by rememberSaveable { mutableStateOf(listOf(0.78f, 0.4f)) }
    var pictureSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    val onLineTolerance = with(LocalDensity.current) { ON_LINE.toPx() }

    // The reading sits on the picture, so the picture gets the room: the angle and what it means.
    val angle: Float
    val good: Boolean
    val meaning: String
    if (measuring) {
        val (deg, vertical) = if (pictureSize == androidx.compose.ui.geometry.Size.Zero) 0f to false
        else LevelMath.edgeAgainstLevel((b[0] - a[0]) * pictureSize.width, (b[1] - a[1]) * pictureSize.height, ax, ay)
        angle = abs(deg)
        good = angle < CAMERA_LEVEL
        val mm = (tan(Math.toRadians(angle.toDouble())) * 500).roundToInt()
        meaning = when {
            good -> stringResource(if (vertical) R.string.level_plumb else R.string.level_level)
            vertical -> stringResource(if (deg > 0) R.string.level_edge_leans_left else R.string.level_edge_leans_right, mm)
            else -> stringResource(if (deg > 0) R.string.level_edge_right_high else R.string.level_edge_left_high, mm)
        }
    } else {
        angle = abs(rotation)
        good = upright && angle < CAMERA_LEVEL
        meaning = stringResource(
            when {
                held -> R.string.level_held
                good -> R.string.level_level
                else -> R.string.level_tilted
            },
        )
    }
    val angleText = localized("%.1f".format(Locale.ROOT, angle)) + "°"

    Box(
        Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF17181A)),
    ) {
        if (!allowed) {
            Column(
                Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(stringResource(R.string.camera_needed), style = AppType.title, color = Color.White, textAlign = TextAlign.Center)
                PillButton(
                    stringResource(if (asked) R.string.camera_open_settings else R.string.camera_allow),
                    onClick = {
                        if (asked) {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        } else {
                            launcher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    container = green,
                    content = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            return@Box
        }
        BindCamera(view, CameraSelector.DEFAULT_BACK_CAMERA) { camera = it }
        AndroidView({ view }, Modifier.fillMaxSize())
        still?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }

        if (measuring) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    var dragging: Int? = null
                    detectDragGestures(
                        onDragStart = { at ->
                            val pa = Offset(a[0] * size.width, a[1] * size.height)
                            val pb = Offset(b[0] * size.width, b[1] * size.height)
                            val da = (at - pa).getDistance()
                            val db = (at - pb).getDistance()
                            dragging = if (minOf(da, db) > 56.dp.toPx()) null else if (da < db) 0 else 1
                        },
                        onDragEnd = { dragging = null },
                    ) { change, amount ->
                        val which = dragging ?: return@detectDragGestures
                        change.consume()
                        val p = if (which == 0) a else b
                        val moved = listOf((p[0] + amount.x / size.width).coerceIn(0f, 1f), (p[1] + amount.y / size.height).coerceIn(0f, 1f))
                        if (which == 0) a = moved else b = moved
                    }
                },
            ) {
                pictureSize = size
                drawEdge(Offset(a[0] * size.width, a[1] * size.height), Offset(b[0] * size.width, b[1] * size.height), ax, ay)
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                // the preview fills the picture from a 4:3 stream: its long side spans this many px
                val f = maxOf(size.height, size.width * 4f / 3f) * ratio * zoom
                val horizon = LevelMath.cameraHorizon(ax, ay, az, f)
                val onLine = horizon != null && hypot(horizon.first.first, horizon.first.second) < onLineTolerance
                drawWallLines(horizon, ax, ay, grid, if (upright && abs(rotation) < CAMERA_LEVEL) green else Color.White)
                drawCentreMark(if (onLine && abs(rotation) < CAMERA_LEVEL) green else Mark)
            }
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CircleIconButton(AppIcons.Grid, stringResource(R.string.level_camera_grid), { grid = !grid }, size = 44.dp, container = if (grid) green.copy(alpha = 0.9f) else Scrim, content = Color.White)
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    CircleIconButton(AppIcons.Flashlight, stringResource(R.string.level_camera_torch), { torch = !torch }, size = 44.dp, container = if (torch) Mark else Scrim, content = if (torch) Color(0xFF17181A) else Color.White)
                }
            }
            val zooms = listOf(1f, 2f, 4f).filter { it <= maxZoom + 0.01f }
            if (zooms.size > 1) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(12.dp).height(36.dp).clip(CircleShape).background(Scrim).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    zooms.forEach { z ->
                        val on = abs(zoom - z) < 0.01f
                        Box(
                            Modifier.widthIn(min = 40.dp).height(30.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent)
                                .pressable(label = stringResource(R.string.level_camera_zoom, z.roundToInt())) { zoom = z },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${z.roundToInt()}×", style = AppType.button.copy(fontSize = 13.sp), color = if (on) Color(0xFF17181A) else Color.White)
                        }
                    }
                }
            }
        }
        Text(
            stringResource(
                when {
                    measuring -> R.string.level_edge_drag
                    held -> R.string.level_camera_held
                    !upright -> R.string.level_camera_upright
                    else -> R.string.level_camera_wall
                },
            ),
            style = AppType.small,
            color = Color.White,
            modifier = Modifier.padding(12.dp).padding(end = if (measuring) 0.dp else 56.dp).clip(RoundedCornerShape(12.dp)).background(Scrim).padding(horizontal = 12.dp, vertical = 4.dp),
        )
        // the reading, bottom left (the zoom sits bottom right)
        Row(
            Modifier.align(Alignment.BottomStart).padding(12.dp).padding(end = if (measuring) 0.dp else 140.dp)
                .clip(RoundedCornerShape(20.dp)).background(if (good) green.copy(alpha = 0.92f) else Scrim)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "$angleText, $meaning"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(angleText, style = AppType.numeric.copy(fontSize = 24.sp), color = Color.White, maxLines = 1, softWrap = false)
            Text(meaning, style = AppType.button.copy(fontSize = 13.sp, lineHeight = 16.sp), color = Color.White)
        }
    }

    if (measuring) {
        PillButton(stringResource(R.string.level_edge_back), onClick = onLive, container = green, content = Color.White, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        return
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(
            stringResource(R.string.level_edge_title),
            onClick = onMeasure,
            container = ToolPalettes.Level.tint(dark),
            content = ToolPalettes.Level.ink(dark),
            modifier = Modifier.weight(1f),
        )
        PillButton(
            stringResource(if (held) R.string.level_release else R.string.level_hold),
            onClick = onHold,
            container = green,
            content = Color.White,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A line with a dark shadow under it, so it shows on light and dark walls alike. */
private fun DrawScope.shadowedLine(color: Color, from: Offset, to: Offset, width: Float, effect: PathEffect? = null) {
    drawLine(Color.Black.copy(alpha = 0.35f), from, to, width + 2.dp.toPx(), pathEffect = effect)
    drawLine(color, from, to, width, pathEffect = effect)
}

/**
 * The true horizontal at the phone's height ([horizon]: its point nearest the centre and direction,
 * in px from the centre), the plumb line through the centre, and with [grid] lines parallel to both.
 */
private fun DrawScope.drawWallLines(horizon: Pair<Pair<Float, Float>, Pair<Float, Float>>?, ax: Float, ay: Float, grid: Boolean, color: Color) {
    val reach = hypot(size.width, size.height)
    val n = hypot(ax, ay).takeIf { it > 1e-3f } ?: return
    // along the true horizontal, and up along the plumb line (screen y down)
    val along = Offset(ay / n, ax / n)
    val up = Offset(ax / n, -ay / n)
    if (grid) {
        val step = GRID.toPx()
        val faint = Color.White.copy(alpha = 0.5f)
        val base = horizon?.let { center + Offset(it.first.first, it.first.second) } ?: center
        for (k in -12..12) {
            if (k == 0) continue
            val o = base + up * (k * step)
            drawLine(faint, o - along * reach, o + along * reach, 1.dp.toPx())
            val v = center + along * (k * step)
            drawLine(faint, v - up * reach, v + up * reach, 1.dp.toPx())
        }
    }
    shadowedLine(Color.White.copy(alpha = 0.85f), center - up * reach, center + up * reach, 2.dp.toPx())
    if (horizon != null) {
        val p = center + Offset(horizon.first.first, horizon.first.second)
        shadowedLine(color, p - along * reach, p + along * reach, 3.dp.toPx())
    }
}

/** The phone's own aim, fixed in the middle: two short bars and a ring that meet the line. */
private fun DrawScope.drawCentreMark(color: Color) {
    val w = 4.dp.toPx()
    for (side in listOf(-1f, 1f)) {
        shadowedLine(color, center + Offset(side * 16.dp.toPx(), 0f), center + Offset(side * 40.dp.toPx(), 0f), w)
    }
    drawCircle(Color.Black.copy(alpha = 0.35f), 10.dp.toPx(), center, style = Stroke(w))
    drawCircle(color, 10.dp.toPx(), center, style = Stroke(3.dp.toPx()))
}

/**
 * The edge laid along a frame or shelf, from [a] to [b], with the true horizontal or vertical
 * through its middle dashed for comparison, and its ends as handles.
 */
private fun DrawScope.drawEdge(a: Offset, b: Offset, ax: Float, ay: Float) {
    val n = hypot(ax, ay).takeIf { it > 1e-3f } ?: return
    val (deg, vertical) = LevelMath.edgeAgainstLevel(b.x - a.x, b.y - a.y, ax, ay)
    val level = abs(deg) < CAMERA_LEVEL
    val color = if (level) ToolPalettes.Level.accent else Mark
    val mid = (a + b) / 2f
    val dir = if (vertical) Offset(ax / n, -ay / n) else Offset(ay / n, ax / n)
    val reach = hypot(size.width, size.height)
    shadowedLine(Color.White, mid - dir * reach, mid + dir * reach, 2.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx())))
    shadowedLine(color, a, b, 3.5f * density)
    for (p in listOf(a, b)) {
        drawCircle(Color.White.copy(alpha = 0.35f), 15.dp.toPx(), p)
        drawCircle(color, 15.dp.toPx(), p, style = Stroke(3.dp.toPx()))
    }
}
