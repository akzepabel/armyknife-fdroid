package de.akzepabel.armyknife.tools.stopwatch

import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.text.localizeDecimal
import androidx.compose.ui.platform.LocalResources
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextAlign
import de.akzepabel.armyknife.tools.timer.rememberStartWithPermission
import de.akzepabel.armyknife.tools.HandleVolumeKeys
import de.akzepabel.armyknife.tools.KeepScreenOn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import de.akzepabel.armyknife.ui.components.Vibration

@Composable
fun StopwatchScreen(onBack: () -> Unit) {
    val state by StopwatchStore.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(StopwatchStore.now()) }
    LaunchedEffect(state.running) {
        now = StopwatchStore.now()
        while (state.running) withFrameMillis { now = StopwatchStore.now() }
    }
    val palette = ToolPalettes.Stopwatch
    val dark = appColors.isDark
    KeepScreenOn()
    // The notification needs permission (Android 13+); asked for when the stopwatch first starts.
    val startWithPermission = rememberStartWithPermission()
    fun toggle() {
        Vibration.heavy()
        if (StopwatchStore.state.value.running) StopwatchStore.toggle() else startWithPermission { StopwatchStore.toggle() }
    }
    // Volume up takes a lap, volume down starts and stops: timing without looking.
    HandleVolumeKeys { up ->
        if (up) { if (StopwatchStore.state.value.running) { Vibration.tick(); StopwatchStore.lap() } } else toggle()
    }

    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    // the time and the laps, for the glyph in the time card
    val shareAll = {
        val s = StopwatchStore.state.value
        val totals = s.laps.runningReduce(Long::plus)
        (listOf(localizeDecimal(formatStopwatch(s.elapsed(StopwatchStore.now())), sep)) + s.laps.indices.map { i ->
            res.getString(R.string.stopwatch_lap, i + 1) + ": " + localizeDecimal(formatStopwatch(s.laps[i]), sep) + " (" + localizeDecimal(formatStopwatch(totals[i]), sep) + ")"
        }).joinToString("\n")
    }
    ToolScaffold(stringResource(R.string.tool_stopwatch), onBack, header = { HeaderTitle(stringResource(R.string.tool_stopwatch)) }) {
        val text = formatStopwatch(state.elapsed(now))
        Box(Modifier.padding(top = 16.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                // holding the card copies the time
                .holdToCopy { localizeDecimal(formatStopwatch(StopwatchStore.state.value.elapsed(StopwatchStore.now())), sep) }
                .height(210.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(palette.tint(dark)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Text(
                buildAnnotatedString {
                    append(localized(text.dropLast(3)))
                    withStyle(SpanStyle(fontSize = 40.sp)) { append(localized(text.takeLast(3))) }
                },
                style = AppType.numeric.copy(fontSize = if (text.length > 8) 58.sp else 72.sp),
                color = palette.ink(dark),
            )
            if (state.elapsed(now) > 0) {
                Text(
                    stringResource(R.string.stopwatch_lap_running, state.laps.size + 1, localized(formatStopwatch(state.currentLap(now)))),
                    style = AppType.button,
                    color = palette.ink(dark),
                )
            }
        }
        ShareGlyph(enabled = state.accumulatedMs > 0 || state.running, tint = palette.ink(dark), modifier = Modifier.align(Alignment.TopEnd).padding(8.dp), text = shareAll)
        }

        if (state.laps.isEmpty()) Spacer(Modifier.weight(1f)) else {
            // Each row carries its own lap, newest first: a row never looks a lap up by index in
            // a list that may have changed under it (that crashed when a lap was taken mid-frame).
            val fastest = state.fastestLap
            val slowest = state.slowestLap
            val rows = state.laps.runningReduce(Long::plus).let { totals -> state.laps.indices.map { Triple(it, state.laps[it], totals[it]) }.reversed() }
            LazyColumn(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(appColors.surface)
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                items(rows, key = { it.first }) { (i, ms, total) ->
                    LapRow(i, ms, total, fastest = i == fastest, slowest = i == slowest)
                    if (i > 0) HorizontalDivider(color = appColors.surface2)
                }
            }
        }

        // The hint explains the buttons, so it sits right above them.
        Text(stringResource(R.string.stopwatch_keys_hint), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val idle = !state.running && state.elapsed(now) == 0L
            PillButton(
                text = stringResource(if (state.running) R.string.action_lap else R.string.action_reset),
                onClick = {
                    Vibration.tick()
                    if (state.running) StopwatchStore.lap() else StopwatchStore.reset()
                },
                container = appColors.surface2,
                content = if (idle) appColors.muted else appColors.text,
                enabled = !idle,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = stringResource(if (state.running) R.string.action_stop else if (state.elapsed(now) > 0) R.string.action_resume else R.string.action_start),
                onClick = ::toggle,
                container = if (state.running) appColors.text else palette.accent,
                content = if (state.running) appColors.background else Color.White,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LapRow(index: Int, ms: Long, total: Long, fastest: Boolean, slowest: Boolean) {
    val dark = appColors.isDark
    // Blue/orange rather than green/red, so the two read apart for colour-blind users too.
    val fastColor = if (dark) Color(0xFFA7AFFF) else Color(0xFF3442C9)
    val slowColor = if (dark) Color(0xFFFFB27A) else Color(0xFFB35000)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.stopwatch_lap, index + 1), style = AppType.label.copy(fontSize = 15.sp), color = appColors.muted, maxLines = 1, modifier = Modifier.widthIn(min = 72.dp).padding(end = 8.dp))
        Box(Modifier.weight(1f)) {
            if (fastest || slowest) {
                Text(
                    stringResource(if (fastest) R.string.stopwatch_fastest else R.string.stopwatch_slowest),
                    maxLines = 1,
                    style = AppType.small.copy(fontSize = 12.sp),
                    color = if (fastest) fastColor else slowColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background((if (fastest) fastColor else slowColor).copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                localized(formatStopwatch(ms)),
                style = AppType.title.copy(fontFeatureSettings = "tnum"),
                color = when {
                    fastest -> fastColor
                    slowest -> slowColor
                    else -> appColors.text
                },
            )
            // The time on the clock when this lap ended.
            Text(stringResource(R.string.stopwatch_total, localized(formatStopwatch(total))), style = AppType.small.copy(fontFeatureSettings = "tnum"), color = appColors.muted)
        }
    }
}
