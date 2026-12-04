package de.akzepabel.armyknife.tools.lookup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.lookup.school.*
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors

const val FORMULA_PREFIX = "f:"
const val GUIDE_PREFIX = "g:"
const val SCHOOL_PREFIX = "s:"
enum class FormelsammlungTab(val label: Int) {
    MATHE(R.string.school_maths), PHYSIK(R.string.school_physics), CHEMIE(R.string.school_chemistry), ELEMENTE(R.string.formulas_tab_elements);
    val subject get() = when (this) { MATHE -> "Mathe"; PHYSIK -> "Physik"; CHEMIE -> "Chemie"; ELEMENTE -> "" }
}
private val palette get() = ToolPalettes.Formulas

@Composable
fun FormelsammlungScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val index = remember { SchoolIndex.get(context) }
    val initialTopic = initial.takeIf { it.startsWith(SCHOOL_PREFIX) }?.removePrefix(SCHOOL_PREFIX)?.let(index::byId)
    val elementInitial = initial.takeIf { it.isNotBlank() && !it.startsWith(SCHOOL_PREFIX) && !it.startsWith(FORMULA_PREFIX) && !it.startsWith(GUIDE_PREFIX) }.orEmpty()
    var tab by rememberSaveable { mutableStateOf(if (elementInitial.isNotEmpty()) FormelsammlungTab.ELEMENTE else runCatching { FormelsammlungTab.valueOf(prefs.getString("formulas_tab", "MATHE") ?: "MATHE") }.getOrDefault(FormelsammlungTab.MATHE)) }
    var topicId by rememberSaveable { mutableStateOf(initialTopic?.id) }
    var calculating by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf(elementInitial) }
    val list = rememberLazyListState()
    val german = LocalConfiguration.current.locales[0].language == "de"
    val topic = topicId?.let(index::byId)
    if (topic != null) {
        if (calculating) {
            BackHandler { calculating = false }
            SchoolEngines.forTopic(topic)?.let { SchoolCalcPage(topic, it, german, { calculating = false }) }
        } else {
            BackHandler { topicId = null }
            SchoolTopicPage(topic, german, { topicId = null }, { calculating = true })
        }
        return
    }
    ToolScaffold(stringResource(R.string.lookup_elements), onBack, header = {
        LookupSearchField(query, { query = it }, stringResource(R.string.school_search_hint), Modifier.weight(1f), cursor = palette.accent)
    }) {
        Segmented(FormelsammlungTab.entries, tab, { tab = it; prefs.edit { putString("formulas_tab", it.name) } }, label = { stringResource(it.label) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), height = 48.dp)
        if (tab == FormelsammlungTab.ELEMENTE) ElementsPane(elementInitial, externalQuery = query)
        else SchoolList(index, tab, query, german, list, { topicId = it }) { symbol ->
            query = symbol
            tab = FormelsammlungTab.ELEMENTE
            prefs.edit { putString("formulas_tab", tab.name) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SchoolList(index: SchoolIndex, tab: FormelsammlungTab, query: String, german: Boolean, list: LazyListState, onTopic: (String) -> Unit, onElement: (String) -> Unit) {
    val searching = query.isNotBlank()
    val topics = remember(query, tab) { if (searching) index.search(query) else index.topics.filter { it.subject == tab.subject } }
    val context = LocalContext.current
    val elements = remember(query) { if (searching) ElementIndex.get(context).search(query).filter { it.symbol.equals(query.trim(), true) || it.nameDe.contains(query.trim(), true) || it.nameEn.contains(query.trim(), true) } else emptyList() }
    LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val subjects = if (searching) listOf("Mathe", "Physik", "Chemie") else listOf(tab.subject)
        subjects.forEach { subject ->
            val rows = topics.filter { it.subject == subject }
            if (rows.isNotEmpty()) {
                if (searching) item(key = "subject:$subject") { SchoolHeading(rows[0].subject(german), true) }
                rows.map { it.area.of(german) }.distinct().forEach { area ->
                    item(key = "area:$subject:$area") { SchoolHeading(area, false) }
                    items(rows.filter { it.area.of(german) == area }, key = { "topic:${it.id}" }) { t -> SchoolRow(t, german) { onTopic(t.id) } }
                }
            }
        }
        if (elements.isNotEmpty()) {
            item(key = "elements") { SchoolHeading(stringResource(R.string.formulas_tab_elements), true) }
            items(elements, key = { "element:${it.z}" }) { e ->
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).pressable { onElement(e.symbol) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.symbol, style = AppType.button, color = palette.ink(appColors.isDark), modifier = Modifier.padding(end = 16.dp))
                    Text(e.name(german), style = AppType.button, color = appColors.text)
                }
            }
        }
        if (searching && topics.isEmpty() && elements.isEmpty()) item { Text(stringResource(R.string.school_nothing), style = AppType.body, color = appColors.muted) }
    }
}

