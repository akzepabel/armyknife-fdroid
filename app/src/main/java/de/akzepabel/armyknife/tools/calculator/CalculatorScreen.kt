package de.akzepabel.armyknife.tools.calculator

import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.tools.calculator.math.MathTouch
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlinx.coroutines.delay
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.BackHandler
import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.finance.DayInterestPane
import de.akzepabel.armyknife.tools.calculator.finance.InterestKindSwitch
import de.akzepabel.armyknife.tools.calculator.finance.InterestPane
import de.akzepabel.armyknife.tools.calculator.finance.MarkupPane
import de.akzepabel.armyknife.tools.calculator.finance.MarkupSolveSwitch
import de.akzepabel.armyknife.tools.calculator.math.Evaluation
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.math.Form
import de.akzepabel.armyknife.tools.calculator.math.FormKind
import de.akzepabel.armyknife.tools.calculator.math.MathColors
import de.akzepabel.armyknife.tools.calculator.math.MathLayout
import de.akzepabel.armyknife.tools.calculator.math.MathNode
import de.akzepabel.armyknife.tools.calculator.math.MathText
import de.akzepabel.armyknife.tools.calculator.math.MathWords
import de.akzepabel.armyknife.tools.calculator.math.Tok
import de.akzepabel.armyknife.tools.calculator.school.SchoolMode
import de.akzepabel.armyknife.tools.calculator.school.SchoolModeKeys
import de.akzepabel.armyknife.tools.calculator.school.SchoolModePane
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.IconTabs
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val palette = ToolPalettes.Calculator

/**
 * The calculator: three pages swiped between or picked in the header. Everyday is plain sums with
 * a tape; School adds the scientific keys, exact results and the modes;
 * Finance adds VAT (19 %, 7 % or another rate), discount and Skonto, percent change, markup, interest and day interest. The display and its tape are shared. In
 * landscape the keys sit beside the display instead of below it.
 */
@Composable
fun CalculatorScreen(onBack: () -> Unit) {
    val state by CalculatorStore.state.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = state.page.ordinal) { CalcPage.entries.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { CalculatorStore.setPage(CalcPage.entries[it]) }
    }
    val title = stringResource(R.string.tool_calculator)
    BackHandler(state.editing != null) { CalculatorStore.cancelEdit() }
    BoxWithConstraints(Modifier.fillMaxSize().background(appColors.background)) {
        val landscape = maxWidth > maxHeight
        // On short screens or with larger text, smaller keys leave the display room.
        val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
        val keyHeight = if (landscape) null else ((maxHeight - 620.dp * fontScale) / 5).coerceIn(44.dp, 52.dp)
        Column(
            Modifier
                .fillMaxSize()
                .semantics { paneTitle = title }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp, end = 16.dp, top = if (landscape) 8.dp else 8.dp, bottom = if (landscape) 8.dp else 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack)
                IconTabs(
                    CalcPage.entries, CalcPage.entries[pager.currentPage],
                    { p -> scope.launch { pager.animateScrollToPage(p.ordinal) } },
                    { it.icon() }, { stringResource(it.label()) }, palette.ink(appColors.isDark), Modifier.weight(1f),
                )
            }
            HorizontalPager(pager, Modifier.weight(1f).padding(top = 16.dp), beyondViewportPageCount = 1, pageSpacing = 16.dp) { i ->
                PageBody(CalcPage.entries[i], landscape, keyHeight)
            }
        }
    }
}

private fun CalcPage.icon(): ImageVector = when (this) {
    CalcPage.Everyday -> AppIcons.Calculator
    CalcPage.School -> AppIcons.School
    CalcPage.Finance -> AppIcons.Bank
}

private fun CalcPage.label() = when (this) {
    CalcPage.Everyday -> R.string.calc_page_everyday
    CalcPage.School -> R.string.calc_page_school
    CalcPage.Finance -> R.string.calc_page_finance
}

