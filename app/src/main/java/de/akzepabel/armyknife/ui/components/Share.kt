package de.akzepabel.armyknife.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** From Android 13 on the system confirms a copy itself, with a preview and its own share button. */
private val systemConfirmsCopy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Puts [text] on the clipboard; below Android 13 a toast says so, unless [toast] is false. */
fun copyText(context: Context, text: String, toast: Boolean = true) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(text.take(40), text))
    if (toast && !systemConfirmsCopy) Toast.makeText(context, context.getString(R.string.share_copied), Toast.LENGTH_SHORT).show()
}

/** Hands [text] to the phone's share sheet. Nothing goes online from the app itself. */
fun shareText(context: Context, text: String, title: String = context.getString(R.string.share_share)) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, title))
}

/**
 * Hands [bitmap] to the phone's share sheet as a JPEG (a frozen camera picture). The file goes to
 * the app's cache, replacing the last one, and only the app picked gets to read it.
 */
suspend fun shareImage(context: Context, bitmap: Bitmap, title: String = context.getString(R.string.share_share)) {
    val uri = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "shared").apply { mkdirs() }.resolve("army-knife.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
    val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(null, uri) } // lets the share sheet show the picture
    context.startActivity(Intent.createChooser(send, title))
}

/** Shares a generated code losslessly, including its white quiet zone. */
suspend fun sharePng(context: Context, bitmap: Bitmap, title: String = context.getString(R.string.share_share)) {
    val uri = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "shared").apply { mkdirs() }.resolve("army-knife-code.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }
    context.startActivity(Intent.createChooser(send, title))
}

/**
 * The share glyph at a tool's result: plain, without a button shape; a tap opens Copy and
 * Share… for the page's whole result as text. [text] is built only when tapped; [enabled] false
 * (or an empty text) means there is nothing yet, and the glyph is dimmed.
 */
@Composable
fun ShareGlyph(modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = appColors.muted, size: Dp = 44.dp, text: () -> String?) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf("") }
    val nothing = stringResource(R.string.share_nothing)
    Box(modifier) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(50)).alpha(if (enabled) 1f else 0.4f)
                .pressable(label = stringResource(R.string.share_result)) {
                    val t = if (enabled) text()?.trim().orEmpty() else ""
                    if (t.isEmpty()) Toast.makeText(context, nothing, Toast.LENGTH_SHORT).show()
                    else { shown = t; open = true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Share, null, Modifier.size(20.dp), tint = tint)
        }
        DropdownMenu(open, { open = false }, containerColor = appColors.surface) {
            DropdownMenuItem(
                { Text(stringResource(R.string.share_copy), style = AppType.button.copy(fontSize = 16.sp), color = appColors.text) },
                { open = false; copyText(context, shown) },
                leadingIcon = { Icon(AppIcons.Copy, null, tint = appColors.text) },
            )
            DropdownMenuItem(
                { Text(stringResource(R.string.share_share), style = AppType.button.copy(fontSize = 16.sp), color = appColors.text) },
                { open = false; shareText(context, shown) },
                leadingIcon = { Icon(AppIcons.Share, null, tint = appColors.text) },
            )
        }
    }
}

/** What was just copied by holding a result; [CopiedBar] shows it with Share. */
object CopiedNotice {
    private val _text = MutableStateFlow<Pair<String, Long>?>(null)
    val text = _text.asStateFlow()
    fun show(text: String) { _text.value = text to System.nanoTime() }
    fun hide() { _text.value = null }
}

/**
 * Holding this copies [text] (one result: "26.218757 mi"); the element dips while held, the phone
 * ticks, and below Android 13 [CopiedBar] offers to share it (from 13 on the system's preview does). A tap, if [onClick] is given, still does its own thing.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.holdToCopy(onClick: (() -> Unit)? = null, onClickLabel: String? = null, text: () -> String?): Modifier = composed {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "hold")
    val label = stringResource(R.string.share_copy)
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick ?: {},
            onClickLabel = onClickLabel,
            onLongClickLabel = label,
            onLongClick = {
                val t = text()?.trim().orEmpty()
                if (t.isNotEmpty()) {
                    Vibration.click()
                    copyText(context, t, toast = false)
                    if (!systemConfirmsCopy) CopiedNotice.show(t)
                }
            },
        )
}

/** The bar after holding a result: "Copied · 26.2188 mi" and Share, gone after a few seconds. Hosted once, over every screen. */
@Composable
fun BoxScope.CopiedBar() {
    val context = LocalContext.current
    var current by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val notice by CopiedNotice.text.collectAsStateWithLifecycle()
    LaunchedEffect(notice) {
        if (notice != null) {
            current = notice
            delay(4000)
            CopiedNotice.hide()
        }
    }
    AnimatedVisibility(
        notice != null,
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp, start = 16.dp, end = 16.dp),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val text = current?.first.orEmpty()
        Row(
            Modifier.height(48.dp).widthIn(max = 420.dp).shadow(8.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF2A2B2E)).padding(start = 16.dp, end = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.share_copied) + " · " + text.lineSequence().first(),
                style = AppType.label, color = Color(0xFFF1EFEA), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Row(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                    .pressable(label = stringResource(R.string.share_share)) { CopiedNotice.hide(); shareText(context, text) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(AppIcons.Share, null, Modifier.size(16.dp), tint = Color(0xFFE8D9C4))
                Text(stringResource(R.string.share_share).trimEnd('…', ' '), style = AppType.button, color = Color(0xFFE8D9C4))
            }
        }
    }
}
