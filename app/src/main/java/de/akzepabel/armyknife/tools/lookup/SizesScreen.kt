package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

private val palette get() = LookupPalette

/**
 * Clothing, shoe, bra and ring sizes: a chip per chart, the picked size in every system in large
 * type, and the whole table below, where tapping a row picks it. A search hit opens its chart
 * ([initial] is the chart's name). The chart and rows picked are remembered.
 */
@Composable
fun SizesScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    var state by remember {
        val stored = SizesState(
            chart = SizeChart.entries.firstOrNull { it.name == prefs.getString("size_chart", null) } ?: SizeChart.Shoes,
            picks = SizesState.decode(prefs.getString("size_picks", null)),
        )
        mutableStateOf(SizeChart.entries.firstOrNull { it.name == initial }?.let { stored.copy(chart = it) } ?: stored)
    }
    val update: ((SizesState) -> SizesState) -> Unit = { f ->
        state = f(state)
        prefs.edit { putString("size_chart", state.chart.name); putString("size_picks", SizesState.encode(state.picks)) }
    }
    val chart = state.chart
    val dark = appColors.isDark
    val title = stringResource(R.string.lookup_sizes)
    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    // the glyph in the main card and holding the card share this
    val shareOn = true
    val shareText: () -> String? = shareText@{
        // "Shoes: EU 42 · UK 8 · US women 10½ …"
        res.getString(chart.label) + "\n" + chart.combine(state.pickedRows()).joinToString("\n") { (head, v) -> res.getString(head) + ": " + localizeDecimal(v, sep) }
    }
    // the card slides away as the table scrolls up; picking brings it back
    val card = rememberCollapsingCard(rememberLazyListState(), state)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp).nestedScroll(card.connection), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ListPicker(stringResource(R.string.size_chart), SizeChart.entries, chart, { c -> update { it.copy(chart = c) } }, palette, Modifier.weight(1f, fill = false)) { stringResource(it.label) }
                ShareGlyph(enabled = shareOn) { shareText() }
            }
            val picked = chart.combine(state.pickedRows())
            CollapsingCardBox(card) {
                Column(
                    Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.size_yours, stringResource(chart.label)), style = AppType.label, color = palette.ink(dark))
                    // Bottom-aligned, so the values line up when a long name ("US Damen") takes two lines.
                    Row(Modifier.cardHead(card).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        picked.forEach { (head, value) ->
                            Column(Modifier.weight(1f).alignBy(LastBaseline), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(head), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 14.sp), color = palette.ink(dark), maxLines = 2)
                                BasicText(
                                    cell(chart, value),
                                    style = AppType.title.copy(color = appColors.text),
                                    maxLines = 1,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = if (picked.size > 4) 24.sp else 28.sp),
                                )
                            }
                        }
                    }
                }
            }
            SizeTables(chart, state, update, card, Modifier.weight(1f))
        }
    }
}

/** The chart's tables, one after another, each with its headings stuck to the top while it scrolls. */
@Composable
private fun SizeTables(chart: SizeChart, state: SizesState, update: ((SizesState) -> SizesState) -> Unit, card: CollapsingCard, modifier: Modifier) {
    val dark = appColors.isDark
    val res = LocalResources.current
    val listState = card.list
    // Opens with the picked row in view.
    LaunchedEffect(chart) { listState.scrollToItem((state.picked(chart, 0) - 2).coerceAtLeast(0)) }
    LazyColumn(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface),
        state = listState,
    ) {
        chart.tables.forEachIndexed { t, table ->
            stickyHeader(key = "head$t") {
                Column(Modifier.fillMaxWidth().background(appColors.surface)) {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        table.head.forEach { h ->
                            Text(stringResource(h), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold), color = appColors.muted, modifier = Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(color = appColors.outline)
                }
            }
            itemsIndexed(table.rows, key = { i, _ -> "$t.$i" }) { i, row ->
                val on = i == state.picked(chart, t)
                val cells = row.map { cell(chart, it) }
                Row(
                    Modifier
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) palette.tint(dark) else Color.Transparent)
                        .pressable(role = Role.RadioButton) { update { it.pick(t, i) } }
                        .semantics(mergeDescendants = true) {
                            selected = on
                            contentDescription = table.head.zip(cells).joinToString(", ") { (h, c) -> res.getString(h) + " " + c }
                        }
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    cells.forEach { c ->
                        Text(
                            c,
                            style = AppType.numeric.copy(fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, letterSpacing = 0.sp),
                            color = if (on) palette.ink(dark) else appColors.text,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item(key = "end$t") { Box(Modifier.height(8.dp)) }
        }
    }
}

/** A cell as shown: decimals in the app's language, and the kids' age cells in words. */
@Composable
private fun cell(chart: SizeChart, value: String): String {
    if (chart != SizeChart.Kids || value.firstOrNull()?.isDigit() == true && value != "0") return localized(value)
    if (value == "0") return stringResource(R.string.size_newborn)
    val range = value.drop(1).replace('-', '–')
    return stringResource(if (value.startsWith('m')) R.string.size_months else R.string.size_years, range)
}
