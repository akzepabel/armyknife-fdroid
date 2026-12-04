package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.ui.components.holdToCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.formatMoney
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.converter.UnitPickerSheet
import de.akzepabel.armyknife.tools.converter.unitName
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val palette = ToolPalettes.Money

private enum class Side { From, To }

/** Whether the currency mode has rates to work with, so the keypad has something to type into. */
@Composable
fun currencyReady(): Boolean {
    val enabled by CurrencyRates.enabled.collectAsStateWithLifecycle()
    val rates by CurrencyRates.rates.collectAsStateWithLifecycle()
    return enabled && rates != null
}

/**
 * The currency converter: an amount (which may be a sum) in one currency and what it comes to in
 * another, with a swap button between them. The rates are opt-in, as they are the only thing that
 * goes online; until they are switched on, this explains that and offers to.
 */
@Composable
fun CurrencyPane(modifier: Modifier) {
    val enabled by CurrencyRates.enabled.collectAsStateWithLifecycle()
    val rates by CurrencyRates.rates.collectAsStateWithLifecycle()
    val status by CurrencyRates.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { CurrencyRates.refresh() }
    val r = rates
    if (!enabled || r == null) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            RatesCard(enabled, status)
        }
        return
    }
    val state by MoneyStore.currency.collectAsStateWithLifecycle()
    val category = remember(r) { Currencies.category(r) }
    var picking by remember { mutableStateOf<Side?>(null) }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val from = category.unit(state.from)
                val to = category.unit(state.to)
                CurrencyCard(
                    name = from?.let { unitName(it) } ?: state.from,
                    code = state.from,
                    value = localized(ExprInput.pretty(state.input).ifEmpty { "0" }),
                    sum = if (ExprInput.isSum(state.input)) localized(formatMoney(state.amount, CurrencyState.decimals(state.from)).orEmpty()) else "",
                    active = true,
                    onPick = { picking = Side.From },
                )
                val converted = state.converted(r)
                val out = converted?.let { exactCurrencyAmount(it, state.to) }?.let { localized(it) }
                val compact = converted?.let { compactCurrencyAmount(it, state.to) }
                val short = compact?.let {
                    val unit = when (it.scale) {
                        CurrencyScale.Lakh -> R.string.money_scale_lakh
                        CurrencyScale.Crore -> R.string.money_scale_crore
                        CurrencyScale.Million -> R.string.money_scale_million
                        CurrencyScale.Billion -> R.string.money_scale_billion
                    }
                    "${localized(it.number)} ${stringResource(unit)}"
                }
                CurrencyCard(
                    name = to?.let { unitName(it) } ?: state.to,
                    code = state.to,
                    value = short ?: out ?: "—",
                    sum = "",
                    active = false,
                    onPick = { picking = Side.To },
                    exact = if (short != null) out else null,
                    // Holding the result always copies its full amount.
                    holdText = { out?.let { "$it ${state.to}" } },
                )
            }
            val swapLabel = stringResource(R.string.money_swap)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-28).dp, y = 94.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(appColors.background)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .pressable(label = swapLabel) { MoneyStore.currency { it.swapped(r) } }
                    .semantics { contentDescription = swapLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.SwapVertical, null, Modifier.size(20.dp), tint = Color.White)
            }
        }
        state.rate(r)?.let { rate ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    localized("1 ${state.from} = ${formatNumber(rate, 5)} ${state.to}"),
                    style = AppType.label,
                    color = appColors.muted,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                MoneyShare()
            }
        }
        val day = r.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))
        Text(
            if (status == CurrencyRates.Status.Failed) stringResource(R.string.currency_rates_offline, day) else stringResource(R.string.currency_rates_of, day),
            style = AppType.small,
            color = appColors.muted,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }

    picking?.let { side ->
        UnitPickerSheet(
            title = stringResource(if (side == Side.From) R.string.converter_from else R.string.converter_to),
            units = category.units,
            current = category.unit(if (side == Side.From) state.from else state.to) ?: category.units.first(),
            palette = palette,
            onPick = { u -> MoneyStore.currency { if (side == Side.From) it.withFrom(u.id, r) else it.withTo(u.id, r) } },
            onDismiss = { picking = null },
        )
    }
}

/** One side: the currency's name (tap to change), the amount, and its code. */
@Composable
private fun CurrencyCard(name: String, code: String, value: String, sum: String, active: Boolean, onPick: () -> Unit, exact: String? = null, holdText: (() -> String?)? = null) {
    val dark = appColors.isDark
    val shape = RoundedCornerShape(28.dp)
    val labelColor = if (active) palette.ink(dark) else appColors.muted
    Column(
        Modifier
            .fillMaxWidth()
            .height(if (exact != null) 136.dp else 116.dp)
            .then(if (holdText != null) Modifier.holdToCopy(text = holdText) else Modifier)
            .clip(shape)
            .background(if (active) palette.tint(dark) else appColors.surface)
            .then(if (active) Modifier.border(2.dp, palette.accent, shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f, fill = false).clip(RoundedCornerShape(12.dp)).pressable(label = stringResource(R.string.money_change_currency), onClick = onPick).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = AppType.button.copy(fontSize = 14.sp), color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(AppIcons.ChevronDown, null, Modifier.padding(start = 4.dp).size(16.dp), tint = labelColor)
            }
            // Leaves room on the right for the swap button, which overlaps the cards' edge.
            if (sum.isNotEmpty()) Text("= $sum", style = AppType.label.copy(fontSize = 13.sp), color = labelColor, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    value,
                    style = AppType.numeric.copy(color = appColors.text),
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 44.sp),
                    modifier = Modifier.weight(1f, fill = false).then(if (active) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }),
                )
                if (active) Box(Modifier.padding(start = 4.dp).width(3.dp).height(34.dp).background(palette.accent))
                Text(code, style = AppType.title.copy(fontSize = 18.sp), color = labelColor, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
            }
            if (exact != null) {
                Text("$exact $code", style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            }
        }
    }
}

/** Shown until there are rates: what switching them on means, or that they are on their way. */
@Composable
private fun RatesCard(enabled: Boolean, status: CurrencyRates.Status) {
    val dark = appColors.isDark
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(palette.accent), contentAlignment = Alignment.Center) {
            Icon(AppIcons.WorldClock, null, Modifier.size(26.dp), tint = Color.White)
        }
        Text(stringResource(R.string.money_rates_title), style = AppType.screenTitle, color = appColors.text)
        Text(stringResource(R.string.money_rates_text), style = AppType.body, color = palette.ink(dark))
        when {
            !enabled -> {
                PillButton(stringResource(R.string.money_rates_on), { CurrencyRates.setEnabled(true) }, container = palette.accent, content = Color.White, height = 48.dp)
            }
            status == CurrencyRates.Status.Failed -> {
                Text(stringResource(R.string.currency_failed), style = AppType.label, color = appColors.text)
                PillButton(stringResource(R.string.money_rates_retry), { CurrencyRates.refresh(force = true) }, container = palette.accent, content = Color.White, height = 48.dp)
            }
            else -> Text(stringResource(R.string.currency_loading), style = AppType.label, color = appColors.text)
        }
    }
}
