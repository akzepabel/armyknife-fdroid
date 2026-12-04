package de.akzepabel.armyknife.tools.converter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.converter.ConverterState.Companion.system
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.NumberPad
import de.akzepabel.armyknife.ui.components.PadKey
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * The converter on number systems: the number typed in one system (A–F above the keypad for
 * bases over ten, Roman letters and their barred thousands for Roman numerals) and read in another,
 * or in all of them. The line under the cards spells out how the number is made up.
 */
@Composable
internal fun ColumnScope.BasesConverter(state: ConverterState, showAll: Boolean, onShowAll: () -> Unit, onPickFrom: () -> Unit, onPickTo: () -> Unit) {
    val palette = ToolPalettes.Converter
    val dark = appColors.isDark
    val from = system(state.from)
    val to = system(state.to)
    val n = state.wholeValue
    val fromShort = if (from.digits) stringResource(from.short) else ""
    val toShort = if (to.digits) stringResource(to.short) else ""

    Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueCard(
                unitName = stringResource(from.label),
                before = if (!from.digits || n == null) state.input else NumberSystems.shown(n, from),
                after = "",
                compound = null,
                symbol = fromShort,
                background = palette.tint(dark),
                content = palette.ink(dark),
                showCursor = true,
                onPickUnit = onPickFrom,
                fontFamily = from.font,
            )
            if (!showAll) ValueCard(
                unitName = stringResource(to.label),
                before = NumberSystems.shown(n, to),
                after = "",
                compound = null,
                symbol = toShort,
                background = appColors.surface,
                content = appColors.text,
                showCursor = false,
                onPickUnit = onPickTo,
                holdText = { ConverterStore.state.value.let { s -> s.wholeValue?.let { NumberSystems.typed(it, system(s.to)) } } },
                fontFamily = to.font,
            )
        }
        if (!showAll) SwapButton(Modifier.align(Alignment.TopEnd))
    }

    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (showAll) stringResource(R.string.base_in_every)
            else basesRelation(n, from, to)?.let { if (it.isNotEmpty() && (if (from != NumberSystem.DEC) from else to) == NumberSystem.CHINESE) stringResource(R.string.base_financial, it) else it }
                ?: outOfRange(n ?: 0, to),
            style = AppType.label,
            color = appColors.muted,
            modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
        )
        ChoiceChip(stringResource(if (showAll) R.string.converter_show_one else R.string.base_show_all), showAll, onShowAll)
    }

    if (showAll) AllSystems(n, from, to, Modifier.weight(1f).padding(top = 8.dp, bottom = 8.dp))
    else Box(Modifier.weight(1f))

    val (top, rows) = basesPad(state.input, from)
    val small = top.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (small) NumberPad(top, onKey = ConverterStore::key, keyHeight = if (top.size > 2) 48.dp else 52.dp)
        NumberPad(
            rows,
            onKey = { if (it == NumberSystems.SWAP) ConverterStore.swap() else ConverterStore.key(it) },
            keyHeight = if (small) 58.dp else 64.dp,
            accent = palette.accent,
        )
    }
}

/** Why [s] shows no number: its range, or that it has no zero or no negative numbers. */
@Composable
private fun outOfRange(n: Long, s: NumberSystem): String = when {
    s == NumberSystem.ROMAN -> stringResource(R.string.base_roman_range)
    s == NumberSystem.EGYPTIAN && n > 0 -> stringResource(R.string.base_egyptian_range)
    s == NumberSystem.CHINESE && n > 0 -> stringResource(R.string.base_chinese_range)
    s == NumberSystem.BABYLONIAN && n == 0L -> stringResource(R.string.base_no_zero, stringResource(s.label))
    else -> stringResource(R.string.base_no_negative, stringResource(s.label))
}

/**
 * "7CA = 7·16² + 12·16 + 10", spelled in the system that isn't decimal (the typed one first);
 * empty when there's nothing to spell, null when the number has no Roman numeral.
 */
internal fun basesRelation(n: Long?, from: NumberSystem, to: NumberSystem): String? {
    if (n == null) return ""
    if (!to.digits && NumberSystems.typed(n, to).isEmpty()) return null
    val spell = if (from != NumberSystem.DEC) from else to
    val parts = NumberSystems.spelled(n, spell)
    if (parts.isEmpty()) return ""
    return if (spell.digits || spell == NumberSystem.RODS) NumberSystems.typed(n, spell) + " = " + parts else parts
}

