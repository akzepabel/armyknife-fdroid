package de.akzepabel.armyknife.tools.camera

import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import de.akzepabel.armyknife.ui.components.FitText
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.shareImage
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

private val Blue get() = ToolPalettes.Magnifier.accent
private const val MAX_ZOOM = 10f

@Composable
fun MagnifierScreen(onBack: () -> Unit) {
    CameraPermissionGate(Tool.MAGNIFIER, stringResource(R.string.tool_magnifier), onBack) {
        Magnifier(onBack)
    }
}

/** How the picture is coloured: as the camera sees it, or black and white with strong contrast, plain or inverted, for reading. */
private enum class Look(val label: Int) { Normal(R.string.magnifier_look_normal), Contrast(R.string.magnifier_look_contrast), Inverted(R.string.magnifier_look_inverted) }

/** Grey with doubled contrast; inverted, light text on dark turns dark on light. */
private fun lookMatrix(look: Look): android.graphics.ColorMatrix? {
    if (look == Look.Normal) return null
    val c = if (look == Look.Inverted) -2f else 2f
    val offset = if (look == Look.Inverted) 383f else -128f
    return android.graphics.ColorMatrix(
        floatArrayOf(
            0.299f * c, 0.587f * c, 0.114f * c, 0f, offset,
            0.299f * c, 0.587f * c, 0.114f * c, 0f, offset,
            0.299f * c, 0.587f * c, 0.114f * c, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

/** [lookMatrix] on the live and frozen picture. Needs Android 12 (RenderEffect). */
private fun lookEffect(look: Look): androidx.compose.ui.graphics.RenderEffect? {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return null
    val m = lookMatrix(look) ?: return null
    return android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m)).asComposeRenderEffect()
}

/** The frozen picture as shared: in the chosen look, as it shows on screen. */
private fun lookBitmap(bitmap: Bitmap, look: Look): Bitmap {
    val m = (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) lookMatrix(look) else null) ?: return bitmap
    val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(bitmap, 0f, 0f, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(m) })
    return out
}

