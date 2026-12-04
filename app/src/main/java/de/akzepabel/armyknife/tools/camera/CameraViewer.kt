package de.akzepabel.armyknife.tools.camera

import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/** Live preview shared by camera tools. The owner keeps any still image in [frozen]. */
@Composable
fun CameraViewer(
    modifier: Modifier = Modifier,
    selector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA,
    frozen: Bitmap? = null,
    paused: Boolean = false,
    analysisEnabled: Boolean = true,
    analyzer: ((ImageProxy) -> Unit)? = null,
    onBound: (Camera?) -> Unit = {},
    onView: (PreviewView) -> Unit = {},
    onTap: (Offset) -> Unit = {},
    onDrag: ((Offset) -> Unit)? = null,
    onDragEnd: () -> Unit = {},
    onFrozenTap: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember(context) { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    } }
    val currentAnalyzer by rememberUpdatedState(analyzer)
    val currentEnabled by rememberUpdatedState(analysisEnabled)
    val currentBound by rememberUpdatedState(onBound)
    val currentTap by rememberUpdatedState(onTap)
    val currentDrag by rememberUpdatedState(onDrag)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    val currentFrozenTap by rememberUpdatedState(onFrozenTap)
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    fun setZoom(value: Float) {
        val next = value.coerceIn(1f, camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f)
        camera?.cameraControl?.setZoomRatio(next)
        zoom = next
    }
    fun focus(at: Offset) {
        camera?.cameraControl?.startFocusAndMetering(
            FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(at.x, at.y)).build(),
        )
    }
    LaunchedEffect(view) { onView(view) }
    DisposableEffect(view, owner, selector, analyzer != null) {
        val executor = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var analysis: ImageAnalysis? = null
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            provider = ProcessCameraProvider.awaitInstance(context)
            preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            analysis = if (analyzer == null) null else ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also { useCase ->
                    useCase.setAnalyzer(executor) { image ->
                        try { if (currentEnabled) currentAnalyzer?.invoke(image) } finally { image.close() }
                    }
                }
            val uses = listOfNotNull(preview, analysis).toTypedArray()
            runCatching { provider?.bindToLifecycle(owner, selector, *uses) }.onSuccess {
                camera = it; currentBound(it)
            }
        }
        onDispose {
            job.cancel()
            camera?.cameraControl?.enableTorch(false)
            provider?.unbind(*listOfNotNull(preview, analysis).toTypedArray())
            executor.shutdown()
            camera = null
            currentBound(null)
        }
    }
    Box(modifier
        .pointerInput(frozen, camera, paused) {
            detectTapGestures(
                onTap = { at -> if (paused) currentFrozenTap() else { focus(at); currentTap(at) } },
                onDoubleTap = { if (!paused && frozen == null) setZoom(if (zoom < 1.5f) 2f else 1f) },
            )
        }
        .pointerInput(camera, paused) { detectTransformGestures { _, _, scale, _ -> if (!paused && frozen == null && scale != 1f) setZoom(zoom * scale) } }
        .then(if (onDrag != null) Modifier.pointerInput(Unit) {
            detectDragGestures(onDragEnd = { currentDragEnd() }) { change, _ -> currentDrag?.invoke(change.position); change.consume() }
        } else Modifier),
    ) {
        AndroidView({ view }, Modifier.fillMaxSize())
        frozen?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        overlay()
        if (camera?.cameraInfo?.hasFlashUnit() == true && frozen == null) {
            CircleIconButton(AppIcons.Flashlight, stringResource(R.string.codes_torch), {
                torch = !torch; camera?.cameraControl?.enableTorch(torch)
            }, Modifier.align(Alignment.TopEnd).padding(12.dp), size = 44.dp,
                container = if (torch) Color(0xFFFFD36B) else Color(0xB8111214),
                content = if (torch) Color.Black else Color.White)
        }
        if (zoom > 1.01f && frozen == null) Text(
            String.format(LocalConfiguration.current.locales[0], "%.1f×", zoom),
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(CircleShape)
                .background(Color(0xB8111214)).pressable { setZoom(1f) }.padding(horizontal = 12.dp, vertical = 8.dp),
            color = Color.White,
        )
    }
}
