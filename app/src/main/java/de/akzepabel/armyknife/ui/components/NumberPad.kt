package de.akzepabel.armyknife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * A keypad key. [code] is what pressing it sends: a digit, '.', 'C' (clear), '<' (delete), or a
 * screen's own code. [accent] keys (such as "Next") take the tool's colour. [digit] keys (digits,
 * and letters that work as digits: hex A–F, Roman numerals) sit on the lighter face; a key that
 * isn't [enabled] is dimmed and does nothing.
 */
data class PadKey(
    val label: String,
    val code: Char,
    val span: Int = 1,
    val icon: ImageVector? = null,
    val description: String = label,
    val accent: Boolean = false,
    val digit: Boolean = code.isDigit(),
    val enabled: Boolean = true,
    /** For signs the app's fonts lack (Maya numerals). */
    val fontFamily: FontFamily? = null,
)

/** [PadKey.code] of the key that moves on to the next field. */
const val NEXT_KEY = 'N'

/**
 * The plain number keypad: digits, decimal separator, clear and delete. With [next] the last row
 * ends in a "Next" key that moves between fields; without it 0 takes the whole row.
 */
@Composable
fun plainPadRows(next: Boolean): List<List<PadKey>> = listOf(
    listOf(PadKey("7", '7'), PadKey("8", '8'), PadKey("9", '9'), PadKey("C", 'C', description = stringResource(R.string.key_clear))),
    listOf(PadKey("4", '4'), PadKey("5", '5'), PadKey("6", '6'), PadKey("⌫", '<', description = stringResource(R.string.key_delete))),
    listOf(
        PadKey("1", '1'), PadKey("2", '2'), PadKey("3", '3'),
        // The key types '.', whatever it shows; numbers are stored with a point.
        PadKey(rememberDecimalSeparator().toString(), '.', description = stringResource(R.string.key_decimal)),
    ),
    if (next) listOf(PadKey("0", '0', span = 3), PadKey(stringResource(R.string.key_next), NEXT_KEY, description = stringResource(R.string.key_next_field), accent = true))
    else listOf(PadKey("0", '0', span = 4)),
)

@Composable
fun NumberPad(
    rows: List<List<PadKey>>,
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 64.dp,
    accent: Color = appColors.text,
) {
    // On a short screen the keys get lower, so every row stays on screen.
    BoxWithConstraints(modifier) {
        val fit = if (constraints.hasBoundedHeight) (maxHeight - 8.dp * (rows.size - 1)) / rows.size else keyHeight
        val height = minOf(keyHeight, fit).coerceAtLeast(40.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val isAction = !key.digit
                        Box(
                            Modifier
                                .weight(key.span.toFloat())
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    when {
                                        !key.enabled -> Color.Transparent
                                        key.accent -> accent
                                        isAction -> appColors.surface2
                                        else -> appColors.surface
                                    },
                                )
                                .then(
                                    if (key.enabled) Modifier.pressable(label = key.description) {
                                        Vibration.tick()
                                        onKey(key.code)
                                    } else Modifier,
                                )
                                .semantics { contentDescription = key.description },
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                key.icon != null -> Icon(key.icon, null, Modifier.size(24.dp), tint = appColors.text)
                                key.accent -> FitText(key.label, style = AppType.button, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp))
                                else -> Text(
                                    key.label,
                                    style = AppType.numeric.copy(fontSize = if (key.label.length > 1 && key.label != "⌫") 22.sp else 26.sp, letterSpacing = 0.sp, fontFamily = key.fontFamily ?: AppType.numeric.fontFamily),
                                    color = if (key.enabled) appColors.text else appColors.muted.copy(alpha = 0.45f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
