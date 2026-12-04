package de.akzepabel.armyknife.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolPicture
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.roundToInt

private val RowHeight = 60.dp
private val RowGap = 8.dp

/**
 * Home's tools: drag the grip to reorder, switch a tool off to hide it from home. A tool with
 * several sections (Unterwegs, Sprache, Haushalt) opens its own list to order them. Each change is
 * saved at once ([onChange]), so leaving by Back or the back gesture keeps it.
 */
@Composable
fun ArrangeToolsScreen(initial: HomeLayout, onChange: (HomeLayout) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    // Not keyed on [initial]: the saved layout flowing back must not reset a list being edited.
    val items = remember { initial.order.toMutableStateList() }
    val hidden = remember { mutableStateListOf<Tool>().apply { addAll(initial.hidden) } }
    val sections = remember { initial.sections.toMutableStateList() }
    fun save() = onChange(initial.copy(order = items.toList(), hidden = hidden.toSet(), sections = sections.toList()))
    val pm = context.packageManager
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = Tool.fromId(openId)

    if (open != null) {
        BackHandler { openId = null }
        val own = remember(open) { sections.filter { it.tool == open }.toMutableStateList() }
        val title = stringResource(open.title)
        ToolScaffold(title, { openId = null }, header = { HeaderTitle(title) }) {
            ReorderList(
                own,
                onSave = {
                    // the tool's sections take their new order in the places they held in the whole list
                    val next = own.iterator()
                    sections.indices.forEach { i -> if (sections[i].tool == open) sections[i] = next.next() }
                    save()
                },
                label = { stringResource(it.title) },
                hint = stringResource(R.string.arrange_sections_hint),
            ) { section, sectionTitle ->
                ToolPicture(section.picture, 40.dp)
                Text(sectionTitle, style = AppType.tileTitle.copy(fontSize = AppType.tileTitle.fontSize * 0.95f), color = appColors.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
            }
        }
        return
    }

    val title = stringResource(R.string.settings_arrange)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        ReorderList(
            items,
            onSave = ::save,
            label = { stringResource(it.title) },
            hint = stringResource(R.string.arrange_hint),
            faded = { it in hidden || !it.isSupported(pm) },
        ) { tool, toolTitle ->
            val supported = tool.isSupported(pm)
            ToolPicture(tool.picture, 40.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(toolTitle, style = AppType.tileTitle.copy(fontSize = AppType.tileTitle.fontSize * 0.95f), color = appColors.text)
                if (!supported) Text(stringResource(R.string.arrange_unavailable), style = AppType.small, color = appColors.muted)
            }
            if (sections.count { it.tool == tool } > 1) {
                val label = stringResource(R.string.arrange_open_sections, toolTitle)
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(50)).pressable(label = label) { openId = tool.id },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Chevron, null, Modifier.size(20.dp), tint = appColors.muted)
                }
            }
            if (supported) {
                AppSwitch(
                    checked = tool !in hidden,
                    onCheckedChange = { show ->
                        if (show) hidden.remove(tool) else hidden.add(tool)
                        save()
                    },
                    label = stringResource(R.string.arrange_show, toolTitle),
                    width = 56.dp,
                    height = 34.dp,
                )
            }
        }
    }
}

/**
 * [items] as rows to reorder: drag the grip, or long press the row, and it lifts and follows the
 * finger, swapping a place whenever it has moved half a row; near the top or bottom edge the list
 * scrolls along. [onSave] runs when a drag ends. [content] fills the row after the grip.
 */
