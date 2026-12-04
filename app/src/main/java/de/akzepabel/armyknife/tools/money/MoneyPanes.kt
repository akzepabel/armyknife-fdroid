package de.akzepabel.armyknife.tools.money

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.Spacer
import de.akzepabel.armyknife.ui.components.holdToCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.formatMoney
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.converter.MeasureUnit
import de.akzepabel.armyknife.tools.converter.UnitPickerSheet
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.DecimalFormat
import java.util.Currency
import java.util.Locale

private val palette = ToolPalettes.Money

/** The currency symbol for the app's language, and whether it goes before the amount ($4.98) or after (4,98 €). */
internal data class Money(val symbol: String, val before: Boolean) {
    fun show(amount: String) = when {
        symbol.isEmpty() -> amount
        before -> "$symbol$amount"
        else -> "$amount $symbol"
    }
}

@Composable
internal fun rememberMoney(): Money {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        // The in-app language can be plain "en" or "de", without a country; the phone's region fills in.
        val region = locale.country.ifEmpty { Locale.getDefault().country }
        val full = Locale.Builder().setLanguage(locale.language).setRegion(region).build()
        val symbol = runCatching { Currency.getInstance(full).getSymbol(full) }.getOrDefault("")
        val pattern = (java.text.NumberFormat.getCurrencyInstance(full) as? DecimalFormat)?.toPattern().orEmpty()
        Money(symbol, pattern.startsWith('¤'))
    }
}

/**
 * A field the keypad types into, shown like a small display: the label, and once it holds a sum
 * its result ([sum]), above the number. The number shrinks to fit and, typed past that, keeps the
 * end in view. The active field is tinted, ringed and has a cursor.
 */
@Composable
internal fun ExprField(
    label: String,
    text: String,
    sum: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    maxSize: TextUnit = 26.sp,
    minSize: TextUnit = 16.sp,
    suffix: String = "",
    inactiveBackground: Color = appColors.surface,
    small: Boolean = false,
    /** What TalkBack calls the field, when the visible label alone is ambiguous ("Amount of offer B"). */
    spokenLabel: String = label,
    palette: ToolPalette = ToolPalettes.Money,
) {
    val dark = appColors.isDark
    val shape = RoundedCornerShape(if (small) 18.dp else 24.dp)
    val labelColor = if (active) palette.ink(dark) else appColors.muted
    val shown = localized(ExprInput.pretty(text).ifEmpty { "0" })
    // In a pane that scrolls, the field being typed into scrolls into view (Weiter moves on to the next one).
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) bring.bringIntoView() }
    Column(
        modifier
            .bringIntoViewRequester(bring)
            // A floor, not a fixed height: with larger text the field grows instead of cutting the number off.
            .heightIn(min = height)
            .clip(shape)
            .background(if (active) palette.tint(dark) else inactiveBackground)
            .then(if (active) Modifier.border(2.dp, palette.accent, shape) else Modifier)
            .pressable(label = spokenLabel, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = listOf(spokenLabel, "$shown $suffix".trim(), sum).filter { it.isNotEmpty() }.joinToString(", ")
                selected = active
            }
            .padding(horizontal = if (small) 12.dp else 16.dp, vertical = if (small) 8.dp else 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        val labelStyle = if (small) AppType.small.copy(fontSize = 11.sp) else AppType.label.copy(fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = labelStyle, color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (sum.isNotEmpty()) {
                Text("= $sum", style = labelStyle, color = labelColor, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                shown,
                style = AppType.numeric.copy(color = appColors.text),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize),
                modifier = Modifier.weight(1f, fill = false),
            )
            if (active) Box(Modifier.padding(start = 4.dp).width(3.dp).height(if (small) 18.dp else 26.dp).background(palette.accent))
            if (suffix.isNotEmpty()) {
                Text(suffix, style = AppType.title.copy(fontSize = if (small) 14.sp else 16.sp), color = labelColor, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
internal fun ResultRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
        FitText(label, style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(value, style = AppType.title.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1, softWrap = false)
    }
}

/**
 * A pane's fields above its result. When the screen is too short for both, the result stays put
 * just above the keypad and only the fields scroll. The fields keep at least [minFields], one row;
 * a result taller than what is left scrolls too, held at its bottom line (the answer).
 * With [fill] the result sits at the bottom of the pane.
 */
@Composable
internal fun PinnedResult(
    modifier: Modifier,
    fill: Boolean = false,
    minFields: Dp = 64.dp,
    fields: @Composable ColumnScope.() -> Unit,
    result: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val resultMax = if (constraints.hasBoundedHeight) (maxHeight - minFields - 8.dp).coerceAtLeast(0.dp) else Dp.Infinity
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f, fill = fill).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), content = fields)
            Column(Modifier.fillMaxWidth().heightIn(max = resultMax).verticalScroll(rememberScrollState(), reverseScrolling = true), content = result)
        }
    }
}

