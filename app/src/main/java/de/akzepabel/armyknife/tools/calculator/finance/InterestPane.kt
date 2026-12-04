package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.tools.money.PinnedResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.akzepabel.armyknife.ui.components.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.ModesStore
import de.akzepabel.armyknife.tools.money.ExprField
import de.akzepabel.armyknife.tools.money.rememberMoney
import de.akzepabel.armyknife.tools.calculator.formatMoney
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

private val palette = ToolPalettes.Calculator

/** The menu's name for a value that can be solved for. */
private fun solveLabel(s: InterestSolve) = when (s) {
    InterestSolve.Balance -> R.string.interest_solve_balance
    InterestSolve.Monthly -> R.string.interest_monthly_needed
    InterestSolve.Years -> R.string.interest_time
    InterestSolve.Rate -> R.string.interest_rate
    InterestSolve.Instalment -> R.string.interest_each_month
    InterestSolve.Amount -> R.string.interest_can_borrow
}

/** Save or borrow, for the top row of the pane's frame. */
@Composable
fun InterestKindSwitch(modifier: Modifier = Modifier) {
    val s by ModesStore.interest.collectAsStateWithLifecycle()
    Segmented(
        InterestKind.entries, s.kind, { k -> ModesStore.interest { it.withKind(k) } },
        label = { stringResource(if (it == InterestKind.Save) R.string.interest_save else R.string.interest_borrow) },
        modifier = modifier, height = 40.dp,
    )
}

