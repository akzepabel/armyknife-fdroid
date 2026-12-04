package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.ui.components.copyText
import android.content.Context
import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Characters often looked for, by group, for when nothing is typed. */
private val Common = listOf(
    R.string.unicode_typography to "„“”‚‘’»«›‹–—…·•†‡§¶°′″©®™ ­",
    R.string.unicode_math to "×÷±∓≈≠≡≤≥∞√∛∑∏∫∂∆πµΩ‰½⅓¼¾¹²³ⁿ∅∈∉⊂∪∩∀∃¬∧∨",
    R.string.unicode_money to "€$£¥¢₹₽₺₩₪₫฿₴₿₣₱₦₡",
    R.string.unicode_arrows to "←→↑↓↔↕↖↗↘↙⇐⇒⇑⇓⇔↩↪↺↻➔",
    R.string.unicode_signs to "✓✔✗✘★☆♥♦♣♠☐☑☒☎✉✂✎⚠☀☁☂❄♪♫♀♂☺☹⌘⌥⇧⏎⌫",
)

/** The general categories in the order of R.array.unicode_categories. */
private val Categories = "Lu Ll Lt Lm Lo Mn Mc Me Nd Nl No Pc Pd Ps Pe Pi Pf Po Sm Sc Sk So Zs Zl Zp Cc Cf Cs Co Cn".split(' ')

/**
 * Unicode characters: a field that finds one by name (English, or CLDR's German short names),
 * by code ("U+20AC", "&euro;") or by pasting it in; the picked one on top, large, with its name,
 * category and block and how UTF-8, UTF-16, HTML and program code write it, each copied by a tap.
 * With nothing typed, often needed characters and the blocks to browse.
 */
@Composable
fun UnicodeScreen(onBack: () -> Unit, initial: String, onSettings: () -> Unit) {
    val context = LocalContext.current
    val index by produceState<UnicodeIndex?>(null) {
        value = withContext(Dispatchers.IO) { UnicodeIndex.get(context).also { it.warm() } }
    }
    val title = stringResource(R.string.lookup_unicode)
    // while a character's page is open, back closes it
    var closePage by remember { mutableStateOf<(() -> Unit)?>(null) }
    ToolScaffold(title, { closePage?.invoke() ?: onBack() }, header = { HeaderTitle(title) }) {
        val i = index
        if (i == null) {
            Text(stringResource(R.string.unicode_loading), style = AppType.body, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 32.dp))
        } else {
            val fonts by UnicodeFonts.state(context).collectAsStateWithLifecycle()
            val unifont: ((Int) -> android.graphics.Typeface?)? = remember(fonts) {
                if (fonts == UnicodeFonts.State.Installed) { cp -> UnicodeFonts.typeface(context, cp) } else null
            }
            CompositionLocalProvider(LocalUnifont provides unifont) { UnicodeContent(i, initial, onSettings) { closePage = it } }
        }
    }
}