@Composable
private fun Magnifier(onBack: () -> Unit) {
    KeepScreenOn()
    val viewLabel = stringResource(R.string.magnifier_view)
    val zoomLabel = stringResource(R.string.magnifier_zoom)
    val context = LocalContext.current
    // TextureView-backed, so the colour effects apply to the live picture too.
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(2f) }
    // Optical/sensor zoom the camera offers; beyond it the preview is enlarged digitally.
    var cameraMaxZoom by remember { mutableFloatStateOf(1f) }
    var light by remember { mutableStateOf(false) }
    var look by rememberSaveable { mutableStateOf(Look.Normal) }
    var controls by remember { mutableStateOf(true) }
    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    // The camera's own zoom when the picture was frozen; the bitmap holds that, the rest is enlarged here.
    var frozenCameraZoom by remember { mutableFloatStateOf(1f) }
    var frozenZoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    BindCamera(view, CameraSelector.DEFAULT_BACK_CAMERA) { cam ->
        camera = cam
        cameraMaxZoom = (cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f).coerceIn(1f, MAX_ZOOM)
    }
    val cameraZoom = zoom.coerceIn(1f, cameraMaxZoom)
    val digitalZoom = zoom / cameraZoom
    LaunchedEffect(camera, cameraZoom) { if (frozen == null) camera?.cameraControl?.setZoomRatio(cameraZoom) }
    LaunchedEffect(camera, light) { camera?.cameraControl?.enableTorch(light) }
    val effect = remember(look) { lookEffect(look) }
    val showLooks = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val scope = rememberCoroutineScope()
    fun resume() {
        frozen = null
        zoom = zoom.coerceIn(1f, MAX_ZOOM)
    }
    // Frozen, only Back and Share show: Back goes back to the live picture.
    BackHandler(enabled = frozen != null) { Vibration.heavy(); resume() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            { view },
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = digitalZoom; scaleY = digitalZoom; renderEffect = effect }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, pinch, _ -> zoom = (zoom * pinch).coerceIn(1f, MAX_ZOOM) }
                }
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        if (!controls) { controls = true; return@detectTapGestures }
                        val point = view.meteringPointFactory.createPoint(p.x, p.y)
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                    }
                }
                .semantics { contentDescription = viewLabel },
        )
        frozen?.let { bitmap ->
            // The frozen picture opens at the zoom it was frozen at, then pinches and pans on its own.
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                fun clampPan(p: Offset, scale: Float) = Offset(
                    p.x.coerceIn(-(scale - 1) * w / 2, (scale - 1) * w / 2),
                    p.y.coerceIn(-(scale - 1) * h / 2, (scale - 1) * h / 2),
                )
                Image(
                    bitmap.asImageBitmap(),
                    stringResource(R.string.camera_frozen_image),
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, move, pinch, _ ->
                                frozenZoom = (frozenZoom * pinch).coerceIn(1f, MAX_ZOOM)
                                pan = clampPan(pan + move, frozenZoom)
                                zoom = (frozenCameraZoom * frozenZoom).coerceIn(1f, MAX_ZOOM)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { pan = Offset.Zero })
                        }
                        .graphicsLayer {
                            scaleX = frozenZoom; scaleY = frozenZoom
                            translationX = pan.x; translationY = pan.y
                            renderEffect = effect
                        },
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val still = frozen
            CircleIconButton(
                AppIcons.Back, stringResource(R.string.back), { if (still != null) { Vibration.heavy(); resume() } else onBack() },
                container = Color(0xB8111214), content = Color(0xFFF1EFEA),
            )
            Box(Modifier.weight(1f))
            if (still != null) {
                CircleIconButton(
                    AppIcons.Share, stringResource(R.string.camera_share_picture), { scope.launch { shareImage(context, lookBitmap(still, look)) } },
                    container = Color(0xB8111214), content = Color(0xFFF1EFEA),
                )
            } else CircleIconButton(
                AppIcons.EyeOff, stringResource(if (controls) R.string.camera_hide_controls else R.string.camera_show_controls), { controls = !controls },
                container = Color(0xB8111214), content = Color(0xFFF1EFEA),
            )
        }
        if (!controls || frozen != null) return@Box
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xDB111214))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row {
                Text(stringResource(R.string.magnifier_zoom), style = AppType.button, color = Color(0xFFA2A3A7), modifier = Modifier.weight(1f).alignByBaseline())
                Text(localized("%.1f×".format(java.util.Locale.ROOT, zoom)), style = AppType.numeric.copy(fontSize = 34.sp), color = Color(0xFFF1EFEA), modifier = Modifier.alignByBaseline())
            }
            Slider(
                zoom, { zoom = it }, valueRange = 1f..MAX_ZOOM,
                colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Blue, inactiveTrackColor = Color(0xFF3A3C41)),
                modifier = Modifier.semantics { contentDescription = zoomLabel },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2f, 4f, 8f).forEach { z ->
                    val active = kotlin.math.abs(zoom - z) < 0.05f
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(if (active) ToolPalettes.Magnifier.tint(false) else Color(0xFF26282C))
                            .pressable(label = stringResource(R.string.magnifier_zoom_times, z.toInt())) { zoom = z },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${z.toInt()}×", style = AppType.button, color = if (active) ToolPalettes.Magnifier.ink(false) else Color(0xFFF1EFEA))
                    }
                }
            }
            if (showLooks) {
                Row(Modifier.clip(CircleShape).background(Color(0xFF26282C)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Look.entries.forEach { l ->
                        val on = l == look
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(CircleShape)
                                .background(if (on) ToolPalettes.Magnifier.tint(false) else Color.Transparent)
                                .selectable(on, role = Role.RadioButton) { look = l }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            FitText(stringResource(l.label), style = AppType.button, color = if (on) ToolPalettes.Magnifier.ink(false) else Color(0xFFF1EFEA))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    stringResource(R.string.magnifier_light),
                    onClick = { light = !light },
                    container = if (light) Blue else Color(0xFF26282C),
                    content = if (light) Color.White else Color(0xFFF1EFEA),
                    icon = AppIcons.Flashlight,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    stringResource(R.string.camera_freeze),
                    onClick = {
                        Vibration.heavy()
                        // The bitmap is the camera's picture before the digital enlargement; carry that over.
                        frozen = view.bitmap
                        frozenCameraZoom = cameraZoom
                        frozenZoom = digitalZoom
                        pan = Offset.Zero
                    },
                    container = Color(0xFF26282C),
                    content = Color(0xFFF1EFEA),
                    icon = AppIcons.Pause,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
