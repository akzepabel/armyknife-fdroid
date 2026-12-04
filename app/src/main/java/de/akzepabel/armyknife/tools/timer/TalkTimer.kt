package de.akzepabel.armyknife.tools.timer

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.Immersive
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Stepper
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Date

/** A presentation board on a stand. */
internal val TalkIcon: ImageVector by lazy {
    ImageVector.Builder("talk", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString("M3 4h18 M4.5 4v10a1 1 0 0 0 1 1h13a1 1 0 0 0 1-1V4 M12 15v4 M8 21l4-2 4 2 M8 11l3-3 2 2 3-3").toNodes(),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

// The full screen's colours: each passes 4.5:1 with its text, so the small line under the time reads too.
private val FullGreen = Color(0xFF197A42)
private val FullYellow = Color(0xFFF5C518)
private val FullRed = Color(0xFFD7263D)
private val FullOver = Color(0xFF7A0F1C)

private fun fullColors(phase: TalkPhase): Pair<Color, Color> = when (phase) {
    TalkPhase.Main -> FullGreen to Color.White
    TalkPhase.First -> FullYellow to Color(0xFF1A1400)
    TalkPhase.Last -> FullRed to Color.White
    TalkPhase.Over -> FullOver to Color.White
}

private data class TalkCardColors(val bg: Color, val ink: Color, val soft: Color, val arc: Color, val button: Color, val onButton: Color)

@Composable
private fun cardColors(phase: TalkPhase, paused: Boolean): TalkCardColors {
    val dark = appColors.isDark
    if (paused) return TalkCardColors(appColors.surface, appColors.text, appColors.text.copy(alpha = 0.10f), appColors.text.copy(alpha = 0.35f), appColors.surface2, appColors.text)
    return when (phase) {
        TalkPhase.Main -> if (dark) Color(0xFF8FD9AE).let { TalkCardColors(Color(0xFF16301F), it, it.copy(alpha = 0.14f), Color(0xFF4FB37C), Color(0xFF4FB37C), Color(0xFF0E2216)) }
            else Color(0xFF1F5A3A).let { TalkCardColors(Color(0xFFD9EEDF), it, it.copy(alpha = 0.10f), FullGreen, FullGreen, Color.White) }
        TalkPhase.First -> if (dark) Color(0xFFFFD95C).let { TalkCardColors(Color(0xFF3A3010), it, it.copy(alpha = 0.14f), FullYellow, FullYellow, Color(0xFF1A1400)) }
            else Color(0xFF5C4300).let { TalkCardColors(Color(0xFFFFF1BF), it, it.copy(alpha = 0.10f), Color(0xFFC99A00), FullYellow, Color(0xFF1A1400)) }
        TalkPhase.Last -> if (dark) Color(0xFFFF9AA6).let { TalkCardColors(Color(0xFF3D1418), it, it.copy(alpha = 0.14f), Color(0xFFE5485C), Color(0xFFE5485C), Color.White) }
            else Color(0xFF8A1424).let { TalkCardColors(Color(0xFFFBD9DC), it, it.copy(alpha = 0.10f), FullRed, FullRed, Color.White) }
        TalkPhase.Over -> TalkCardColors(FullOver, Color.White, Color.White.copy(alpha = 0.18f), Color.White, Color.White, FullOver)
    }
}

/** "+1:23": time past the end, counted in whole seconds. */
private fun formatOver(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    return if (h > 0) "+%d:%02d:%02d".format(h, m, s) else "+%d:%02d".format(m, s)
}

private fun talkTime(t: TimerItem, now: Long) =
    if (t.talkPhase(now) == TalkPhase.Over && t.running) formatOver(t.overMs(now)) else formatCountdown(t.remaining(now))

/** The three parts of the talk as one bar, with a mark where it stands now. */
@Composable
private fun PhaseBar(t: TimerItem, talk: Talk, now: Long, height: Int, mark: Color, modifier: Modifier = Modifier) {
    val total = t.totalMs.coerceAtLeast(1)
    val main = (total - talk.firstMs).coerceAtLeast(0)
    val first = (talk.firstMs - talk.lastMs).coerceAtLeast(0)
    val done = ((total - t.remaining(now)).toFloat() / total).coerceIn(0f, 1f)
    BoxWithConstraints(modifier.fillMaxWidth().height((height * 2).dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Outlined in the text colour: the part in the screen's own colour would vanish otherwise.
        Row(Modifier.fillMaxWidth().height(height.dp).border(2.dp, mark.copy(alpha = 0.6f), RoundedCornerShape(height.dp / 2)).padding(2.dp).clip(RoundedCornerShape(height.dp / 2))) {
            if (main > 0) Box(Modifier.weight(main.toFloat()).fillMaxSize().background(FullGreen))
            if (first > 0) Box(Modifier.weight(first.toFloat()).fillMaxSize().background(FullYellow))
            if (talk.lastMs > 0) Box(Modifier.weight(talk.lastMs.toFloat()).fillMaxSize().background(FullRed))
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = (maxWidth - 4.dp) * done)
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(mark),
        )
    }
}

/** What the talk says under its time: the next warning and the end, or that it's over. */
@Composable
private fun talkLines(t: TimerItem, talk: Talk, now: Long): Pair<String, String?> {
    val context = LocalContext.current
    val fmt = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    if (!t.running) return stringResource(R.string.timer_paused) to null
    val end = t.endsAt!!
    val endText = fmt.format(Date(end))
    return when (t.talkPhase(now)) {
        TalkPhase.Main -> stringResource(R.string.talk_first_at, fmt.format(Date(end - talk.firstMs))) to stringResource(R.string.talk_end_at, endText)
        TalkPhase.First -> stringResource(R.string.talk_last_at, fmt.format(Date(end - talk.lastMs))) to stringResource(R.string.talk_end_at, endText)
        TalkPhase.Last -> stringResource(R.string.talk_end_at, endText) to null
        TalkPhase.Over -> stringResource(R.string.talk_over) to stringResource(R.string.talk_ended_at, endText)
    }
}

/** Speaking time and the two warnings, then Start. Starts from the lengths used last time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TalkSheet(onDismiss: () -> Unit, onStart: (Long, Talk) -> Unit) {
    val saved = remember { TimerRepository.talkPlan }
    var total by rememberSaveable { mutableStateOf((saved.first / 60_000).toInt()) }
    var first by rememberSaveable { mutableStateOf((saved.second.firstMs / 60_000).toInt()) }
    var last by rememberSaveable { mutableStateOf((saved.second.lastMs / 60_000).toInt()) }
    // Keep the order: last warning < first warning < speaking time.
    fun fix() {
        total = total.coerceIn(3, 180)
        first = first.coerceIn(2, total - 1)
        last = last.coerceIn(1, first - 1)
    }
    val palette = ToolPalettes.Timer
    val min = 60_000L
    val before = { m: Int -> formatDuration(m * min) }

    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.background) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.talk), style = AppType.screenTitle, color = appColors.text)
            Stepper(stringResource(R.string.talk_length), formatDuration(total * min), palette, { total -= 1; fix() }, { total += 1; fix() }, Modifier.fillMaxWidth())
            Stepper(stringResource(R.string.talk_first), stringResource(R.string.talk_before, before(first)), palette, { first -= 1; fix() }, { first += 1; if (first >= total) total = first + 1; fix() }, Modifier.fillMaxWidth())
            Stepper(stringResource(R.string.talk_last), stringResource(R.string.talk_before, before(last)), palette, { last -= 1; fix() }, { last += 1; if (last >= first) first = last + 1; if (first >= total) total = first + 1; fix() }, Modifier.fillMaxWidth())
            // The split, drawn in the colours the screen will take.
            Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp)).clearAndSetSemantics {}) {
                listOf(Triple(total - first, FullGreen, Color.White), Triple(first - last, FullYellow, Color(0xFF1A1400)), Triple(last, FullRed, Color.White)).forEach { (m, bg, fg) ->
                    if (m > 0) Box(Modifier.weight(m.toFloat()).fillMaxSize().background(bg), contentAlignment = Alignment.Center) {
                        Text(m.toString(), style = AppType.small, color = fg, maxLines = 1)
                    }
                }
            }
            PillButton(
                stringResource(R.string.action_start), { onStart(total * min, Talk(first * min, last * min)) },
                Modifier.fillMaxWidth(), container = palette.accent, content = Color.White, icon = AppIcons.Play,
            )
        }
    }
}

/** A talk timer on page 2, tinted by its phase. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TalkCard(t: TimerItem, talk: Talk, now: Long, onFull: () -> Unit, modifier: Modifier = Modifier) {
    val phase = t.talkPhase(now)
    val c = cardColors(phase, !t.running)
    val removeLabel = stringResource(R.string.timer_remove)
    val shape = RoundedCornerShape(28.dp)
    val dismiss = rememberSwipeToDismissBoxState()
    val (line1, line2) = talkLines(t, talk, now)
    val ofText = stringResource(R.string.timer_of, formatDuration(t.totalMs))

    SwipeToDismissBox(
        dismiss,
        modifier = modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(removeLabel) { TimerRepository.remove(t.id); true })
        },
        enableDismissFromStartToEnd = false,
        onDismiss = { TimerRepository.remove(t.id) },
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().clip(shape).background(appColors.surface2).padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Close, removeLabel, Modifier.size(24.dp), tint = appColors.muted)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(c.bg).padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.talk), style = AppType.tileTitle, color = c.ink, maxLines = 1)
                FitText(talkTime(t, now), style = AppType.numeric.copy(fontSize = 40.sp), color = c.ink, minSize = 24.sp)
                PhaseBar(t, talk, now, 8, c.ink, Modifier.padding(vertical = 4.dp))
                Text(line1, style = AppType.label, color = c.ink)
                // Over time "Ende war …" says enough; with the length beside it the line would wrap.
                Text(listOfNotNull(line2, ofText.takeIf { phase != TalkPhase.Over || !t.running }).joinToString(" · "), style = AppType.label, color = c.ink.copy(alpha = 0.75f))
                Row(
                    Modifier
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(c.soft)
                        .pressable(onClick = onFull)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(AppIcons.FullScreen, null, Modifier.size(16.dp), tint = c.ink)
                    Text(stringResource(R.string.talk_full), style = AppType.button.copy(fontSize = 14.sp), color = c.ink, maxLines = 1)
                }
            }
            Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                val over = phase == TalkPhase.Over && t.running
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(c.soft, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(c.arc, -90f, 360f * (if (over) 1f else t.progress(now)), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                // Over time there is nothing to pause: the ring only shows it has run out.
                if (!over) CircleIconButton(
                    if (t.running) AppIcons.Pause else AppIcons.Play,
                    stringResource(if (t.running) R.string.action_pause else R.string.action_resume),
                    { if (t.running) TimerRepository.pause(t.id) else TimerRepository.resume(t.id) },
                    size = 56.dp, iconSize = 22.dp, container = c.button, content = c.onButton,
                )
            }
        }
    }
}

/** The talk across the whole screen in its phase colour, readable from the lectern; the screen stays on. */
@Composable
fun TalkFullScreen(id: Long, onBack: () -> Unit) {
    Immersive()
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val state by TimerRepository.state.collectAsStateWithLifecycle()
    val t = state.find(id)
    val talk = t?.talk
    LaunchedEffect(t == null) { if (t == null) onBack() }
    if (t == null || talk == null) return
    val now = rememberTimerNow(state)
    val phase = t.talkPhase(now)
    val (bgTarget, ink) = fullColors(phase)
    val bg by animateColorAsState(bgTarget, label = "talk")
    var controls by rememberSaveable { mutableStateOf(false) }
    val tapLabel = stringResource(if (controls) R.string.sign_controls_hide else R.string.sign_controls_show)
    val (line1, line2) = talkLines(t, talk, now)

    Box(
        Modifier
            .fillMaxSize()
            .background(bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = tapLabel) { controls = !controls }
            .semantics { onClick(tapLabel) { controls = !controls; true } }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
    ) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FitText(talkTime(t, now), style = AppType.numeric.copy(fontSize = 150.sp), color = ink, minSize = 48.sp, textAlign = TextAlign.Center)
            // Each on its own line, so neither breaks mid-phrase.
            Text(line1, style = AppType.body.copy(fontSize = 17.sp), color = ink, textAlign = TextAlign.Center)
            if (line2 != null) Text(line2, style = AppType.body.copy(fontSize = 17.sp), color = ink.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PhaseBar(t, talk, now, 12, ink)
            if (controls) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xD9111214)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val over = phase == TalkPhase.Over && t.running
                    if (!over) PillButton(
                        stringResource(if (t.running) R.string.action_pause else R.string.action_resume),
                        { if (t.running) TimerRepository.pause(t.id) else TimerRepository.resume(t.id) },
                        Modifier.weight(1f), container = Color(0xFF26282C), content = Color(0xFFF1EFEA),
                        icon = if (t.running) AppIcons.Pause else AppIcons.Play,
                    )
                    PillButton(stringResource(R.string.talk_to_list), onBack, Modifier.weight(1f), container = Color(0xFF26282C), content = Color(0xFFF1EFEA))
                }
            }
        }
    }
}