@Composable
private fun ColumnScope.UnicodeContent(index: UnicodeIndex, initial: String, onSettings: () -> Unit, onPage: ((() -> Unit)?) -> Unit) {
    val context = LocalContext.current
    val german = LocalConfiguration.current.locales[0].language == "de"
    var query by rememberSaveable { mutableStateOf(initial) }
    // a search from the look up's start ("€", "U+20AC") opens on its character
    var picked by rememberSaveable { mutableStateOf(if (initial.isNotBlank()) index.search(initial, 1).firstOrNull()?.cp ?: -1 else -1) }
    var block by rememberSaveable { mutableStateOf(-1) }
    val found = remember(query, index) { index.search(query) }
    val blockChars = remember(block, index) { index.blocks.getOrNull(block)?.let { index.inBlock(it) }.orEmpty() }
    // a block on a page of its own, the list behind it keeping where it was; a picked character in a panel above the grid
    val grid = rememberLazyGridState()
    val blockGrid = rememberLazyGridState()
    val back = { if (picked >= 0) picked = -1 else block = -1 }
    BackHandler(picked >= 0 || block >= 0, back)
    LaunchedEffect(picked >= 0 || block >= 0) { onPage(if (picked >= 0 || block >= 0) back else null) }
    LaunchedEffect(block) { if (block >= 0) blockGrid.scrollToItem(0) }
    val pick: (Int) -> Unit = { cp -> picked = cp }
    if (picked >= 0) {
        Details(index.describe(picked), index, german, context, { picked = -1 }, onSettings, Modifier.padding(top = 12.dp))
    }
    if (block >= 0) {
        val b = index.blocks[block]
        LazyVerticalGrid(
            GridCells.Adaptive(52.dp),
            Modifier.weight(1f),
            blockGrid,
            contentPadding = PaddingValues(top = if (picked >= 0) 8.dp else 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            wide("block") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LookupPalette.tint(appColors.isDark)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(b.name, style = AppType.button, color = appColors.text)
                    Text(range(b) + " · " + stringResource(R.string.unicode_count, blockChars.size), style = AppType.small, color = LookupPalette.ink(appColors.isDark))
                }
            }
            items(blockChars, key = { "b$it" }) { cp -> Cell(index.describe(cp), cp == picked) { pick(cp) } }
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Adaptive(52.dp),
        Modifier.weight(1f),
        grid,
        contentPadding = PaddingValues(top = if (picked >= 0) 8.dp else 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        wide("field") {
            LookupSearchField(query, { query = it }, stringResource(R.string.unicode_hint), Modifier.padding(vertical = 8.dp), caps = KeyboardCapitalization.None)
        }
        when {
            query.isNotBlank() -> {
                items(found, key = { "f" + it.cp }, span = { GridItemSpan(maxLineSpan) }) { c -> CharRow(c, german, c.cp == picked) { pick(c.cp) } }
                if (found.isEmpty()) wide("none") {
                    Text(stringResource(R.string.hazard_none), style = AppType.body, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
            }
            else -> {
                Common.forEach { (label, chars) ->
                    wide("h$label") { Overline(stringResource(label), Modifier.padding(top = 8.dp)) }
                    items(Uni.codePoints(chars), key = { "c$label.$it" }) { cp -> Cell(index.describe(cp), cp == picked) { pick(cp) } }
                }
                wide("blocks") { Overline(stringResource(R.string.unicode_blocks), Modifier.padding(top = 8.dp)) }
                index.blocks.forEachIndexed { n, b ->
                    wide("k$n") { BlockRow(b) { block = n } }
                }
            }
        }
        wide("note") {
            Text(stringResource(R.string.unicode_note), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun range(b: UniBlock) = Uni.code(b.first) + "–" + Uni.code(b.last)

/** The picked character above the grid: large, its names, and how it's written, each line copied by a tap; closed by its X or back. */
@Composable
private fun Details(
    c: UniChar,
    index: UnicodeIndex,
    german: Boolean,
    context: Context,
    onClose: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = appColors.isDark
    val categories = stringArrayResource(R.array.unicode_categories)
    val copyLabel = stringResource(R.string.unicode_copy, c.text.takeUnless { c.invisible || c.combining } ?: c.abbr.ifEmpty { c.code })
    val category = Categories.indexOf(c.category).takeIf { it >= 0 }?.let { categories[it] } ?: c.category
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // the glyph copies the character itself
            Box(
                Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                    .pressable(label = copyLabel) { copy(context, c.text) },
                contentAlignment = Alignment.Center,
            ) {
                Glyph(c, 46.sp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                c.shortName(german)?.let {
                    Text(
                        it.replaceFirstChar(Char::uppercaseChar),
                        style = AppType.button.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                        color = appColors.text,
                    )
                }
                Text(
                    c.name.ifEmpty { category },
                    style = AppType.small.copy(lineHeight = 17.sp),
                    color = if (c.shortName(german) != null) appColors.muted else appColors.text,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(c.code + (if (c.abbr.isNotEmpty()) " · " + c.abbr else ""), style = AppType.numeric.copy(fontSize = 16.sp, letterSpacing = 0.sp), color = LookupPalette.ink(dark))
                Text(
                    listOfNotNull(category, index.block(c.cp)?.name).joinToString(" · "),
                    style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = appColors.muted,
                )
                if (!c.invisible && c.name.isNotEmpty()) when (drawn(c)) {
                    Drawn.UNIFONT -> Text(stringResource(R.string.unicode_by_unifont), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                    Drawn.NONE -> if (LocalUnifont.current == null) {
                        Text(
                            stringResource(R.string.unicode_no_font_load),
                            style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = LookupPalette.ink(dark),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable(label = stringResource(R.string.unicode_no_font_load), onClick = onSettings),
                        )
                    } else {
                        Text(stringResource(R.string.unicode_no_font), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                    }
                    Drawn.PHONE -> {}
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PanelIcon(AppIcons.Close, stringResource(R.string.unicode_close), onClose)
                if (c.name.isNotEmpty()) PanelIcon(AppIcons.Copy, copyLabel) { copy(context, c.text) }
            }
        }
        // what programs and pages write for it, two to a row; a tap copies one
        val values = listOfNotNull(
            "UTF-8" to Uni.utf8(c.cp),
            "UTF-16" to Uni.utf16(c.cp),
            c.entity.takeIf { it.isNotEmpty() }?.let { "HTML" to it },
            "HTML" to Uni.htmlNumber(c.cp),
            "Java · JS · JSON" to Uni.escape(c.cp),
            stringResource(R.string.unicode_decimal) to c.cp.toString(),
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(4.dp)) {
            values.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEach { (label, value) ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).pressable(label = "$label $value") { copy(context, value) }.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(label, style = AppType.small.copy(fontSize = 11.sp, lineHeight = 14.sp), color = appColors.muted, maxLines = 1)
                            Text(value, style = AppType.body.copy(fontSize = 15.sp, lineHeight = 19.sp), color = appColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PanelIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).pressable(label = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = appColors.muted)
    }
}

private fun copy(context: Context, text: String) = copyText(context, text)

@Composable
private fun CharRow(c: UniChar, german: Boolean, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(if (on) LookupPalette.tint(appColors.isDark) else appColors.surface)
            .pressable(label = c.name, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Glyph(c, 26.sp) }
        Column(Modifier.weight(1f)) {
            Text(c.shortName(german)?.replaceFirstChar(Char::uppercaseChar) ?: c.name.ifEmpty { c.code }, style = AppType.button, color = appColors.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(c.code + if (c.shortName(german) != null) " · " + c.name else "", style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Cell(c: UniChar, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.aspectRatio(0.86f).clip(RoundedCornerShape(12.dp)).background(if (on) LookupPalette.tint(appColors.isDark) else appColors.surface)
            .pressable(label = c.name.ifEmpty { c.code }, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Glyph(c, 24.sp) }
        Text("%04X".format(c.cp), style = AppType.small.copy(fontSize = 10.sp, lineHeight = 12.sp), color = appColors.muted, maxLines = 1)
    }
}

@Composable
private fun BlockRow(b: UniBlock, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).pressable(label = b.name, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(b.name, style = AppType.body.copy(fontSize = 15.sp), color = appColors.text, modifier = Modifier.weight(1f))
        Text(range(b), style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted)
    }
}

/** Unifont's typeface while it's loaded (Settings), for what the phone's fonts lack. */
private val LocalUnifont = staticCompositionLocalOf<((Int) -> android.graphics.Typeface?)?> { null }

/** How a character can be shown: by the phone's fonts, by Unifont, or not at all. */
private enum class Drawn { PHONE, UNIFONT, NONE }

@Composable
private fun drawn(c: UniChar): Drawn {
    val unifont = LocalUnifont.current
    return when {
        c.invisible || c.name.isEmpty() -> Drawn.NONE
        hasGlyph(c) -> Drawn.PHONE
        unifont?.invoke(c.cp)?.let { UnicodeFonts.has(it, c.cp, shown(c)) } == true -> Drawn.UNIFONT
        else -> Drawn.NONE
    }
}

private fun shown(c: UniChar) = (if (c.combining) "◌" else "") + c.text

/**
 * The character as fonts draw it, Unifont's pixels where the phone has none; a mark on a dotted
 * circle; the invisible ones (spaces, controls, joiners) and those no font has as a dashed box with
 * their abbreviation or code.
 */
@Composable
private fun Glyph(c: UniChar, size: TextUnit) {
    val how = drawn(c)
    if (how != Drawn.NONE) {
        val family = if (how == Drawn.UNIFONT) LocalUnifont.current?.invoke(c.cp)?.let { FontFamily(Typeface(it)) } else null
        Text(shown(c), style = AppType.body.copy(fontSize = size, lineHeight = size * 1.2f, fontFamily = family ?: AppType.body.fontFamily), color = appColors.text, maxLines = 1)
    } else {
        Box(
            Modifier.border(1.dp, appColors.muted, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(c.abbr.ifEmpty { "%04X".format(c.cp) }, style = AppType.small.copy(fontSize = size * 0.38f, lineHeight = size * 0.46f), color = appColors.muted, maxLines = 1)
        }
    }
}

private val glyphs = Paint()
private val glyphCache = HashMap<Int, Boolean>()

/** Whether a font on this phone draws the character (marks on a base, to be measured at all). */
private fun hasGlyph(c: UniChar): Boolean = synchronized(glyphCache) {
    glyphCache.getOrPut(c.cp) { glyphs.hasGlyph(shown(c)) }
}
