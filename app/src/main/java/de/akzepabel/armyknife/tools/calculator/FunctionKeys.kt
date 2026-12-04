package de.akzepabel.armyknife.tools.calculator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.math.MathKey
import de.akzepabel.armyknife.tools.calculator.math.Tok
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/** A function key: its face (text with an optional exponent, or the fraction template) and what it does. */
private data class FnKey(
    val label: String,
    val description: String,
    val press: () -> Unit,
    val sup: String = "",
    val fraction: Boolean = false,
    val mixed: Boolean = false,
    val word: Boolean = false,
    val toggled: Boolean? = null,
    val tinted: Boolean = false,
    val span: Int = 1,
    /** Choices the key offers in a menu instead of acting at once (the VAT rates). */
    val menu: List<Pair<String, () -> Unit>> = emptyList(),
)

/**
 * The School page's keys above the everyday keypad, two rows of seven; with 2nd they become the
 * inverse functions and the rarer ones, for one key press as on a school calculator. With [x]
 * (typing f(x) for the value table) the n! key types x instead.
 */
@Composable
fun SchoolKeys(palette: ToolPalette, second: Boolean, keyHeight: Dp, onKey: (CalcKey) -> Unit, modifier: Modifier = Modifier, x: Boolean = false) {
    fun m(k: MathKey) = { onKey(CalcKey.Math(k)) }
    val keys = listOf(
        FnKey(stringResource(R.string.calc_second), stringResource(R.string.calc_second_desc), { onKey(CalcKey.Second) }, word = true, toggled = second),
        FnKey("(", stringResource(R.string.calc_open), m(MathKey.Open)),
        FnKey(")", stringResource(R.string.calc_close), m(MathKey.Close)),
        if (second) FnKey("", stringResource(R.string.calc_mixed), m(MathKey.Mixed), fraction = true, mixed = true)
        else FnKey("", stringResource(R.string.calc_fraction), m(MathKey.Fraction), fraction = true),
        if (second) FnKey("x", stringResource(R.string.calc_cube), m(MathKey.Cube), sup = "3") else FnKey("x", stringResource(R.string.calc_square), m(MathKey.Square), sup = "2"),
        if (second) FnKey("x", stringResource(R.string.calc_reciprocal), m(MathKey.Reciprocal), sup = "−1") else FnKey("x", stringResource(R.string.calc_power), m(MathKey.Power), sup = "y"),
        if (second) FnKey("ⁿ√", stringResource(R.string.calc_nroot), m(MathKey.NthRoot)) else FnKey("√", stringResource(R.string.calc_sqrt), m(MathKey.Sqrt)),
        if (second) FnKey("sin", stringResource(R.string.calc_asin), m(MathKey.Func(Tok.ASIN)), sup = "−1") else FnKey("sin", stringResource(R.string.calc_sin), m(MathKey.Func(Tok.SIN))),
        if (second) FnKey("cos", stringResource(R.string.calc_acos), m(MathKey.Func(Tok.ACOS)), sup = "−1") else FnKey("cos", stringResource(R.string.calc_cos), m(MathKey.Func(Tok.COS))),
        if (second) FnKey("tan", stringResource(R.string.calc_atan), m(MathKey.Func(Tok.ATAN)), sup = "−1") else FnKey("tan", stringResource(R.string.calc_tan), m(MathKey.Func(Tok.TAN))),
        if (second) FnKey("10", stringResource(R.string.calc_ten_pow), { onKey(CalcKey.Math(MathKey.Digit('1'))); onKey(CalcKey.Math(MathKey.Digit('0'))); onKey(CalcKey.Math(MathKey.Power)) }, sup = "x")
        else FnKey("log", stringResource(R.string.calc_log), m(MathKey.Func(Tok.LOG))),
        if (second) FnKey("e", stringResource(R.string.calc_e_pow), { onKey(CalcKey.Math(MathKey.Const(Tok.E))); onKey(CalcKey.Math(MathKey.Power)) }, sup = "x")
        else FnKey("ln", stringResource(R.string.calc_ln), m(MathKey.Func(Tok.LN))),
        if (second) FnKey("e", stringResource(R.string.calc_e), m(MathKey.Const(Tok.E))) else FnKey("π", stringResource(R.string.calc_pi), m(MathKey.Const(Tok.PI))),
        when {
            second -> FnKey("nCr", stringResource(R.string.calc_choose), m(MathKey.Choose))
            x -> FnKey("x", "x", m(MathKey.Const(Tok.X)))
            else -> FnKey("n!", stringResource(R.string.calc_factorial), m(MathKey.Factorial))
        },
    )
    KeyGrid(keys, 7, palette, keyHeight, modifier)
}

/**
 * The Finance page's keys: VAT on and off, each offering Germany's two rates (19 % and the reduced
 * 7 %) or another one typed in; discount and Skonto, change, and the markup, interest and day
 * interest panes.
 */
