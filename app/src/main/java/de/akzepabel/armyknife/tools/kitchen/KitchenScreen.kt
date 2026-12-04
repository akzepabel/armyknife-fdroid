package de.akzepabel.armyknife.tools.kitchen

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.CalcKeypad
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.SWAP_KEY
import de.akzepabel.armyknife.tools.money.ExprField
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.IconTabs
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

private val palette = ToolPalettes.Kitchen

/**
 * Kitchen: scale a recipe's amounts by servings or by baking tin, convert ingredients (cups to
 * grams) and oven temperatures, and look up core temperatures. The panes
 * that take numbers type on the calculator's keypad; in landscape it sits beside the pane.
 */
@Composable
fun KitchenScreen(onBack: () -> Unit) {
    val mode by KitchenStore.mode.collectAsStateWithLifecycle()
    val oven by KitchenStore.ovenPage.collectAsStateWithLifecycle()
    val pad = when (mode) {
        KitchenMode.Servings, KitchenMode.Tin -> true
        KitchenMode.Ingredients -> true
        KitchenMode.Oven -> oven == OvenPage.Temperatures
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(
                Modifier.fillMaxSize().background(appColors.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack)
                        ModeTabs(mode, Modifier.weight(1f))
                    }
                    Pane(mode, Modifier.weight(1f))
                }
                if (pad) Keypad(mode, Modifier.weight(1f).fillMaxHeight(), keyHeight = null) else Spacer(Modifier.weight(1f))
            }
        } else {
            // Smaller keys on short screens or with larger text, so the pane keeps its room.
            val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
            val keyHeight = ((maxHeight - 580.dp * fontScale) / 5).coerceIn(44.dp, 58.dp)
            ToolScaffold(stringResource(R.string.tool_kitchen), onBack, header = { ModeTabs(mode, Modifier.weight(1f)) }) {
                Pane(mode, Modifier.weight(1f).padding(top = 16.dp))
                if (pad) Keypad(mode, Modifier.padding(top = 8.dp), keyHeight = keyHeight)
            }
        }
    }
}

@Composable
private fun ModeTabs(mode: KitchenMode, modifier: Modifier = Modifier) =
    IconTabs(KitchenMode.entries, mode, KitchenStore::setMode, { it.icon() }, { stringResource(it.label) }, palette.ink(appColors.isDark), modifier)

private fun KitchenMode.icon(): ImageVector = when (this) {
    KitchenMode.Servings -> AppIcons.Servings
    KitchenMode.Tin -> AppIcons.BakingTin
    KitchenMode.Ingredients -> AppIcons.Jug
    KitchenMode.Oven -> AppIcons.Oven
}

@Composable
private fun Pane(mode: KitchenMode, modifier: Modifier) = when (mode) {
    KitchenMode.Servings -> ServingsPane(modifier)
    KitchenMode.Tin -> TinPane(modifier)
    KitchenMode.Ingredients -> IngredientsPane(modifier)
    KitchenMode.Oven -> OvenPane(modifier)
}

@Composable
private fun Keypad(mode: KitchenMode, modifier: Modifier, keyHeight: Dp?) {
    val swap = mode == KitchenMode.Ingredients || mode == KitchenMode.Oven
    CalcKeypad(
        palette, allClear = false, next = !swap, keyHeight = keyHeight, swap = swap,
        onKey = { k ->
            when (mode) {
                KitchenMode.Servings -> KitchenStore.servings { it.press(k) }
                KitchenMode.Tin -> KitchenStore.tin { it.press(k) }
                KitchenMode.Ingredients -> KitchenStore.cups { it.press(k) }
                KitchenMode.Oven -> KitchenStore.oven { it.press(k) }
            }
        },
        modifier = modifier,
    )
}

/** The sub-pages of a tab as chips (Oven: temperatures, core). */
@Composable
private fun <T> SubChips(options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String) {
    // Widths by label length, so a long label isn't shrunk beside a short one; the share icon at
    // the end, as the header has no room beside four tabs.
    val labels = options.map { label(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEachIndexed { i, o -> ChoiceChip(labels[i], o == selected, { onSelect(o) }, Modifier.weight(labels[i].length + 6f), sidePadding = 10.dp) }
        KitchenShare()
    }
}

/** A plain line naming where data comes from. */
@Composable
private fun Source(text: String) {
    Text(text, style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = appColors.muted, modifier = Modifier.padding(horizontal = 8.dp))
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** A result in the tool's tint: a label and a large value, with a smaller line under it. */
@Composable
private fun ResultBox(label: String, value: String, sub: String) {
    val dark = appColors.isDark
    Column(
        // holding the box copies its result: "Trockenhefe: 14 g"
        Modifier.fillMaxWidth().holdToCopy { "$label: $value" }.clip(RoundedCornerShape(20.dp)).background(palette.tint(dark)).padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = AppType.button, color = palette.ink(dark), modifier = Modifier.weight(1f).padding(end = 8.dp))
            BasicText(value, style = AppType.title.copy(color = palette.ink(dark)), maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 28.sp))
        }
        Text(sub, style = AppType.small, color = palette.ink(dark), modifier = Modifier.align(Alignment.End))
    }
}

