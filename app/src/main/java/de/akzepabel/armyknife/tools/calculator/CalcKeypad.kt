package de.akzepabel.armyknife.tools.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/** Key code of AC, which clears the whole sum (C clears just the active field). */
const val ALL_CLEAR = 'A'

private enum class KeyKind { Number, Function, Operator, Accent }

private data class Key(val code: Char, val label: String, val kind: KeyKind, val description: String, val span: Int = 1)

/** The keypad's ⇅ key (see [CalcKeypad]'s `swap`). */
const val SWAP_KEY = 'S'

/**
 * The everyday keypad, the same in the calculator and in every Money mode:
 * AC/C ⌫ % ÷ · 7 8 9 × · 4 5 6 − · 1 2 3 + · 0 , and "=" or "Next".
 * [allClear] makes the first key AC instead of C; [next] makes the last key Next instead of "=";
 * [plusMinus] puts ± where % is, for fields that take a negative number; [swap] makes the last
 * key ⇅ ([SWAP_KEY]), for panes with one field that converts both ways (cups ↔ grams, °C ↔ °F).
 * [keyHeight] null shares the height out (landscape). Keys arrive at [onKey] as their codes:
 * digits, '.', '%' or '±', + − × ÷, '<' (delete), 'C', [ALL_CLEAR], '=' and [NEXT_KEY].
 */
@Composable
fun CalcKeypad(
    palette: ToolPalette,
    allClear: Boolean,
    next: Boolean,
    keyHeight: Dp?,
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    plusMinus: Boolean = false,
    swap: Boolean = false,
) {
    val first = if (allClear) Key(ALL_CLEAR, "AC", KeyKind.Function, stringResource(R.string.key_clear))
    else Key('C', "C", KeyKind.Function, stringResource(R.string.key_clear_field))
    val last = if (swap) Key(SWAP_KEY, "⇅", KeyKind.Accent, stringResource(R.string.converter_swap))
    else if (next) Key(NEXT_KEY, stringResource(R.string.key_next), KeyKind.Accent, stringResource(R.string.key_next_field))
    else Key('=', "=", KeyKind.Accent, stringResource(R.string.calc_equals))
    fun digit(c: Char) = Key(c, c.toString(), KeyKind.Number, c.toString())
    val rows = listOf(
        listOf(first, Key('<', "⌫", KeyKind.Function, stringResource(R.string.key_delete)), if (plusMinus) Key('±', "±", KeyKind.Function, stringResource(R.string.key_plus_minus)) else Key('%', "%", KeyKind.Function, stringResource(R.string.calc_percent)), Key('÷', "÷", KeyKind.Operator, stringResource(R.string.calc_divide))),
        listOf(digit('7'), digit('8'), digit('9'), Key('×', "×", KeyKind.Operator, stringResource(R.string.calc_multiply))),
        listOf(digit('4'), digit('5'), digit('6'), Key('−', "−", KeyKind.Operator, stringResource(R.string.calc_minus))),
        listOf(digit('1'), digit('2'), digit('3'), Key('+', "+", KeyKind.Operator, stringResource(R.string.calc_plus))),
        listOf(digit('0').copy(span = 2), Key('.', rememberDecimalSeparator().toString(), KeyKind.Number, stringResource(R.string.key_decimal)), last),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().let { if (keyHeight == null) it.weight(1f) else it.height(keyHeight) },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { key -> KeyButton(key, palette, Modifier.weight(key.span.toFloat()).fillMaxHeight()) { onKey(key.code) } }
            }
        }
    }
}

@Composable
private fun KeyButton(key: Key, palette: ToolPalette, modifier: Modifier, onClick: () -> Unit) {
    val dark = appColors.isDark
    val (bg, fg) = when (key.kind) {
        KeyKind.Number -> appColors.surface to appColors.text
        KeyKind.Function -> appColors.surface2 to appColors.text
        KeyKind.Operator -> palette.tint(dark) to palette.ink(dark)
        KeyKind.Accent -> palette.accent to Color.White
    }
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .pressable(label = key.description) {
                Vibration.tick()
                onClick()
            }
            .semantics { contentDescription = key.description },
        contentAlignment = Alignment.Center,
    ) {
        if (key.code == NEXT_KEY) {
            FitText(key.label, style = AppType.button, color = fg, modifier = Modifier.padding(horizontal = 8.dp))
        } else {
            val small = key.code == ALL_CLEAR || key.code == 'C'
            Text(key.label, style = AppType.numeric.copy(fontSize = if (small) 21.sp else 28.sp, letterSpacing = 0.sp), color = fg)
        }
    }
}