/** One page: its display (or open mode) and its keys, below in portrait and beside in landscape. */
@Composable
private fun PageBody(page: CalcPage, landscape: Boolean, keyHeight: Dp?) {
    val state by CalculatorStore.state.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    val school by ModesStore.school.collectAsStateWithLifecycle()
    val finance by ModesStore.finance.collectAsStateWithLifecycle()
    val schoolMode = school.takeIf { page == CalcPage.School }
    val financeMode = finance.takeIf { page == CalcPage.Finance }
    val main: @Composable (Modifier) -> Unit = { m ->
        when {
            schoolMode != null -> ModeFrame(stringResource(schoolMode.label()), { ModesStore.openSchool(null) }, m) { SchoolModePane(schoolMode, Modifier.weight(1f)) }
            financeMode == FinanceMode.Interest -> ModeFrame(stringResource(R.string.money_mode_interest), { ModesStore.openFinance(null) }, m, end = { InterestKindSwitch(Modifier.width(184.dp)) }) {
                InterestPane(Modifier.weight(1f))
            }
            financeMode == FinanceMode.Markup -> BoxWithConstraints(m) {
                // Too narrow for the switch beside the mode's pill: it gets a row of its own in the pane.
                val narrow = maxWidth < 370.dp
                ModeFrame(stringResource(R.string.calc_markup), { ModesStore.openFinance(null) }, Modifier.fillMaxSize(), end = { if (!narrow) MarkupSolveSwitch(Modifier.width(200.dp)) }) {
                    MarkupPane(Modifier.weight(1f), switchOnTop = narrow)
                }
            }
            financeMode == FinanceMode.DayInterest -> ModeFrame(stringResource(R.string.interest_day), { ModesStore.openFinance(null) }, m) { DayInterestPane(Modifier.weight(1f)) }
            // while a tape number is being changed, everything it leads to shows worked out again
            else -> CalcDisplay(page, state.live, m)
        }
    }
    val fnHeight = if (keyHeight == null) 38.dp else (keyHeight - 8.dp).coerceAtLeast(40.dp)
    val functionKeys: @Composable () -> Unit = {
        if (schoolMode == null && financeMode == null) {
            if (page == CalcPage.School) SchoolKeys(palette, state.second, fnHeight, CalculatorStore::press)
            if (page == CalcPage.Finance) FinanceKeys(palette, fnHeight, CalculatorStore::press, { ModesStore.openFinance(FinanceMode.Markup) }, { ModesStore.openFinance(FinanceMode.Interest) }, { ModesStore.openFinance(FinanceMode.DayInterest) })
        }
    }
    // In landscape the function keys go under the display, so the keypad keeps its full height.
    val keys: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
            val pad = Modifier.weight(1f, fill = keyHeight == null)
            when {
                schoolMode != null -> SchoolModeKeys(schoolMode, keyHeight, fnHeight, pad)
                financeMode == FinanceMode.Interest -> CalcKeypad(palette, allClear = false, next = true, keyHeight = keyHeight, onKey = { c -> ModesStore.interest { it.press(c) } }, modifier = pad)
                financeMode == FinanceMode.Markup -> CalcKeypad(palette, allClear = false, next = true, keyHeight = keyHeight, onKey = { c -> ModesStore.markup.value = ModesStore.markup.value.press(c) }, modifier = pad)
                financeMode == FinanceMode.DayInterest -> CalcKeypad(palette, allClear = false, next = true, keyHeight = keyHeight, onKey = { c -> ModesStore.dayInterest.value = ModesStore.dayInterest.value.press(c) }, modifier = pad)
                else -> {
                    state.editing?.let { EditStrip(it, localize) }
                    if (!landscape && state.editing == null) functionKeys()
                    CalcKeypad(palette, allClear = true, next = false, keyHeight = keyHeight, onKey = ::press, modifier = pad)
                }
            }
        }
    }
    if (landscape) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                main(Modifier.weight(1f))
                functionKeys()
            }
            keys(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            main(Modifier.weight(1f))
            keys(Modifier.padding(top = 8.dp))
        }
    }
}

