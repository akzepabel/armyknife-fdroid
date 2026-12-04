package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import de.akzepabel.armyknife.ui.components.AppIcons
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.Image
import kotlinx.coroutines.launch
import de.akzepabel.armyknife.ui.components.ListPicker
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** Flags a code-book keypad offers: letters, numeral pennants and the three substitutes. */
private val keypad = SignalFlags.KEYS.map(Char::toString) + listOf("S1", "S2", "S3")

/** Appends a tapped flag to the query; a substitute is written as the flag it repeats. */
internal fun appendFlag(query: String, key: String): String {
    val keys = SignalFlags.encode(query).dropLastWhile { it == " " } + key
    val resolved = Substitutes.resolve(keys) ?: return query
    return query.trimEnd() + resolved.last()
}

/** The group as it would be hoisted with one set of flags. */
private fun hoist(code: String) = Substitutes.apply(SignalFlags.encode(code))

/** Shown code: "AE 1", "CD 5", "A 045". */
private fun spaced(reading: CodeReading) = listOfNotNull(reading.entry.code.takeWhile { it.isLetter() }
    .let { letters -> if (reading.entry.code.length > letters.length) "$letters ${reading.entry.code.drop(letters.length)}" else letters },
    reading.complement?.first).joinToString(" ")

@Composable
private fun kindLabel(kind: String) = stringResource(when (kind) {
    "procedure" -> R.string.flags_kind_procedure
    "medical" -> R.string.flags_kind_medical
    "complement" -> R.string.flags_kind_complement
    "appendix" -> R.string.flags_part_appendix
    "single" -> R.string.flags_kind_single
    else -> R.string.flags_kind_general
})

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlagKeypad(onKey: (String) -> Unit, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (keypad + "⌫").chunked(8).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    Column(
                        Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp)).background(appColors.surface2)
                            .pressable(label = if (key == "⌫") stringResource(R.string.key_delete) else key) { if (key == "⌫") onBack() else onKey(key) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        if (key == "⌫") Text(key, style = AppType.title, color = appColors.text)
                        else {
                            SignalFlagPicture(key, Modifier.size(30.dp, 24.dp))
                            Text(key, style = AppType.small, color = appColors.muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HoistRow(code: String, big: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        hoist(code).forEach { key ->
            if (key == " ") Box(Modifier.size(12.dp, if (big) 40.dp else 24.dp))
            else SignalFlagPicture(key, if (big) Modifier.size(46.dp, 40.dp) else Modifier.size(28.dp, 24.dp))
        }
    }
}

/** Results for the code-book tab: meanings of the group, else groups whose meaning holds the words. */
internal fun LazyListScope.codeBookResults(
    query: String,
    book: SignalCodeBook,
    single: SignalFlag?,
    german: Boolean,
    dark: Boolean,
    onPick: (String) -> Unit,
) {
    val code = SignalCodeBook.normalise(query)
    val readings = book.decode(code)
    val singleMeaning = single?.meaning(german)?.takeIf { it.isNotBlank() }
    if (readings.isNotEmpty() || singleMeaning != null) {
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HoistRow(code, big = true)
                if (singleMeaning != null) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Overline("${single.key} · ${kindLabel("single")}")
                    Text(singleMeaning, style = AppType.body, color = appColors.text)
                }
                readings.forEach { reading ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Overline("${spaced(reading)} · ${kindLabel(reading.entry.kind)}")
                        Text(reading.entry.text, style = AppType.body, color = appColors.text)
                        reading.complement?.takeIf { it.second.isNotEmpty() }?.let { (digits, row) ->
                            Text("$digits · $row", style = AppType.body, color = appColors.text)
                        }
                    }
                }
            }
        }
    } else if (query.isNotBlank()) {
        items(book.search(query), key = { it.kind + it.code }) { entry ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                    .pressable(label = entry.code) { onPick(entry.code) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HoistRow(entry.code, big = false)
                    Text(spaced(CodeReading(entry)), style = AppType.button, color = appColors.text, maxLines = 1)
                }
                Text(entry.text, style = AppType.small, color = appColors.text)
            }
        }
    }
}

/** The code book's parts, as the Tabelle lists them. */
internal enum class CodeSection(val kind: String? = null) {
    PROCEDURE, SINGLE, GENERAL, TABLES, MEDICAL, MEDICAL_TABLES,
    DISTRESS("distress"), LIFESAVING, RADIO("radio"), SPELLING("spelling"), APPENDIX("appendix"),
}

/** One line of the Tabelle: a group and its meaning, or a heading ([code] empty). */
private data class ChartLine(
    val code: String, val text: String, val opens: Boolean, val heading: Int? = null, val table: String? = null, val title: String? = null,
    // a whole complement table: its rows in one compact card
    val rows: List<Pair<String, String>>? = null,
)

/**
 * Tabelle: the whole code book, a part at a time (picker), the general and medical parts with a
 * letter to jump to; each group with its flags and meaning. Tapping a group opens it in Decode.
 */
