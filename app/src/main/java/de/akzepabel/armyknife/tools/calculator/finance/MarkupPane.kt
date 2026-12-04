package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.money.PinnedResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.ModesStore
import de.akzepabel.armyknife.tools.calculator.formatMoney
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.palette
import de.akzepabel.armyknife.tools.calculator.rememberLocalize
import de.akzepabel.armyknife.tools.money.ExprField
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.math.RoundingMode

/** Cost, selling price and a percentage: whichever two are given work out the third and the margins. */
@Composable
fun MarkupPane(modifier: Modifier, switchOnTop: Boolean = false) {
    val s by ModesStore.markup.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    fun money(v: Exact?) = v?.let { localize(formatMoney(ExactFormat.cents(it))) } ?: "–"
    fun pct(v: Exact?) = v?.let { localize(ExactFormat.display(it.toBigDecimal(16).setScale(2, RoundingMode.HALF_UP)) + " %") } ?: "–"
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // On a narrow screen the switch leaves the frame's top row for its own row here.
        if (switchOnTop) MarkupSolveSwitch(Modifier.fillMaxWidth())
        PinnedResult(Modifier.weight(1f), fill = true, fields = {
            // The solved value's slot holds the percentage.
            val labels = when (s.solve) {
                MarkupSolve.Margins -> listOf(R.string.calc_cost, R.string.calc_price)
                MarkupSolve.Price -> listOf(R.string.calc_cost, R.string.markup_percent)
                MarkupSolve.Cost -> listOf(R.string.calc_price, R.string.markup_percent)
            }
            labels.forEachIndexed { i, l ->
                val text = s.texts[i]
                val isPercent = l == R.string.markup_percent
                val sum = if (!ExprInput.isSum(text)) "" else localize((if (isPercent) formatNumber(ExprInput.value(text) ?: 0.0) else formatMoney(ExprInput.value(text) ?: 0.0)).orEmpty())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExprField(
                        stringResource(l), text, sum,
                        s.active == i, { ModesStore.markup.value = s.pick(i) }, Modifier.weight(1f), height = 60.dp, suffix = if (isPercent) "%" else "", palette = palette,
                    )
                    // What the percentage is measured on.
                    if (isPercent) Segmented(
                        MarkupPercent.entries, s.percentKind, { p -> ModesStore.markup.value = s.withPercent(p) },
                        label = { stringResource(if (it == MarkupPercent.Markup) R.string.calc_markup_pct else R.string.calc_margin) },
                        modifier = Modifier.width(190.dp), height = 52.dp,
                    )
                }
            }
        }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (s.solve != MarkupSolve.Margins) {
                    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        FitText(
                            stringResource(if (s.solve == MarkupSolve.Price) R.string.calc_price else R.string.calc_cost),
                            style = AppType.button, color = palette.ink(appColors.isDark), modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        BasicText(
                            money(if (s.solve == MarkupSolve.Price) s.solvedPrice else s.solvedCost),
                            style = AppType.title.copy(color = appColors.text),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
                        )
                    }
                }
                listOf(
                    stringResource(R.string.calc_profit) to money(s.profit),
                    stringResource(R.string.calc_markup_pct) to pct(s.markup),
                    stringResource(R.string.calc_margin) to pct(s.margin),
                ).forEachIndexed { i, (label, value) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = if (i == 0) 30.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = if (i == 0) AppType.label else AppType.button, color = if (i == 0) appColors.muted else palette.ink(appColors.isDark), modifier = Modifier.weight(1f))
                        Text(value, style = if (i == 0) AppType.title.copy(fontSize = 16.sp) else AppType.title.copy(fontSize = 24.sp), color = appColors.text, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** What the markup pane works out, for the top row of the pane's frame. */
@Composable
fun MarkupSolveSwitch(modifier: Modifier = Modifier) {
    val s by ModesStore.markup.collectAsStateWithLifecycle()
    Segmented(
        MarkupSolve.entries, s.solve, { v -> ModesStore.markup.value = s.withSolve(v) },
        label = {
            stringResource(
                when (it) {
                    MarkupSolve.Margins -> R.string.markup_margins
                    MarkupSolve.Price -> R.string.markup_price
                    MarkupSolve.Cost -> R.string.markup_cost
                },
            )
        },
        modifier = modifier, height = 40.dp,
    )
}