/** Tip and split: the bill, tip and people, and what each person pays. */
@Composable
fun TipPane(modifier: Modifier) {
    val tip by MoneyStore.tip.collectAsStateWithLifecycle()
    val money = rememberMoney()
    val dark = appColors.isDark
    fun pick(f: TipField) = { MoneyStore.tip { it.copy(active = f) } }
    PinnedResult(modifier, minFields = 80.dp, fields = {
        ExprField(
            stringResource(R.string.tip_bill), tip.bill,
            sum = if (ExprInput.isSum(tip.bill)) localized(formatMoney(tip.billAmount)) else "",
            active = tip.active == TipField.Bill, onClick = pick(TipField.Bill),
            modifier = Modifier.fillMaxWidth(), height = 76.dp, maxSize = 34.sp, minSize = 18.sp, suffix = money.symbol,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExprField(
                stringResource(R.string.tip_percent), tip.percent,
                sum = if (ExprInput.isSum(tip.percent)) localized(tip.percentValue.toPlainString()) else "",
                active = tip.active == TipField.Percent, onClick = pick(TipField.Percent),
                modifier = Modifier.weight(1f), suffix = "%",
            )
            ExprField(
                stringResource(R.string.tip_people), tip.people,
                sum = if (ExprInput.isSum(tip.people)) "${tip.peopleCount}" else "",
                active = tip.active == TipField.People, onClick = pick(TipField.People),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipState.QUICK_PERCENTS.forEach { p ->
                ChoiceChip("$p %", tip.isPercent(p), { MoneyStore.tip { it.withPercent(p) } }, Modifier.weight(1f))
            }
        }
    }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(start = 16.dp, end = 16.dp, top = 8.dp),
        ) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                ResultRow(stringResource(R.string.tip_bill), money.show(localized(formatMoney(tip.billAmount))))
                ResultRow(stringResource(R.string.tip_tip), money.show(localized(formatMoney(tip.tip))))
                ResultRow(stringResource(R.string.tip_total), money.show(localized(formatMoney(tip.total))))
                val eachLabel = if (tip.peopleCount == 1) stringResource(R.string.tip_you_pay) else stringResource(R.string.tip_each, tip.peopleCount)
                val eachValue = money.show(localized(formatMoney(tip.perPerson, if (tip.roundUp) 0 else 2)))
                // holding the line copies "Each of 2: 30.45 €"; the glyph shares the whole bill
                Row(Modifier.fillMaxWidth().height(48.dp).holdToCopy { "$eachLabel: $eachValue" }, verticalAlignment = Alignment.CenterVertically) {
                    MoneyShare(size = 40.dp)
                    FitText(
                        eachLabel,
                        style = AppType.button,
                        color = palette.ink(dark),
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    BasicText(
                        eachValue,
                        style = AppType.title.copy(color = appColors.text),
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 32.sp),
                    )
                }
            }
            HorizontalDivider(color = appColors.outline)
            val roundLabel = stringResource(R.string.tip_round_up)
            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(roundLabel, style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
                AppSwitch(tip.roundUp, { r -> MoneyStore.tip { it.copy(roundUp = r) } }, roundLabel, onColor = palette.accent, width = 52.dp, height = 30.dp)
            }
        }
    }
}

@Composable
private fun unitSymbol(unit: MeasureUnit): String = if (unit == UnitPrice.PIECE) stringResource(R.string.unit_piece_symbol) else unit.symbol