@Composable
internal fun ColumnScope.CodeBookChart(book: SignalCodeBook, flags: List<SignalFlag>, german: Boolean, dark: Boolean, onOpen: (String) -> Unit) {
    var section by rememberSaveable { mutableStateOf(CodeSection.GENERAL) }
    val lines = remember(section, german) {
        when (section) {
            CodeSection.PROCEDURE -> book.entries.filter { it.kind == "procedure" }.map { ChartLine(it.code, it.text, true) }
            CodeSection.SINGLE -> flags.filter { it.key.length == 1 && it.key[0].isLetter() && it.meaning(german).isNotBlank() }
                .map { ChartLine(it.key, it.meaning(german), true) } +
                ChartLine("", "", false, heading = R.string.flags_kind_complement) +
                book.entries.filter { it.kind == "complement" }.map { ChartLine(it.code, it.text, false) }
            CodeSection.GENERAL -> book.entries.filter { it.kind == "general" }.map { ChartLine(it.code, it.text, true) }
            CodeSection.MEDICAL -> book.entries.filter { it.kind == "medical" }.map { ChartLine(it.code, it.text, true) }
            // Chapter 2's tables (1–3 and UV) here, Chapter 3's (M-1 to M-3) under the medical code
            CodeSection.TABLES, CodeSection.MEDICAL_TABLES -> book.entries.filter { it.kind == "table" && it.code.startsWith("M-") == (section == CodeSection.MEDICAL_TABLES) }
                .groupBy { it.code.substringBefore(':') }
                .map { (n, rows) -> ChartLine("", "", false, table = n, rows = rows.map { it.code.substringAfter(':') to it.text }) }
            CodeSection.LIFESAVING -> emptyList()
            // Chapter 4 and the appendix: headings ("#"), prose (no code) and coded rows
            else -> book.entries.filter { it.kind == section.kind }.map {
                when (it.code) {
                    "#" -> ChartLine("", "", false, title = it.text)
                    else -> ChartLine(it.code, it.text, section == CodeSection.APPENDIX && Regex("[A-Z]{2,3}\\d{0,2}").matches(it.code))
                }
            }
        }
    }
    // the letter that sorts a group: its first, or in the medical part (all M…) its second
    val sortLetter: (String) -> Char? = { code -> (if (section == CodeSection.MEDICAL) code.getOrNull(1) else code.firstOrNull())?.takeIf { it.isLetter() } }
    val letters = if (section == CodeSection.GENERAL || section == CodeSection.MEDICAL) lines.mapNotNull { sortLetter(it.code) }.distinct() else emptyList()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // the picker shows the letter at the top of the list, as it scrolls
    val letter by remember(section, lines) { derivedStateOf { lines.getOrNull(list.firstVisibleItemIndex)?.let { sortLetter(it.code) } } }
    LaunchedEffect(section) { list.scrollToItem(0) }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        ListPicker(
            stringResource(R.string.flags_code), CodeSection.entries, section, { section = it }, LookupPalette, Modifier.weight(1f, fill = false), showTitle = false,
            trailing = { s -> when (s) {
                CodeSection.PROCEDURE -> book.entries.count { it.kind == "procedure" }
                CodeSection.SINGLE -> 26
                CodeSection.GENERAL -> book.entries.count { it.kind == "general" }
                CodeSection.MEDICAL -> book.entries.count { it.kind == "medical" }
                CodeSection.TABLES -> book.entries.count { it.kind == "table" && !it.code.startsWith("M-") }
                CodeSection.MEDICAL_TABLES -> book.entries.count { it.kind == "table" && it.code.startsWith("M-") }
                CodeSection.LIFESAVING -> LIFESAVING_PAGES.count()
                else -> book.entries.count { it.kind == s.kind && it.code != "#" && it.code.isNotEmpty() }
            }.toString() },
        ) { sectionLabel(it) }
        if (letters.isNotEmpty()) ListPicker(stringResource(R.string.flags_code_letter), letters, letter ?: letters.first(), { l ->
            val at = lines.indexOfFirst { sortLetter(it.code) == l }
            if (at >= 0) scope.launch { list.scrollToItem(at) }
        }, LookupPalette, showTitle = false) { (if (section == CodeSection.MEDICAL) "M" else "") + it }
    }
    if (section == CodeSection.LIFESAVING) {
        LifesavingPages()
        return
    }
    LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(lines.size) { i ->
            val line = lines[i]
            if (line.rows != null) {
                ComplementTable(line.table!!, line.rows, dark)
                return@items
            }
            if (line.title != null) {
                Overline(line.title, Modifier.padding(top = 12.dp))
                return@items
            }
            if (line.code.isEmpty() && line.heading == null) {
                Text(line.text, style = AppType.body, color = appColors.text, modifier = Modifier.padding(horizontal = 4.dp))
                return@items
            }
            if (line.heading != null) {
                Overline(line.table?.let { tableHeading(it) } ?: stringResource(line.heading), Modifier.padding(top = 8.dp))
                return@items
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                    .then(if (line.opens) Modifier.pressable(label = line.code) { onOpen(line.code) } else Modifier)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(line.code, style = AppType.button, color = LookupPalette.ink(dark))
                    if (line.opens) HoistRow(line.code, big = false)
                }
                Text(line.text, style = AppType.body, color = appColors.text)
            }
        }
        item { Text(stringResource(R.string.flags_code_sources), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** "Tafel 1", or for the medical and innocent-passage tables their title as Pub. 102 prints it. */
@Composable
private fun tableHeading(table: String): String = table.toIntOrNull()?.let { stringResource(R.string.flags_table_n, it) }
    ?: SignalCodeBook.TABLE_TITLES[table]?.let { stringResource(R.string.flags_table_named, table, it) }
    ?: stringResource(R.string.flags_table_named, table, "")

@Composable
private fun sectionLabel(s: CodeSection) = stringResource(when (s) {
    CodeSection.PROCEDURE -> R.string.flags_part_procedure
    CodeSection.SINGLE -> R.string.flags_part_single
    CodeSection.GENERAL -> R.string.flags_kind_general
    CodeSection.MEDICAL -> R.string.flags_kind_medical
    CodeSection.TABLES -> R.string.flags_part_tables
    CodeSection.MEDICAL_TABLES -> R.string.flags_part_medical_tables
    CodeSection.DISTRESS -> R.string.flags_part_distress
    CodeSection.LIFESAVING -> R.string.flags_part_lifesaving
    CodeSection.RADIO -> R.string.flags_part_radio
    CodeSection.SPELLING -> R.string.flags_part_spelling
    CodeSection.APPENDIX -> R.string.flags_part_appendix
})

/**
 * One complement table: its heading, for M-1 the book's two figures of the body (its numbers mark the
 * regions; tap to zoom), then every row compactly, number and meaning on one line, in one card.
 */
@Composable
private fun ComplementTable(table: String, rows: List<Pair<String, String>>, dark: Boolean) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Overline(tableHeading(table))
        if (table == "M-1") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..2).forEach { n ->
                val label = stringResource(R.string.flags_figure_n, n)
                figureImage(context, n)?.let { image ->
                    Image(
                        image, label,
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Color.White).pressable(label = label) { open = n }
                            .padding(4.dp).aspectRatio(image.width.toFloat() / image.height),
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
            rows.forEachIndexed { i, (n, text) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, style = AppType.button, color = LookupPalette.ink(dark), modifier = Modifier.width(32.dp))
                    Text(text, style = AppType.body, color = appColors.text, modifier = Modifier.weight(1f))
                }
                if (i < rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(appColors.outline))
            }
        }
    }
    // decoded once per opened figure, not on every redraw of the viewer
    open?.let { n -> remember(n) { figureImage(context, n) }?.let { PageViewer(it, stringResource(R.string.flags_figure_n, n)) { open = null } } }
}

