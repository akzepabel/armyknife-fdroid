package de.akzepabel.armyknife.tools.decide

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

private val palette = ToolPalettes.Decide

/**
 * Lists of one's own options (who pays, where to eat): draw one, or put them all in order. With
 * "no repeats" each option comes up once before any comes up again. Hold a list's chip to rename
 * or delete it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.ListPane(state: DecideState, onDraw: () -> Unit, pop: Float) {
    val dark = appColors.isDark
    val res = LocalResources.current
    var naming by remember { mutableStateOf<Int?>(null) } // -1: a new list
    val list = state.currentList

    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(state.lists) { i, l -> ListChip(l.name, i == state.listIndex, { DecideStore.change { it.selectList(i) } }, { naming = i }) }
        }
        CircleIconButton(AppIcons.Plus, stringResource(R.string.decide_new_list), { naming = -1 }, size = 40.dp, iconSize = 18.dp)
    }

    // The result: tap it to draw, like the other modes.
    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(palette.tint(dark))
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = stringResource(R.string.decide_draw)) { onDraw() }
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val order = state.listOrder
        when {
            order != null -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                order.forEachIndexed { i, item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", style = AppType.title, color = palette.ink(dark), modifier = Modifier.padding(end = 12.dp))
                        Text(item, style = AppType.title, color = appColors.text)
                    }
                }
            }
            state.listResult != null -> BasicText(
                state.listResult,
                style = AppType.numeric.copy(color = appColors.text, textAlign = TextAlign.Center, fontSize = 48.sp),
                maxLines = 3,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 56.sp),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            else -> Text(
                stringResource(
                    when {
                        list == null || list.items.isEmpty() -> R.string.decide_list_empty
                        state.allDrawn -> R.string.decide_all_drawn
                        else -> R.string.decide_tap_draw
                    },
                ),
                style = AppType.label,
                color = palette.ink(dark),
                textAlign = TextAlign.Center,
            )
        }
    }

    // The options, each removable, and a field for another.
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (list != null && list.items.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.items.forEach { item ->
                    val used = state.listNoRepeat && item in state.listDrawn
                    val remove = stringResource(R.string.decide_remove_option, item)
                    Row(
                        Modifier.heightIn(min = 36.dp).clip(CircleShape).background(if (used) appColors.surface2 else palette.tint(dark)).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item, style = AppType.label, color = if (used) appColors.muted else palette.ink(dark))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).pressable(label = remove) { DecideStore.change { it.removeItem(item) } }.semantics { contentDescription = remove },
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.Close, null, Modifier.size(14.dp), tint = if (used) appColors.muted else palette.ink(dark)) }
                    }
                }
            }
        }
        var text by remember { mutableStateOf("") }
        fun add() {
            if (text.isBlank()) return
            DecideStore.change { it.addItem(text, res.getString(R.string.decide_list_default, it.lists.size + 1)) }
            text = ""
        }
        val hint = stringResource(R.string.decide_add_option)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(CircleShape).background(appColors.background).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text(hint, style = AppType.body, color = appColors.muted)
                BasicTextField(
                    text, { text = it.take(DecideState.MAX_NAME) },
                    textStyle = AppType.body.copy(color = appColors.text),
                    singleLine = true,
                    cursorBrush = SolidColor(palette.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
                )
            }
            CircleIconButton(AppIcons.Plus, stringResource(R.string.decide_add), ::add, size = 44.dp, iconSize = 18.dp, container = Color.Transparent, content = palette.ink(dark))
        }
    }
    Box(Modifier.padding(top = 8.dp)) {
        NoRepeatRow(
            state.listNoRepeat,
            if (!state.listNoRepeat) stringResource(R.string.decide_list_repeats)
            else stringResource(R.string.decide_left, state.listPool.size),
        ) { on -> DecideStore.change { it.withListNoRepeat(on) } }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(
            stringResource(R.string.decide_order), { DecideStore.change { it.shuffle() } },
            container = palette.tint(dark), content = palette.ink(dark), height = 72.dp, modifier = Modifier.weight(1f),
        )
        PillButton(
            stringResource(if (state.allDrawn) R.string.decide_start_over else R.string.decide_draw), onDraw,
            container = palette.accent, content = Color.White, height = 72.dp, modifier = Modifier.weight(2f),
        )
    }

    naming?.let { i ->
        val existing = state.lists.getOrNull(i)
        var name by remember(i) { mutableStateOf(existing?.name ?: res.getString(R.string.decide_list_default, state.lists.size + 1)) }
        AlertDialog(
            onDismissRequest = { naming = null },
            containerColor = appColors.surface,
            title = { Text(stringResource(if (existing == null) R.string.decide_new_list else R.string.decide_edit_list), style = AppType.title, color = appColors.text) },
            text = { OutlinedTextField(name, { name = it.take(DecideState.MAX_NAME) }, label = { Text(stringResource(R.string.decide_list_name)) }, singleLine = true) },
            confirmButton = {
                TextButton({
                    DecideStore.change { if (existing == null) it.addList(name) else it.renameList(i, name) }
                    naming = null
                }) { Text(stringResource(R.string.action_save), style = AppType.button) }
            },
            dismissButton = {
                if (existing != null) TextButton({ DecideStore.change { it.deleteList(i) }; naming = null }) {
                    Text(stringResource(R.string.action_delete), style = AppType.button, color = ToolPalettes.Compass.accent)
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListChip(name: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(if (selected) appColors.text else appColors.surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, appColors.outline, CircleShape))
            .combinedClickable(onLongClickLabel = stringResource(R.string.decide_edit_list), onLongClick = onLongClick, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, style = AppType.label, color = if (selected) appColors.background else appColors.text, maxLines = 1)
    }
}
