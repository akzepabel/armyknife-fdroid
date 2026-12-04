package de.akzepabel.armyknife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** One of a row of quick choices (10 %, Days): 48 dp like every other control, outlined, or filled in the text colour when chosen. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, sidePadding: Dp = 12.dp, style: TextStyle = AppType.label) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) appColors.text else appColors.surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, appColors.outline, RoundedCornerShape(50)))
            .pressable(role = Role.RadioButton, label = text, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = sidePadding),
        contentAlignment = Alignment.Center,
    ) {
        // Shrinks rather than overflow when a chip is narrow (several in a row, longer German words).
        FitText(text, style = style, color = if (selected) appColors.background else appColors.text)
    }
}
