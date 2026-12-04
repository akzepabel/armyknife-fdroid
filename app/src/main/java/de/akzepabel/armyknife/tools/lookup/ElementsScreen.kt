package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

/** Each kind's colour: light enough for dark symbols in both themes, its name for the key. */
private fun ElementKind.color(): Color = when (this) {
    ElementKind.ALKALI -> Color(0xFFF4B6A8)
    ElementKind.EARTH -> Color(0xFFF6D3A1)
    ElementKind.TRANSITION -> Color(0xFFF2E39B)
    ElementKind.POST -> Color(0xFFC9DFA7)
    ElementKind.METALLOID -> Color(0xFFA9DCC9)
    ElementKind.NONMETAL -> Color(0xFFA9D3EE)
    ElementKind.HALOGEN -> Color(0xFFB9C4F2)
    ElementKind.NOBLE -> Color(0xFFD3BDF0)
    ElementKind.LANTHANIDE -> Color(0xFFEDBFDA)
    ElementKind.ACTINIDE -> Color(0xFFE3C9C0)
}

@StringRes private fun ElementKind.label(): Int = when (this) {
    ElementKind.ALKALI -> R.string.element_alkali
    ElementKind.EARTH -> R.string.element_earth
    ElementKind.TRANSITION -> R.string.element_transition
    ElementKind.POST -> R.string.element_post
    ElementKind.METALLOID -> R.string.element_metalloid
    ElementKind.NONMETAL -> R.string.element_nonmetal
    ElementKind.HALOGEN -> R.string.element_halogen
    ElementKind.NOBLE -> R.string.element_noble
    ElementKind.LANTHANIDE -> R.string.element_lanthanide
    ElementKind.ACTINIDE -> R.string.element_actinide
}

private val Ink = Color(0xFF17181A)

/**
 * The periodic table: the picked element on top with its facts, a field that finds one by number,
 * symbol or name (English or German), and the whole table across the screen to tap, coloured by
 * kind, lanthanides and actinides in their two rows below.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.ElementsPane(initial: String, externalQuery: String? = null) {
    val context = LocalContext.current
    val index = remember { ElementIndex.get(context) }
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    var query by rememberSaveable { mutableStateOf(initial) }
    var z by rememberSaveable { mutableIntStateOf(index.search(initial).firstOrNull()?.z ?: 26) }
    val e = index.byNumber(z)!!
    val facts = facts(e, locale)
    val shareText: () -> String = { "${e.z} ${e.symbol} · ${e.name(german)}\n" + facts.joinToString("\n") { (l, v) -> "$l: $v" } }
    val dark = appColors.isDark
    // the card slides away as the table scrolls up; picking brings it back
    val card = rememberCollapsingCard(rememberLazyListState(), z)
    androidx.compose.runtime.LaunchedEffect(externalQuery) {
        externalQuery?.takeIf { it.isNotBlank() }?.let { index.search(it).firstOrNull()?.let { found -> z = found.z; card.reveal() } }
    }
    Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card) {
            Box(Modifier.padding(top = 16.dp)) {
                Column(
                    Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.cardHead(card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // the element's tile as on a wall chart
                        Column(
                            Modifier.width(72.dp).heightIn(min = 78.dp).clip(RoundedCornerShape(20.dp)).background(e.kind.color()).padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${e.z}", style = AppType.small.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = Ink, maxLines = 1)
                            Text(e.symbol, style = AppType.title.copy(fontSize = 28.sp, lineHeight = 30.sp), color = Ink, maxLines = 1)
                            Text(localNumber(e.mass, locale), style = AppType.small.copy(fontSize = 10.sp, lineHeight = 12.sp), color = Ink, maxLines = 1)
                        }
                        Column(Modifier.weight(1f).padding(end = 24.dp)) {
                            Text(e.name(german), style = AppType.title.copy(lineHeight = 26.sp), color = appColors.text)
                            if (e.nameEn != e.nameDe) Text(e.name(!german), style = AppType.small, color = appColors.muted)
                            Text(stringResource(e.kind.label()), style = AppType.small, color = LookupPalette.ink(dark))
                        }
                    }
                    Column {
                        facts.forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(label, style = AppType.small, color = appColors.muted, modifier = Modifier.weight(1f))
                                Text(value, style = AppType.button.copy(fontSize = 14.sp), color = appColors.text, textAlign = TextAlign.End)
                            }
                        }
                    }
                }
                ShareGlyph(enabled = true, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
            }
        }
        if (externalQuery == null) LookupSearchField(query, { query = it; index.search(it).firstOrNull()?.let { f -> z = f.z; card.reveal() } }, stringResource(R.string.elements_hint), Modifier.padding(top = 12.dp))
        LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "table") { Table(index, z) { z = it; query = "" } }
            item {
                FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ElementKind.entries.forEach { k ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(k.color()))
                            Text(stringResource(k.label()), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                        }
                    }
                }
            }
            item {
                Text(stringResource(R.string.elements_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** All 118 in their places, cells sharing the width; the picked one ringed. */