/** Two or three packs side by side by their price per kilogram, litre or piece. */
@Composable
fun PricePane(modifier: Modifier) {
    val state by MoneyStore.price.collectAsStateWithLifecycle()
    val money = rememberMoney()
    val dark = appColors.isDark
    var picking by remember { mutableStateOf<Int?>(null) }
    val cheapest = state.cheapest
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // On a short screen lower packs keep two of them in view.
        val short = maxHeight < 300.dp
        val fieldHeight = if (short) 48.dp else 58.dp
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.offers.forEachIndexed { i, offer ->
                val letter = "ABC"[i].toString()
                val best = i == cheapest
                val per = offer.perBase?.let { money.show(localized(formatMoney(it, state.decimals) ?: "—")) } ?: "—"
                val fieldBg = if (best) appColors.surface else appColors.background
                Column(
                    Modifier
                        .fillMaxWidth()
                        // holding a pack copies "A: 4.98 € / kg"
                        .holdToCopy { "$letter: $per / ${PriceKind.of(offer.unitId).base.symbol}" }
                        .clip(RoundedCornerShape(28.dp))
                        .background(if (best) palette.tint(dark) else appColors.surface)
                        .padding(start = 12.dp, end = 12.dp, top = if (short) 4.dp else 8.dp, bottom = if (short) 8.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 8.dp),
                ) {
                    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(if (best) palette.accent else appColors.surface2),
                            contentAlignment = Alignment.Center,
                        ) { Text(letter, style = AppType.label, color = if (best) Color.White else appColors.text) }
                        BasicText(
                            "$per / ${unitSymbol(state.kind.base)}",
                            style = AppType.title.copy(color = appColors.text),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 19.sp),
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        if (best) state.saving?.let { s ->
                            val cheaper = stringResource(R.string.price_cheaper, s)
                            Text(
                                stringResource(R.string.price_saving, s),
                                style = AppType.small,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                                    .semantics { contentDescription = cheaper },
                            )
                        }
                        if (i >= UnitPrice.MIN_OFFERS) {
                            CircleIconButton(AppIcons.Close, stringResource(R.string.price_remove, letter), { MoneyStore.price { it.removeOffer(i) } }, size = 32.dp, iconSize = 14.dp, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExprField(
                            stringResource(R.string.price_amount), offer.amount,
                            sum = if (ExprInput.isSum(offer.amount)) ExprInput.value(offer.amount)?.let { localized(formatNumber(it).orEmpty()) }.orEmpty() else "",
                            active = state.active == i && state.field == OfferField.Amount,
                            onClick = { MoneyStore.price { it.select(i, OfferField.Amount) } },
                            modifier = Modifier.weight(1f), height = fieldHeight, maxSize = 21.sp, minSize = 14.sp,
                            inactiveBackground = fieldBg, small = true, spokenLabel = stringResource(R.string.price_amount_of, letter),
                        )
                        Row(
                            Modifier.width(64.dp).heightIn(min = fieldHeight).clip(RoundedCornerShape(20.dp)).background(fieldBg)
                                .pressable(label = stringResource(R.string.price_unit_of, letter)) { picking = i },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FitText(unitSymbol(offer.unit), style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f, fill = false))
                            Icon(AppIcons.ChevronDown, null, Modifier.padding(start = 2.dp).size(14.dp), tint = appColors.muted)
                        }
                        ExprField(
                            stringResource(R.string.price_price), offer.price,
                            sum = if (ExprInput.isSum(offer.price)) ExprInput.value(offer.price)?.let { localized(formatMoney(it).orEmpty()) }.orEmpty() else "",
                            active = state.active == i && state.field == OfferField.Price,
                            onClick = { MoneyStore.price { it.select(i, OfferField.Price) } },
                            modifier = Modifier.weight(1f), height = fieldHeight, maxSize = 21.sp, minSize = 14.sp,
                            suffix = money.symbol, inactiveBackground = fieldBg, small = true, spokenLabel = stringResource(R.string.price_price_of, letter),
                        )
                    }
                }
            }
            // the glyph shares every pack's price per unit
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.offers.size < UnitPrice.MAX_OFFERS) {
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).border(2.dp, appColors.outline, RoundedCornerShape(50))
                            .pressable { MoneyStore.price { it.addOffer() } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ " + stringResource(R.string.price_add), style = AppType.button, color = appColors.muted)
                    }
                } else Spacer(Modifier.weight(1f))
                MoneyShare()
            }
        }
    }

    picking?.let { i ->
        // The first pack sets the kind (weight, volume, pieces); the others follow it.
        val units = PriceKind.pickerUnits(if (i == 0) null else state.kind)
        UnitPickerSheet(
            title = stringResource(R.string.price_unit_title),
            units = units,
            current = units.firstOrNull { it.id == state.offers[i].unitId } ?: units.first(),
            palette = palette,
            onPick = { u -> MoneyStore.price { it.withUnit(i, u.id) } },
            onDismiss = { picking = null },
            symbol = { unitSymbol(it) },
        )
    }
}
