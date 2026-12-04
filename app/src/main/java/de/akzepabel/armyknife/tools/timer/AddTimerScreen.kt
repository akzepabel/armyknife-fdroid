package de.akzepabel.armyknife.tools.timer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

/** Wheels + optional name for an extra timer; it lands on the Timer's second page. */
@Composable
fun AddTimerScreen(onClose: () -> Unit, onStarted: () -> Unit) {
    var ms by rememberSaveable { mutableLongStateOf(10 * 60_000L) }
    var name by rememberSaveable { mutableStateOf("") }
    var keepAsPreset by rememberSaveable { mutableStateOf(false) }
    val startWithPermission = rememberStartWithPermission()
    val coral = ToolPalettes.Timer.accent

    val title = stringResource(R.string.timer_add)
    ToolScaffold(title, onClose, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                TimeWheels(
                    totalMs = ms,
                    onChange = { ms = it },
                    visibleRows = 5,
                    rowHeight = 56.dp,
                    centerSize = 44.sp,
                    sideSize = 26.sp,
                    columnWidth = 96.dp,
                )
            }

            TextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(stringResource(R.string.timer_name_optional), style = AppType.label) },
                placeholder = { Text(stringResource(R.string.timer_name_example), style = AppType.body) },
                singleLine = true,
                textStyle = AppType.body.copy(color = appColors.text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(20.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = appColors.surface,
                    unfocusedContainerColor = appColors.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = coral,
                    focusedLabelColor = ToolPalettes.Timer.ink(appColors.isDark),
                    unfocusedLabelColor = appColors.muted,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val keepLabel = stringResource(R.string.timer_keep_preset)
                // All six places taken: say how to free one rather than silently keep nothing.
                val full = TimerRepository.state.collectAsStateWithLifecycle().value.presetsFull
                Column(Modifier.weight(1f).padding(vertical = 8.dp).padding(end = 12.dp)) {
                    Text(keepLabel, style = AppType.button, color = if (full) appColors.muted else appColors.text)
                    if (full) Text(stringResource(R.string.timer_presets_full), style = AppType.small, color = appColors.muted)
                }
                AppSwitch(keepAsPreset && !full, { keepAsPreset = it }, keepLabel, onColor = coral, width = 56.dp, height = 34.dp, enabled = !full)
            }
        }

        val valid = ms > 0
        PillButton(
            if (valid) stringResource(R.string.timer_start_value, formatCountdown(ms) + (if (name.isNotBlank()) " · ${name.trim()}" else "")) else stringResource(R.string.timer_set_time),
            onClick = {
                if (valid) startWithPermission {
                    TimerRepository.addExtra(ms, name)
                    if (keepAsPreset) TimerRepository.addPreset(ms)
                    onStarted()
                }
            },
            container = if (valid) coral else appColors.surface2,
            content = if (valid) Color.White else appColors.muted,
            height = 64.dp,
            icon = AppIcons.Play,
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