@Composable private fun SchoolHeading(text: String, subject: Boolean) {
    Text(text.uppercase(), style = AppType.overline.copy(fontSize = if (subject) 14.sp else 12.sp), color = if (subject) palette.ink(appColors.isDark) else appColors.muted, modifier = Modifier.padding(start = 4.dp, top = if (subject) 8.dp else 12.dp))
}

@Composable private fun SchoolRow(topic: SchoolTopic, german: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).pressable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
        Text(topic.title.of(german), style = AppType.button, color = appColors.text)
        val bg = appColors.surface
        if (topic.tex.isNotBlank()) Box(Modifier.fillMaxWidth().clipToBounds().drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(listOf(Color.Transparent, bg), startX = size.width * .86f, endX = size.width)) }) {
            MathDisplay(topic.formula(german), 15.sp, centered = false, scrollable = false, split = false)
        }
    }
}

@Composable
internal fun SchoolTopicPage(topic: SchoolTopic, german: Boolean, onBack: () -> Unit, onCalc: () -> Unit, scroll: ScrollState = rememberScrollState()) {
    val dark = appColors.isDark
    ToolScaffold(topic.title.of(german), onBack) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${topic.subject(german)} · ${topic.area.of(german)}".uppercase(), style = AppType.overline.copy(fontSize = 12.sp), color = palette.ink(dark))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(topic.title.of(german), style = AppType.screenTitle, color = appColors.text, modifier = Modifier.weight(1f))
                ReportErrorMenu("formulas", "${topic.id} / ${topic.title.of(german)}")
            }
            if (topic.tex.isNotBlank()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                MathDisplay(topic.formula(german), 21.sp, id = topic.id, where = "rule", stack = true)
            }
            topic.fig?.let { fig -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(12.dp), contentAlignment = Alignment.Center) { SchoolSketch(fig, Modifier.widthIn(max = 300.dp).fillMaxWidth()) } }
            val blocks = topic.blocks(german)
            if (blocks.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(24.dp)) { blocks.forEachIndexed { i, b -> SchoolBlockView(topic.id, i, b, german) } }
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { topic.legend(german).forEach { (symbol, meaning) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(legendSymbol(symbol), style = AppType.body.copy(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic), modifier = Modifier.widthIn(min = 48.dp), color = appColors.text)
                    Text(meaning, style = AppType.body, color = appColors.text)
                }
            } }
        }
        if (SchoolEngines.forTopic(topic) != null) PillButton(stringResource(R.string.school_work), onCalc, Modifier.fillMaxWidth(), container = palette.accent, content = palette.onAccent)
    }
}

@Composable private fun SchoolBlockView(id: String, index: Int, block: SchoolBlock, german: Boolean) {
    var expanded by rememberSaveable(id, index) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        block.label?.let { Text(it.uppercase(), style = AppType.overline.copy(fontSize = 12.sp), color = appColors.muted) }
        block.body.forEachIndexed { p, para ->
            when (para.kind) {
                "math" -> para.tex?.let { MathDisplay(it, 18.sp, id = id, where = "block:$index:$p") }
                "elide" -> Text("[…]", style = AppType.body, color = appColors.muted)
                else -> Row(Modifier.fillMaxWidth().padding(start = if (para.level == 2) 16.dp else 0.dp)) {
                    if (para.kind == "li") Text(para.number?.let { "$it. " } ?: "• ", style = AppType.body, color = appColors.text)
                    MathInlineText(para.runs, if (para.kind == "h") AppType.body.copy(fontWeight = FontWeight.Bold) else AppType.body, id = id, where = "block:$index:$p")
                }
            }
        }
        if (german && block.orig.isNotEmpty()) {
            Text(stringResource(R.string.school_original) + if (expanded) " ⌃" else " ⌄", style = AppType.label, color = palette.ink(appColors.isDark), modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, appColors.outline, RoundedCornerShape(24.dp)).pressable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 12.dp))
            if (expanded) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                block.orig.forEach { Text("• $it", style = AppType.body, color = appColors.text) }
            }
        }
        block.image?.let { img -> SchoolPicture(img) }
        Text(block.credit.text, style = AppType.small.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline), color = appColors.muted, modifier = Modifier.pressable(role = Role.Button) { runCatching { uri.openUri(block.credit.url) } })
    }
}

