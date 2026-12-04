package de.akzepabel.armyknife.tools.converter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/** A unit's name in the app's language: its string, or for a currency the locale's own name. */
@Composable
fun unitName(unit: MeasureUnit): String =
    unit.label?.invoke(LocalConfiguration.current.locales[0]) ?: stringResource(unit.name)

/**
 * The bottom sheet listing [units] to pick from, with a heading where a group (UK, US, historic)
 * starts. Picking one calls [onPick] and closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitPickerSheet(
    title: String,
    units: List<MeasureUnit>,
    current: MeasureUnit,
    palette: ToolPalette,
    onPick: (MeasureUnit) -> Unit,
    onDismiss: () -> Unit,
    symbol: @Composable (MeasureUnit) -> String = { it.symbol },
) {
    val dark = appColors.isDark
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = appColors.surface) {
        Text(
            title,
            style = AppType.screenTitle,
            color = appColors.text,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(units, key = { _, unit -> unit.id }) { i, unit ->
                val group = unit.group
                if (group != null && group != units.getOrNull(i - 1)?.group) {
                    Overline(stringResource(group.label), Modifier.padding(start = 20.dp, end = 20.dp, top = if (i == 0) 4.dp else 20.dp, bottom = 8.dp))
                }
                val selected = unit == current
                val name = unitName(unit)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressable(label = name) {
                            onPick(unit)
                            onDismiss()
                        }
                        .background(if (selected) palette.tint(dark) else Color.Transparent)
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, style = AppType.body, color = if (selected) palette.ink(dark) else appColors.text, modifier = Modifier.weight(1f))
                    Text(symbol(unit), style = AppType.label, color = if (selected) palette.ink(dark) else appColors.muted)
                }
            }
        }
    }
}
