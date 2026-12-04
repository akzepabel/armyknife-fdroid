package de.akzepabel.armyknife.tools.camera

import de.akzepabel.armyknife.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.ui.components.ToolPicture
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Shows [content] once the camera may be used, otherwise asks for it. The preview is only shown
 * live; nothing is ever saved or sent anywhere.
 */
@Composable
fun CameraPermissionGate(
    tool: Tool, title: String, onBack: () -> Unit,
    denied: (@Composable (request: () -> Unit, asked: Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    fun granted() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var asked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = granted() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!allowed) launcher.launch(Manifest.permission.CAMERA) }

    if (allowed) {
        content()
        return
    }
    val request = {
        if (asked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        else launcher.launch(Manifest.permission.CAMERA)
    }
    if (denied != null) {
        denied(request, asked)
        return
    }
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            ToolPicture(tool.picture, 96.dp)
            Text(stringResource(R.string.camera_needed), style = AppType.title, color = appColors.text)
        }
        PillButton(
            stringResource(if (asked) R.string.camera_open_settings else R.string.camera_allow),
            onClick = request,
            container = tool.palette.accent,
            content = tool.palette.onAccent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Binds a preview of the given lens to [view] for as long as this is composed. */
@Composable
fun BindCamera(view: PreviewView, selector: CameraSelector, onBound: (Camera) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    LaunchedEffect(selector) {
        val p = ProcessCameraProvider.awaitInstance(context)
        provider = p
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        p.unbindAll()
        runCatching { p.bindToLifecycle(owner, selector, preview) }.onSuccess(onBound)
    }
    DisposableEffect(Unit) { onDispose { provider?.unbindAll() } }
}
