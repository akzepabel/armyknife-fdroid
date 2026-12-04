package de.akzepabel.armyknife.tools.lookup

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.ui.components.NumberPad
import de.akzepabel.armyknife.ui.components.PadKey
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlin.math.abs

enum class MorseIn { TYPE, TAP, LISTEN }

/** How much of the signal the strip shows, in milliseconds. */
private const val TRACE_MS = 6000L

/** The last few seconds of signal for the strip: on and off stretches, oldest first (on positive, off negative). */
private class Trace {
    val parts = ArrayDeque<Long>()
    var version by mutableIntStateOf(0)

    fun add(on: Boolean, ms: Long) {
        val v = if (on) ms else -ms
        if (parts.isNotEmpty() && (parts.last() > 0) == on) parts[parts.lastIndex] += v else parts.addLast(v)
        var total = parts.sumOf { abs(it) }
        while (parts.size > 1 && total - abs(parts.first()) >= TRACE_MS) total -= abs(parts.removeFirst())
    }

    fun clear() {
        parts.clear()
        version++
    }
}

/**
 * Morse in: dots and dashes typed or pasted, keyed on one big key, or heard by the microphone.
 * Keying and listening learn the speed as they go; the strip shows the signal of the last seconds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.MorseReceivePane() {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val dark = appColors.isDark
    var mode by rememberSaveable { mutableStateOf(runCatching { MorseIn.valueOf(prefs.getString("morse_in", "")!!) }.getOrDefault(MorseIn.TYPE)) }
    var code by rememberSaveable { mutableStateOf("") }
    val keyer = remember { MorseKeyer() }
    var pending by remember { mutableStateOf("") }
    var wpm by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableStateOf<Int?>(null) }
    val trace = remember { Trace() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun add(s: String?) {
        if (s != null) code = (code + s).takeLast(2000)
        pending = keyer.pending
    }
    fun clear() {
        code = ""
        keyer.clear()
        pending = ""
        trace.clear()
    }
    // the last letter goes, or the one being keyed
    fun deleteLetter() {
        if (keyer.pending.isNotEmpty()) keyer.clear()
        else code = code.trimEnd().removeSuffix("/").trimEnd().let { c -> c.substring(0, c.lastIndexOf(' ') + 1) }
        pending = keyer.pending
    }

    Segmented(
        MorseIn.entries,
        mode,
        {
            keyboard?.hide()
            mode = it
            listening = false
            on = false
            keyer.clear()
            pending = ""
            // a letter typed half way ends here, so the next one doesn't run into it
            if (code.isNotBlank() && !code.last().isWhitespace()) code += " "
            prefs.edit { putString("morse_in", it.name) }
        },
        label = { stringResource(when (it) { MorseIn.TYPE -> R.string.morse_in_type; MorseIn.TAP -> R.string.morse_in_tap; MorseIn.LISTEN -> R.string.morse_in_listen }) },
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        height = 48.dp,
    )

    if (mode == MorseIn.TYPE) LookupSearchField(
        code,
        { code = it },
        stringResource(R.string.morse_code_hint),
        modifier = Modifier.padding(top = 12.dp),
        caps = KeyboardCapitalization.None,
        icon = null,
        maxLength = 2000,
        textStyle = AppType.title.copy(letterSpacing = 1.sp),
    )

    // the card: the text, and each letter's code over it
    val letters = Morse.read(code)
    val text = letters.joinToString("") { (c, _) -> (c ?: '?').toString() }
    val shareText = { (text + "\n" + letters.joinToString(" ") { it.second }).takeIf { text.isNotBlank() } }
    Box(Modifier.padding(top = 12.dp)) {
        Row(
            Modifier.holdToCopy { shareText() }.fillMaxWidth().heightIn(min = 128.dp).clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                .padding(start = 16.dp, end = 44.dp, top = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (mode != MorseIn.TYPE) {
                val lamp by animateColorAsState(if (on) Color(0xFFFFF6D6) else if (dark) Color(0xFF2B2840) else Color(0xFFCFC9E2), label = "lamp")
                Box(
                    Modifier.size(56.dp)
                        .then(if (on) Modifier.shadow(18.dp, CircleShape, ambientColor = Color(0xFFFFD66B), spotColor = Color(0xFFFFD66B)) else Modifier)
                        .clip(CircleShape).background(lamp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val guess = if (pending.isEmpty()) "" else (Morse.charOf(pending) ?: '…').toString()
                Text(
                    text.takeLast(120) + guess,
                    style = AppType.title.copy(fontSize = 28.sp, lineHeight = 34.sp),
                    color = appColors.text,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val shown = letters.filter { it.second != "/" }.takeLast(16).map { (c, s) -> (c ?: '?') to s } +
                        (if (pending.isEmpty()) emptyList() else listOf((Morse.charOf(pending) ?: '…') to pending))
                    shown.forEachIndexed { i, (c, s) ->
                        val alpha = if (c == '?' || (pending.isNotEmpty() && i == shown.lastIndex)) 0.5f else 1f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s, style = AppType.title.copy(fontSize = 16.sp, letterSpacing = 1.5.sp), color = appColors.text.copy(alpha = alpha))
                            Text(c.toString(), style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark).copy(alpha = alpha))
                        }
                    }
                }
            }
        }
        ShareGlyph(enabled = text.isNotBlank(), tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
    }

    if (mode != MorseIn.TYPE) {
        TraceStrip(trace, Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp, end = 4.dp)) {
            Text(
                if (wpm > 0) "≈ " + pluralStringResource(R.plurals.morse_wpm, wpm, wpm) else "",
                style = AppType.label,
                color = appColors.muted,
                modifier = Modifier.weight(1f),
            )
            if (mode == MorseIn.LISTEN && listening) Text(
                pitch?.let { stringResource(R.string.morse_tone_hz, it) } ?: stringResource(R.string.morse_no_tone),
                style = AppType.label,
                color = appColors.muted,
            )
        }
    }

    when (mode) {
        MorseIn.TYPE -> {
            Box(Modifier.weight(1f))
            val key = { label: String, c: Char, description: String -> PadKey(label, c, description = description, digit = true) }
            NumberPad(
                listOf(
                    listOf(key("·", '·', stringResource(R.string.morse_dot)), key("−", '−', stringResource(R.string.morse_dash)), PadKey("⌫", '<', description = stringResource(R.string.key_delete))),
                    listOf(PadKey("␣", ' ', description = stringResource(R.string.morse_next_letter)), PadKey("/", '/', description = stringResource(R.string.morse_next_word)), PadKey("AC", '∅', description = stringResource(R.string.key_clear))),
                ),
                onKey = { k ->
                    code = when (k) {
                        '∅' -> ""
                        '<' -> if (code.endsWith(" / ")) code.dropLast(2) else code.dropLast(1)
                        ' ' -> if (code.isBlank()) "" else code.trimEnd() + " "
                        '/' -> if (code.isBlank()) "" else code.trimEnd().removeSuffix("/").trimEnd() + " / "
                        else -> code + k
                    }
                },
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        MorseIn.TAP -> {
            var upAt by remember { mutableLongStateOf(0L) }
            // the silence after a mark ends the letter, then the word; the strip moves on
            LaunchedEffect(Unit) {
                var last = SystemClock.uptimeMillis()
                while (true) {
                    delay(20)
                    val now = SystemClock.uptimeMillis()
                    if (on || upAt > 0) trace.add(on, now - last)
                    if (!on && upAt > 0) add(keyer.silence(now - upAt))
                    last = now
                    trace.version++
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallKey("AC", stringResource(R.string.key_clear), Modifier.weight(1f)) { clear() }
                SmallKey("⌫", stringResource(R.string.key_delete), Modifier.weight(1f)) { deleteLetter() }
            }
            val keyName = stringResource(R.string.morse_key)
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 140.dp)
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(if (on) LookupPalette.accent else LookupPalette.tint(dark))
                    .semantics { contentDescription = keyName; role = Role.Button }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            on = true
                            val up = waitForUpOrCancellation()?.uptimeMillis ?: SystemClock.uptimeMillis()
                            on = false
                            upAt = up
                            add(keyer.mark(up - down.uptimeMillis))
                            wpm = keyer.wpm
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                val ink = if (on) LookupPalette.onAccent else LookupPalette.ink(dark)
                Text("·  −", style = AppType.title.copy(fontSize = 40.sp, letterSpacing = 6.sp), color = ink)
                Text(stringResource(R.string.morse_key_how), style = AppType.button, color = ink)
            }
        }

        MorseIn.LISTEN -> {
            fun granted() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            var asked by remember { mutableStateOf(false) }
            var denied by remember { mutableStateOf(false) }
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                listening = it
                denied = !it
                asked = true
            }
            if (listening) {
                KeepScreenOn()
                LaunchedEffect(Unit) {
                    var onMs = 0L
                    var offMs = 0L
                    var frames = 0
                    try {
                        toneFrames(context).collect { f ->
                            trace.add(f.on, 10)
                            if (f.on) {
                                onMs += 10
                                offMs = 0
                            } else {
                                if (onMs > 0) {
                                    add(keyer.mark(onMs))
                                    wpm = keyer.wpm
                                    onMs = 0
                                }
                                offMs += 10
                                add(keyer.silence(offMs))
                            }
                            on = f.on
                            // the meter and strip move 20 times a second
                            if (++frames % 5 == 0) {
                                level = f.level
                                pitch = f.pitchHz
                                trace.version++
                            }
                        }
                    } finally {
                        on = false
                        level = 0f
                    }
                    // the microphone couldn't be opened, or stopped
                    listening = false
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.morse_level), style = AppType.label, color = appColors.muted)
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(appColors.surface2)) {
                    Box(Modifier.fillMaxWidth(if (listening) level else 0f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (on) LookupPalette.accent else appColors.muted))
                }
            }
            if (denied) Text(
                stringResource(R.string.sound_needed),
                style = AppType.small,
                color = appColors.muted,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
            )
            Box(Modifier.weight(1f))
            PillButton(
                stringResource(if (listening) R.string.action_stop else if (denied && asked) R.string.camera_open_settings else R.string.morse_listen),
                onClick = {
                    when {
                        listening -> listening = false
                        granted() -> { denied = false; listening = true }
                        denied && asked -> context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        else -> launcher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                container = if (listening) appColors.text else LookupPalette.accent,
                content = if (listening) appColors.background else LookupPalette.onAccent,
                height = 64.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

/** The signal of the last seconds as bars, the newest at the right. */
@Composable
private fun TraceStrip(trace: Trace, modifier: Modifier) {
    val bar = LookupPalette.accent
    Canvas(modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp)).background(appColors.surface)) {
        trace.version
        val perMs = size.width / TRACE_MS
        var x = size.width
        val h = 12.dp.toPx()
        for (i in trace.parts.indices.reversed()) {
            val ms = trace.parts[i]
            val w = abs(ms) * perMs
            x -= w
            if (ms > 0) drawRoundRect(bar, Offset(x, (size.height - h) / 2), Size(w.coerceAtLeast(2f), h), CornerRadius(3.dp.toPx()))
            if (x < 0) break
        }
    }
}

@Composable
private fun SmallKey(label: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(appColors.surface).pressable(onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppType.button.copy(fontSize = 16.sp), color = appColors.text)
    }
}
