package de.akzepabel.armyknife.tools.converter

import de.akzepabel.armyknife.ui.components.ListPicker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.ChoiceChip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.SpaceGrotesk
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.NumberPad
import de.akzepabel.armyknife.ui.components.PadKey
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

private enum class Picking { From, To }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(onBack: () -> Unit) {
    val state by ConverterStore.state.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Picking?>(null) }
    val palette = ToolPalettes.Converter
    val dark = appColors.isDark
    // The value in every unit of the category at once, instead of in one.
    var showAll by rememberSaveable { mutableStateOf(false) }

    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    val locale = LocalConfiguration.current.locales[0]
    ToolScaffold(stringResource(R.string.tool_converter), onBack, header = {
        ListPicker(stringResource(R.string.converter_category), ConverterStore.categories, state.category, ConverterStore::selectCategory, palette, Modifier.weight(1f, fill = false), showTitle = false) { stringResource(it.name) }
        // the glyph shares the conversion (or every unit); holding the result card copies the result
        ShareGlyph {
            val s = ConverterStore.state.value
            if (s.isBases) basesShareText(s, showAll) { res.getString(it.label) }
            else converterShareText(s, showAll, sep) { u -> u.label?.invoke(locale) ?: res.getString(u.name) }
        }
    }) {
        if (state.isBases) {
            BasesConverter(state, showAll, { showAll = !showAll }, onPickFrom = { picking = Picking.From }, onPickTo = { picking = Picking.To })
            return@ToolScaffold
        }
        Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ValueCard(
                    unitName = unitName(state.from),
                    before = state.inputDisplay.first,
                    after = state.inputDisplay.second,
                    compound = state.from.compound,
                    symbol = if (state.from.compound != null) "" else state.from.symbol,
                    background = palette.tint(dark),
                    content = palette.ink(dark),
                    showCursor = true,
                    onPickUnit = { picking = Picking.From },
                )
                if (!showAll) ValueCard(
                    unitName = unitName(state.to),
                    before = formatValue(state.output, state.to),
                    after = "",
                    compound = state.to.compound,
                    symbol = if (state.to.compound != null) "" else state.to.symbol,
                    background = appColors.surface,
                    content = appColors.text,
                    showCursor = false,
                    onPickUnit = { picking = Picking.To },
                    holdText = { withUnit(ConverterStore.state.value.output, ConverterStore.state.value.to, sep) },
                )
            }
            if (!showAll) SwapButton(Modifier.align(Alignment.TopEnd))
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showAll) stringResource(R.string.converter_in_every_unit) else localized(relation(state.from, state.to)),
                style = AppType.label,
                color = appColors.muted,
                modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
            )
            ChoiceChip(stringResource(if (showAll) R.string.converter_show_one else R.string.converter_show_all), showAll, { showAll = !showAll })
        }

        if (showAll) AllUnits(state, Modifier.weight(1f).padding(top = 8.dp, bottom = 8.dp))
        else Box(Modifier.weight(1f))
        NumberPad(padRows(state.from.compound, state.nextPart), onKey = { if (it == 'S') ConverterStore.swap() else ConverterStore.key(it) })
    }

    picking?.let { which ->
        UnitPickerSheet(
            title = stringResource(if (which == Picking.From) R.string.converter_from else R.string.converter_to),
            units = state.category.units,
            current = if (which == Picking.From) state.from else state.to,
            palette = palette,
            onPick = { unit -> if (which == Picking.From) ConverterStore.setFrom(unit) else ConverterStore.setTo(unit) },
            symbol = { u -> if (state.isBases) stringResource(ConverterState.system(u).short) else u.symbol },
            onDismiss = { picking = null },
        )
    }
}

/**
 * One side of the conversion. The value is a single auto-sized line: digits in the numeric style,
 * and the unit words of a two-part value ("6 ft 2 in") at half size, so they all match and shrink
 * together. The source card shows its cursor inline, where the next digit will go.
 */
/** The round button between the two cards that swaps them. */
@Composable
internal fun SwapButton(modifier: Modifier) {
    val swapLabel = stringResource(R.string.converter_swap)
    Box(
        modifier
            .offset(x = (-28).dp, y = 92.dp)
            .size(52.dp)
            .clip(CircleShape)
            .background(appColors.background)
            .padding(4.dp)
            .clip(CircleShape)
            .background(ToolPalettes.Converter.accent)
            .pressable(label = swapLabel, onClick = ConverterStore::swap)
            .semantics { contentDescription = swapLabel },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.SwapVertical, null, Modifier.size(20.dp), tint = Color.White)
    }
}