@Composable
fun FinanceKeys(
    palette: ToolPalette,
    keyHeight: Dp,
    onKey: (CalcKey) -> Unit,
    onMarkup: () -> Unit,
    onInterest: () -> Unit,
    onDayInterest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fun m(k: MathKey) = { onKey(CalcKey.Math(k)) }
    val other = stringResource(R.string.calc_vat_other)
    val labels = VAT_RATES.map { localized("$it %") }
    fun rates(key: (String) -> MathKey) = VAT_RATES.mapIndexed { i, r -> labels[i] to m(key(r)) } + (other to m(key("")))
    val keys = listOf(
        FnKey(stringResource(R.string.calc_vat_add), stringResource(R.string.calc_vat_add_desc), {}, word = true, tinted = true, menu = rates { MathKey.VatAdd(it) }),
        FnKey(stringResource(R.string.calc_vat_off), stringResource(R.string.calc_vat_off_desc), {}, word = true, tinted = true, menu = rates { MathKey.VatOff(it) }),
        FnKey(stringResource(R.string.calc_discount), stringResource(R.string.calc_discount), m(MathKey.Discount), word = true),
        FnKey(stringResource(R.string.calc_skonto), stringResource(R.string.calc_skonto), m(MathKey.Skonto), word = true),
        FnKey("Δ%", stringResource(R.string.calc_change_desc), m(MathKey.Change), word = true),
        FnKey(stringResource(R.string.calc_markup), stringResource(R.string.calc_markup), onMarkup, word = true),
        FnKey(stringResource(R.string.money_mode_interest), stringResource(R.string.money_mode_interest), onInterest, word = true),
        FnKey(stringResource(R.string.interest_day), stringResource(R.string.interest_day), onDayInterest, word = true),
    )
    KeyGrid(keys, 4, palette, keyHeight, modifier)
}



/** Germany's two VAT rates: the standard one and the reduced one (food, books, local transport). */
private val VAT_RATES = listOf("19", "7")

@Composable
private fun KeyGrid(keys: List<FnKey>, columns: Int, palette: ToolPalette, keyHeight: Dp, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val rows = ArrayList<List<FnKey>>()
        var row = ArrayList<FnKey>()
        var used = 0
        for (k in keys) {
            if (used + k.span > columns) { rows += row; row = ArrayList(); used = 0 }
            row += k
            used += k.span
        }
        if (row.isNotEmpty()) rows += row
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                r.forEach { k -> FnButton(k, palette, Modifier.weight(k.span.toFloat()).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun FnButton(k: FnKey, palette: ToolPalette, modifier: Modifier) {
    val dark = appColors.isDark
    val (bg, fg) = when {
        k.toggled == true -> palette.accent to palette.onAccent
        k.toggled == false || k.tinted -> palette.tint(dark) to palette.ink(dark)
        else -> appColors.surface2 to appColors.text
    }
    val on = stringResource(R.string.status_on)
    val off = stringResource(R.string.status_off)
    var open by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .pressable(label = k.description) {
                Vibration.tick()
                if (k.menu.isNotEmpty()) open = true else k.press()
            }
            .semantics {
                contentDescription = k.description
                if (k.toggled != null) stateDescription = if (k.toggled) on else off
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            k.fraction -> FractionFace(fg, k.mixed)
            k.word -> FitText(k.label, style = AppType.button.copy(fontSize = 14.sp), color = fg, modifier = Modifier.padding(horizontal = 4.dp))
            else -> Text(
                buildAnnotatedString {
                    append(k.label)
                    if (k.sup.isNotEmpty()) withStyle(SpanStyle(fontSize = 0.62.em, baselineShift = BaselineShift(0.55f))) { append(k.sup) }
                },
                style = AppType.numeric.copy(fontSize = if (k.label.length > 2) 16.sp else 18.sp, letterSpacing = 0.sp),
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
        }
        DropdownMenu(open, { open = false }, containerColor = appColors.surface) {
            k.menu.forEach { (label, action) ->
                DropdownMenuItem(
                    { Text(label, style = AppType.button.copy(fontSize = 16.sp), color = appColors.text) },
                    { open = false; action() },
                )
            }
        }
    }
}

/** The fraction key's face: two boxes over a bar, with a whole-number box in front for a mixed number. */
@Composable
private fun FractionFace(color: Color, mixed: Boolean) {
    Canvas(Modifier.size(if (mixed) 26.dp else 18.dp, 24.dp)) {
        val s = 1.5.dp.toPx()
        val box = Size(8.dp.toPx(), 7.dp.toPx())
        val r = CornerRadius(1.5.dp.toPx())
        val x = if (mixed) 10.dp.toPx() else 1.dp.toPx()
        val cx = x + 7.5.dp.toPx()
        if (mixed) drawRoundRect(color, Offset(0f, size.height / 2 - 5.dp.toPx()), Size(7.dp.toPx(), 10.dp.toPx()), r, style = Stroke(s))
        drawRoundRect(color, Offset(cx - box.width / 2, 2.dp.toPx()), box, r, style = Stroke(s))
        drawLine(color, Offset(x, size.height / 2), Offset(x + 15.dp.toPx(), size.height / 2), strokeWidth = 2.dp.toPx())
        drawRoundRect(color, Offset(cx - box.width / 2, size.height - 2.dp.toPx() - box.height), box, r, style = Stroke(s))
    }
}