internal fun SchoolMode.label() = when (this) {
    SchoolMode.Equations -> R.string.calc_mode_equations
    SchoolMode.Statistics -> R.string.calc_mode_statistics
    SchoolMode.Binomial -> R.string.calc_mode_binomial
    SchoolMode.Table -> R.string.calc_mode_table
    SchoolMode.Primes -> R.string.calc_mode_primes
}

private fun SchoolMode.sub() = when (this) {
    SchoolMode.Equations -> R.string.calc_mode_equations_sub
    SchoolMode.Statistics -> R.string.calc_mode_statistics_sub
    SchoolMode.Binomial -> R.string.calc_mode_binomial_sub
    SchoolMode.Table -> R.string.calc_mode_table_sub
    SchoolMode.Primes -> R.string.calc_mode_primes_sub
}

private fun SchoolMode.icon() = when (this) {
    SchoolMode.Equations -> AppIcons.Equation
    SchoolMode.Statistics -> AppIcons.Bars
    SchoolMode.Binomial -> AppIcons.Distribution
    SchoolMode.Table -> AppIcons.Grid
    SchoolMode.Primes -> AppIcons.Hash
}

/** While a tape number is being changed: what is being changed, and Cancel. */
@Composable
private fun EditStrip(e: TapeEdit, localize: (String) -> String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(palette.accent).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.calc_changing, localize(e.original)),
            style = AppType.button.copy(fontSize = 14.sp), color = palette.onAccent, maxLines = 1, modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.timer_cancel),
            style = AppType.button.copy(fontSize = 14.sp), color = palette.onAccent,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).pressable { CalculatorStore.cancelEdit() }.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** The display's panel; [tools] are its small pills on the left of the top row, [end] what sits on the right. */
@Composable
private fun Panel(modifier: Modifier, tools: @Composable RowScope.() -> Unit, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(palette.tint(appColors.isDark))
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tools()
            Spacer(Modifier.weight(1f))
            end()
        }
        content()
    }
}

/** A small pill in the display's top row; [on] fills it with the accent. */
@Composable
internal fun ToolPill(text: String, on: Boolean, onClick: () -> Unit, description: String = text, icon: ImageVector? = null, role: Role? = null) {
    val dark = appColors.isDark
    val chip = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.7f)
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) palette.accent else chip)
            .pressable(role = role ?: Role.Button, label = description, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description; if (role == Role.Switch) selected = on }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val fg = if (on) palette.onAccent else palette.ink(dark)
        Text(text, style = AppType.label.copy(fontSize = 13.sp), color = fg, maxLines = 1, softWrap = false)
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = fg)
    }
}

