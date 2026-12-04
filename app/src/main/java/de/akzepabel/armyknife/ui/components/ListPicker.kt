package de.akzepabel.armyknife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * A choice from a long list (unit categories, ingredients, languages): the chosen one on an outlined
 * button with ⌄, only as wide as it needs (room for the share glyph beside it), [title] small in front of it unless [showTitle] is false (where the screen already
 * says it), and a tap opens the whole list in a sheet instead of a chip row to scroll through. A
 * [trailing] value shows beside each option in the sheet, under [trailingHeader] ("g per cup").
 * With [group], options that follow each other under the same group name get a heading.
 */
@Composable
fun <T> ListPicker(
    title: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    palette: ToolPalette,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    trailingHeader: String? = null,
    trailing: (@Composable (T) -> String)? = null,
    group: (@Composable (T) -> String)? = null,
    label: @Composable (T) -> String,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = label(selected)
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(appColors.surface)
            .border(1.dp, appColors.outline, RoundedCornerShape(50))
            .pressable(label = "$title: $current") { open = true }
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTitle) Text(title, style = AppType.small, color = appColors.muted)
        // a long value shrinks rather than being cut off
        FitText(current, style = AppType.body.copy(fontWeight = FontWeight.ExtraBold), color = appColors.text, modifier = Modifier.weight(1f, fill = false), minSize = 12.sp)
        Icon(AppIcons.ChevronDown, null, Modifier.size(18.dp), tint = appColors.muted)
    }
    if (open) ListPickerSheet(title, options, selected, { onSelect(it); open = false }, { open = false }, palette, trailingHeader, trailing, label, group)
}

/** The sheet behind [ListPicker]: every option, the chosen one tinted and in view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> ListPickerSheet(
    title: String,
    options: List<T>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    palette: ToolPalette,
    trailingHeader: String?,
    trailing: (@Composable (T) -> String)?,
    label: @Composable (T) -> String,
    group: (@Composable (T) -> String)? = null,
) {
    val dark = appColors.isDark
    // each option, with a heading (a String) before the first of each group
    val groups = group?.let { g -> options.map { g(it) } }
    val rows: List<Any?> = if (groups == null) options else buildList {
        options.forEachIndexed { i, o ->
            if (i == 0 || groups[i] != groups[i - 1]) add(GroupHeading(groups[i]))
            add(o)
        }
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (rows.indexOf(selected) - 2).coerceAtLeast(0))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), ) {
            Text(title, style = AppType.screenTitle, color = appColors.text, modifier = Modifier.weight(1f).alignByBaseline())
            if (trailingHeader != null) Text(trailingHeader, style = AppType.small, color = appColors.muted, modifier = Modifier.alignByBaseline())
        }
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(rows) { _, row ->
                if (row is GroupHeading) {
                    Text(
                        row.name.uppercase(), style = AppType.overline, color = appColors.muted,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                    )
                    return@itemsIndexed
                }
                @Suppress("UNCHECKED_CAST") val o = row as T
                val on = o == selected
                val name = label(o)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .pressable(role = Role.RadioButton, label = name) { onPick(o) }
                        .semantics(mergeDescendants = true) { this.selected = on }
                        .background(if (on) palette.tint(dark) else Color.Transparent)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(name, style = AppType.body.copy(fontWeight = FontWeight.Bold), color = if (on) palette.ink(dark) else appColors.text, modifier = Modifier.weight(1f))
                    if (trailing != null) Text(trailing(o), style = AppType.label, color = if (on) palette.ink(dark) else appColors.muted)
                }
            }
        }
    }
}

private class GroupHeading(val name: String)
