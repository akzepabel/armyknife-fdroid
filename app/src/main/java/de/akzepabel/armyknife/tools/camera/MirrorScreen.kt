package de.akzepabel.armyknife.tools.camera

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import de.akzepabel.armyknife.ui.components.AppSwitch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import de.akzepabel.armyknife.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.LocalActivity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.components.shareImage
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

private val Purple get() = ToolPalettes.Mirror.accent

/** [bitmap] mirrored left to right. */
private fun flipped(bitmap: Bitmap): Bitmap =
    Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, android.graphics.Matrix().apply { preScale(-1f, 1f) }, false)

@Composable
fun MirrorScreen(onBack: () -> Unit) {
    CameraPermissionGate(Tool.MIRROR, stringResource(R.string.tool_mirror), onBack) {
        Mirror(onBack)
    }
}

@Composable
private fun Mirror(onBack: () -> Unit) {
    KeepScreenOn()
    val mirrorLabel = stringResource(R.string.tool_mirror)
    val warmthLabel = stringResource(R.string.mirror_ring_warmth)
    val context = LocalContext.current
    // PreviewView mirrors the front camera already, like a real mirror.
    // TextureView-backed: a SurfaceView ignores the flip that "as others see you" applies.
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var ring by rememberSaveable { mutableStateOf(true) }
    var warmth by rememberSaveable { mutableFloatStateOf(0.4f) }
    var frozen by remember { mutableStateOf<Bitmap?>(null) }
    // The preview mirrors like a real mirror; "as others see you" turns that back.
    var others by rememberSaveable { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    BindCamera(view, CameraSelector.DEFAULT_FRONT_CAMERA) {}
    val scope = rememberCoroutineScope()

    // The ring light is the screen itself, so run it at full brightness while on.
    val activity = LocalActivity.current
    DisposableEffect(ring) {
        val window = activity?.window
        window?.let {
            it.attributes = it.attributes.apply {
                screenBrightness = if (ring) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
        onDispose {
            window?.let { it.attributes = it.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }

    val pad by animateDpAsState(if (ring) 26.dp else 0.dp, label = "ring")
    val corner by animateDpAsState(if (ring) 36.dp else 0.dp, label = "corner")
    val ringColor = if (ring) lerp(Color(0xFFEAF2FF), Color(0xFFFFE2B8), warmth) else Color(0xFF111214)

    Box(Modifier.fillMaxSize().background(ringColor).padding(pad)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(corner))
                .background(Color(0xFF2A2B2E))
                .graphicsLayer { scaleX = if (others) -1f else 1f }
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = !controls) { controls = true },
        ) {
            AndroidView({ view }, Modifier.fillMaxSize().semantics { contentDescription = mirrorLabel })
            frozen?.let { Image(it.asImageBitmap(), stringResource(R.string.camera_frozen_image), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }

        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack, container = Color(0xB8111214), content = Color(0xFFF1EFEA))
            Box(Modifier.weight(1f))
            frozen?.let { still ->
                // shared as it shows: flipped back too when "as others see you" is on
                CircleIconButton(
                    AppIcons.Share, stringResource(R.string.camera_share_picture), { scope.launch { shareImage(context, if (others) flipped(still) else still) } },
                    Modifier.padding(end = 8.dp), container = Color(0xB8111214), content = Color(0xFFF1EFEA),
                )
            }
            CircleIconButton(
                AppIcons.EyeOff, stringResource(if (controls) R.string.camera_hide_controls else R.string.camera_show_controls), { controls = !controls },
                container = Color(0xB8111214), content = Color(0xFFF1EFEA),
            )
        }
        if (!controls) return@Box

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xD1111214))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ring) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.mirror_warmth), style = AppType.small, color = Color(0xFFA2A3A7))
                    Slider(
                        warmth, { warmth = it },
                        modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { contentDescription = warmthLabel },
                        colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = Purple, inactiveTrackColor = Color(0xFF3A3C41)),
                    )
                }
            }
            val othersLabel = stringResource(R.string.mirror_others)
            // The whole row switches it, not just the small switch.
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).toggleable(others, role = Role.Switch) { others = it },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(othersLabel, style = AppType.button, color = Color(0xFFF1EFEA), modifier = Modifier.weight(1f).padding(end = 12.dp))
                AppSwitch(others, { others = it }, othersLabel, onColor = Purple, width = 52.dp, height = 30.dp, modifier = Modifier.clearAndSetSemantics {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    stringResource(R.string.mirror_ring_light), { ring = !ring },
                    container = if (ring) Purple else Color(0xFF26282C), content = if (ring) Color.White else Color(0xFFF1EFEA),
                    icon = AppIcons.RingLight, sidePadding = 10.dp, modifier = Modifier.weight(1f),
                )
                PillButton(
                    stringResource(if (frozen != null) R.string.action_resume else R.string.camera_freeze),
                    { frozen = if (frozen != null) null else view.bitmap },
                    container = if (frozen != null) Purple else Color(0xFF26282C), content = if (frozen != null) Color.White else Color(0xFFF1EFEA),
                    icon = if (frozen != null) AppIcons.Play else AppIcons.Pause, sidePadding = 10.dp, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
