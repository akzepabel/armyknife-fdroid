package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Banks of Germany, Austria and Switzerland: one field that reads an IBAN or a BIC, or searches by
 * name, place or number. An IBAN or BIC is taken apart on a card with its bank below; a row's bank
 * shows on the same card. Nothing typed here is kept.
 */
@Composable
fun BanksScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val data by produceState<Pair<BankIndex, IbanFormats>?>(null) {
        value = withContext(Dispatchers.IO) { BankIndex.get(context) to IbanFormats.get(context) }
    }
    var query by rememberSaveable { mutableStateOf(initial) }
    var pickedKey by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val title = stringResource(R.string.lookup_banks)
    val palette = LookupSection.BANKS.palette
    val dark = appColors.isDark
    val reading = remember(query, data) { data?.let { (banks, formats) -> if (query.isBlank()) BankQuery.Found(banks.all) else readBankQuery(query, banks, formats) } }
    val rows = when (reading) {
        is BankQuery.Found -> reading.banks
        is BankQuery.BicQuery -> reading.reading.banks.takeIf { it.size > 1 }.orEmpty()
        else -> emptyList()
    }
    val picked = rows.firstOrNull { rowKey(it) == pickedKey } ?: (reading as? BankQuery.Found)?.banks?.singleOrNull()
    val list = rememberLazyListState()
    val card = rememberCollapsingCard(list, pickedKey + query)

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            val hasCard = picked != null || reading is BankQuery.IbanQuery || reading is BankQuery.BicQuery
            if (hasCard) CollapsingCardBox(card, reportEntry = picked?.let(::rowKey).orEmpty()) {
                Box(Modifier.padding(top = 16.dp)) {
                    val head = Modifier.cardHead(card)
                    when {
                        reading is BankQuery.IbanQuery -> IbanCard(reading.reading, locale, head)
                        reading is BankQuery.BicQuery -> BicCard(reading.reading, picked, locale, head)
                        picked != null -> BankCard(picked, locale, head)
                    }
                }
            }
            LookupSearchField(
                query,
                { query = it; pickedKey = ""; card.reveal() },
                stringResource(R.string.banks_hint),
                Modifier.padding(top = if (hasCard) 12.dp else 16.dp),
                cursor = palette.accent,
                onPaste = { clipboardText(context) },
            )
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (reading) {
                    is BankQuery.IbanQuery -> item(key = "facts") { IbanFacts(reading.reading, locale) }
                    is BankQuery.BicQuery -> item(key = "facts") { BicFacts(reading.reading, picked, locale) }
                    else -> Unit
                }
                items(rows, key = { rowKey(it) }) { b ->
                    val on = b == picked
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (on) palette.tint(dark) else appColors.surface)
                            .pressable(role = Role.RadioButton, label = b.name) { pickedKey = rowKey(b) }
                            .semantics(mergeDescendants = true) { selected = on }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(b.name, style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                        Text(
                            listOfNotNull(b.town, b.list + " " + b.code, b.bic).joinToString(" · "),
                            style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = appColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (reading is BankQuery.Found && reading.banks.isEmpty()) item(key = "none") {
                    Text(stringResource(R.string.banks_none), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                item(key = "source") {
                    Text(stringResource(R.string.banks_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}

private fun rowKey(b: Bank) = b.list + ":" + b.code

private fun countryName(code: String, locale: Locale) = Locale.Builder().setRegion(code).build().getDisplayCountry(locale)

/** BLZ in Germany and Austria, IID in Switzerland and Liechtenstein, else just "bank". */
@Composable
private fun codeLabel(country: String): String = stringResource(
    when (country) {
        "DE", "AT" -> R.string.banks_code_blz
        "CH", "LI" -> R.string.banks_code_iid
        else -> R.string.banks_part_bank
    },
)

@Composable
private fun IbanCard(r: IbanReading, locale: Locale, head: Modifier) {
    val country = countryName(r.country, locale)
    val kind = "IBAN · " + country.uppercase(locale)
    val palette = LookupSection.BANKS.palette
    if (!r.complete) {
        NumberCard(
            palette, kind, null, listOf(NumberPart(r.iban, "")),
            stringResource(R.string.banks_iban_typing, r.iban.length, r.format.length), NumberCheck.PLAIN, r.iban, head,
        )
        return
    }
    val parts = listOf(
        NumberPart(r.country, stringResource(R.string.banks_part_country)),
        NumberPart(r.checkDigits, stringResource(R.string.banks_part_check), wrong = !r.ok),
    ) + r.parts.map { (f, v) ->
        NumberPart(v, when (f.kind) {
            'b' -> codeLabel(r.country)
            's' -> stringResource(R.string.banks_part_branch)
            'c' -> stringResource(R.string.banks_part_account)
            'x' -> stringResource(R.string.banks_part_national)
            else -> stringResource(R.string.banks_part_other)
        })
    }
    NumberCard(
        palette, kind, null, parts,
        if (r.ok) stringResource(R.string.banks_check_ok) else stringResource(R.string.banks_check_bad, r.computed, r.checkDigits),
        if (r.ok) NumberCheck.OK else NumberCheck.BAD,
        r.iban, head,
    )
}

@Composable
private fun IbanFacts(r: IbanReading, locale: Locale) {
    if (!r.complete) return
    val b = r.bank
    FactsCard(buildList {
        if (b != null) {
            add(stringResource(R.string.banks_fact_bank) to b.name)
            add(stringResource(R.string.banks_fact_place) to b.town)
            b.bic?.let { add("BIC" to it) }
        } else if (r.listed) {
            add(stringResource(R.string.banks_fact_bank) to stringResource(R.string.banks_not_listed))
        } else {
            add(stringResource(R.string.banks_fact_country) to countryName(r.country, locale))
            add(stringResource(R.string.banks_fact_length) to stringResource(R.string.banks_length, r.format.length))
        }
        add(stringResource(R.string.banks_fact_grouped) to r.grouped)
    }, lastWhole = true)
}

@Composable
private fun BicCard(r: BicReading, picked: Bank?, locale: Locale, head: Modifier) {
    val parts = buildList {
        add(NumberPart(r.bank, stringResource(R.string.banks_part_bank)))
        add(NumberPart(r.country, stringResource(R.string.banks_part_country)))
        add(NumberPart(r.place, stringResource(R.string.banks_part_place)))
        r.branch?.let { add(NumberPart(it, stringResource(R.string.banks_part_branch))) }
    }
    val holder = picked ?: r.banks.firstOrNull()
    NumberCard(
        LookupSection.BANKS.palette, "BIC · " + countryName(r.country, locale).uppercase(locale), null, parts,
        stringResource(if (holder != null) R.string.banks_bic_listed else R.string.banks_bic_unlisted),
        if (holder != null) NumberCheck.OK else NumberCheck.PLAIN,
        r.bic, head,
    )
}

@Composable
private fun BicFacts(r: BicReading, picked: Bank?, locale: Locale) {
    val holder = picked ?: r.banks.firstOrNull()
    FactsCard(buildList {
        if (holder != null) {
            add(stringResource(R.string.banks_fact_bank) to holder.name)
            add(stringResource(R.string.banks_fact_place) to holder.town)
            add(codeLabel(holder.list) to holder.code)
        } else add(stringResource(R.string.banks_fact_country) to countryName(r.country, locale))
    })
}

@Composable
private fun BankCard(b: Bank, locale: Locale, head: Modifier) {
    val parts = buildList {
        add(NumberPart(b.code, codeLabel(b.list)))
        b.bic?.let { add(NumberPart(it, "BIC")) }
    }
    NumberCard(
        LookupSection.BANKS.palette, stringResource(R.string.banks_kind_bank) + " · " + countryName(b.country, locale).uppercase(locale), b.name, parts,
        b.town, NumberCheck.PLAIN,
        listOfNotNull(b.name, b.bic, b.code).joinToString(" · "), head,
    )
}
