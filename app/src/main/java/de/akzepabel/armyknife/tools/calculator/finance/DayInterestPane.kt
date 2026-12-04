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
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.palette
import de.akzepabel.armyknife.tools.calculator.rememberLocalize
import de.akzepabel.armyknife.tools.money.ExprField
import de.akzepabel.armyknife.tools.money.rememberMoney
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** Day interest: capital, rate and days, on a year of 360 or 365 days. */
@Composable
fun DayInterestPane(modifier: Modifier) {
    val s by ModesStore.dayInterest.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    val money = rememberMoney()
    fun show(v: String?) = v ?: "—"
    Column(modifier.fillMaxWidth()) {
        PinnedResult(Modifier.weight(1f), fill = true, fields = {
            @Composable
            fun field(i: Int, label: Int, suffix: String, modifier: Modifier) {
                val text = s.texts[i]
                ExprField(
                    stringResource(label), text,
                    if (ExprInput.isSum(text)) localized((if (label == R.string.interest_capital) formatMoney(ExprInput.value(text) ?: 0.0) else formatNumber(ExprInput.value(text) ?: 0.0)).orEmpty()) else "",
                    s.active == i, { ModesStore.dayInterest.value = s.pick(i) }, modifier, height = 60.dp, suffix = suffix, palette = palette,
                )
            }
            field(0, R.string.interest_capital, money.symbol, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(1, R.string.interest_rate, "%", Modifier.weight(1f))
                field(2, R.string.interest_days, "", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FitText(stringResource(R.string.interest_year_of), style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f).padding(end = 12.dp))
                Segmented(
                    listOf(360, 365), s.basis, { b -> ModesStore.dayInterest.value = s.copy(basis = b) },
                    label = { stringResource(if (it == 360) R.string.interest_360 else R.string.interest_365) },
                    modifier = Modifier.width(160.dp), height = 40.dp,
                )
            }
        }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    FitText(stringResource(R.string.interest_earned), style = AppType.button, color = palette.ink(appColors.isDark), modifier = Modifier.weight(1f).padding(end = 12.dp))
                    BasicText(
                        show(s.interest?.let { localize(formatMoney(ExactFormat.cents(it))) }),
                        style = AppType.title.copy(color = appColors.text),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
                    )
                }
                Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                    FitText(stringResource(R.string.interest_capital_interest), style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Text(show(s.total?.let { localize(formatMoney(ExactFormat.cents(it))) }), style = AppType.title.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
