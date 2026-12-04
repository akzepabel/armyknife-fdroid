package de.akzepabel.armyknife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/** A small value with − and + beside it (dice count, tip percent, people). The buttons sit as far from the box's end as from its top and bottom. */
@Composable
fun Stepper(
    label: String,
    value: String,
    palette: ToolPalette,
    onDec: () -> Unit,
    onInc: () -> Unit,
    modifier: Modifier = Modifier,
    decLabel: String = stringResource(R.string.decide_lower, label),
    incLabel: String = stringResource(R.string.decide_raise, label),
) {
    val dark = appColors.isDark
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            FitText(label, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
            FitText(value, style = AppType.title, color = appColors.text)
        }
        CircleIconButton(AppIcons.Minus, decLabel, onDec, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
        Box(Modifier.width(8.dp))
        CircleIconButton(AppIcons.Plus, incLabel, onInc, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
    }
}

/**
 * A whole number you can type, or nudge with − and +. A typed value applies on Done or when the
 * field loses focus.
 */
@Composable
fun RangeField(
    label: String,
    value: Int,
    palette: ToolPalette,
    onSet: (Int) -> Unit,
    onDec: () -> Unit,
    onInc: () -> Unit,
    modifier: Modifier = Modifier,
    maxDigits: Int = 7,
) {
    val dark = appColors.isDark
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf("$value") }
    var focused by remember { mutableStateOf(false) }
    val outline = appColors.outline
    // Follow outside changes (−/+, clamping) unless the user is typing.
    LaunchedEffect(value, focused) { if (!focused) text = "$value" }
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
            BasicTextField(
                text,
                { t -> text = t.filter(Char::isDigit).take(maxDigits) },
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        if (focused && !it.isFocused) text.toIntOrNull()?.let(onSet)
                        focused = it.isFocused
                    }
                    .semantics { contentDescription = label }
                    // An underline marks the value as typeable.
                    .drawBehind {
                        val y = size.height - 1.dp.toPx()
                        drawLine(if (focused) palette.accent else outline, Offset(0f, y), Offset(size.width, y), if (focused) 2.dp.toPx() else 1.dp.toPx())
                    },
                textStyle = AppType.title.copy(color = appColors.text),
                singleLine = true,
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            )
        }
        CircleIconButton(AppIcons.Minus, stringResource(R.string.decide_lower, label), { focus.clearFocus(); onDec() }, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
        Box(Modifier.width(8.dp))
        CircleIconButton(AppIcons.Plus, stringResource(R.string.decide_raise, label), { focus.clearFocus(); onInc() }, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
    }
}