// --- Servings ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServingsPane(modifier: Modifier) {
    val s by KitchenStore.servings.collectAsStateWithLifecycle()
    val dark = appColors.isDark
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    fun pick(f: ServingsField) = { KitchenStore.servings { it.copy(active = f) } }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // On a short screen lower fields and list head leave the list more room.
        val short = maxHeight < 270.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExprField(
                    stringResource(R.string.kitchen_recipe_serves), s.from, sum = sumOf(s.from), active = s.active == ServingsField.From,
                    onClick = pick(ServingsField.From), modifier = Modifier.weight(1f), palette = palette, height = if (short) 54.dp else 64.dp,
                )
                // the factor where the arrow points from one to the other: times this
                Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(AppIcons.Forward, null, Modifier.size(18.dp), tint = appColors.muted)
                    Text(
                        localized("× " + (s.factor?.let { plain(it, 3) } ?: "—")),
                        style = AppType.title.copy(fontSize = 16.sp),
                        color = palette.ink(dark),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(palette.tint(dark)).padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                ExprField(
                    stringResource(R.string.kitchen_you_want), s.to, sum = sumOf(s.to), active = s.active == ServingsField.To,
                    onClick = pick(ServingsField.To), modifier = Modifier.weight(1f), palette = palette, height = if (short) 54.dp else 64.dp,
                )
            }
            Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(if (short) 4.dp else 8.dp)) {
                // the list's head: its name, clearing it, and share at the top right of the card it shares
                Row(Modifier.fillMaxWidth().heightIn(min = if (short) 40.dp else 48.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Overline(stringResource(R.string.kitchen_amounts), Modifier.weight(1f))
                    if (s.amounts.isNotEmpty()) {
                        TextButton({ KitchenStore.servings { it.copy(amounts = emptyList()) } }) {
                            Text(stringResource(R.string.kitchen_clear_list), style = AppType.button, color = appColors.muted)
                        }
                    }
                    KitchenShare()
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(s.amounts) { i, a ->
                        val name = a.name.ifEmpty { stringResource(R.string.kitchen_amount_n, i + 1) }
                        AmountRow(
                            name = name, named = a.name.isNotEmpty(),
                            from = localized(kitchenNumber(ExprInput.value(a.text) ?: Double.NaN)),
                            to = localized(s.scaled(a.text)?.let(::kitchenNumber) ?: "—"),
                            onClick = { editing = i },
                        )
                    }
                    item {
                        val on = s.active == ServingsField.Amount
                        val label = stringResource(R.string.kitchen_next_amount)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = if (short) 46.dp else 52.dp).clip(RoundedCornerShape(20.dp))
                                .background(if (on) palette.tint(dark) else Color.Transparent)
                                .then(if (on) Modifier.border(2.dp, palette.accent, RoundedCornerShape(20.dp)) else Modifier)
                                .pressable(label = label, onClick = pick(ServingsField.Amount))
                                .semantics { selected = on }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(label, style = AppType.label, color = palette.ink(dark), modifier = Modifier.weight(1f))
                            Text(localized(ExprInput.pretty(s.input)), style = AppType.numeric.copy(fontSize = 18.sp), color = appColors.text, maxLines = 1)
                            if (on) Box(Modifier.size(3.dp, 20.dp).background(palette.accent))
                            Icon(AppIcons.Forward, null, Modifier.size(16.dp), tint = appColors.muted)
                            Text(
                                localized(s.scaled(s.input)?.let(::kitchenNumber) ?: ""),
                                style = AppType.title, color = palette.ink(dark), maxLines = 1,
                                modifier = Modifier.widthIn(min = 56.dp),
                            )
                        }
                    }
                    if (s.amounts.isEmpty()) item {
                        Text(stringResource(R.string.kitchen_servings_empty), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(horizontal = 8.dp, vertical = if (short) 4.dp else 8.dp))
                    }
                }
            }
        }
    }
    if (editing in s.amounts.indices) AmountSheet(editing, s.amounts[editing]) { editing = -1 }
}