@Composable
private fun Table(index: ElementIndex, picked: Int, onPick: (Int) -> Unit) {
    val german = LocalConfiguration.current.locales[0].language == "de"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 2.dp
        val w = (maxWidth - gap * 17) / 18
        val h = w * 1.25f
        // the f-block rows sit a little apart from the main table
        fun y(row: Int) = (h + gap) * (row - 1) + if (row >= 9) -h * 0.5f else 0.dp
        val symbol = with(LocalDensity.current) { (w * 0.48f).toSp() }
        Box(Modifier.fillMaxWidth().height(y(10) + h)) {
            index.all.forEach { e ->
                val (col, row) = e.cell
                val on = e.z == picked
                Box(
                    Modifier.offset(x = (w + gap) * (col - 1), y = y(row)).size(w, h).clip(RoundedCornerShape(4.dp)).background(e.kind.color())
                        .then(if (on) Modifier.border(2.dp, if (appColors.isDark) Color.White else Ink, RoundedCornerShape(4.dp)) else Modifier)
                        .pressable(role = Role.RadioButton, label = "${e.z} ${e.name(german)}") { onPick(e.z) }
                        .semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(e.symbol, style = AppType.title.copy(fontSize = symbol, lineHeight = symbol), color = Ink, maxLines = 1, softWrap = false)
                }
            }
            // group 3's gaps in periods 6 and 7 point to the rows below
            listOf(6 to ElementKind.LANTHANIDE, 7 to ElementKind.ACTINIDE).forEach { (row, kind) ->
                Box(Modifier.offset(x = (w + gap) * 2, y = y(row)).size(w, h).clip(RoundedCornerShape(4.dp)).background(kind.color().copy(alpha = 0.45f)))
            }
        }
    }
}

/** The card's lines: mass, place, state, melting and boiling, density, electrons, electronegativity, discovery. */
@Composable
private fun facts(e: Element, locale: Locale): List<Pair<String, String>> {
    val nf = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    fun c(v: Double?) = v?.let { nf.format(it) + " °C" }
    val gas = e.state == ElementState.GAS
    val density = e.density?.let {
        // gases in g/L, as their g/cm³ is a row of zeros
        val v = if (gas) it * 1000 else it
        // four significant digits: 7,874 · 0,08988
        val digits = (3 - kotlin.math.floor(kotlin.math.log10(v)).toInt()).coerceIn(0, 6)
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = digits }.format(v) + if (gas) " g/L" else " g/cm³"
    }
    val state = stringResource(when (e.state) { ElementState.SOLID -> R.string.element_solid; ElementState.LIQUID -> R.string.element_liquid; ElementState.GAS -> R.string.element_gas })
        .let { if (e.stateExpected) stringResource(R.string.element_expected, it) else it }
    val discovered = if (e.discovered.equals("Ancient", ignoreCase = true)) stringResource(R.string.element_ancient) else e.discovered
    return listOfNotNull(
        stringResource(R.string.element_mass) to localNumber(e.mass, locale) + " u",
        stringResource(R.string.element_place) to (e.group?.toString() ?: "–") + " · " + e.period,
        stringResource(R.string.element_state) to state,
        (if (e.melts != null || e.boils != null) stringResource(R.string.element_melts_boils) to (c(e.melts) ?: "–") + " · " + (c(e.boils) ?: "–") else null),
        density?.let { stringResource(R.string.element_density) to it },
        stringResource(R.string.element_electrons) to e.electronsShown.let { if (e.electronsPredicted) stringResource(R.string.element_expected, it) else it },
        e.electronegativity?.let { stringResource(R.string.element_electronegativity) to localNumber(it, locale) },
        discovered.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.element_discovered) to it },
    )
}

/** PubChem's "55.84" with the locale's decimal sign. */
private fun localNumber(s: String, locale: Locale) = s.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
