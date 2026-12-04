package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.NumberFormat
import java.util.Locale

/**
 * Battery sizes: a field that finds one by any of its names ("Mignon", "LR44", "357"), the picked
 * one on top with every name, its size and volts (a lithium coin cell's name read letter by letter),
 * and all sizes below by kind, each kind drawn to one scale.
 */
@Composable
fun BatteriesScreen(onBack: () -> Unit, initial: String) {
    var query by rememberSaveable { mutableStateOf(initial) }
    var picked by rememberSaveable { mutableStateOf(batterySearch(initial).firstOrNull()?.second?.name ?: "AA") }
    val found = batterySearch(query)
    val all = BatteryGroups.flatMap { g -> g.sizes.map { g to it } }
    val (group, battery) = all.first { it.second.name == picked }
    // a lithium coin cell not in the list is still read from its name
    val unlisted = coinCode(query).takeIf { found.isEmpty() }
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val list = rememberLazyListState()
    // the card slides away as the list scrolls up; picking brings it back
    val card = rememberCollapsingCard(list, picked)
    val title = stringResource(R.string.lookup_batteries)
    val shareText: () -> String = {
        battery.names.joinToString(" · ") + "\n" + dimensions(battery, locale) + " · " + volts(battery, locale)
    }
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            CollapsingCardBox(card) {
                Box(Modifier.padding(top = 16.dp)) {
                    if (unlisted != null) CoinCard(query.trim().uppercase(), unlisted)
                    else Box {
                        Column(
                            Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(Modifier.cardHead(card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Shape(group.shape, battery, maxOf(battery.width, battery.height), 56, LookupPalette.ink(dark))
                                Column(Modifier.weight(1f).padding(end = 28.dp)) {
                                    Text(battery.name, style = AppType.title.copy(fontSize = 24.sp, lineHeight = 28.sp), color = appColors.text)
                                    Text(stringResource(group.title) + " · " + volts(battery, locale), style = AppType.small, color = LookupPalette.ink(dark))
                                }
                            }
                            Text(dimensions(battery, locale), style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp), color = appColors.text)
                            if (battery.other.isNotEmpty()) Text(battery.other.joinToString(" · "), style = AppType.body.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                            hearingTab(battery.name)?.let { Text(stringResource(it), style = AppType.small, color = LookupPalette.ink(dark)) }
                            coinCode(battery.name)?.let { CoinLines(it) }
                        }
                        ShareGlyph(enabled = true, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
                    }
                }
            }
            LookupSearchField(
                query,
                { query = it; batterySearch(it).firstOrNull()?.let { (_, b) -> picked = b.name; card.reveal() } },
                stringResource(R.string.batteries_hint),
                Modifier.padding(top = 12.dp),
                caps = KeyboardCapitalization.Characters,
            )
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // what the search found, else every kind
                val groups = if (query.isNotBlank() && found.isNotEmpty()) found.groupBy({ it.first }, { it.second }).toList() else BatteryGroups.map { it to it.sizes }
                groups.forEach { (g, sizes) ->
                    item(key = "h" + g.title) { Overline(stringResource(g.title), Modifier.padding(top = 8.dp)) }
                    val biggest = g.sizes.maxOf { maxOf(it.width, it.height) }
                    items(sizes, key = { g.title.toString() + it.name }) { b ->
                        val on = b.name == picked
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp))
                                .background(if (on) LookupPalette.tint(dark) else appColors.surface)
                                .pressable(role = Role.RadioButton, label = b.name) { picked = b.name }
                                .semantics(mergeDescendants = true) { selected = on }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Shape(g.shape, b, biggest, 40, if (on) LookupPalette.ink(dark) else appColors.muted)
                            FitText(b.name, style = AppType.title.copy(fontSize = 18.sp), color = if (on) LookupPalette.ink(dark) else appColors.text, modifier = Modifier.width(72.dp))
                            Column(Modifier.weight(1f)) {
                                if (b.other.isNotEmpty()) Text(b.other.take(3).joinToString(" · "), style = AppType.button.copy(fontSize = 14.sp), color = appColors.text, maxLines = 1)
                                Text(dimensions(b, locale) + " · " + volts(b, locale), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                            }
                        }
                    }
                }
                item(key = "source") {
                    Text(stringResource(R.string.batteries_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}

/** A coin cell's name not in the list, read from its letters and digits alone. */
@Composable
private fun CoinCard(name: String, code: CoinCode) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(appColors.isDark)).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, style = AppType.title.copy(fontSize = 24.sp, lineHeight = 28.sp), color = appColors.text)
        CoinLines(code)
    }
}

/** C · R · 20 · 32, each with what it says. */
@Composable
private fun CoinLines(code: CoinCode) {
    val dark = appColors.isDark
    val locale = LocalConfiguration.current.locales[0]
    val tenths = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(code.tenths / 10.0)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
            code.chemistry.toString() to stringResource(if (code.chemistry == 'C') R.string.battery_code_c else R.string.battery_code_b),
            "R" to stringResource(R.string.battery_code_r),
            code.diameter.toString() to stringResource(R.string.battery_code_diameter, code.diameter),
            "%02d".format(code.tenths) to stringResource(R.string.battery_code_height, tenths),
        ).forEach { (key, text) ->
            Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(key, style = AppType.title.copy(fontSize = 16.sp), color = LookupPalette.ink(dark), modifier = Modifier.width(34.dp))
                Text(text, style = AppType.label, color = appColors.text)
            }
        }
    }
}

/** The battery drawn to scale against [biggest] mm filling [box] dp: standing, a block, or a coin edge-on. */
@Composable
private fun Shape(shape: BatteryShape, b: Battery, biggest: Double, box: Int, ink: Color) {
    Canvas(Modifier.size(box.dp)) {
        val k = size.height / biggest.toFloat()
        val w = (b.width * k).toFloat().coerceAtLeast(3f)
        val h = (b.height * k).toFloat().coerceAtLeast(3f)
        val tl = Offset((size.width - w) / 2, (size.height - h) / 2)
        val r = when (shape) { BatteryShape.ROUND -> minOf(w / 2, 4.dp.toPx()); BatteryShape.BLOCK -> 2.dp.toPx(); BatteryShape.COIN -> minOf(h / 2, 2.dp.toPx()) }
        drawRoundRect(ink.copy(alpha = 0.12f), tl, Size(w, h), CornerRadius(r))
        drawRoundRect(ink, tl, Size(w, h), CornerRadius(r), style = Stroke(1.5.dp.toPx()))
        // the plus pole: a round cell's nub on top
        if (shape == BatteryShape.ROUND && h > 12.dp.toPx()) {
            val nw = w * 0.36f
            drawRoundRect(ink, Offset(tl.x + (w - nw) / 2, tl.y - 2.dp.toPx()), Size(nw, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
        }
    }
}

/** The volts with the locale's decimal sign: "1,5 V · NiMH 1,2 V". */
private fun volts(b: Battery, locale: Locale): String =
    b.volts.replace('.', java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator)
        // a number keeps its unit and its chemistry on its line
        .replace(" V", "\u00A0V").replace("NiMH ", "NiMH\u00A0").replace("LR ", "LR\u00A0").replace("Li-ion ", "Li-ion\u00A0")

/** "Ø 14.5 × 50.5 mm", a block's "26.5 × 17.5 × 48.5 mm". */
private fun dimensions(b: Battery, locale: Locale): String {
    val f = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }
    return if (b.depth != null) "${f.format(b.width)} × ${f.format(b.depth)} × ${f.format(b.height)} mm"
    else "Ø ${f.format(b.width)} × ${f.format(b.height)} mm"
}
