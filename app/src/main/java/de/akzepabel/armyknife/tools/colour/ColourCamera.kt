package de.akzepabel.armyknife.tools.colour

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.hardware.camera2.CaptureRequest
import android.view.View
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.tools.camera.CameraViewer
import de.akzepabel.armyknife.tools.camera.CameraPermissionGate
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A small square around the aimed point, averaging noisy camera or photo pixels. */
fun samplePatch(bitmap: Bitmap, x: Double, y: Double): Rgb {
    val cx = (x * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
    val cy = (y * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
    var r = 0L; var g = 0L; var b = 0L; var count = 0
    for (py in (cy-3).coerceAtLeast(0)..(cy+3).coerceAtMost(bitmap.height-1)) for (px in (cx-3).coerceAtLeast(0)..(cx+3).coerceAtMost(bitmap.width-1)) {
        val pixel = bitmap.getPixel(px, py)
        r += android.graphics.Color.red(pixel); g += android.graphics.Color.green(pixel); b += android.graphics.Color.blue(pixel); count++
    }
    return Rgb((r/count).toInt(), (g/count).toInt(), (b/count).toInt())
}

/** Keeps the phone's own white balance still, or a correction made against it would drift with the scene. */
@OptIn(ExperimentalCamera2Interop::class)
private fun lockCameraBalance(camera: Camera, locked: Boolean) {
    runCatching {
        val control = Camera2CameraControl.from(camera.cameraControl)
        if (locked) control.setCaptureRequestOptions(CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true).build())
        else control.clearCaptureRequestOptions()
    }
}

/** Tints the live preview on screen only: [PreviewView.getBitmap] still gives the camera's own colours. */
private fun PreviewView.showBalance(balance: WhiteBalance?) {
    if (balance == null) { setLayerType(View.LAYER_TYPE_NONE, null); return }
    val (r, g, b) = balance.screenGains
    setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(r, g, b, 1f) }) })
}

@Composable
fun ColourCamera(onChange: (Rgb) -> Unit, modifier: Modifier = Modifier) {
    CameraPermissionGate(Tool.COLOURS, stringResource(R.string.tool_colours), {},
        denied = { request, asked ->
            Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                Text(stringResource(R.string.camera_needed), style = AppType.title, color = appColors.text)
                PillButton(stringResource(if (asked) R.string.camera_open_settings else R.string.camera_allow), request, Modifier.fillMaxWidth(), ToolPalettes.Colours.accent, ToolPalettes.Colours.onAccent)
            }
        },
    ) {
        var view by remember { mutableStateOf<PreviewView?>(null) }
        var held by remember { mutableStateOf(false) }
        var frozen by remember { mutableStateOf<Bitmap?>(null) }
        var camera by remember { mutableStateOf<Camera?>(null) }
        var balance by remember { mutableStateOf<WhiteBalance?>(null) }
        var frozenBalanced by remember { mutableStateOf<Bitmap?>(null) }
        var armed by remember { mutableStateOf(false) }
        var refused by remember { mutableStateOf(false) }
        val currentBalance by rememberUpdatedState(balance)
        var point by remember { mutableStateOf(Offset(.5f, .5f)) }
        val currentPoint by rememberUpdatedState(point)
        var width by remember { mutableIntStateOf(1) }; var height by remember { mutableIntStateOf(1) }
        fun read(source: Bitmap): Rgb = samplePatch(source, currentPoint.x.toDouble(), currentPoint.y.toDouble()).let { currentBalance?.apply(it) ?: it }
        // Locked from the moment a reference is wanted, so the reference and what follows share one setting.
        val locked = armed || balance != null
        LaunchedEffect(camera, locked) { camera?.let { lockCameraBalance(it, locked) } }
        LaunchedEffect(view, balance) { view?.showBalance(balance) }
        LaunchedEffect(view, held) {
            while (!held) {
                view?.bitmap?.let { onChange(read(it)) }
                delay(250)
            }
        }
        LaunchedEffect(frozen, balance) {
            val source = frozen; val current = balance
            frozenBalanced = if (source != null && current != null) withContext(Dispatchers.Default) { runCatching { source.balanced(current) }.getOrNull() } else null
            source?.let { onChange(read(it)) }
        }
        fun aim(p: Offset) {
            point = Offset((p.x / width).coerceIn(0f, 1f), (p.y / height).coerceIn(0f, 1f))
            frozen?.let { onChange(read(it)) }
        }
        fun takeReference() {
            val source = frozen ?: view?.bitmap ?: return
            val found = WhiteBalance.from(samplePatch(source, point.x.toDouble(), point.y.toDouble()))
            refused = found == null
            if (found != null) { balance = found; armed = false }
        }
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CameraViewer(
                modifier = Modifier.weight(1f).fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).onSizeChanged { width = it.width; height = it.height },
                frozen = frozenBalanced ?: frozen,
                onView = { view = it },
                onBound = { camera = it },
                onTap = { aim(it); if (armed) takeReference() },
                onDrag = ::aim,
                onDragEnd = { if (armed) takeReference() },
                onFrozenTap = {},
            ) {
                AimRing(Modifier.offset { IntOffset((point.x*width).roundToInt()-22.dp.roundToPx(), (point.y*height).roundToInt()-22.dp.roundToPx()) })
                if (armed) BalanceHint(refused, Modifier.align(Alignment.TopCenter))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(stringResource(if (held) R.string.colour_live else R.string.colour_hold), {
                    if (held) { frozen = null; held = false }
                    else { frozen = view?.bitmap; held = frozen != null }
                }, Modifier.weight(1f), appColors.surface, appColors.text, sidePadding = 12.dp)
                BalanceButton(balance != null, armed) {
                    when {
                        balance != null -> balance = null
                        armed -> { armed = false; refused = false }
                        else -> armed = true
                    }
                }
            }
        }
    }
}