@Composable
internal fun ValueCard(
    unitName: String,
    before: String,
    after: String,
    compound: Compound?,
    symbol: String,
    background: Color,
    content: Color,
    showCursor: Boolean,
    onPickUnit: () -> Unit,
    /** What holding the card copies; null for the card being typed into. */
    holdText: (() -> String?)? = null,
    /** For signs the app's fonts lack (Maya numerals). */
    fontFamily: FontFamily? = null,
) {
    val separator = rememberDecimalSeparator()
    val unitStyle = SpanStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 0.5.em, letterSpacing = 0.em, color = content)
    fun AnnotatedString.Builder.appendValue(text: String) {
        text.split(' ').forEachIndexed { i, token ->
            if (i > 0) append(' ')
            if (compound != null && token in compound.parts) withStyle(unitStyle) { append(token) }
            else append(localizeDecimal(token, separator))
        }
    }
    val value = buildAnnotatedString {
        appendValue(before)
        if (showCursor) appendInlineContent(CURSOR, "|")
        appendValue(after)
    }
    val cursor = mapOf(
        CURSOR to InlineTextContent(Placeholder(0.14.em, 0.8.em, PlaceholderVerticalAlign.TextCenter)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxHeight().width(3.dp).background(ToolPalettes.Converter.accent))
            }
        },
    )
    Column(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .then(if (holdText != null) Modifier.holdToCopy(text = holdText) else Modifier)
            .clip(RoundedCornerShape(28.dp))
            .background(background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f, fill = false).clip(RoundedCornerShape(12.dp)).pressable(label = stringResource(R.string.converter_change_unit), onClick = onPickUnit).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(unitName, style = AppType.button.copy(fontSize = 14.sp), color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(AppIcons.ChevronDown, null, Modifier.padding(start = 4.dp).size(16.dp), tint = content)
            }
        }
        Row {
            BasicText(
                value,
                style = AppType.numeric.copy(color = appColors.text, fontFamily = fontFamily ?: AppType.numeric.fontFamily),
                maxLines = 1,
                inlineContent = cursor,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 44.sp),
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
            if (symbol.isNotEmpty()) Text(symbol, style = AppType.title.copy(fontSize = 18.sp), color = content, modifier = Modifier.padding(start = 8.dp).alignByBaseline())
        }
    }
}

private const val CURSOR = "cursor"

/** For compound units (feet & inches) the ± key becomes the key for the next part ("in"; ′, then ″). */
@Composable
private fun padRows(compound: Compound?, nextPart: String?) = listOf(
    listOf(PadKey("7", '7'), PadKey("8", '8'), PadKey("9", '9'), PadKey("C", 'C', description = stringResource(R.string.key_clear))),
    listOf(PadKey("4", '4'), PadKey("5", '5'), PadKey("6", '6'), PadKey("⌫", '<', description = stringResource(R.string.key_delete))),
    listOf(
        PadKey("1", '1'), PadKey("2", '2'), PadKey("3", '3'),
        if (compound != null) (nextPart ?: compound.parts.last()).let { PadKey(it, 'U', description = stringResource(R.string.converter_type_minor, it)) }
        else PadKey("±", '±', description = stringResource(R.string.key_plus_minus)),
    ),
    listOf(
        PadKey("0", '0', span = 2),
        // The key types '.', whatever it shows; numbers are stored with a point.
        PadKey(rememberDecimalSeparator().toString(), '.', description = stringResource(R.string.key_decimal)),
        PadKey("", 'S', icon = AppIcons.SwapVertical, description = stringResource(R.string.converter_swap)),
    ),
)


/** The value in every unit of its category; tapping one makes it the target. */
@Composable
private fun AllUnits(state: ConverterState, modifier: Modifier) {
    val palette = ToolPalettes.Converter
    val dark = appColors.isDark
    LazyColumn(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface), contentPadding = PaddingValues(8.dp)) {
        items(state.category.units.filter { it != state.from }, key = { it.id }) { unit ->
            val on = unit == state.to
            val name = unitName(unit)
            val value = localized(formatValue(convert(state.inputValue, state.from, unit), unit))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) palette.tint(dark) else Color.Transparent)
                    .pressable(label = "$value $name") { ConverterStore.setTo(unit) }
                    .semantics { selected = on }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = AppType.label, color = if (on) palette.ink(dark) else appColors.text, modifier = Modifier.weight(1f).padding(end = 8.dp))
                Text(value, style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp), color = if (on) palette.ink(dark) else appColors.text, textAlign = TextAlign.End)
                if (unit.compound == null) Text(unit.symbol, style = AppType.small, color = appColors.muted, maxLines = 1, modifier = Modifier.padding(start = 8.dp).widthIn(min = 32.dp))
            }
        }
    }
}

/** "42.195 km" or, for a unit read in parts, "6 ft 2 in". */
private fun withUnit(v: Double, unit: MeasureUnit, sep: Char) =
    localizeDecimal(formatValue(v, unit), sep) + if (unit.compound == null) " " + unit.symbol else ""

/** "42,195 km = 26,21876 mi"; with [all], the value in every unit of the category, one per line. */
internal fun converterShareText(s: ConverterState, all: Boolean, sep: Char, name: (MeasureUnit) -> String): String {
    val from = withUnit(s.inputValue, s.from, sep)
    if (!all) return "$from = ${withUnit(s.output, s.to, sep)}"
    return (listOf(from + " (" + name(s.from) + ")") + s.category.units.filter { it != s.from }.map { u ->
        "= " + withUnit(convert(s.inputValue, s.from, u), u, sep) + " (" + name(u) + ")"
    }).joinToString("\n")
}
