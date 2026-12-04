package de.akzepabel.armyknife.tools.timer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Stepper
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

private val Coral get() = ToolPalettes.Timer.accent

/** A tomato with its leaves, in the app's stroke style. */
internal val TomatoIcon: ImageVector by lazy {
    ImageVector.Builder("tomato", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = androidx.compose.ui.graphics.vector.PathParser()
            .parsePathString("M12 8c4.4 0 8 2.6 8 6.3S16.4 21 12 21s-8-2.9-8-6.7S7.6 8 12 8z M8.5 7.5 12 9l3.5-1.5 M12 9V4.5 M12 4.5c1-1 2.2-1.3 3.2-1").toNodes(),
        fill = null,
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()
}

/** What + offers: another timer, the egg timer, a Pomodoro, a talk. */
@Composable
internal fun AddMenu(expanded: Boolean, onDismiss: () -> Unit, onTimer: () -> Unit, onEgg: () -> Unit, onPomo: () -> Unit, onTalk: () -> Unit) {
    DropdownMenu(
        expanded, onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = appColors.surface,
    ) {
        listOf(
            Triple(AppIcons.Timer, R.string.timer_menu_timer, onTimer),
            Triple(AppIcons.Egg, R.string.egg_title, onEgg),
            Triple(TomatoIcon, R.string.pomo, onPomo),
            Triple(TalkIcon, R.string.talk, onTalk),
        ).forEach { (icon, label, action) ->
            DropdownMenuItem(
                text = { Text(stringResource(label), style = AppType.body.copy(fontSize = 16.sp), color = appColors.text) },
                leadingIcon = { Icon(icon, null, Modifier.size(22.dp), tint = appColors.text) },
                onClick = action,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** Choosing the four lengths, then Start. Starts from the lengths used last time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PomoSheet(onDismiss: () -> Unit, onStart: (PomoPlan) -> Unit) {
    val saved = remember { TimerRepository.pomoPlan }
    var work by rememberSaveable { mutableStateOf(saved.workMs / 60_000) }
    var brk by rememberSaveable { mutableStateOf(saved.breakMs / 60_000) }
    var long by rememberSaveable { mutableStateOf(saved.longMs / 60_000) }
    var rounds by rememberSaveable { mutableStateOf(saved.rounds) }
    val plan = PomoPlan(work * 60_000, brk * 60_000, long * 60_000, rounds)
    val palette = ToolPalettes.Timer

    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.background) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.pomo), style = AppType.screenTitle, color = appColors.text)
            Stepper(stringResource(R.string.pomo_work), formatDuration(work * 60_000), palette, { work = (work - 5).coerceAtLeast(5) }, { work = (work + 5).coerceAtMost(90) }, Modifier.fillMaxWidth())
            Stepper(stringResource(R.string.pomo_break), formatDuration(brk * 60_000), palette, { brk = (brk - 1).coerceAtLeast(1) }, { brk = (brk + 1).coerceAtMost(30) }, Modifier.fillMaxWidth())
            Stepper(stringResource(R.string.pomo_long), formatDuration(long * 60_000), palette, { long = (long - 5).coerceAtLeast(5) }, { long = (long + 5).coerceAtMost(60) }, Modifier.fillMaxWidth())
            Stepper(stringResource(R.string.pomo_rounds), rounds.toString(), palette, { rounds = (rounds - 1).coerceAtLeast(2) }, { rounds = (rounds + 1).coerceAtMost(8) }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.pomo_cycle, formatDuration(plan.cycleMs)), style = AppType.label, color = appColors.muted, modifier = Modifier.padding(horizontal = 4.dp))
            PillButton(
                stringResource(R.string.action_start), { onStart(plan) },
                Modifier.fillMaxWidth(), container = Coral, content = Color.White, icon = AppIcons.Play,
            )
        }
    }
}

private data class PomoColors(val bg: Color, val ink: Color, val arc: Color, val soft: Color, val button: Color, val onButton: Color)