@Composable
private fun <T : Any> ColumnScope.ReorderList(
    items: SnapshotStateList<T>,
    onSave: () -> Unit,
    label: @Composable (T) -> String,
    hint: String,
    faded: (T) -> Boolean = { false },
    content: @Composable RowScope.(T, String) -> Unit,
) {
    var dragging by remember { mutableStateOf<T?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var listTop by remember { mutableFloatStateOf(0f) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val stepPx = with(density) { (RowHeight + RowGap).toPx() }
    val rowPx = with(density) { RowHeight.toPx() }
    val edgePx = with(density) { RowHeight.toPx() }
    val maxSpeedPx = with(density) { 18.dp.toPx() }

    fun move(item: T, by: Int) {
        val from = items.indexOf(item)
        val to = (from + by).coerceIn(0, items.lastIndex)
        if (to != from) {
            items.add(to, items.removeAt(from))
            Vibration.tick()
        }
    }

    fun follow(item: T) {
        val shift = (dragOffset / stepPx).roundToInt()
        if (shift != 0) {
            val before = items.indexOf(item)
            move(item, shift)
            dragOffset -= (items.indexOf(item) - before) * stepPx
        }
    }

    fun start(item: T) { dragging = item; dragOffset = 0f; Vibration.click() }
    fun end() { dragging = null; dragOffset = 0f; onSave() }
    fun drag(item: T, change: PointerInputChange, dy: Float) {
        change.consume()
        dragOffset += dy
        follow(item)
    }

    // While a row is held near an edge, scroll the list under it; the row stays under the finger.
    LaunchedEffect(dragging) {
        val item = dragging ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val top = listTop + items.indexOf(item) * stepPx + dragOffset - scroll.value
            val bottom = top + rowPx
            val view = scroll.viewportSize.toFloat()
            val speed = when {
                top < edgePx -> -(edgePx - top) / edgePx
                bottom > view - edgePx -> (bottom - view + edgePx) / edgePx
                else -> 0f
            }.coerceIn(-1f, 1f)
            if (speed != 0f) {
                val used = scroll.scrollBy(speed * maxSpeedPx)
                if (used != 0f) {
                    dragOffset += used
                    follow(item)
                }
            }
        }
    }

    val moveUp = stringResource(R.string.arrange_move_up)
    val moveDown = stringResource(R.string.arrange_move_down)

    Column(Modifier.weight(1f).padding(top = 16.dp).verticalScroll(scroll)) {
        Text(hint, style = AppType.label, color = appColors.muted, modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp))
        Column(Modifier.onPlaced { listTop = it.positionInParent().y }, verticalArrangement = Arrangement.spacedBy(RowGap)) {
            items.forEach { item ->
                // Keyed, so a row being dragged keeps its gesture when it changes place.
                key(item) {
                    val isDragging = item == dragging
                    val lift by animateFloatAsState(if (isDragging) 1f else 0f, label = "lift")
                    val elevation by animateDpAsState(if (isDragging) 12.dp else 0.dp, label = "elev")
                    val itemLabel = label(item)
                    val reorder = stringResource(R.string.arrange_reorder, itemLabel)
                    Row(
                        Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffset else 0f
                                scaleX = 1f + 0.03f * lift
                                scaleY = scaleX
                                rotationZ = -1f * lift
                            }
                            .shadow(elevation, RoundedCornerShape(20.dp))
                            .fillMaxWidth()
                            .height(RowHeight)
                            .clip(RoundedCornerShape(20.dp))
                            .background(appColors.surface)
                            .pointerInput(item) {
                                detectDragGesturesAfterLongPress(onDragStart = { start(item) }, onDragEnd = { end() }, onDragCancel = { end() }) { change, d -> drag(item, change, d.y) }
                            }
                            .graphicsLayer { alpha = if (faded(item)) 0.55f else 1f }
                            .semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction(moveUp) { move(item, -1); onSave(); true },
                                    CustomAccessibilityAction(moveDown) { move(item, 1); onSave(); true },
                                )
                            }
                            .padding(start = 4.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp, 48.dp)
                                .pointerInput(item) {
                                    detectDragGestures(onDragStart = { start(item) }, onDragEnd = { end() }, onDragCancel = { end() }) { change, d -> drag(item, change, d.y) }
                                }
                                .semantics { contentDescription = reorder },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Grip, null, Modifier.size(18.dp), tint = appColors.muted)
                        }
                        content(item, itemLabel)
                    }
                }
            }
        }
    }
}