/** What a field adds up to, when it is a sum. */
@Composable
private fun sumOf(text: String) = if (ExprInput.isSum(text)) ExprInput.value(text)?.let { localized(plain(it, 2)) }.orEmpty() else ""

@Composable
private fun AmountRow(name: String, named: Boolean, from: String, to: String, onClick: () -> Unit) {
    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    Row(
        // a tap names or deletes the line; holding it copies the whole scaled recipe
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp))
            .holdToCopy(onClick = onClick, onClickLabel = stringResource(R.string.kitchen_edit_amount, name)) { kitchenShareText(res, sep) }
            .semantics(mergeDescendants = true) { contentDescription = "$name, $from → $to" }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, style = AppType.button, color = if (named) appColors.text else appColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(from, style = AppType.numeric.copy(fontSize = 16.sp), color = appColors.muted, maxLines = 1)
        Icon(AppIcons.Forward, null, Modifier.size(16.dp), tint = appColors.muted)
        Text(to, style = AppType.title, color = appColors.text, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp))
    }
}

/** A line's name, typed on the phone's keyboard, and removing the line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmountSheet(index: Int, amount: Amount, onDismiss: () -> Unit) {
    var name by remember(index) { mutableStateOf(amount.name) }
    fun save() = KitchenStore.servings { it.rename(index, name) }
    ModalBottomSheet(onDismissRequest = { save(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(localized(kitchenNumber(ExprInput.value(amount.text) ?: Double.NaN)), style = AppType.screenTitle, color = appColors.text)
            OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.kitchen_amount_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ KitchenStore.servings { it.remove(index) }; onDismiss() }) {
                    Text(stringResource(R.string.action_delete), style = AppType.button, color = ToolPalettes.Compass.accent)
                }
                Spacer(Modifier.weight(1f))
                PillButton(stringResource(R.string.action_done), { save(); onDismiss() }, container = palette.accent, content = Color.White, height = 52.dp)
            }
        }
    }
}

// --- Baking tin ---

@Composable
private fun TinPane(modifier: Modifier) {
    val s by KitchenStore.tin.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TinCard(stringResource(R.string.kitchen_recipe_tin), s.recipe, active = !s.yoursActive, part = s.part, yours = false)
        TinCard(stringResource(R.string.kitchen_your_tin), s.yours, active = s.yoursActive, part = s.part, yours = true)
        val f = s.factor
        Card {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(localized("× " + (f?.let { plain(it, 2) } ?: "—")), style = AppType.title.copy(fontSize = 28.sp), color = appColors.text, maxLines = 1)
                    if (f != null) Text(
                        localized(stringResource(R.string.kitchen_tin_areas, plain(s.recipe.area!!, 0), plain(s.yours.area!!, 0), plain(f * 100, 0))),
                        style = AppType.small, color = appColors.muted,
                    )
                }
                KitchenShare()
            }
            PillButton(
                stringResource(R.string.kitchen_scale_recipe),
                { if (f != null) { KitchenStore.servings { it.withFactor(f) }; KitchenStore.setMode(KitchenMode.Servings) } },
                modifier = Modifier.fillMaxWidth(),
                container = palette.accent, content = Color.White, height = 48.dp, icon = AppIcons.Servings, enabled = f != null,
            )
        }
    }
}

@Composable
private fun TinCard(title: String, tin: Tin, active: Boolean, part: Char, yours: Boolean) {
    val dark = appColors.isDark
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (active) palette.tint(dark) else appColors.surface)
            .then(if (active) Modifier.border(2.dp, palette.accent, shape) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = AppType.label, color = if (active) palette.ink(dark) else appColors.muted, modifier = Modifier.weight(1f))
            Segmented(
                TinShape.entries, tin.shape, { sh -> KitchenStore.tin { it.setShape(yours, sh) } },
                label = { stringResource(if (it == TinShape.Round) R.string.kitchen_round else R.string.kitchen_rect) },
                modifier = Modifier.width(190.dp),
                height = 36.dp,
            )
        }
        val partsLabel = stringResource(if (tin.shape == TinShape.Round) R.string.kitchen_diameter else R.string.kitchen_sides)
        Row(
            Modifier.pressable(label = "$title, $partsLabel") { KitchenStore.tin { it.pick(yours) } },
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            @Composable
            fun part(text: String, on: Boolean, p: Char) {
                Text(
                    localized(ExprInput.pretty(text).ifEmpty { "0" }),
                    style = AppType.numeric.copy(fontSize = 28.sp),
                    color = appColors.text,
                    modifier = Modifier.pressable(label = partsLabel) { KitchenStore.tin { it.pick(yours, p) } },
                )
                if (on) Box(Modifier.padding(bottom = 8.dp).size(3.dp, 26.dp).background(palette.accent))
            }
            if (tin.shape == TinShape.Round) {
                Text("Ø", style = AppType.title, color = appColors.muted, modifier = Modifier.padding(bottom = 4.dp))
                part(tin.a, active, 'a')
            } else {
                part(tin.a, active && part == 'a', 'a')
                Text("×", style = AppType.title, color = appColors.muted, modifier = Modifier.padding(bottom = 4.dp))
                part(tin.b, active && part == 'b', 'b')
            }
            Text("cm", style = AppType.title.copy(fontSize = 18.sp), color = appColors.muted, modifier = Modifier.padding(bottom = 4.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tin.shape == TinShape.Round) items(TinState.ROUND_SIZES) { d ->
                ChoiceChip("$d", ExprInput.value(tin.a) == d.toDouble(), { KitchenStore.tin { it.setSize(yours, "$d") } })
            } else items(TinState.RECT_SIZES) { (a, b) ->
                ChoiceChip("$a × $b", ExprInput.value(tin.a) == a.toDouble() && ExprInput.value(tin.b) == b.toDouble(), { KitchenStore.tin { it.setSize(yours, "$a", "$b") } })
            }
        }
    }
}

// --- Ingredients ---

@Composable
private fun IngredientsPane(modifier: Modifier) {
    val s by KitchenStore.cups.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ListPicker(
                stringResource(R.string.kitchen_ingredient), Ingredient.entries, s.ingredient, { i -> KitchenStore.cups { it.copy(ingredient = i) } },
                palette, Modifier.weight(1f, fill = false),
                trailingHeader = stringResource(R.string.kitchen_g_per_cup), trailing = { localized(plain(it.gramsPerCup, 0)) + " g" },
            ) { stringResource(it.label) }
            KitchenShare()
        }
        ExprField(
            stringResource(if (s.measure == Measure.Grams) R.string.kitchen_grams else R.string.kitchen_us_measure), s.input,
            sum = sumOf(s.input), active = true, onClick = {}, modifier = Modifier.fillMaxWidth(), palette = palette,
        )
        Segmented(Measure.entries, s.measure, { m -> KitchenStore.cups { it.copy(measure = m) } }, label = { stringResource(it.label) }, modifier = Modifier.fillMaxWidth(), height = 44.dp)
        val r = s.result
        val name = stringResource(s.ingredient.label)
        ResultBox(
            name,
            if (r == null) "—" else if (s.measure == Measure.Grams) localized(kitchenNumber(r)) + " " + stringResource(R.string.measure_cup)
            else localized(plain(r, if (r < 10) 1 else 0)) + " g",
            localized(stringResource(R.string.kitchen_per_measure, plain(s.ingredient.gramsPerCup, 0), plain(s.ingredient.gramsPerCup / 16, 1), plain(s.ingredient.gramsPerCup / 48, 1))),
        )
        Source(stringResource(R.string.kitchen_cups_source))
    }
}

// --- Oven ---

@Composable
private fun OvenPane(modifier: Modifier) {
    val page by KitchenStore.ovenPage.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubChips(OvenPage.entries, page, KitchenStore::setOvenPage) { stringResource(it.label) }
        when (page) {
            OvenPage.Temperatures -> TemperaturesPage(Modifier.weight(1f))
            OvenPage.Core -> CorePage(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemperaturesPage(modifier: Modifier) {
    val o by KitchenStore.oven.collectAsStateWithLifecycle()
    val unit = if (o.fahrenheit) "°F" else "°C"
    val otherUnit = if (o.fahrenheit) "°C" else "°F"
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExprField(stringResource(R.string.kitchen_recipe_says), o.input, sum = sumOf(o.input), active = true, onClick = {}, modifier = Modifier.fillMaxWidth(), suffix = unit, palette = palette)
        Segmented(listOf(false, true), o.fahrenheit, { f -> if (f != o.fahrenheit) KitchenStore.oven { it.press(SWAP_KEY) } }, label = { if (it) "°F" else "°C" }, modifier = Modifier.fillMaxWidth(), height = 44.dp)
        Card(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            OvenRow(stringResource(if (o.fahrenheit) R.string.kitchen_celsius else R.string.kitchen_fahrenheit), o.other?.let { "$it $otherUnit" } ?: "—")
            OvenRow(stringResource(R.string.kitchen_gas_mark), o.gasMark?.toString() ?: "—")
            OvenRow(stringResource(R.string.kitchen_fan_oven), o.fan?.let { "$it $unit" } ?: "—")
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            GasMarks.forEach { (mark, temps) ->
                val on = mark == o.gasMark
                val dark = appColors.isDark
                Text(
                    "$mark · " + (if (o.fahrenheit) "${temps.second} °F" else "${temps.first} °C"),
                    style = AppType.label, color = if (on) Color.White else appColors.text, maxLines = 1,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) palette.accent else if (dark) appColors.surface2 else appColors.surface)
                        .padding(vertical = 8.dp).semantics { selected = on },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun OvenRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AppType.label, color = appColors.muted, modifier = Modifier.weight(1f))
        Text(value, style = AppType.title, color = appColors.text, maxLines = 1)
    }
}

@Composable
private fun CorePage(modifier: Modifier) {
    val dark = appColors.isDark
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CoreTemperatures.forEach { g ->
            Card {
                Text(stringResource(g.title).uppercase(), style = AppType.overline, color = palette.ink(dark))
                g.rows.forEach { r ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(r.what), style = AppType.body, color = appColors.text, modifier = Modifier.weight(1f))
                        Text(localized(r.celsius) + " °C", style = AppType.title.copy(fontSize = 18.sp), color = appColors.text)
                    }
                }
            }
        }
        Source(stringResource(R.string.kitchen_core_source))
    }
}

// --- Share ---

/** The share glyph (in each page's top row, as the header has no room): what the open page shows, as text. */
@Composable
private fun KitchenShare() {
    val res = LocalResources.current
    val sep = rememberDecimalSeparator()
    ShareGlyph { kitchenShareText(res, sep) }
}