@Composable
internal fun SchoolCalcPage(topic: SchoolTopic, engine: SchoolEngine, german: Boolean, onBack: () -> Unit,
    inputs: Map<String, String> = engine.fields.associate { it.key to it.default }, scroll: ScrollState = rememberScrollState()) {
    val context = LocalContext.current
    if (engine.id == "balance" || engine.id == "molar") ChemistryElements.index = remember(context) { ElementIndex.get(context) }
    var values by rememberSaveable(engine.id, inputs) { mutableStateOf(inputs) }
    val result = remember(values, german, engine) { engine.solve(values, german) }
    // The accent is too dark to read on the dark background; ink keeps 4.5:1 there.
    val signal = if (appColors.isDark) palette.ink(true) else palette.accent
    ToolScaffold(stringResource(R.string.school_work), onBack, header = { Column {
        Text(stringResource(R.string.school_work), style = AppType.title, color = appColors.text)
        Text(topic.title.of(german), style = AppType.small, color = appColors.muted)
    } }) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                engine.equation?.let { MathDisplay(it, 21.sp, id = topic.id, where = "calc:equation") }
                val rows = mutableListOf<MutableList<CalcField>>()
                engine.fields.forEach { field ->
                    if (field.keyboard == CalcKeyboard.Text) rows.add(mutableListOf(field))
                    else {
                        if (rows.isEmpty() || rows.last().size == 3 || rows.last().any { it.keyboard == CalcKeyboard.Text }) rows.add(mutableListOf())
                        rows.last() += field
                    }
                }
                rows.forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { field -> OutlinedTextField(
                        value = values[field.key].orEmpty(), onValueChange = { values = values + (field.key to it) },
                        label = { Text(field.label.of(german)) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        singleLine = true, shape = RoundedCornerShape(20.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = if (field.keyboard == CalcKeyboard.Text) KeyboardType.Text else KeyboardType.Decimal),
                        isError = (result is CalcOutcome.Invalid && field.key in result.fields) ||
                            (result is CalcOutcome.Empty && field.keyboard == CalcKeyboard.Decimal &&
                                !(field.optional && values[field.key].isNullOrBlank()) && Rational.parse(values[field.key].orEmpty()) == null),
                        colors = OutlinedTextFieldDefaults.colors(errorBorderColor = signal, focusedBorderColor = signal, unfocusedBorderColor = appColors.outline),
                    ) }
                } }
                if (result is CalcOutcome.Invalid) result.message?.let { Text(it, style = AppType.small, color = signal) }
            }
            if (result is CalcOutcome.Done) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(appColors.isDark)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(result.headline.uppercase(), style = AppType.overline.copy(fontSize = 12.sp), color = palette.ink(appColors.isDark))
                    result.results.forEach { MathDisplay(it, 21.sp, id = topic.id, where = "calc:root") }
                }
                SchoolHeading(stringResource(R.string.school_working), false)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    result.steps.forEach { step -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(step.label, style = AppType.small.copy(fontSize = 13.sp), color = appColors.muted)
                        step.lines.forEach { MathDisplay(it, 17.sp, id = topic.id, where = "calc:step", centered = false) }
                    } }
                }
            }
        }
    }
}

/** A picture the quote talks about (assets/lookup/<file>), with its own credit line. */
@Composable private fun SchoolPicture(img: SchoolImage) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val bitmap = remember(img.file) { runCatching { context.assets.open("lookup/${img.file}").use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        bitmap?.let { Image(it, img.alt, Modifier.widthIn(max = 200.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth) }
        Text(img.credit.text, style = AppType.small.copy(fontSize = 13.sp, textDecoration = TextDecoration.Underline), color = appColors.muted, modifier = Modifier.pressable(role = Role.Button) { runCatching { uri.openUri(img.credit.url) } })
    }
}

/** A legend symbol as written in the data ("R_f", "E_pot, E_kin"): what follows "_" up to a space or comma is a subscript. */
private fun legendSymbol(symbol: String) = androidx.compose.ui.text.buildAnnotatedString {
    var i = 0
    while (i < symbol.length) {
        if (symbol[i] == '_') {
            val end = symbol.indexOfAny(charArrayOf(' ', ',', ';', ')'), i + 1).let { if (it < 0) symbol.length else it }
            pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = 12.sp, baselineShift = androidx.compose.ui.text.style.BaselineShift.Subscript, fontStyle = FontStyle.Normal))
            append(symbol.substring(i + 1, end)); pop()
            i = end
        } else { append(symbol[i]); i++ }
    }
}
