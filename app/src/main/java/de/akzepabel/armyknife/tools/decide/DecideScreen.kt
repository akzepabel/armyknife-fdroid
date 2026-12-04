package de.akzepabel.armyknife.tools.decide

import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.BiasAlignment
import androidx.compose.foundation.shape.GenericShape
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.IconTabs
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import android.hardware.Sensor
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import de.akzepabel.armyknife.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.tools.sensorReadings
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.RangeField
import de.akzepabel.armyknife.ui.components.Stepper
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.sqrt
import de.akzepabel.armyknife.ui.components.Vibration

private const val SHAKE_THRESHOLD = 13f // m/s² beyond gravity
private const val SHAKE_COOLDOWN_MS = 900L

/** Coin, dice or a random number (tap the result, the button, or shake the phone), or the finger chooser. */
@Composable
fun DecideScreen(onBack: () -> Unit) {
    val state by DecideStore.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val palette = ToolPalettes.Decide
    val dark = appColors.isDark
    val pop = remember { Animatable(1f) }
    val focus = LocalFocusManager.current

    if (state.mode == DecideMode.Fingers) {
        ToolScaffold(stringResource(R.string.tool_decide), onBack, header = { ModeSwitch(state) }) { ShareRow(state); FingersPane(state) }
        return
    }

    fun go() {
        focus.clearFocus() // applies a range value still being typed
        DecideStore.change { it.go() }
        Vibration.heavy()
    }

    // A little bounce on each new dice or number result.
    LaunchedEffect(state.history.firstOrNull(), state.history.size) {
        if (state.history.isNotEmpty() && state.mode != DecideMode.Coin) {
            pop.snapTo(0.86f)
            pop.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }

    // Shake to decide.
    LaunchedEffect(Unit) {
        var last = 0L
        sensorReadings(context, Sensor.TYPE_ACCELEROMETER).collect { r ->
            val (x, y, z) = Triple(r.values[0], r.values[1], r.values[2])
            val force = sqrt(x * x + y * y + z * z) - 9.81f
            val now = SystemClock.elapsedRealtime()
            if (force > SHAKE_THRESHOLD && now - last > SHAKE_COOLDOWN_MS) {
                last = now
                go()
            }
        }
    }

    if (state.mode == DecideMode.List) {
        ToolScaffold(stringResource(R.string.tool_decide), onBack, header = { ModeSwitch(state) }) { ShareRow(state); ListPane(state, onDraw = ::go, pop = pop.value) }
        return
    }

    val action = stringResource(if (state.allDrawn) R.string.decide_start_over else state.mode.action)
    val res = LocalResources.current
    val latest = state.history.firstOrNull()?.let { historyText(it) }
    val tapTo = stringResource(R.string.decide_tap_to, action)
    ToolScaffold(
        stringResource(R.string.tool_decide),
        onBack,
        header = { ModeSwitch(state) },
    ) {
        ShareRow(state)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // a tap throws again; holding copies the result
                .holdToCopy(onClick = { go() }, onClickLabel = action) { DecideStore.state.value.history.firstOrNull()?.let { historyText(res, it) } }
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = latest ?: tapTo
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            when (state.mode) {
                DecideMode.Coin -> Coin(state)
                DecideMode.Fingers, DecideMode.List -> Unit // They have panes of their own.
                DecideMode.Dice -> {
                    // Smaller dice as there are more, so ten still fit on the screen.
                    val dieSize = when (state.dice.size) { in 1..4 -> 96.dp; in 5..6 -> 80.dp; else -> 64.dp }
                    val gap = if (state.dice.size > 6) 12.dp else 16.dp
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        state.dice.forEachIndexed { i, v ->
                            val held = i in state.held
                            Die(
                                v,
                                state.sides,
                                dieSize,
                                tilt = if (held) 0f else listOf(-4f, 3f, -2f, 5f, -3f)[i % 5],
                                held = held,
                                pop = if (held) 1f else pop.value,
                                onClick = {
                                    DecideStore.change { it.toggleHold(i) }
                                    Vibration.tick()
                                },
                            )
                        }
                    }
                    if (state.dice.size > 1) Text(stringResource(R.string.decide_total, state.diceTotal), style = AppType.button, color = appColors.muted)
                }
                DecideMode.Number -> Text(
                    state.number?.toString() ?: "?",
                    style = AppType.numeric.copy(fontSize = if ((state.number ?: 0) >= 10_000) 84.sp else 120.sp, lineHeight = 120.sp),
                    color = palette.ink(dark),
                    modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                )
            }
            if (state.mode == DecideMode.Dice && state.held.isNotEmpty()) {
                Text(
                    stringResource(R.string.decide_kept_release, state.held.size),
                    style = AppType.label,
                    color = palette.ink(dark),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.tint(dark))
                        .pressable(label = stringResource(R.string.decide_release_all)) { DecideStore.change { it.releaseAll() } }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    stringResource(if (state.allDrawn) R.string.decide_all_drawn else if (state.mode == DecideMode.Dice) R.string.decide_hint_dice else R.string.decide_hint),
                    style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center,
                )
            }
        }

        when (state.mode) {
            DecideMode.Dice -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecideState.SIDES.forEach { n ->
                        ChoiceChip("d$n", state.sides == n, { DecideStore.change { it.withSides(n) } }, Modifier.weight(1f))
                    }
                }
                Stepper(
                stringResource(R.string.decide_dice),
                "${state.diceCount}",
                palette,
                onDec = { DecideStore.change { it.withDiceCount(it.diceCount - 1) } },
                onInc = { DecideStore.change { it.withDiceCount(it.diceCount + 1) } },
                modifier = Modifier.fillMaxWidth(),
                decLabel = stringResource(R.string.decide_one_less),
                incLabel = stringResource(R.string.decide_one_more),
            )
            }
            DecideMode.Number -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // A typed bound that crosses the other one swaps them, so 10 → 5 means 5–10.
                RangeField(stringResource(R.string.decide_from), state.min, palette, { n -> DecideStore.change { s -> s.withRange(minOf(n, s.max), maxOf(n, s.max)) } }, { DecideStore.change { s -> s.withRange(s.min - 1, s.max) } }, { DecideStore.change { s -> s.withRange(s.min + 1, s.max) } }, Modifier.weight(1f))
                RangeField(stringResource(R.string.decide_to), state.max, palette, { n -> DecideStore.change { s -> s.withRange(minOf(s.min, n), maxOf(s.min, n)) } }, { DecideStore.change { s -> s.withRange(s.min, s.max - 1) } }, { DecideStore.change { s -> s.withRange(s.min, s.max + 1) } }, Modifier.weight(1f))
            }
            NoRepeatRow(
                state.noRepeat,
                if (state.noRepeat) stringResource(R.string.decide_drawn_left, state.drawn.size, state.numbersLeft.coerceAtLeast(0)) else stringResource(R.string.decide_repeats_allowed),
            ) { on -> DecideStore.change { it.withNoRepeat(on) } }
            }
            DecideMode.Coin, DecideMode.Fingers, DecideMode.List -> Unit
        }

        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.history.forEachIndexed { i, h ->
                Text(
                    historyText(h),
                    style = AppType.small,
                    color = if (i == 0) palette.ink(dark) else appColors.muted,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (i == 0) palette.tint(dark) else appColors.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        PillButton(action, ::go, container = palette.accent, content = Color.White, height = 72.dp, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun RowScope.ModeSwitch(state: DecideState) = IconTabs(
    DecideMode.entries, state.mode, { m -> DecideStore.change { it.withMode(m) } },
    icon = {
        when (it) {
            DecideMode.Coin -> AppIcons.Coin
            DecideMode.Dice -> AppIcons.Decide
            DecideMode.Number -> AppIcons.Hash
            DecideMode.List -> AppIcons.ListBullets
            DecideMode.Fingers -> AppIcons.Hand
        }
    },
    label = { stringResource(it.label) },
    ink = ToolPalettes.Decide.ink(appColors.isDark),
    modifier = Modifier.weight(1f),
)

/** "No repeats": each number or option comes up once until all have; [detail] says how far the draw is. */
@Composable
internal fun NoRepeatRow(on: Boolean, detail: String, onChange: (Boolean) -> Unit) {
    val label = stringResource(R.string.decide_no_repeats)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = AppType.button, color = appColors.text)
            Text(detail, style = AppType.small, color = appColors.muted)
        }
        AppSwitch(on, onChange, label, onColor = ToolPalettes.Decide.accent, width = 52.dp, height = 30.dp)
    }
}

