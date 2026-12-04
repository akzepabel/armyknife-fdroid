package de.akzepabel.armyknife.tools.money

import de.akzepabel.armyknife.tools.calculator.plainNumber
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.formatMoney
import java.math.BigDecimal
import android.content.res.Resources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.components.ShareGlyph
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.CalcKeypad
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.IconTabs
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.appColors

private val palette = ToolPalettes.Money

/**
 * Money: currencies, tip and split, and price per unit (interest moved to the calculator's Finance page). Every mode types on the same
 * keypad as the calculator; currencies end it with "=", the modes with several fields with "Next".
 * In landscape the keypad sits beside the mode instead of below it.
 */
@Composable
fun MoneyScreen(onBack: () -> Unit) {
    val mode by MoneyStore.mode.collectAsStateWithLifecycle()
    // Without rates there is nothing to type a currency amount into.
    val pad = mode != MoneyMode.Currency || currencyReady()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(
                Modifier
                    .fillMaxSize()
                    .background(appColors.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack)
                        ModeTabs(mode, Modifier.weight(1f))
                    }
                    ModeContent(mode, Modifier.weight(1f))
                }
                if (pad) Keypad(mode, Modifier.weight(1f).fillMaxHeight(), keyHeight = null)
                else Spacer(Modifier.weight(1f))
            }
        } else {
            // On short screens or with larger text, smaller keys leave the fields and results room.
            val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
            val keyHeight = ((maxHeight - 560.dp * fontScale) / 5).coerceIn(46.dp, 60.dp)
            ToolScaffold(stringResource(R.string.tool_money), onBack, header = { ModeTabs(mode, Modifier.weight(1f)) }) {
                ModeContent(mode, Modifier.weight(1f).padding(top = 16.dp))
                if (pad) Keypad(mode, Modifier.padding(top = 8.dp), keyHeight = keyHeight)
            }
        }
    }
}

@Composable
private fun ModeContent(mode: MoneyMode, modifier: Modifier) = when (mode) {
    MoneyMode.Currency -> CurrencyPane(modifier)
    MoneyMode.Tip -> TipPane(modifier)
    MoneyMode.Price -> PricePane(modifier)
}

@Composable
private fun Keypad(mode: MoneyMode, modifier: Modifier, keyHeight: Dp?) {
    val currency = mode == MoneyMode.Currency
    CalcKeypad(
        palette, allClear = false, next = !currency, keyHeight = keyHeight,
        onKey = { code ->
            when (mode) {
                MoneyMode.Currency -> MoneyStore.currency { it.press(code) }
                MoneyMode.Tip -> MoneyStore.tip { it.press(code) }
                MoneyMode.Price -> MoneyStore.price { it.press(code) }
            }
        },
        modifier = modifier,
    )
}

private fun MoneyMode.icon() = when (this) {
    MoneyMode.Currency -> AppIcons.WorldClock
    MoneyMode.Tip -> AppIcons.Receipt
    MoneyMode.Price -> AppIcons.Tag
}

/** The modes as icon tabs; the chosen one also shows its name. */
@Composable
private fun ModeTabs(mode: MoneyMode, modifier: Modifier = Modifier) =
    IconTabs(MoneyMode.entries, mode, MoneyStore::setMode, { it.icon() }, { stringResource(it.label) }, palette.ink(appColors.isDark), modifier)

/** The share glyph at a mode's result: the open mode's result as text. */
@Composable
internal fun MoneyShare(size: androidx.compose.ui.unit.Dp = 44.dp) {
    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    val money = rememberMoney()
    val locale = LocalConfiguration.current.locales[0]
    ShareGlyph(size = size) { moneyShareText(res, sep, money, locale) }
}

private fun moneyShareText(res: Resources, sep: Char, money: Money, locale: java.util.Locale): String? {
    fun m(v: BigDecimal, d: Int = 2) = money.show(localizeDecimal(formatMoney(v, d), sep))
    return when (MoneyStore.mode.value) {
        MoneyMode.Currency -> {
            val c = MoneyStore.currency.value
            val rates = CurrencyRates.rates.value?.takeIf { CurrencyRates.enabled.value } ?: return null
            val out = c.converted(rates) ?: return null
            val day = rates.date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(locale))
            fun amount(v: Double, code: String) = localizeDecimal(exactCurrencyAmount(v, code) ?: "—", sep) + " " + code
            amount(c.amount, c.from) + " = " + amount(out, c.to) + "\n" + res.getString(R.string.currency_rates_of, day)
        }
        MoneyMode.Tip -> {
            val t = MoneyStore.tip.value
            listOf(
                res.getString(R.string.tip_bill) + ": " + m(t.billAmount),
                res.getString(R.string.tip_tip) + " (" + localizeDecimal(t.percentValue.toPlainString(), sep) + " %): " + m(t.tip),
                res.getString(R.string.tip_total) + ": " + m(t.total),
                (if (t.peopleCount == 1) res.getString(R.string.tip_you_pay) else res.getString(R.string.tip_each, t.peopleCount)) + ": " + m(t.perPerson, if (t.roundUp) 0 else 2),
            ).joinToString("\n")
        }
        MoneyMode.Price -> {
            val p = MoneyStore.price.value
            val base = if (p.kind.base == UnitPrice.PIECE) res.getString(R.string.unit_piece_symbol) else p.kind.base.symbol
            val lines = p.offers.mapIndexedNotNull { i, o ->
                val per = o.perBase ?: return@mapIndexedNotNull null
                val unit = if (o.unit == UnitPrice.PIECE) res.getString(R.string.unit_piece_symbol) else o.unit.symbol
                val amount = localizeDecimal(ExprInput.value(o.amount)?.let { plainNumber(it) } ?: o.amount, sep)
                val price = m(BigDecimal(ExprInput.value(o.price) ?: return@mapIndexedNotNull null))
                "ABC"[i] + ": " + amount + " " + unit + ", " + price + " → " + money.show(localizeDecimal(formatMoney(per, p.decimals) ?: "—", sep)) + " / " + base +
                    (if (i == p.cheapest) p.saving?.let { "  " + res.getString(R.string.price_cheaper, it) } ?: "" else "")
            }
            lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }
    }
}
