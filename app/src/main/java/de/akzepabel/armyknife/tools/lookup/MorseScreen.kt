package de.akzepabel.armyknife.tools.lookup

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.flashlight.TorchController
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Two tabs. Send: text to Morse, sent by the flashlight, a tone or vibration, the table underneath.
 * Receive: Morse to text (see [MorseReceivePane]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MorseScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val torch by TorchController.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(initial.ifEmpty { "SOS" }) }
    var out by rememberSaveable { mutableStateOf(runCatching { MorseOut.valueOf(prefs.getString("morse_out", "")!!) }.getOrDefault(MorseOut.LIGHT)) }
    var wpm by rememberSaveable { mutableIntStateOf(prefs.getInt("morse_wpm", 12)) }
    // text handed over from a search sends; otherwise the tab last used
    var receive by rememberSaveable { mutableStateOf(initial.isEmpty() && prefs.getBoolean("morse_receive", false)) }
    var lit by remember { mutableStateOf(false) }
    var at by remember { mutableIntStateOf(-1) }
    var job by remember { mutableStateOf<Job?>(null) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val card = rememberCollapsingCard(rememberLazyListState(), text)
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    val dark = appColors.isDark
    val encoded = Morse.encode(text)

    val title = stringResource(R.string.lookup_morse)
    // letters a space apart in the code, words a slash
    // the glyph in the main card and holding the card share this
    val shareOn = text.isNotBlank()
    val shareText: () -> String? = shareText@{
        text.trim() + "\n" + encoded.joinToString(" ") { (c, code) -> if (c == ' ') "/" else code ?: "?" }
    }
    ToolScaffold(title, onBack, header = {
        Segmented(
            listOf(false, true),
            receive,
            { job?.cancel(); keyboard?.hide(); receive = it; prefs.edit { putBoolean("morse_receive", it) } },
            label = { stringResource(if (it) R.string.morse_receive else R.string.morse_send) },
            modifier = Modifier.weight(1f),
            height = 48.dp,
        )
    }) {
        if (receive) {
            MorseReceivePane()
            return@ToolScaffold
        }
        // the text, how it goes out and the speed stay put; its code slides away as the table scrolls up
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            LookupSearchField(text, { job?.cancel(); text = it; card.reveal() }, stringResource(R.string.morse_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Characters)
            CollapsingCardBox(card) {
                Box(Modifier.padding(top = 12.dp)) {
                    Row(
                        Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // The lamp blinks along whatever the signal goes out by
                        val lamp by animateColorAsState(if (lit) Color(0xFFFFF6D6) else if (dark) Color(0xFF2B2840) else Color(0xFFCFC9E2), label = "lamp")
                        Box(
                            Modifier.size(56.dp)
                                .then(if (lit) Modifier.shadow(18.dp, CircleShape, ambientColor = Color(0xFFFFD66B), spotColor = Color(0xFFFFD66B)) else Modifier)
                                .clip(CircleShape).background(lamp),
                        )
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            encoded.forEachIndexed { i, (c, code) ->
                                if (c == ' ') return@forEachIndexed
                                val alpha = if (at < 0 || at == i) 1f else 0.45f
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(code ?: "?", style = AppType.title.copy(fontSize = 24.sp, letterSpacing = 2.sp), color = appColors.text.copy(alpha = alpha))
                                    Text(c.toString(), style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark).copy(alpha = alpha))
                                }
                            }
                        }
                    }
                    ShareGlyph(enabled = shareOn, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
                }
            }
            Segmented(
                MorseOut.entries,
                out,
                { job?.cancel(); out = it; prefs.edit { putString("morse_out", it.name) } },
                label = {
                    stringResource(
                        when (it) {
                            MorseOut.LIGHT -> if (torch.available) R.string.morse_flashlight else R.string.morse_screen
                            MorseOut.SOUND -> R.string.morse_sound
                            MorseOut.VIBRATE -> R.string.morse_vibrate
                        },
                    )
                },
                modifier = Modifier.padding(top = 12.dp),
                height = 48.dp,
            )
            val speed = stringResource(R.string.morse_speed)
            Row(Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(speed, style = AppType.button, color = appColors.text)
                Slider(
                    wpm.toFloat(),
                    { wpm = it.roundToInt(); prefs.edit { putInt("morse_wpm", wpm) } },
                    valueRange = 5f..25f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = LookupPalette.accent,
                        activeTrackColor = LookupPalette.accent,
                        inactiveTrackColor = appColors.surface2,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f).semantics { contentDescription = speed },
                )
                Text(pluralStringResource(R.plurals.morse_wpm, wpm, wpm), style = AppType.label, color = appColors.muted, modifier = Modifier.width(72.dp))
            }
            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Overline(stringResource(R.string.morse_table), Modifier.padding(top = 4.dp)) }
                Morse.letters.entries.chunked(4).forEach { row ->
                    item {
                        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (c, code) ->
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(c.toString(), style = AppType.title.copy(fontSize = 15.sp), color = LookupPalette.ink(dark), modifier = Modifier.width(16.dp))
                                    Text(code, style = AppType.button.copy(letterSpacing = 1.sp), color = appColors.text)
                                }
                            }
                            repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        val canSend = Morse.steps(text).isNotEmpty()
        PillButton(
            when {
                sending -> stringResource(R.string.action_stop)
                else -> stringResource(
                    when (out) {
                        MorseOut.LIGHT -> if (torch.available) R.string.morse_send_light else R.string.morse_send_screen
                        MorseOut.SOUND -> R.string.morse_send_sound
                        MorseOut.VIBRATE -> R.string.morse_send_vibrate
                    },
                )
            },
            onClick = {
                if (sending) job?.cancel()
                else if (canSend) {
                    sending = true
                    job = scope.launch { sendMorse(text, out, wpm) { on, i -> lit = on; at = i } }.apply { invokeOnCompletion { sending = false } }
                }
            },
            container = if (sending) appColors.text else LookupPalette.accent,
            content = if (sending) appColors.background else LookupPalette.onAccent,
            height = 64.dp,
            icon = if (sending) null else AppIcons.Play,
            enabled = sending || canSend,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}
