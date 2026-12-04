package de.akzepabel.armyknife.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.lookup.UnicodeFonts
import de.akzepabel.armyknife.tools.timer.TimerSound
import de.akzepabel.armyknife.tools.timer.TimerSoundPreview
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** A settings sub-page: the shared header, then [content] scrolling below it. */
@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(
            Modifier.weight(1f).padding(top = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

/** The build-generated entry for the installed minor version, presented as plain text. */
@Composable
fun WhatsNewScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val section = remember(language) { context.assets.open("whatsnew/${if (language == "de") "de" else "en"}.md").bufferedReader().use { it.readText() } }
    val lines = remember(section) {
        val result = mutableListOf<Pair<Int, String>>()
        section.lineSequence().forEach { raw ->
            val trimmed = raw.trim()
            when {
                trimmed.startsWith("## ") -> result += 0 to trimmed.removePrefix("## ")
                trimmed.startsWith("- ") -> result += (if (raw.startsWith("  ")) 2 else 1) to trimmed.removePrefix("- ")
                trimmed.isNotEmpty() && result.isNotEmpty() -> {
                    val last = result.removeAt(result.lastIndex)
                    result += last.first to (last.second + " " + trimmed)
                }
            }
        }
        result.map { (level, value) -> level to value.replace("**", "") }
    }
    SettingsPage(stringResource(R.string.whats_new), onBack) {
        lines.forEach { (level, text) ->
            Text(if (level == 0) text else "• $text",
                style = if (level == 0) AppType.title else AppType.body,
                color = appColors.text,
                modifier = Modifier.padding(start = if (level == 2) 32.dp else if (level == 1) 16.dp else 0.dp,
                    bottom = if (level == 0) 8.dp else 4.dp))
        }
    }
}

/** What a finished timer rings with; tapping one chooses it and plays a few seconds of it. */
@Composable
fun TimerSoundScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var current by remember { mutableStateOf(TimerSound.get(context)) }
    val preview = remember { TimerSoundPreview(context) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    SettingsPage(stringResource(R.string.timer_sound), onBack) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(vertical = 8.dp)) {
            TimerSound.entries.forEach { sound ->
                val on = sound == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .pressable(role = Role.RadioButton, label = stringResource(sound.label)) {
                            current = sound
                            TimerSound.set(context, sound)
                            preview.play(sound)
                        }
                        .semantics { selected = on }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(sound.label), style = AppType.body, color = appColors.text, modifier = Modifier.weight(1f))
                    if (on) Icon(AppIcons.Check, null, Modifier.size(22.dp), tint = appColors.text)
                }
            }
        }
        Text(
            stringResource(R.string.timer_sound_hint) + "\n" + stringResource(R.string.timer_sound_credit),
            style = AppType.small,
            color = appColors.muted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** Loads or removes GNU Unifont, which draws the characters the phone's fonts lack in the Unicode look up. */
@Composable
fun UnicodeFontScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state by UnicodeFonts.state(context).collectAsStateWithLifecycle()
    val megabytes = unicodeFontMegabytes()
    SettingsPage(stringResource(R.string.unicode_font), onBack) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.unicode_font_hint), style = AppType.body.copy(fontSize = 14.sp, lineHeight = 19.sp), color = appColors.muted)
            when (val s = state) {
                is UnicodeFonts.State.Loading -> Text(
                    stringResource(R.string.unicode_font_loading, (100 * s.done / UnicodeFonts.totalBytes).toInt()),
                    style = AppType.button,
                    color = appColors.text,
                )
                UnicodeFonts.State.Installed -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.unicode_font_installed, megabytes), style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f))
                    PillButton(stringResource(R.string.unicode_font_delete), onClick = { UnicodeFonts.delete(context) }, container = appColors.background, content = appColors.text, height = 44.dp, sidePadding = 16.dp)
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s == UnicodeFonts.State.Failed) Text(stringResource(R.string.unicode_font_failed), style = AppType.small, color = appColors.text)
                    PillButton(stringResource(R.string.unicode_font_load, megabytes), onClick = { UnicodeFonts.download(context) }, height = 48.dp, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Text(stringResource(R.string.unicode_font_credit), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** The font's download size in MB, in the app's number format. */
@Composable
internal fun unicodeFontMegabytes(): String =
    String.format(LocalConfiguration.current.locales[0], "%.1f", UnicodeFonts.totalBytes / 1e6)