/** The open page's result as plain text; numbers in the reader's decimal separator. */
private fun kitchenShareText(res: Resources, sep: Char): String? {
    fun n(v: Double, d: Int = 2) = localizeDecimal(plain(v, d), sep)
    fun k(v: Double) = localizeDecimal(kitchenNumber(v), sep)
    return when (KitchenStore.mode.value) {
        KitchenMode.Servings -> {
            val s = KitchenStore.servings.value
            val f = s.factor ?: return null
            val from = ExprInput.value(s.from) ?: return null
            val to = ExprInput.value(s.to) ?: return null
            val head = res.getString(R.string.home_kitchen_servings, n(from), n(to)) + " (× ${n(f, 3)})"
            val lines = s.amounts.map { a ->
                val v = ExprInput.value(a.text) ?: Double.NaN
                (if (a.name.isNotEmpty()) "${a.name}: " else "") + "${k(v)} → ${k(v * f)}"
            }
            (listOf(head) + lines).joinToString("\n")
        }
        KitchenMode.Tin -> {
            val t = KitchenStore.tin.value
            val f = t.factor ?: return null
            fun tin(x: Tin) = if (x.shape == TinShape.Round) "Ø ${n(ExprInput.value(x.a) ?: 0.0)} cm" else "${n(ExprInput.value(x.a) ?: 0.0)} × ${n(ExprInput.value(x.b) ?: 0.0)} cm"
            "${tin(t.recipe)} → ${tin(t.yours)}: × ${n(f)}"
        }
        KitchenMode.Ingredients -> {
            val c = KitchenStore.cups.value
            val a = c.amount ?: return null
            val r = c.result ?: return null
            val name = res.getString(c.ingredient.label)
            val cup = res.getString(R.string.measure_cup)
            if (c.measure == Measure.Grams) "${n(a, 1)} g $name = ${k(r)} $cup"
            else "${k(a)} ${res.getString(c.measure.label)} $name = ${n(r, if (r < 10) 1 else 0)} g"
        }
        KitchenMode.Oven -> when (KitchenStore.ovenPage.value) {
            OvenPage.Temperatures -> {
                val o = KitchenStore.oven.value
                val v = ExprInput.value(o.input) ?: return null
                val unit = if (o.fahrenheit) "°F" else "°C"
                val other = if (o.fahrenheit) "°C" else "°F"
                listOfNotNull(
                    "${n(v, 0)} $unit = ${o.other} $other",
                    o.gasMark?.let { res.getString(R.string.kitchen_gas_mark) + " $it" },
                    o.fan?.let { res.getString(R.string.kitchen_fan_oven) + " $it $unit" },
                ).joinToString(" · ")
            }
            OvenPage.Core -> CoreTemperatures.joinToString("\n") { g ->
                g.rows.joinToString("\n") { r -> res.getString(g.title) + ", " + res.getString(r.what) + ": " + r.celsius + " °C" }
            } + "\n" + res.getString(R.string.kitchen_core_source)
        }
    }
}
