package de.akzepabel.armyknife.tools.counter

import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.rememberModalBottomSheetState
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.RangeField
import de.akzepabel.armyknife.ui.components.ChoiceChip
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import de.akzepabel.armyknife.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.tools.HandleVolumeKeys
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Tally counter: the lower half of the screen is one big + pad, so counting works without
 * looking. Volume up counts too, volume down takes one away. With more than one counter, each
 * gets its own card with − and + on the same screen; the volume keys count on the last one
 * tapped. Long-press a counter to rename, reset or delete it.
 */
@Composable
fun CounterScreen(onBack: () -> Unit) {
    KeepScreenOn()
    val state by CounterStore.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Int?>(null) }

    fun count(by: Int, index: Int = CounterStore.state.value.active) {
        val before = CounterStore.state.value.counters.getOrNull(index)?.reached == true
        CounterStore.change { it.add(index, by) }
        val t = CounterStore.state.value.current
        // A long buzz when the target is reached; otherwise a firmer tick on every tenth, so long counts can be followed by feel.
        when {
            t.reached && !before -> Vibration.long()
            by > 0 && t.count % 10 == 0 -> Vibration.heavy()
            else -> Vibration.tick()
        }
    }
    HandleVolumeKeys { up -> count(if (up) 1 else -1) }

    val multi = state.counters.size > 1
    val resources = LocalResources.current
    val newName = { n: Int -> resources.getString(R.string.counter_name, n) }
    ToolScaffold(
        stringResource(R.string.tool_counter),
        onBack,
        header = {
            if (multi) {
                Text(pluralStringResource(R.plurals.counter_count, state.counters.size, state.counters.size), style = AppType.button, color = appColors.muted)
                ShareGlyph { counterShareText() }
                Box(Modifier.weight(1f))
            } else {
                CounterChip(state.current, selected = true, onClick = {}, onLongClick = { editing = 0 })
                Box(Modifier.weight(1f))
            }
        },
        actions = {
            if (!multi) CircleIconButton(AppIcons.Reset, stringResource(R.string.counter_reset_named, state.current.name), { CounterStore.change { it.reset() } })
            CircleIconButton(AppIcons.Plus, stringResource(R.string.counter_new), { CounterStore.change { it.newCounter(newName) } })
        },
    ) {
        if (multi) {
            CounterList(state, onCount = { i, by -> count(by, i) }, onEdit = { editing = it })
        } else {
            SingleCounter(state.current, onCount = { count(it) })
        }
    }

    editing?.let { index ->
        val tally = state.counters.getOrNull(index) ?: return@let
        CounterSheet(tally, index, newName, onDismiss = { editing = null })
    }
}

