package de.akzepabel.armyknife.tools.decide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.Stepper
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.delay

/** Finger colours: the tools' own accents, so the chooser stays in the app's palette. */
private val FINGER_COLORS = with(ToolPalettes) {
    listOf(Timer, Stopwatch, Converter, Ruler, Flashlight, Mirror, Magnifier, Compass, WorldClock, Counter, Level, Dates, Money).map { it.accent }
}

private const val COUNTDOWN_SECONDS = 3

private class Finger(val id: Long, val color: Int, position: Offset) {
    var position by mutableStateOf(position)
}

private enum class Phase { Waiting, Counting, Result }

/**
 * Everyone puts a finger on the screen; once they hold still for three seconds it picks one or
 * more, splits them into teams, or numbers them. The settings show only while no finger is down;
 * a tap after a result starts over.
 */
@Composable
fun ColumnScope.FingersPane(state: DecideState) {
    val fingers = remember { mutableStateListOf<Finger>() }
    var phase by remember { mutableStateOf(Phase.Waiting) }
    var result by remember { mutableStateOf<FingerResult?>(null) }
    var secondsLeft by remember { mutableIntStateOf(COUNTDOWN_SECONDS) }
    // Bumped whenever a finger lands or lifts, which restarts the countdown.
    var changes by remember { mutableIntStateOf(0) }
    val reveal = remember { Animatable(0f) }
    val mode = state.fingerMode
    val count = state.fingerCount

    LaunchedEffect(changes, mode, count) {
        if (phase == Phase.Result) return@LaunchedEffect
        if (fingers.size < mode.minFingers(count)) {
            phase = Phase.Waiting
            return@LaunchedEffect
        }
        phase = Phase.Counting
        for (s in COUNTDOWN_SECONDS downTo 1) {
            secondsLeft = s
            delay(1000)
        }
        result = FingerChooser.choose(fingers.map { it.id }, mode, count)
        phase = Phase.Result
        Vibration.heavy()
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "pulse",
    )

    val winnerColor = (result as? FingerResult.Picked)?.winners?.firstOrNull()
        ?.let { id -> fingers.firstOrNull { it.id == id } }?.let { FINGER_COLORS[it.color] }
    val area = if (winnerColor != null) lerp(appColors.surface, winnerColor, 0.22f * reveal.value) else appColors.surface
    val measurer = rememberTextMeasurer()
    val announcement = when (phase) {
        Phase.Waiting -> if (fingers.isEmpty()) stringResource(R.string.fingers_hint) else pluralStringResource(R.plurals.fingers_down, fingers.size, fingers.size)
        Phase.Counting -> stringResource(R.string.fingers_hold_still, secondsLeft)
        Phase.Result -> resultText(result, mode, count)
    }

    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(area)
            .semantics {
                contentDescription = announcement
                liveRegion = LiveRegionMode.Polite
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        var changed = false
                        for (c in event.changes) {
                            val id = c.id.value
                            val known = fingers.firstOrNull { it.id == id }
                            when {
                                c.pressed && known == null -> {
                                    if (phase == Phase.Result) {
                                        // A fresh touch after the result clears it, once every finger has lifted.
                                        if (event.changes.none { it.previousPressed }) {
                                            fingers.clear()
                                            result = null
                                            phase = Phase.Waiting
                                            changed = true
                                        }
                                    } else {
                                        val used = fingers.map { it.color }.toSet()
                                        val color = FINGER_COLORS.indices.firstOrNull { it !in used } ?: (fingers.size % FINGER_COLORS.size)
                                        fingers += Finger(id, color, c.position)
                                        Vibration.tick()
                                        changed = true
                                    }
                                }
                                c.pressed && known != null -> known.position = c.position
                                !c.pressed && known != null && phase != Phase.Result -> {
                                    fingers.remove(known)
                                    changed = true
                                }
                            }
                            c.consume()
                        }
                        if (changed) changes++
                    }
                }
            },
    ) {
        if (fingers.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.fingers_hint), style = AppType.title.copy(textAlign = TextAlign.Center), color = appColors.text)
                Text(modeHint(mode, count), style = AppType.label.copy(textAlign = TextAlign.Center), color = appColors.muted)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = 48.dp.toPx()
            val shown = reveal.value
            fingers.forEach { f ->
                var color = FINGER_COLORS[f.color]
                var radius = r
                var alpha = 1f
                var label: String? = null
                when (val res = result) {
                    is FingerResult.Picked -> if (f.id in res.winners) radius = r * (1f + 0.45f * shown) else alpha = 1f - shown
                    is FingerResult.Teams -> res.teamOf[f.id]?.let { team ->
                        color = lerp(color, FINGER_COLORS[team], shown)
                        label = "${team + 1}"
                    }
                    is FingerResult.Order -> label = res.placeOf[f.id]?.toString()
                    null -> {}
                }
                val ringGrow = if (phase == Phase.Counting) 10.dp.toPx() + 8.dp.toPx() * pulse else 10.dp.toPx()
                drawCircle(color.copy(alpha = 0.22f * alpha), radius + ringGrow, f.position)
                drawCircle(color.copy(alpha = alpha), radius, f.position)
                label?.let {
                    val text = measurer.measure(it, TextStyle(fontFamily = AppType.numeric.fontFamily, fontSize = 34.sp, color = Color.White.copy(alpha = shown)))
                    drawText(text, topLeft = f.position - Offset(text.size.width / 2f, text.size.height / 2f))
                }
            }
        }
        val footer = when (phase) {
            Phase.Waiting -> if (fingers.isNotEmpty()) stringResource(R.string.fingers_more) else null
            Phase.Counting -> stringResource(R.string.fingers_hold_still, secondsLeft)
            Phase.Result -> stringResource(R.string.fingers_again)
        }
        footer?.let {
            Text(it, style = AppType.label.copy(textAlign = TextAlign.Center), color = appColors.muted, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        }
    }

    // Settings, while nobody is touching.
    if (fingers.isEmpty()) {
        Segmented(
            FingerMode.entries, mode,
            { m -> DecideStore.change { it.withFingers(m, m.counts.first) } },
            { stringResource(it.label) },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            height = 48.dp,
        )
        if (mode != FingerMode.Order) {
            Stepper(
                stringResource(if (mode == FingerMode.Pick) R.string.fingers_count_pick else R.string.fingers_count_teams),
                "$count",
                ToolPalettes.Decide,
                onDec = { DecideStore.change { it.withFingers(mode, count - 1) } },
                onInc = { DecideStore.change { it.withFingers(mode, count + 1) } },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun modeHint(mode: FingerMode, count: Int): String = when (mode) {
    FingerMode.Pick -> pluralStringResource(R.plurals.fingers_hint_pick, count, count)
    FingerMode.Teams -> pluralStringResource(R.plurals.fingers_hint_teams, count, count)
    FingerMode.Order -> stringResource(R.string.fingers_hint_order)
}

@Composable
private fun resultText(result: FingerResult?, mode: FingerMode, count: Int): String = when (result) {
    is FingerResult.Picked -> pluralStringResource(R.plurals.fingers_result_pick, result.winners.size, result.winners.size)
    is FingerResult.Teams -> pluralStringResource(R.plurals.fingers_result_teams, count, count)
    is FingerResult.Order -> stringResource(R.string.fingers_result_order)
    null -> modeHint(mode, count)
}