/** The keys: rows on top (A–F, the barred Roman thousands, Chinese place words, Babylonian tens, Maya's twenty digits), then the keypad. */
@Composable
private fun basesPad(input: String, s: NumberSystem): Pair<List<List<PadKey>>, List<List<PadKey>>> {
    fun key(label: String, code: Char, description: String = label) =
        PadKey(label, code, description = description, digit = true, enabled = NumberSystems.canType(input, s, code), fontFamily = s.font)
    val clear = PadKey("AC", NumberSystems.CLEAR, description = stringResource(R.string.key_clear))
    val delete = PadKey("⌫", NumberSystems.DELETE, description = stringResource(R.string.key_delete))
    val swap = PadKey("", NumberSystems.SWAP, icon = AppIcons.SwapVertical, description = stringResource(R.string.converter_swap))
    // the keypad's shape, with what each of the nine keys types and shows
    fun nine(k: (Int) -> PadKey, last: List<PadKey>, third: PadKey = swap) = listOf(
        listOf(k(7), k(8), k(9), clear),
        listOf(k(4), k(5), k(6), delete),
        listOf(k(1), k(2), k(3), third),
    ) + listOf(last).filter { it.isNotEmpty() }
    return when (s) {
        NumberSystem.ROMAN -> {
            val barred = "IVXLCDM".map { c -> key("$c${NumberSystems.BAR}", c, stringResource(R.string.base_type_bar, c.toString())) }
            val plain = { c: Char -> key(c.toString(), c.lowercaseChar()) }
            listOf(barred) to listOf(
                listOf(plain('M'), plain('D'), plain('C'), clear),
                listOf(plain('L'), plain('X'), plain('V'), delete),
                listOf(plain('I').copy(span = 3), swap),
            )
        }
        // the keys show the unit digits; a digit takes its other form by itself in the tens and thousands
        NumberSystem.RODS -> emptyList<List<PadKey>>() to nine(
            { d -> key(AncientNumerals.rods(d.toLong()), '0' + d, d.toString()) },
            listOf(key("〇", '0', "0, " + stringResource(R.string.base_empty_place)).copy(span = 4)),
        )
        NumberSystem.CHINESE -> {
            val units = listOf('s' to "10", 'b' to "100", 'q' to "1000", 'w' to "10 000", 'y' to "100 000 000")
                .map { (c, v) -> key(AncientNumerals.ZH_UNITS.getValue(c), c, AncientNumerals.ZH_UNITS.getValue(c) + ", " + v) }
            listOf(units + key("零", '0', "零, 0")) to nine({ d -> key("一二三四五六七八九"[d - 1].toString(), '0' + d, "一二三四五六七八九"[d - 1] + ", " + d) }, emptyList())
        }
        NumberSystem.EGYPTIAN -> {
            val names = listOf(R.string.base_eg_1, R.string.base_eg_10, R.string.base_eg_100, R.string.base_eg_1000, R.string.base_eg_10000, R.string.base_eg_100000, R.string.base_eg_1000000)
                .map { stringResource(it) }
            val sign = { e: Int -> key(AncientNumerals.EgyptianSigns[e], '1' + e, names[e]) }
            emptyList<List<PadKey>>() to listOf(
                listOf(sign(6), sign(5), sign(4), clear),
                listOf(sign(3), sign(2), sign(1), delete),
                listOf(sign(0).copy(span = 3), swap),
            )
        }
        NumberSystem.BABYLONIAN -> {
            val tens = (1..5).map { t -> key(AncientNumerals.BabylonianTens[t - 1], 'a' + t - 1, (t * 10).toString()) }
            val next = PadKey(stringResource(R.string.base_next_place), AncientNumerals.NEXT_PLACE, span = 3, accent = true,
                enabled = NumberSystems.canType(input, s, AncientNumerals.NEXT_PLACE))
            listOf(tens) to nine(
                { d -> key(AncientNumerals.babylonianOnes(d), '0' + d, d.toString()) },
                listOf(next, swap),
                third = key(AncientNumerals.Placeholder, '0', stringResource(R.string.base_empty_place)),
            )
        }
        NumberSystem.MAYA -> (0..19).map { d -> key(AncientNumerals.maya(d.toLong()), if (d < 10) '0' + d else 'A' + d - 10, d.toString()) }.chunked(5) to
            listOf(listOf(clear, delete, swap.copy(span = 2)))
        else -> {
            val top = if (s.radix > 10) listOf("ABCDEF".map { key(it.toString(), it) }) else emptyList()
            val d = { c: Char -> key(c.toString(), c) }
            top to listOf(
                listOf(d('7'), d('8'), d('9'), clear),
                listOf(d('4'), d('5'), d('6'), delete),
                listOf(d('1'), d('2'), d('3'), PadKey("±", NumberSystems.SIGN, description = stringResource(R.string.key_plus_minus))),
                listOf(d('0').copy(span = 3), swap),
            )
        }
    }
}

/** The number in every other system; tapping one makes it the target. */
@Composable
private fun AllSystems(n: Long?, from: NumberSystem, to: NumberSystem, modifier: Modifier) {
    val palette = ToolPalettes.Converter
    val dark = appColors.isDark
    LazyColumn(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface), contentPadding = PaddingValues(8.dp)) {
        items(NumberSystem.entries.filter { it != from }, key = { it.id }) { s ->
            val on = s == to
            val name = stringResource(s.label)
            val value = NumberSystems.shown(n, s)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) palette.tint(dark) else Color.Transparent)
                    .pressable(label = "$value $name") { ConverterStore.setTo(Units.Bases.unit(s.id)!!) }
                    .semantics { selected = on }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = AppType.label, color = if (on) palette.ink(dark) else appColors.text, modifier = Modifier.padding(end = 8.dp))
                Text(
                    value,
                    style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp, fontFamily = s.font ?: AppType.numeric.fontFamily),
                    color = if (on) palette.ink(dark) else appColors.text,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(if (s.digits) stringResource(s.short) else "", style = AppType.small, color = appColors.muted, maxLines = 1, modifier = Modifier.padding(start = 8.dp).widthIn(min = 32.dp))
            }
        }
    }
}

/** "7CA (Hexadecimal) = 1 994 (Decimal)"; with [all], the number in every system, one per line. */
internal fun basesShareText(s: ConverterState, all: Boolean, name: (NumberSystem) -> String): String {
    val n = s.wholeValue
    val from = system(s.from)
    val first = NumberSystems.shown(n, from) + " (" + name(from) + ")"
    val others = if (all) NumberSystem.entries.filter { it != from } else listOf(system(s.to))
    return if (!all) "$first = " + others.single().let { NumberSystems.shown(n, it) + " (" + name(it) + ")" }
    else (listOf(first) + others.map { "= " + NumberSystems.shown(n, it) + " (" + name(it) + ")" }).joinToString("\n")
}