private fun figureImage(context: android.content.Context, n: Int): ImageBitmap? = runCatching {
    context.assets.open("lookup/m1_figure$n.webp").use { android.graphics.BitmapFactory.decodeStream(it).asImageBitmap() }
}.getOrNull()

/** The table of lifesaving signals, printed pages 140–146 of Pub. 102, as images (assets/lookup/lifesaving). */
private val LIFESAVING_PAGES = 140..146

/** The pages one under the other; tapping one opens it full screen to pinch and zoom. */
@Composable
private fun ColumnScope.LifesavingPages() {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(LIFESAVING_PAGES.count()) { i ->
            val page = LIFESAVING_PAGES.first + i
            val image = remember(page) { pageImage(context, page) }
            val label = stringResource(R.string.flags_page_n, page)
            if (image != null) Image(
                image, label,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).pressable(label = label) { open = page }
                    .padding(4.dp).aspectRatio(image.width.toFloat() / image.height),
            )
        }
        item { Text(stringResource(R.string.flags_code_sources), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(top = 4.dp)) }
    }
    // decoded once per opened page (a 1168×1608 bitmap), not on every redraw of the viewer
    open?.let { page -> remember(page) { pageImage(context, page) }?.let { PageViewer(it, stringResource(R.string.flags_page_n, page)) { open = null } } }
}

private fun pageImage(context: android.content.Context, page: Int): ImageBitmap? = runCatching {
    context.assets.open("lookup/lifesaving/p$page.webp").use { android.graphics.BitmapFactory.decodeStream(it).asImageBitmap() }
}.getOrNull()

/** One page full screen on white: pinch to zoom, drag to move, the close button top right. */
@Composable
internal fun PageViewer(image: ImageBitmap, label: String, onClose: () -> Unit) {
    var zoom by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.White)) {
            Image(
                image, label,
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, pinch, _ ->
                            zoom = (zoom * pinch).coerceIn(1f, 5f)
                            offset = if (zoom == 1f) Offset.Zero else offset + pan
                        }
                    }
                    .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y },
            )
            val close = stringResource(R.string.action_done)
            Box(
                Modifier.align(Alignment.TopEnd).padding(16.dp).size(48.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                    .pressable(label = close, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Close, close, Modifier.size(22.dp), tint = Color.White) }
        }
    }
}