/** A counter's name, step, target and whether it may go negative; and Reset and Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CounterSheet(tally: Tally, index: Int, newName: (Int) -> String, onDismiss: () -> Unit) {
    val palette = ToolPalettes.Counter
    val dark = appColors.isDark
    var name by remember(index) { mutableStateOf(tally.name) }
    var step by remember(index) { mutableIntStateOf(tally.step) }
    var target by remember(index) { mutableIntStateOf(tally.target) }
    var negative by remember(index) { mutableStateOf(tally.negative) }
    fun save() = CounterStore.change { it.rename(index, name).configure(index, step, target, negative) }
    ModalBottomSheet(onDismissRequest = { save(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.counter_title), style = AppType.screenTitle, color = appColors.text)
            OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.counter_name_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            RangeField(
                stringResource(R.string.counter_step),
                step, palette,
                onSet = { step = it.coerceIn(1, CounterState.MAX_STEP) },
                onDec = { step = (step - 1).coerceAtLeast(1) },
                onInc = { step = (step + 1).coerceAtMost(CounterState.MAX_STEP) },
                modifier = Modifier.fillMaxWidth(),
                maxDigits = 4,
            )
            RangeField(
                stringResource(R.string.counter_target) + if (target == 0) " · " + stringResource(R.string.counter_no_target) else "",
                target, palette,
                onSet = { target = it.coerceIn(0, CounterState.MAX_COUNT) },
                onDec = { target = (target - 5).coerceAtLeast(0) },
                onInc = { target = (target + 5).coerceAtMost(CounterState.MAX_COUNT) },
                modifier = Modifier.fillMaxWidth(),
            )
            val negLabel = stringResource(R.string.counter_negative)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(negLabel, style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f).padding(end = 12.dp))
                AppSwitch(negative, { negative = it }, negLabel, onColor = palette.accent, width = 52.dp, height = 30.dp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ CounterStore.change { it.delete(index, newName) }; onDismiss() }) {
                    Text(stringResource(R.string.action_delete), style = AppType.button, color = ToolPalettes.Compass.accent)
                }
                TextButton({ CounterStore.change { it.reset(index) } }) { Text(stringResource(R.string.action_reset), style = AppType.button, color = appColors.text) }
            }
            // Done gets a row of its own, so "Fertig" is never squeezed by the two beside it.
            Row {
                PillButton(stringResource(R.string.action_done), { save(); onDismiss() }, container = palette.accent, content = Color.White, height = 52.dp, modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterChip(t: Tally, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (selected) appColors.text else appColors.surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, appColors.outline, CircleShape))
            .combinedClickable(onLongClickLabel = stringResource(R.string.counter_rename_delete), onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val fg = if (selected) appColors.background else appColors.text
        Text(t.name, style = AppType.label, color = fg, maxLines = 1)
        Text(countText(t.count), style = AppType.label, color = fg.copy(alpha = 0.7f))
    }
}

/** One counter: its number on top, the big + pad below and One less at the bottom. */
@Composable
private fun ColumnScope.SingleCounter(tally: Tally, onCount: (Int) -> Unit) {
    val valueLabel = stringResource(R.string.counter_value, tally.name, tally.count)
    val palette = ToolPalettes.Counter
    val dark = appColors.isDark
    Column(
        Modifier.weight(1f).fillMaxWidth().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = valueLabel
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            countText(tally.count),
            style = AppType.numeric.copy(color = if (tally.reached) palette.accent else palette.ink(dark), lineHeight = 1.1.em),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 48.sp, maxFontSize = 120.sp),
            // holding the number copies "Counter 1: 12"
            modifier = Modifier.padding(horizontal = 8.dp).holdToCopy { "${tally.name}: ${tally.count}" },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (tally.target > 0) stringResource(R.string.counter_of_target, tally.name, tally.target) else tally.name,
                style = AppType.button,
                color = appColors.muted,
            )
            ShareGlyph(size = 40.dp) { counterShareText() }
        }
        if (tally.target > 0) {
            TargetBar(tally, Modifier.padding(top = 8.dp).widthIn(max = 240.dp).fillMaxWidth(0.6f))
            if (tally.reached) {
                Text(
                    stringResource(R.string.counter_target_reached),
                    style = AppType.label,
                    color = Color.White,
                    modifier = Modifier.padding(top = 8.dp).clip(CircleShape).background(palette.accent).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    // The big + pad.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 900f), label = "pad")
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1.05f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(28.dp))
            .background(palette.accent)
            .clickable(interaction, ripple(color = Color.White), role = Role.Button, onClickLabel = stringResource(R.string.counter_one_more)) { onCount(1) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        if (tally.step == 1) Icon(AppIcons.Plus, null, Modifier.size(72.dp), tint = Color.White)
        else Text("+${tally.step}", style = AppType.numeric, color = Color.White)
        Text(stringResource(R.string.counter_hint), style = AppType.button, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
    }

    PillButton(
        if (tally.step == 1) stringResource(R.string.counter_one_less) else "${tally.step}",
        onClick = { onCount(-1) },
        container = palette.tint(dark),
        content = palette.ink(dark),
        icon = AppIcons.Minus,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}

/**
 * All counters at once, each a card with its own − and a wide + button. The cards share the
 * screen's height; past what fits comfortably, the list scrolls.
 */
@Composable
private fun ColumnScope.CounterList(state: CounterState, onCount: (index: Int, by: Int) -> Unit, onEdit: (Int) -> Unit) {
    // All counters added up, as for people counted at several doors.
    Text(
        stringResource(R.string.counter_total, state.total.toString().replace('-', '−')),
        style = AppType.label,
        color = appColors.muted,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
    )
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
        val gap = 10.dp
        val n = state.counters.size
        val cardHeight = ((maxHeight - gap * (n - 1)) / n).coerceAtLeast(96.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(gap)) {
            state.counters.forEachIndexed { i, t ->
                CounterCard(t, active = i == state.active, height = cardHeight, onCount = { by -> onCount(i, by) }, onEdit = { onEdit(i) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterCard(t: Tally, active: Boolean, height: Dp, onCount: (Int) -> Unit, onEdit: () -> Unit) {
    val valueLabel = stringResource(R.string.counter_value, t.name, t.count)
    val moreLabel = stringResource(R.string.counter_one_more_on, t.name)
    val palette = ToolPalettes.Counter
    val dark = appColors.isDark
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(appColors.surface)
            .border(if (active) 2.dp else 1.dp, if (active) palette.accent else appColors.outline, shape)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(onLongClickLabel = stringResource(R.string.counter_rename_reset_delete), onLongClick = onEdit, onClick = { onCount(1) })
                .padding(horizontal = 12.dp)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = valueLabel
                },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(t.name, style = AppType.label, color = appColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                BasicText(
                    countText(t.count),
                    style = AppType.numeric.copy(color = if (t.reached) palette.accent else palette.ink(dark), lineHeight = 1.1.em),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = if (height < 120.dp) 40.sp else 56.sp),
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                )
                if (t.target > 0) Text(" / ${t.target}", style = AppType.label, color = appColors.muted, modifier = Modifier.alignByBaseline())
            }
            if (t.target > 0) TargetBar(t, Modifier.padding(top = 4.dp).fillMaxWidth())
        }
        CircleIconButton(AppIcons.Minus, stringResource(R.string.counter_one_less_on, t.name), { onCount(-1) }, size = 52.dp, container = palette.tint(dark), content = palette.ink(dark))
        Box(
            Modifier
                .fillMaxHeight()
                .width(104.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.accent)
                .clickable(role = Role.Button, onClickLabel = moreLabel) { onCount(1) }
                .semantics { contentDescription = moreLabel },
            contentAlignment = Alignment.Center,
        ) {
            if (t.step == 1) Icon(AppIcons.Plus, null, Modifier.size(40.dp), tint = Color.White)
            else Text("+${t.step}", style = AppType.numeric.copy(fontSize = 28.sp), color = Color.White)
        }
    }
}

/** A count with a real minus sign. */
private fun countText(n: Int) = if (n < 0) "−${-n}" else "$n"

/** How far a counter is towards its target. */
@Composable
private fun TargetBar(tally: Tally, modifier: Modifier = Modifier) {
    val palette = ToolPalettes.Counter
    val dark = appColors.isDark
    val fraction = (tally.count.toFloat() / tally.target).coerceIn(0f, 1f)
    Box(modifier.height(8.dp).clip(CircleShape).background(palette.tint(dark))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(palette.accent))
    }
}

/** Every counter with its count, one a line. */
private fun counterShareText() = CounterStore.state.value.counters.joinToString("\n") { "${it.name}: ${it.count}" }