/** The coin spins about its vertical axis on each flip and lands on the result. */
@Composable
private fun historyText(entry: String): String = historyText(LocalResources.current, entry)

/** A history entry in words where it has any (see [DecideState.HEADS]); home shows the latest. */
fun historyText(res: Resources, entry: String): String = when {
    entry == DecideState.HEADS -> res.getString(R.string.decide_heads)
    entry == DecideState.TAILS -> res.getString(R.string.decide_tails)
    DecideState.MANY_DICE in entry -> entry.split(DecideState.MANY_DICE).let { (n, sum) ->
        res.getString(R.string.decide_dice_total, n.toInt(), sum.toInt())
    }
    else -> entry
}

@Composable
private fun Coin(state: DecideState) {
    val target = state.flips * 720f + if (state.heads) 0f else 180f
    val angle by animateFloatAsState(target, tween(700, easing = FastOutSlowInEasing), label = "coin")
    // Which face shows depends on where the spin is now, so the label flips mid-turn too.
    val showingHeads = ((angle % 360f + 360f) % 360f).let { it < 90f || it > 270f }
    Box(
        Modifier
            .size(220.dp)
            .graphicsLayer { rotationY = angle; cameraDistance = 16 * density }
            .shadow(18.dp, CircleShape, ambientColor = Color(0xFF5E3210), spotColor = Color(0xFF5E3210))
            .clip(CircleShape)
            .background(Color(0xFFAF611C))
            .border(12.dp, Color(0xFFD08A4A), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(if (showingHeads) R.string.decide_heads else R.string.decide_tails),
            style = AppType.headline.copy(fontSize = 40.sp),
            color = Color(0xFFFFF4E8),
            // Un-mirror the back face.
            modifier = Modifier.graphicsLayer { rotationY = if (showingHeads) 0f else 180f },
        )
    }
}

