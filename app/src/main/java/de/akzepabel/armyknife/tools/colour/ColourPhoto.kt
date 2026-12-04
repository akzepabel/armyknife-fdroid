package de.akzepabel.armyknife.tools.colour

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private fun decodePhoto(context: android.content.Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = generateSequence(1) { it * 2 }.first { bounds.outWidth / it <= 1600 && bounds.outHeight / it <= 1600 }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val orientation = resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } ?: ExifInterface.ORIENTATION_NORMAL
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postScale(-1f, 1f); postRotate(90f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { postScale(-1f, 1f); postRotate(270f) }
        }
    }
    // With nothing to turn (most files have no orientation at all), createBitmap hands back the same bitmap.
    val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (turned !== bitmap) bitmap.recycle()
    return turned
}

internal fun Bitmap.balanced(balance: WhiteBalance): Bitmap {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    balance.apply(pixels)
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

/** Says what to tap while a white balance waits for its reference. */
@Composable
internal fun BalanceHint(refused: Boolean, modifier: Modifier = Modifier) {
    Text(stringResource(if (refused) R.string.colour_balance_refused else R.string.colour_balance_hint), modifier.padding(12.dp)
        .clip(RoundedCornerShape(12.dp)).background(appColors.surface).padding(horizontal = 12.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = AppType.label, color = appColors.text)
}

@Composable
internal fun RowScope.BalanceButton(on: Boolean, armed: Boolean, onClick: () -> Unit) {
    val active = on || armed
    PillButton(stringResource(when { on -> R.string.colour_balance_off; armed -> R.string.colour_balance_cancel; else -> R.string.colour_balance }), onClick,
        Modifier.weight(1f), if (active) ToolPalettes.Colours.accent else appColors.surface, if (active) ToolPalettes.Colours.onAccent else appColors.text, sidePadding = 12.dp)
}

@Composable
fun ColourPhoto(onChange: (Rgb) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var balance by remember { mutableStateOf<WhiteBalance?>(null) }
    var balanced by remember { mutableStateOf<Bitmap?>(null) }
    var armed by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    var point by remember { mutableStateOf(Offset(.5f, .5f)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked -> if (picked != null) uri = picked }
    LaunchedEffect(uri) {
        balance = null; balanced = null; armed = false; refused = false
        bitmap = uri?.let { withContext(Dispatchers.IO) { runCatching { decodePhoto(context, it) }.getOrNull() } }
        bitmap?.let { onChange(samplePatch(it, .5, .5)) }
        point = Offset(.5f, .5f)
    }
    LaunchedEffect(bitmap, balance) {
        val source = bitmap; val current = balance
        balanced = if (source != null && current != null) withContext(Dispatchers.Default) { runCatching { source.balanced(current) }.getOrNull() } else null
        if (current != null) {
            if (balanced == null) balance = null
            (balanced ?: source)?.let { onChange(samplePatch(it, point.x.toDouble(), point.y.toDouble())) }
        }
    }
    val choose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    var width by remember { mutableIntStateOf(1) }; var height by remember { mutableIntStateOf(1) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val shown = balanced ?: bitmap
        if (shown == null) {
            Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Photo, null, Modifier.size(48.dp), tint = appColors.muted)
            }
        } else {
            fun pick(pos: Offset) {
                val scale = minOf(width.toFloat() / shown.width, height.toFloat() / shown.height)
                val drawnW = shown.width * scale; val drawnH = shown.height * scale
                val x = ((pos.x - (width - drawnW)/2) / drawnW).coerceIn(0f, 1f)
                val y = ((pos.y - (height - drawnH)/2) / drawnH).coerceIn(0f, 1f)
                point = Offset(x, y)
                onChange(samplePatch(shown, x.toDouble(), y.toDouble()))
            }
            fun takeReference() {
                val found = WhiteBalance.from(samplePatch(shown, point.x.toDouble(), point.y.toDouble()))
                refused = found == null
                if (found != null) { balance = found; armed = false }
            }
            Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                .onSizeChanged { width = it.width; height = it.height }
                .pointerInput(shown) { detectTapGestures { pick(it); if (armed) takeReference() } }
                .pointerInput(shown) { detectDragGestures(onDragEnd = { if (armed) takeReference() }) { change, _ -> pick(change.position); change.consume() } }, contentAlignment = Alignment.Center) {
                Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                val scale = minOf(width.toFloat()/shown.width, height.toFloat()/shown.height)
                val px = (width - shown.width*scale)/2 + point.x*shown.width*scale
                val py = (height - shown.height*scale)/2 + point.y*shown.height*scale
                AimRing(Modifier.align(Alignment.TopStart).offset { IntOffset(px.roundToInt()-22.dp.roundToPx(), py.roundToInt()-22.dp.roundToPx()) })
                if (armed) BalanceHint(refused, Modifier.align(Alignment.TopCenter))
            }
        }
        if (shown == null) PillButton(stringResource(R.string.colour_choose_photo), choose, Modifier.fillMaxWidth(), ToolPalettes.Colours.accent, ToolPalettes.Colours.onAccent)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(stringResource(R.string.colour_another_photo), choose, Modifier.weight(1f), appColors.surface, appColors.text, sidePadding = 12.dp)
            BalanceButton(balance != null, armed) {
                when {
                    balance != null -> {
                        balance = null
                        bitmap?.let { onChange(samplePatch(it, point.x.toDouble(), point.y.toDouble())) }
                    }
                    armed -> { armed = false; refused = false }
                    else -> armed = true
                }
            }
        }
    }
}
