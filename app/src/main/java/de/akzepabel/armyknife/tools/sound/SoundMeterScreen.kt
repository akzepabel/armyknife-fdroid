package de.akzepabel.armyknife.tools.sound

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.ui.components.ToolPicture
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private val Palette get() = ToolPalettes.Sound

/** The scale: quiet rooms to concerts. */
private const val LOW = 30.0
private const val HIGH = 120.0

/** Long exposure above this harms hearing. */
private const val HARMFUL = 85.0

/** How many readings the curve shows: the last 30 seconds. */
private const val HISTORY = 30 * READINGS_PER_SECOND

@StringRes
private fun likeFor(db: Double) = when {
    db < 35 -> R.string.sound_like_whisper
    db < 50 -> R.string.sound_like_quiet
    db < 65 -> R.string.sound_like_talk
    db < 78 -> R.string.sound_like_street
    db < HARMFUL -> R.string.sound_like_traffic
    else -> R.string.sound_harmful
}

private fun scale(db: Double) = ((db - LOW) / (HIGH - LOW)).coerceIn(0.0, 1.0).toFloat()

/** Sound level in dB(A): now, min, energy average and max since the start or reset, the last 30 s, the strongest tone. */
@Composable
fun SoundMeterScreen(onBack: () -> Unit) {
    KeepScreenOn()
    val context = LocalContext.current
    fun granted() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var asked by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = granted() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!allowed) launcher.launch(Manifest.permission.RECORD_AUDIO) }

    val title = stringResource(R.string.tool_sound)
    if (!allowed) {
        ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                ToolPicture(Tool.SOUND.picture, 96.dp)
                Text(stringResource(R.string.sound_needed), style = AppType.title, color = appColors.text, textAlign = TextAlign.Center)
            }
            PillButton(
                stringResource(if (asked) R.string.camera_open_settings else R.string.sound_allow),
                onClick = {
                    if (asked) {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    } else {
                        launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                container = Palette.accent,
                content = Palette.onAccent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }

    var paused by rememberSaveable { mutableStateOf(false) }
    var now by remember { mutableDoubleStateOf(Double.NaN) }
    var tone by remember { mutableStateOf<Double?>(null) }
    val history = remember { mutableStateListOf<Double>() }
    // since the start or the last reset: min, max and the energy sum for the average
    var min by remember { mutableDoubleStateOf(Double.NaN) }
    var max by remember { mutableDoubleStateOf(Double.NaN) }
    var energy by remember { mutableDoubleStateOf(0.0) }
    var count by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(paused) {
        if (paused) return@LaunchedEffect
        var any = false
        soundReadings(context).collect { r ->
            any = true
            now = r.db
            tone = r.toneHz
            history.add(r.db)
            if (history.size > HISTORY) history.removeAt(0)
            min = if (min.isNaN()) r.db else minOf(min, r.db)
            max = if (max.isNaN()) r.db else maxOf(max, r.db)
            energy += 10.0.pow(r.db / 10)
            count++
        }
        failed = !any
    }

    val dark = appColors.isDark
    val average = if (count > 0) 10 * log10(energy / count) else Double.NaN
    fun shown(db: Double) = if (db.isNaN()) "–" else db.roundToInt().toString()

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // On a short screen a smaller number, a lower graph and tighter gaps keep it all in view.
            val short = maxHeight < 530.dp
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = if (short) 8.dp else 16.dp, bottom = if (short) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 12.dp),
            ) {
                val like = if (now.isNaN()) "" else stringResource(likeFor(now))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.tint(dark)).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)
                        .semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = "${shown(now)} dB(A), $like"
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(shown(now), style = AppType.numeric.copy(fontSize = if (short) 64.sp else 84.sp, lineHeight = if (short) 68.sp else 88.sp), color = appColors.text, modifier = Modifier.alignByBaseline())
                        Text("dB(A)", style = AppType.title, color = Palette.ink(dark), modifier = Modifier.alignByBaseline())
                    }
                    Text(
                        if (failed) stringResource(R.string.sound_no_microphone) else like,
                        style = AppType.button.copy(fontSize = 16.sp),
                        color = Palette.ink(dark),
                    )
                    LevelScale(now, min, max, dark)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat(R.string.sound_min, shown(min), Modifier.weight(1f))
                    Stat(R.string.sound_average, shown(average), Modifier.weight(1f))
                    Stat(R.string.sound_max, shown(max), Modifier.weight(1f))
                }

                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Overline(stringResource(R.string.sound_last_30s), Modifier.weight(1f))
                        Text("${HARMFUL.roundToInt()} dB", style = AppType.small.copy(fontSize = 12.sp), color = harmInk(dark))
                    }
                    History(history, dark, Modifier.fillMaxWidth().height(if (short) 60.dp else 92.dp).padding(top = 8.dp))
                }

                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Wave, null, Modifier.size(22.dp), tint = Palette.accent)
                    Text(stringResource(R.string.sound_tone), style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f))
                    val t = tone
                    Text(
                        if (t == null) stringResource(R.string.sound_no_tone) else stringResource(R.string.sound_tone_value, t.roundToInt(), SoundMath.noteName(t)),
                        style = if (t == null) AppType.label else AppType.numeric.copy(fontSize = 21.sp),
                        color = if (t == null) appColors.muted else appColors.text,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(
                stringResource(R.string.sound_reset),
                onClick = {
                    min = Double.NaN; max = Double.NaN; energy = 0.0; count = 0
                    history.clear()
                },
                container = Palette.tint(dark),
                content = Palette.ink(dark),
                modifier = Modifier.weight(1f),
            )
            PillButton(
                stringResource(if (paused) R.string.sound_go_on else R.string.sound_pause),
                onClick = { paused = !paused },
                container = Palette.accent,
                content = Palette.onAccent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun harmInk(dark: Boolean) = if (dark) Color(0xFFFF8E90) else Color(0xFFB3261E)

/** Green to 70 dB, yellow to 85, red above; the bar is now, the thin ticks min and max. */
@Composable
private fun LevelScale(now: Double, min: Double, max: Double, dark: Boolean) {
    val ok = if (dark) Color(0xFF3A5A3C) else Color(0xFFB9DDB0)
    val loud = if (dark) Color(0xFF7A5A1E) else Color(0xFFF2CF83)
    val harm = if (dark) Color(0xFF7A2A2A) else Color(0xFFF0A3A3)
    val ink = Palette.ink(dark)
    val needle = appColors.text
    Column {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val y = size.height / 2
            val h = 12.dp.toPx()
            val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
            fun x(db: Double) = scale(db) * size.width
            drawRoundRect(harm, Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width, h), r)
            drawRoundRect(loud, Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(x(HARMFUL), h), r)
            drawRoundRect(ok, Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(x(70.0), h), r)
            for (d in listOf(min, max)) if (!d.isNaN()) drawLine(ink.copy(alpha = 0.6f), Offset(x(d), y - 10.dp.toPx()), Offset(x(d), y + 10.dp.toPx()), 2.dp.toPx())
            if (!now.isNaN()) drawRoundRect(needle, Offset(x(now) - 3.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(6.dp.toPx(), size.height), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        }
        // the numbers where they sit on the scale
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            val w = maxWidth
            for (db in listOf(30, 50, 70, 85, 100, 120)) {
                val at = w * scale(db.toDouble())
                val shift = when (db) { 30 -> 0.dp; 120 -> (-24).dp; else -> (-10).dp }
                Text("$db", style = AppType.small.copy(fontSize = 11.sp), color = ink, modifier = Modifier.offset(x = at + shift).width(28.dp))
            }
        }
    }
}

@Composable
private fun Stat(@StringRes label: Int, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(stringResource(label), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1)
        Text(value, style = AppType.numeric.copy(fontSize = 24.sp), color = appColors.text)
    }
}

/** The last 30 seconds as a filled curve, newest on the right, with the 85 dB line dashed. */
@Composable
private fun History(levels: List<Double>, dark: Boolean, modifier: Modifier) {
    val fill = Palette.tint(dark)
    val line = Palette.accent.let { if (dark) Palette.ink(dark) else it }
    val harm = harmInk(dark)
    Canvas(modifier) {
        fun y(db: Double) = size.height - ((db.coerceIn(LOW, 100.0) - LOW) / (100.0 - LOW)).toFloat() * size.height
        val step = size.width / (HISTORY - 1)
        drawLine(harm, Offset(0f, y(HARMFUL)), Offset(size.width, y(HARMFUL)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
        if (levels.size < 2) return@Canvas
        val x0 = size.width - (levels.size - 1) * step
        val curve = Path().apply {
            levels.forEachIndexed { i, d -> if (i == 0) moveTo(x0, y(d)) else lineTo(x0 + i * step, y(d)) }
        }
        val area = Path().apply {
            addPath(curve)
            lineTo(size.width, size.height)
            lineTo(x0, size.height)
            close()
        }
        drawPath(area, fill)
        drawPath(curve, line, style = Stroke(2.5.dp.toPx()))
    }
}