/** An open mode: its name with a close button on top, its pane below. */
@Composable
private fun ModeFrame(title: String, onClose: () -> Unit, modifier: Modifier, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Panel(modifier, tools = { ToolPill(title, true, onClose, stringResource(R.string.calc_close_mode, title), AppIcons.Close) }, end = end) {
        Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun mathColors() = MathColors(appColors.text, palette.ink(appColors.isDark), palette.accent)

@Composable
internal fun mathWords() = MathWords(
    vat = stringResource(R.string.calc_vat),
    discount = stringResource(R.string.calc_discount),
    skonto = stringResource(R.string.calc_skonto),
)

/** Puts the language's decimal separator into calculator text. */
@Composable
internal fun rememberLocalize(): (String) -> String {
    val separator = rememberDecimalSeparator()
    return remember(separator) { { s: String -> if (separator == '.') s else s.replace('.', separator) } }
}

/** The display: the tape of earlier sums, then the sum being typed and its result. */
@Composable
private fun CalcDisplay(page: CalcPage, state: CalculatorState, modifier: Modifier) {
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val localize = rememberLocalize()
    val words = mathWords()
    val colors = mathColors()
    var modes by rememberSaveable { mutableStateOf(false) }
    Panel(
        modifier,
        tools = {
            when (page) {
                CalcPage.Everyday -> {}
                CalcPage.School -> {
                    ToolPill(
                        if (state.degrees) "DEG" else "RAD", false, { CalculatorStore.setDegrees(!state.degrees) },
                        stringResource(if (state.degrees) R.string.calc_deg_desc else R.string.calc_rad_desc),
                    )
                    ToolPill(stringResource(R.string.calc_modes), false, { modes = true }, icon = AppIcons.ChevronDown)
                }
                CalcPage.Finance -> {}
            }
        },
        end = {
            // the glyph shares the sum (or the invoice); holding the result below copies just it
            val res = LocalResources.current
            val sep = rememberDecimalSeparator()
            ShareGlyph(enabled = state.history.isNotEmpty() || state.preview != null, size = 40.dp, tint = ink) { calculatorShareText(CalculatorStore.state.value, res) { localizeDecimal(it, sep) } }
            if (state.history.isNotEmpty()) {
                Text(
                    stringResource(R.string.calc_clear_history),
                    style = AppType.label,
                    color = ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).pressable { CalculatorStore.clearHistory() }.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    ) {
        // Newest at the bottom, next to the sum it led to; older ones scroll away upwards.
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(state.history, key = { it.id }) { entry -> TapeRow(entry, words, colors, localize, state.editing?.takeIf { it.id == entry.id }, entry.id in state.changed && state.editing == null) }
        }
        // On a short screen the sum and invoice can be taller than the panel: they scroll, held at the bottom so the total stays in view.
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true)) {
            Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.16f)))
            val sep = rememberDecimalSeparator()
            Column(Modifier.fillMaxWidth().holdToCopy { calculatorResultText(CalculatorStore.state.value) { localizeDecimal(it, sep) } }) {
                SumAndResult(page, state, words, colors, localize)
            }
            if (page == CalcPage.Finance) state.evaluation?.takeIf { it.steps.isNotEmpty() || it.change }?.let { Receipt(it, state, localize) }
            state.share?.takeIf { page != CalcPage.Finance }?.let { share ->
                Text(
                    localized(formatNumber(Math.round(share * 100) / 100.0).orEmpty()) + " %",
                    style = AppType.label,
                    color = appColors.text,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    if (modes) ModesSheet { m ->
        modes = false
        if (m != null) ModesStore.openSchool(m)
    }
}

/** One finished sum on the tape, laid out as typed; tapping it takes the result into the sum. */
@Composable
private fun TapeRow(entry: HistoryEntry, words: MathWords, colors: MathColors, localize: (String) -> String, editing: TapeEdit?, changed: Boolean) {
    val error = entry.result == CalculatorState.ERROR
    // the number being changed shows as typed so far, framed
    val expression = editing?.let { e -> entry.expression.replaceRange(e.start, e.start + entryNumberLength(entry, e), e.text.ifEmpty { "0" }) } ?: entry.expression
    val node = remember(expression, entry.result, entry.links, editing, words) {
        MathNode.Row(
            MathLayout.of(expression, words, cursor = false, links = entry.links.map { it.start until it.end }, mark = editing?.start).items +
                MathNode.Text(" = ", MathNode.Role.Muted) +
                (if (error) emptyList() else MathLayout.of(entry.result, words, group = true, cursor = false).items),
        )
    }
    val result = if (error) stringResource(R.string.calc_error) else localize(MathLayout.inline(MathLayout.of(entry.result, words, group = true)))
    val tint by animateColorAsState(if (changed) CHANGED.copy(alpha = 0.16f) else Color.Transparent, tween(if (changed) 150 else 900), label = "changed")
    if (changed) LaunchedEffect(entry.result) {
        delay(1400)
        CalculatorStore.settle()
    }
    val use = stringResource(R.string.calc_use_again, result)
    val change = stringResource(R.string.calc_change_number)
    val touch = remember(entry.id) {
        MathTouch(
            onTap = { CalculatorStore.use(entry) },
            onLongPressNumber = { start, end -> Vibration.heavy(); CalculatorStore.startEdit(entry.id, start, end) },
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint)
            .pressable(label = use) { CalculatorStore.use(entry) }
            .semantics { customActions = listOf(CustomAccessibilityAction(change) { numbersOf(entry.expression).firstOrNull()?.let { CalculatorStore.startEdit(entry.id, it.first, it.last + 1) }; true }) },
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MathText(node, AppType.numeric, colors, 18.sp, 15.sp, Modifier.weight(1f, fill = false), localize = localize, touch = touch)
        if (error) Text(stringResource(R.string.calc_error), style = AppType.numeric.copy(fontSize = 18.sp), color = appColors.text, maxLines = 1)
    }
}

/** The tint of tape lines a change has just worked out again. */
private val CHANGED = Color(0xFF43A047)

/** How long the number being changed is in [entry] as it now stands (the change replaces just it). */
private fun entryNumberLength(entry: HistoryEntry, e: TapeEdit): Int =
    entry.expression.drop(e.start).takeWhile { it.isDigit() || it == '.' }.length

/** The plain numbers in calculator text, as character ranges. */
private fun numbersOf(text: String): List<IntRange> = Regex("[0-9.]+").findAll(text).map { it.range }.toList()

/** The sum being typed (it slides away on "="), and the result or the running preview. */
@Composable
private fun SumAndResult(page: CalcPage, state: CalculatorState, words: MathWords, colors: MathColors, localize: (String) -> String) {
    val context = LocalContext.current
    val animate = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    // "=": the sum slides up towards the tape while the result grows into place.
    val grow = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(state.history.size) }
    LaunchedEffect(state.done, state.history.size) {
        if (state.done && state.history.size != seen && animate) {
            grow.snapTo(0.62f)
            grow.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        seen = state.history.size
    }
    AnimatedVisibility(
        visible = !state.done,
        enter = fadeIn(tween(120)),
        exit = if (animate) fadeOut(tween(200)) + slideOutVertically(tween(260)) { -it / 2 } + shrinkVertically(tween(260)) else fadeOut(tween(0)),
    ) {
        val node = remember(state.expr, state.cursor, state.links, words) {
            if (state.expr.isEmpty()) MathNode.Row(listOf(MathNode.Text("0")))
            else MathLayout.of(state.expr, words, links = state.links.map { it.start until it.end }, cursorAt = state.cursor)
        }
        // tapping or dragging along the sum puts the cursor there; on School ◀ ▶ step it through fractions and roots
        val touch = remember { MathTouch(onCaret = { CalculatorStore.cursor(it) }) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (page == CalcPage.School && state.expr.isNotEmpty() && state.editing == null) {
                // the same chip as the display's pills
                val tint = if (appColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.7f)
                CircleIconButton(AppIcons.Back, stringResource(R.string.calc_cursor_left), { CalculatorStore.press(CalcKey.Left) }, size = 40.dp, iconSize = 20.dp, container = tint, content = palette.ink(appColors.isDark))
                CircleIconButton(AppIcons.Chevron, stringResource(R.string.calc_cursor_right), { CalculatorStore.press(CalcKey.Right) }, size = 40.dp, iconSize = 20.dp, container = tint, content = palette.ink(appColors.isDark))
            }
            MathText(node, AppType.numeric, colors.copy(text = colors.muted), 40.sp, 20.sp, Modifier.weight(1f), localize = localize, touch = touch.takeIf { state.editing == null })
        }
    }
    // On the Finance page an invoice below shows the result instead.
    if (page == CalcPage.Finance && state.evaluation?.let { it.steps.isNotEmpty() || it.change } == true && state.shownResult != CalculatorState.ERROR) return
    if (state.done) {
        val shown = state.shownResult.orEmpty()
        if (shown == CalculatorState.ERROR) {
            Text(
                stringResource(R.string.calc_error), style = AppType.numeric.copy(fontSize = 40.sp), color = appColors.text, textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
            return
        }
        val form = state.forms.firstOrNull { it.shown == shown }
        val node = remember(shown, words) { MathLayout.of(shown, words, group = true, cursor = false) }
        val big: @Composable (Modifier) -> Unit = { m ->
            MathText(
                node, AppType.numeric, colors, 64.sp, 28.sp,
                m.fillMaxWidth().graphicsLayer { scaleX = grow.value; scaleY = grow.value; transformOrigin = TransformOrigin(1f, 1f) }
                    .semantics { liveRegion = LiveRegionMode.Polite },
                localize = localize,
            )
        }
        if (form != null && form.kind == FormKind.Decimal && form.approx && page != CalcPage.Finance) MoreDigits(state, localize, big) else big(Modifier)
        if (page == CalcPage.School) Chips(state, form, words, colors, localize)
    } else {
        val preview = state.preview ?: return
        val node = remember(preview, words) {
            MathNode.Row((if (preview.startsWith('≈')) emptyList() else listOf(MathNode.Text("= ", MathNode.Role.Muted))) + MathLayout.of(preview, words, group = true, cursor = false).items)
        }
        MathText(node, AppType.numeric, colors, 34.sp, 20.sp, Modifier.fillMaxWidth(), localize = localize)
    }
}

/** The other ways to write the result; tapping one makes it how this page shows results. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(state: CalculatorState, current: Form?, words: MathWords, colors: MathColors, localize: (String) -> String) {
    val others = state.forms.filter { it != current }
    if (others.isEmpty()) return
    val dark = appColors.isDark
    val visible = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(state.history.size) }
    LaunchedEffect(state.history.size) {
        if (state.history.size != seen) {
            visible.snapTo(0f)
            visible.animateTo(1f, tween(300, delayMillis = 120))
        }
        seen = state.history.size
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp).graphicsLayer { alpha = visible.value; translationY = (1f - visible.value) * 12f },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        others.forEach { f ->
            val node = remember(f, words) { MathLayout.of(f.shown, words, group = true, cursor = false) }
            val spoken = localize(MathLayout.inline(node))
            Box(
                Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.7f))
                    .pressable(label = stringResource(R.string.calc_show_as, spoken)) { CalculatorStore.prefer(f.kind) }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                MathText(node, AppType.numeric, colors, 17.sp, 12.sp, description = spoken, localize = localize)
            }
        }
    }
}

/**
 * A rounded decimal result that can be dragged sideways for more digits, worked out as needed.
 * Digits keep their place while dragging (tabular figures); the hint below says which are in view.
 */
@Composable
private fun MoreDigits(state: CalculatorState, localize: (String) -> String, big: @Composable (Modifier) -> Unit) {
    var drag by remember(state.lastExpr) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val size = 46.sp
    val digitWidth = with(density) { size.toPx() } * 0.6f
    val shownDigits = (drag / digitWidth).roundToInt()
    val wanted = ((shownDigits / 40) + 1) * 40 + 20
    val value = state.evaluation?.value
    val digits by produceState<String?>(null, value, wanted) {
        val v = value ?: return@produceState
        this.value = withContext(Dispatchers.Default) { runCatching { v.decimals(wanted).toPlainString() }.getOrNull() }
    }
    val dragState = rememberDraggableState { d -> drag = (drag - d).coerceIn(0f, digitWidth * 1000) }
    Column(Modifier.fillMaxWidth().draggable(dragState, Orientation.Horizontal)) {
        val text = digits
        if (drag < digitWidth || text == null) {
            big(Modifier)
        } else {
            val shown = "≈ " + localize(text.replace('-', '−'))
            Box(Modifier.fillMaxWidth().height(72.dp).clipToBounds()) {
                BasicText(
                    shown,
                    style = AppType.numeric.copy(fontSize = size, color = appColors.text),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(with(density) { (digitWidth * (shown.length + 2)).toDp() })
                        .offset { IntOffset(-drag.roundToInt(), 0) },
                )
            }
        }
        val first = (shownDigits - 1).coerceAtLeast(1)
        Text(
            if (drag < digitWidth) stringResource(R.string.calc_digits_hint) else stringResource(R.string.calc_digits, first, first + 11),
            style = AppType.small.copy(fontSize = 12.sp),
            color = palette.ink(appColors.isDark),
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/** A finance sum's invoice lines (label, rate, amount), and its total's label and amount. */
private class ReceiptLines(val rows: List<Triple<String, String, String>>, val totalLabel: String, val total: String)

private fun receiptLines(eval: Evaluation, state: CalculatorState, res: Resources, localize: (String) -> String): ReceiptLines {
    fun money(v: Exact) = localize(formatMoney(ExactFormat.cents(v)))
    fun rate(v: Exact) = localize(ExactFormat.display(v.toBigDecimal(12))) + " %"
    if (eval.change) return ReceiptLines(emptyList(), res.getString(R.string.calc_change), localize(state.shownResult ?: state.preview.orEmpty()))
    val rows = ArrayList<Triple<String, String, String>>()
    val onlyVat = eval.steps.size == 1 && eval.steps[0].kind == Tok.VAT_ADD
    val onlyVatOff = eval.steps.size == 1 && eval.steps[0].kind == Tok.VAT_OFF
    rows += Triple(res.getString(if (onlyVat) R.string.calc_net else if (onlyVatOff) R.string.calc_gross else R.string.calc_amount), "", money(eval.start ?: eval.value))
    eval.steps.forEachIndexed { i, s ->
        val label = when (s.kind) {
            Tok.VAT_ADD, Tok.VAT_OFF -> res.getString(R.string.calc_vat)
            Tok.DISCOUNT -> res.getString(R.string.calc_discount)
            Tok.SKONTO -> res.getString(R.string.calc_skonto)
            '+' -> res.getString(R.string.calc_line_plus)
            else -> res.getString(R.string.calc_line_minus)
        }
        rows += Triple(label, rate(s.rate), money(s.amount))
        if (i < eval.steps.lastIndex) rows += Triple(res.getString(R.string.calc_subtotal), "", money(s.after))
    }
    val totalLabel = res.getString(
        when {
            onlyVat -> R.string.calc_gross
            onlyVatOff -> R.string.calc_net
            eval.steps.any { it.kind == Tok.SKONTO || it.kind == Tok.DISCOUNT } -> R.string.calc_to_pay
            else -> R.string.calc_total
        },
    )
    return ReceiptLines(rows, totalLabel, money(eval.value))
}

/** A finance sum as an invoice: each step on its line, dotted leaders, the total under a double rule. */
@Composable
private fun Receipt(eval: Evaluation, state: CalculatorState, localize: (String) -> String) {
    val ink = palette.ink(appColors.isDark)
    val lines = receiptLines(eval, state, LocalResources.current, localize)
    val rows = lines.rows
    val total = lines.total
    val totalLabel = lines.totalLabel
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        rows.forEach { (label, note, value) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = AppType.label, color = appColors.muted, maxLines = 1)
                if (note.isNotEmpty()) Text(note, style = AppType.label, color = ink, maxLines = 1)
                DottedLeader(Modifier.weight(1f).widthIn(min = 8.dp), ink.copy(alpha = 0.35f))
                Text(value, style = AppType.numeric.copy(fontSize = 16.sp, letterSpacing = 0.sp), color = appColors.text, maxLines = 1, softWrap = false)
            }
        }
        if (rows.isNotEmpty()) {
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(2.dp).background(appColors.text))
            Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(2.dp).background(appColors.text))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(totalLabel, style = AppType.button, color = ink, modifier = Modifier.padding(end = 12.dp))
            // The receipt stands in for the big result on the Finance page, so its total is the large number.
            BasicText(
                total, style = AppType.numeric.copy(fontSize = 34.sp, color = appColors.text, textAlign = TextAlign.End), maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 34.sp), modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun DottedLeader(modifier: Modifier, color: Color) {
    Canvas(modifier.height(10.dp)) {
        val step = 5.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawCircle(color, radius = 1.dp.toPx(), center = Offset(x + 1.dp.toPx(), size.height * 0.75f))
            x += step
        }
    }
}

/** The School page's modes as a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModesSheet(onPick: (SchoolMode?) -> Unit) {
    ModalBottomSheet(onDismissRequest = { onPick(null) }, containerColor = appColors.background) {
        Text(stringResource(R.string.calc_modes), style = AppType.screenTitle, color = appColors.text, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SchoolMode.entries.forEach { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 66.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(appColors.surface)
                        .pressable(label = stringResource(m.label())) { onPick(m) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(palette.tint(appColors.isDark)), contentAlignment = Alignment.Center) {
                        Icon(m.icon(), null, Modifier.size(22.dp), tint = palette.ink(appColors.isDark))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(m.label()), style = AppType.button.copy(fontSize = 16.sp), color = appColors.text)
                        Text(stringResource(m.sub()), style = AppType.small, color = appColors.muted, maxLines = 2)
                    }
                }
            }
        }
    }
}

private fun press(code: Char) = CalculatorStore.press(
    when (code) {
        ALL_CLEAR -> CalcKey.Clear
        '<' -> CalcKey.Delete
        '%' -> CalcKey.Percent
        '.' -> CalcKey.Dot
        '=' -> CalcKey.Equals
        in '0'..'9' -> CalcKey.Digit(code)
        else -> CalcKey.Op(code)
    },
)

/** A sum written on one line: "¾ + 2√2", "3⁄4 · 2⁵". */
private fun inlineSum(text: String) = MathLayout.inline(MathLayout.of(text, group = true, cursor = false))

/**
 * What the display shows, as text: "48.60 + 12.30 = 60.90", a finance sum's invoice line by line,
 * or, with no sum yet, the latest one on the tape.
 */
private fun calculatorShareText(state: CalculatorState, res: Resources, localize: (String) -> String): String? {
    val eval = state.evaluation
    if (state.page == CalcPage.Finance && eval != null && (eval.steps.isNotEmpty() || eval.change) && state.shownResult != CalculatorState.ERROR) {
        val r = receiptLines(eval, state, res, localize)
        val lines = r.rows.map { (label, note, value) -> listOf(label, note).filter { it.isNotEmpty() }.joinToString(" ") + ": " + value }
        return (listOf(localize(inlineSum(if (state.done) state.lastExpr else state.expr))) + lines + (r.totalLabel + ": " + r.total)).joinToString("\n")
    }
    val shown = state.shownResult ?: state.preview
    val sum = if (state.done) state.lastExpr else state.expr
    if (sum.isNotEmpty() && shown != null && shown != CalculatorState.ERROR) {
        val result = localize(inlineSum(shown))
        return localize(inlineSum(sum)) + if (result.startsWith('≈')) " $result" else " = $result"
    }
    val last = state.history.firstOrNull { it.result != CalculatorState.ERROR } ?: return null
    return localize(inlineSum(last.expression)) + " = " + localize(inlineSum(last.result))
}

/** Just the result shown, for holding it: "60.90", "¾", "≈0.333333333333". */
private fun calculatorResultText(state: CalculatorState, localize: (String) -> String): String? {
    val shown = state.shownResult ?: state.preview ?: return null
    if (shown == CalculatorState.ERROR) return null
    return localize(inlineSum(shown))
}