@Composable
private fun pomoColors(phase: PomoPhase, paused: Boolean): PomoColors {
    val dark = appColors.isDark
    val palette = ToolPalettes.Timer
    return when {
        paused -> PomoColors(appColors.surface, appColors.text, appColors.text.copy(alpha = 0.35f), appColors.text.copy(alpha = 0.10f), appColors.surface2, appColors.text)
        phase == PomoPhase.Work -> palette.ink(dark).let { PomoColors(palette.tint(dark), it, Coral, it.copy(alpha = 0.10f), Coral, Color.White) }
        // Breaks are green, so the phase reads at a glance.
        dark -> Color(0xFF8FD9AE).let { PomoColors(Color(0xFF16301F), it, Color(0xFF4FB37C), it.copy(alpha = 0.14f), Color(0xFF4FB37C), Color(0xFF0E2216)) }
        else -> Color(0xFF1F5A3A).let { PomoColors(Color(0xFFD9EEDF), it, Color(0xFF2F7A55), it.copy(alpha = 0.10f), Color(0xFF2F7A55), Color.White) }
    }
}

/** A Pomodoro timer on page 2: phase, time left, round, what comes next; Skip; play/pause in the ring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PomoCard(t: TimerItem, pomo: Pomo, now: Long, modifier: Modifier = Modifier) {
    val paused = !t.running
    val c = pomoColors(pomo.phase, paused)
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val removeLabel = stringResource(R.string.timer_remove)
    val shape = RoundedCornerShape(28.dp)
    val dismiss = rememberSwipeToDismissBoxState()
    val next = pomo.next()
    val thenText = when (next.phase) {
        PomoPhase.Break -> stringResource(R.string.pomo_then_break, formatDuration(next.phaseMs))
        PomoPhase.LongBreak -> stringResource(R.string.pomo_then_long, formatDuration(next.phaseMs))
        PomoPhase.Work -> stringResource(R.string.pomo_then_round, next.round)
    }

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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.pomo), style = AppType.tileTitle, color = c.ink, maxLines = 1)
                    Text(
                        stringResource(if (paused) R.string.timer_paused else pomo.phase.label).uppercase(locale),
                        style = AppType.overline.copy(fontSize = 11.sp),
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).clip(CircleShape).background(c.soft).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                FitText(formatCountdown(t.remaining(now)), style = AppType.numeric.copy(fontSize = 40.sp), color = c.ink, minSize = 24.sp)
                val roundText = stringResource(R.string.pomo_round, pomo.round, pomo.plan.rounds)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(roundText, style = AppType.label, color = c.ink.copy(alpha = 0.75f))
                    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val done = if (pomo.phase == PomoPhase.Work) pomo.round - 1 else pomo.round
                        repeat(pomo.plan.rounds) { i ->
                            val color = when {
                                i < done -> c.ink
                                i == pomo.round - 1 && pomo.phase == PomoPhase.Work -> c.arc
                                else -> c.soft
                            }
                            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        }
                    }
                }
                // End time and what comes next on lines of their own, so neither breaks mid-phrase.
                if (t.running) {
                    val at = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(t.endsAt!!))
                    Text(stringResource(R.string.timer_ends_at, at), style = AppType.label, color = c.ink)
                }
                Text(thenText, style = AppType.label, color = c.ink)
                Text(
                    stringResource(R.string.pomo_skip),
                    style = AppType.button.copy(fontSize = 14.sp),
                    color = c.ink,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(c.soft)
                        .pressable(label = stringResource(R.string.pomo_skip_to)) { TimerRepository.skip(t.id) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 6.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(c.soft, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(c.arc, -90f, 360f * t.progress(now), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                CircleIconButton(
                    if (t.running) AppIcons.Pause else AppIcons.Play,
                    stringResource(if (t.running) R.string.action_pause else R.string.action_resume),
                    { if (t.running) TimerRepository.pause(t.id) else TimerRepository.resume(t.id) },
                    size = 56.dp, iconSize = 22.dp, container = c.button, content = c.onButton,
                )
            }
        }
    }
}