/** Saving or borrowing at interest: the fields, what is solved for, how often interest is added, and the outcome. */
@Composable
fun InterestPane(modifier: Modifier) {
    val s by ModesStore.interest.collectAsStateWithLifecycle()
    val money = rememberMoney()
    val dark = appColors.isDark
    @Composable
    fun show(v: Double?) = v?.takeIf { s.answered }?.let { money.show(localized(formatMoney(it).orEmpty())) } ?: "—"

    @Composable
    fun rate(v: Double?) = v?.let { localized(formatMoney(it).orEmpty() + " %") } ?: "—"

    /** Whole months as years and months, e.g. "7 years 3 months". */
    @Composable
    fun duration(n: Int?): String {
        n ?: return "—"
        val years = pluralStringResource(R.plurals.interest_dur_years, n / 12, n / 12)
        val months = pluralStringResource(R.plurals.interest_dur_months, n % 12, n % 12)
        return when {
            n % 12 == 0 -> years
            n < 12 -> months
            else -> "$years $months"
        }
    }

    PinnedResult(modifier, fields = {
        @Composable
        fun field(f: InterestField, modifier: Modifier) {
            val text = s.text(f)
            val (label, suffix) = when (f) {
                InterestField.Start -> R.string.interest_start to money.symbol
                InterestField.Monthly -> R.string.interest_monthly to money.symbol
                InterestField.Amount -> R.string.interest_amount to money.symbol
                InterestField.Rate -> R.string.interest_rate to "%"
                InterestField.Years -> R.string.interest_years to ""
                InterestField.Goal -> (if (s.kind == InterestKind.Save) R.string.interest_target else R.string.interest_instalment) to money.symbol
            }
            val sum = when {
                !ExprInput.isSum(text) -> ""
                f == InterestField.Rate -> localized(formatNumber(s.rateValue).orEmpty())
                f == InterestField.Years -> s.yearsCount.toString()
                else -> localized(formatMoney(ExprInput.value(text) ?: 0.0).orEmpty())
            }
            ExprField(
                stringResource(label), text, sum, active = s.active == f, onClick = { ModesStore.interest { it.copy(active = f) } },
                modifier = modifier, height = 54.dp, suffix = suffix, palette = palette,
                maxSize = if (f == InterestField.Amount || (f == InterestField.Goal && s.kind == InterestKind.Borrow)) 30.sp else 26.sp,
            )
        }
        if (s.kind == InterestKind.Save) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(s.fields[0], Modifier.weight(1f))
                field(s.fields[1], Modifier.weight(1f))
            }
        } else {
            field(s.fields[0], Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field(s.fields[s.fields.size - 2], Modifier.weight(1f))
            field(s.fields.last(), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(stringResource(R.string.interest_added), style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f).padding(end = 12.dp))
            Segmented(
                listOf(false, true), s.yearly, { y -> ModesStore.interest { it.copy(yearly = y) } },
                label = { stringResource(if (it) R.string.interest_yearly else R.string.interest_monthly_added) },
                modifier = Modifier.width(160.dp), height = 40.dp,
            )
        }
    }) {
        val paidColor = if (dark) Color(0xFF5A6E80) else Color(0xFFAEB9CC)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            val big: String
            val bigLabel: String
            val share: Pair<Double, Double>
            if (s.kind == InterestKind.Save) {
                DotRow(stringResource(R.string.interest_paid_in), show(s.paidIn), paidColor)
                DotRow(stringResource(R.string.interest_earned), show(s.earned), palette.accent)
                when (s.solving) {
                    InterestSolve.Monthly -> {
                        big = show(s.solvedMonthly)
                        bigLabel = stringResource(R.string.interest_monthly_needed)
                    }
                    InterestSolve.Years -> {
                        big = duration(s.solvedMonths)
                        bigLabel = stringResource(R.string.interest_time)
                    }
                    InterestSolve.Rate -> {
                        big = rate(s.solvedRate)
                        bigLabel = stringResource(R.string.interest_rate)
                    }
                    else -> {
                        big = show(s.balance)
                        bigLabel = pluralStringResource(R.plurals.interest_after_years, s.yearsShown, s.yearsShown)
                    }
                }
                share = s.paidIn to s.earned
            } else {
                DotRow(stringResource(R.string.interest_owed), show(s.interestOwed), palette.accent)
                DotRow(stringResource(R.string.interest_repaid), show(s.repaid), Color.Transparent)
                when (s.solving) {
                    InterestSolve.Amount -> {
                        big = show(s.solvedAmount)
                        bigLabel = stringResource(R.string.interest_can_borrow)
                    }
                    InterestSolve.Years -> {
                        big = duration(s.solvedMonths)
                        bigLabel = stringResource(R.string.interest_time)
                    }
                    InterestSolve.Rate -> {
                        big = rate(s.solvedRate)
                        bigLabel = stringResource(R.string.interest_rate)
                    }
                    else -> {
                        big = show(s.instalment)
                        bigLabel = stringResource(R.string.interest_each_month)
                    }
                }
                share = s.amountShown to (s.interestOwed ?: 0.0)
            }
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                // What the big number is, and the menu to work out another value instead.
                var open by remember { mutableStateOf(false) }
                val solveFor = stringResource(R.string.calc_solve_for)
                Box(Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).clickable(onClickLabel = solveFor) { open = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FitText(bigLabel, style = AppType.button, color = palette.ink(dark), modifier = Modifier.weight(1f, fill = false))
                        Icon(AppIcons.ChevronDown, null, tint = palette.ink(dark), modifier = Modifier.padding(start = 4.dp).size(18.dp))
                    }
                    DropdownMenu(open, { open = false }, containerColor = appColors.surface) {
                        InterestSolve.options(s.kind).forEach { v ->
                            DropdownMenuItem(
                                { Text(stringResource(solveLabel(v)), style = AppType.button.copy(fontSize = 16.sp), color = if (v == s.solving) palette.ink(dark) else appColors.text) },
                                { open = false; ModesStore.interest { it.withSolve(v) } },
                            )
                        }
                    }
                }
                BasicText(
                    big,
                    style = AppType.title.copy(color = appColors.text),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
                )
            }
            // How much of the outcome is money paid in (or borrowed) and how much is interest.
            val total = if (s.answered) share.first + share.second else 0.0
            Row(Modifier.padding(top = 4.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(appColors.surface2)) {
                if (total > 0) {
                    val a = (share.first / total).toFloat().coerceIn(0f, 1f)
                    if (a > 0f) Box(Modifier.weight(a).fillMaxHeight().background(paidColor))
                    if (a < 1f) Box(Modifier.weight(1f - a).fillMaxHeight().background(palette.accent))
                }
            }
        }
    }
}

@Composable
private fun DotRow(label: String, value: String, dot: Color) {
    Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        FitText(label, style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f).padding(start = 8.dp, end = 12.dp))
        Text(value, style = AppType.title.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1, softWrap = false)
    }
}
