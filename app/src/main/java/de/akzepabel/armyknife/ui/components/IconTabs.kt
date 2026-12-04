package de.akzepabel.armyknife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Tabs for a tool's modes, when there are too many for words: each an icon, and the chosen one
 * also its name. Unselected tabs stay narrow, so the chosen name has room even on small screens.
 */
@Composable
fun <T> IconTabs(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    icon: (T) -> ImageVector,
    label: @Composable (T) -> String,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(appColors.surface2).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val name = label(option)
            Row(
                (if (on) Modifier.weight(1f) else Modifier.width(40.dp))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) appColors.surface else Color.Transparent)
                    .pressable(role = Role.Tab, label = name) { onSelect(option) }
                    .semantics(mergeDescendants = true) { this.selected = on; contentDescription = name }
                    .padding(horizontal = if (on) 8.dp else 0.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = if (on) ink else appColors.muted
                // With five or more tabs the chosen one drops its icon, so its name has room.
                val wordsOnly = on && options.size >= 5
                if (!wordsOnly) Icon(icon(option), null, Modifier.size(20.dp), tint = tint)
                if (on) FitText(name, style = AppType.button, color = tint, modifier = Modifier.padding(start = if (wordsOnly) 0.dp else 8.dp))
            }
        }
    }
}