/** A die; tap it to keep it out of the next roll. Kept dice sit straight inside an accent ring. */
@Composable
private fun Die(value: Int, sides: Int, size: Dp, tilt: Float, held: Boolean, pop: Float, onClick: () -> Unit) {
    val keptLabel = if (held) stringResource(R.string.decide_die_kept, value) else "$value"
    val pip = Color(0xFF5E3210)
    if (sides != 6) return PolyDie(value, sides, size, tilt, held, pop, keptLabel, onClick)
    val shape = RoundedCornerShape(size / 4)
    Canvas(
        Modifier
            .size(size)
            .graphicsLayer { rotationZ = tilt; scaleX = pop; scaleY = pop }
            .shadow(if (held) 2.dp else size / 10, shape)
            .clip(shape)
            .background(Color.White)
            .border(if (held) 4.dp else 1.dp, if (held) ToolPalettes.Decide.accent else Color(0xFFE8DCCF), shape)
            .clickable(onClickLabel = stringResource(if (held) R.string.decide_roll_again else R.string.decide_keep)) { onClick() }
            .semantics { contentDescription = keptLabel },
    ) {
        val cell = this.size.width / 4.4f
        val start = (this.size.width - cell * 2) / 2
        for (p in DecideState.PIPS[value].orEmpty()) {
            drawCircle(pip, radius = this.size.width / 12f, center = Offset(start + (p % 3) * cell, start + (p / 3) * cell))
        }
    }
}


/** The outline of a die other than a cube, as seen from above, on a 0–100 square, and where its number sits (in %). */
private val DIE_OUTLINES = mapOf(
    4 to (listOf(50f to 8f, 94f to 88f, 6f to 88f) to 0.62f),
    8 to (listOf(50f to 4f, 94f to 50f, 50f to 96f, 6f to 50f) to 0.5f),
    10 to (listOf(50f to 4f, 92f to 40f, 76f to 92f, 24f to 92f, 8f to 40f) to 0.56f),
    12 to (listOf(50f to 4f, 92f to 34f, 80f to 88f, 20f to 88f, 8f to 34f) to 0.54f),
    20 to (listOf(50f to 4f, 90f to 27f, 90f to 73f, 50f to 96f, 10f to 73f, 10f to 27f) to 0.5f),
)

/** d4, d8, d10, d12 and d20: a shape with the number on it, as such dice show their result. */
@Composable
private fun PolyDie(value: Int, sides: Int, size: Dp, tilt: Float, held: Boolean, pop: Float, label: String, onClick: () -> Unit) {
    val (points, textAt) = DIE_OUTLINES.getValue(sides)
    val shape = GenericShape { box, _ ->
        points.forEachIndexed { i, (x, y) ->
            val px = x / 100f * box.width
            val py = y / 100f * box.height
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    Box(
        Modifier
            .size(size)
            .graphicsLayer { rotationZ = tilt; scaleX = pop; scaleY = pop }
            .shadow(if (held) 2.dp else size / 10, shape)
            .clip(shape)
            .background(Color.White)
            .border(if (held) 4.dp else 1.dp, if (held) ToolPalettes.Decide.accent else Color(0xFFE8DCCF), shape)
            .clickable(onClickLabel = stringResource(if (held) R.string.decide_roll_again else R.string.decide_keep)) { onClick() }
            .semantics { contentDescription = label },
    ) {
        Text(
            "$value",
            style = AppType.numeric.copy(fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold),
            color = Color(0xFF5E3210),
            modifier = Modifier.align(BiasAlignment(0f, textAt * 2 - 1)),
        )
    }
}

/** The share icon above the result, at the right: the header has no room beside five modes. */
@Composable
private fun ShareRow(state: DecideState) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) { DecideShare(state) }
}

/** The share icon: the latest result in words. */
@Composable
private fun DecideShare(state: DecideState) {
    val res = LocalResources.current
    ShareGlyph(enabled = state.history.isNotEmpty()) { DecideStore.state.value.history.firstOrNull()?.let { historyText(res, it) } }
}
