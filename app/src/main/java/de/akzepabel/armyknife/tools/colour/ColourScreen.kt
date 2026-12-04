package de.akzepabel.armyknife.tools.colour

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.lookup.CollapsingCardBox
import de.akzepabel.armyknife.tools.lookup.cardHead
import de.akzepabel.armyknife.tools.lookup.rememberCollapsingCard
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.IconTabs
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.NumberPad
import de.akzepabel.armyknife.ui.components.PadKey
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.copyText
import de.akzepabel.armyknife.ui.components.plainPadRows
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private enum class Tab(val label: Int) { Pick(R.string.colour_pick), Names(R.string.colour_names), Camera(R.string.colour_camera), Photo(R.string.colour_photo) }
private enum class NameList(val label: Int, val system: String?) { All(R.string.colour_all, null), Ral(R.string.colour_ral, "ral"), Css(R.string.colour_css, "css"), Xkcd(R.string.colour_xkcd, "xkcd") }
private enum class TypeFormat { HEX, RGB, HSL, CMYK }

private fun Rgb.color() = Color(r, g, b)
private fun Rgb.ink(): Color {
    fun linear(v: Int): Double { val c = v / 255.0; return if (c <= .04045) c / 12.92 else Math.pow((c + .055) / 1.055, 2.4) }
    return if (.2126 * linear(r) + .7152 * linear(g) + .0722 * linear(b) > .179) Color.Black else Color.White
}

@Composable
fun ColourScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val german = LocalConfiguration.current.locales[0].language == "de"
    val rgb by ColourStore.current.collectAsStateWithLifecycle()
    val names by produceState<ColourNames?>(null) { value = withContext(Dispatchers.IO) { ColourNames.get(context.applicationContext) } }
    var near by remember { mutableStateOf<List<ColourMatch>>(emptyList()) }
    LaunchedEffect(rgb, names) {
        delay(80)
        near = withContext(Dispatchers.Default) { names?.nearestAll(rgb).orEmpty() }
    }
    var tab by rememberSaveable { mutableStateOf(Tab.Pick) }
    val tabs = remember { if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)) Tab.entries else Tab.entries.filter { it != Tab.Camera } }
    var typing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf(NameList.All) }
    val listState = rememberLazyListState()
    val card = rememberCollapsingCard(listState, rgb.hex)
    val title = stringResource(R.string.tool_colours)
    ToolScaffold(title, onBack, header = {
        IconTabs(tabs, tab, { tab = it; card.open() }, { when (it) { Tab.Pick -> AppIcons.Palette; Tab.Names -> AppIcons.ListBullets; Tab.Camera -> AppIcons.Camera; Tab.Photo -> AppIcons.Photo } }, { stringResource(it.label) }, if (appColors.isDark) ToolPalettes.Colours.ink(true) else ToolPalettes.Colours.accent, Modifier.fillMaxWidth())
    }) {
        val body = Modifier.fillMaxWidth().padding(top = 16.dp)
        if (tab == Tab.Names) {
            Column(body.weight(1f).nestedScroll(card.connection), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CollapsingCardBox(card, Modifier.fillMaxWidth(), below = 0.dp) {
                    // With the keyboard up there's no room for the whole card as well as the search and its results.
                    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                    ColourCard(rgb, near, german, { ColourStore.set(it) }, { typing = true }, Modifier.cardHead(card), headOnly = keyboard)
                }
                NameSearch(query, { query = it; card.open() }, list, { list = it; card.open() })
                val rows = remember(names, query, list) { names?.search(query, list.system).orEmpty() }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface), state = listState) {
                    items(rows, key = { it.system + it.code }) { row ->
                        val chosen = row.rgb == rgb
                        Row(Modifier.fillMaxWidth().height(56.dp).background(if (chosen) ToolPalettes.Colours.tint(appColors.isDark) else Color.Transparent)
                            .pressable(label = row.title(german)) { ColourStore.set(row.rgb); card.open() }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(row.rgb.color()).border(1.dp, appColors.outline, RoundedCornerShape(8.dp)))
                            Column(Modifier.weight(1f)) {
                                FitText(row.title(german), style = AppType.label.copy(fontWeight = FontWeight.ExtraBold), color = appColors.text)
                                Text(when (row.system) { "ral" -> "RAL Classic"; "css" -> "CSS"; else -> "xkcd" }, style = AppType.small, color = appColors.muted)
                            }
                            Text(row.rgb.hex, style = AppType.small, color = appColors.muted)
                        }
                    }
                    if (rows.isEmpty()) item { Text(stringResource(R.string.colour_none), Modifier.fillMaxWidth().padding(24.dp), style = AppType.body, color = appColors.muted) }
                }
            }
        } else {
            BoxWithConstraints(body.weight(1f)) {
                var cardHeight by remember { mutableIntStateOf(0) }
                val cardDp = with(LocalDensity.current) { cardHeight.toDp() }
                val minimum = if (tab == Tab.Pick) 164.dp else 188.dp
                // A picture needs the room more than the values do, so those wait one scroll below it.
                val valuesBelow = tab == Tab.Camera || tab == Tab.Photo
                val fieldHeight = (maxHeight - cardDp - 12.dp).coerceAtLeast(minimum)
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.onSizeChanged { cardHeight = it.height }) {
                        ColourCard(rgb, near, german, { ColourStore.set(it) }, { typing = true }, values = !valuesBelow)
                    }
                    when (tab) {
                        Tab.Pick -> ColourField(rgb, ColourStore::set, Modifier.fillMaxWidth().height(fieldHeight))
                        Tab.Camera -> ColourCamera(ColourStore::set, Modifier.fillMaxWidth().height(fieldHeight))
                        Tab.Photo -> ColourPhoto(ColourStore::set, Modifier.fillMaxWidth().height(fieldHeight))
                        else -> Unit
                    }
                    if (valuesBelow) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp, 8.dp)) { ColourValues(rgb) }
                }
            }
        }
    }
    if (typing) ColourTypeSheet(rgb, { ColourStore.set(it); typing = false }, { typing = false })
}

@Composable
private fun ColourCard(rgb: Rgb, near: List<ColourMatch>, german: Boolean, onPick: (Rgb) -> Unit, onType: () -> Unit, headModifier: Modifier = Modifier, headOnly: Boolean = false, values: Boolean = true) {
    val exact = near.firstOrNull { it.name.rgb == rgb }
    val best = near.minByOrNull { it.delta }
    val heading = (exact ?: best)?.name?.let { (if (exact == null) "≈ " else "") + it.title(german) }.orEmpty()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)) {
        Row(headModifier.fillMaxWidth().height(80.dp).background(rgb.color()).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FitText(rgb.hex, style = AppType.numeric.copy(fontSize = 34.sp), color = rgb.ink(), minSize = 24.sp)
                FitText(heading, style = AppType.label, color = rgb.ink(), minSize = 11.sp)
            }
            Box(Modifier.size(44.dp).pressable(label = stringResource(R.string.colour_type)) { onType() }, contentAlignment = Alignment.Center) {
                Icon(AppIcons.Edit, null, Modifier.size(22.dp), tint = rgb.ink())
            }
            ShareGlyph(tint = rgb.ink()) { rgb.hex + if (heading.isNotEmpty()) " · $heading" else "" }
        }
        if (!headOnly) Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            // Room for the three rows before the names have loaded, so the card keeps its size.
            Column(Modifier.heightIn(min = 132.dp)) { near.forEach { match ->
                val n = match.name
                Row(Modifier.fillMaxWidth().height(44.dp).pressable(label = n.title(german)) { onPick(n.rgb) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(n.rgb.color()).border(1.dp, appColors.outline, RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        FitText(n.title(german), style = AppType.label.copy(fontWeight = FontWeight.ExtraBold), color = appColors.text, minSize = 11.sp)
                        Text(when (n.system) { "ral" -> "RAL Classic"; "css" -> "CSS"; else -> "xkcd" }, style = AppType.small, color = appColors.muted)
                    }
                    Text(if (n.rgb == rgb) stringResource(R.string.colour_exact) else "ΔE " + String.format(if (german) Locale.GERMAN else Locale.ENGLISH, "%.1f", match.delta), style = AppType.label, color = appColors.muted)
                }
            } }
            if (values) {
                Spacer(Modifier.height(8.dp))
                ColourValues(rgb)
            }
        }
    }
}

@Composable
private fun ColourValues(rgb: Rgb) {
    val context = LocalContext.current
    val hsl = rgb.hsl(); val hsv = rgb.hsv(); val cmyk = rgb.cmyk(); val lab = rgb.lab()
    val formats = listOf(
        "HEX" to rgb.hex, "RGB" to "${rgb.r} ${rgb.g} ${rgb.b}",
        "HSL" to "${hsl.h.roundToInt() % 360}° ${(hsl.s*100).roundToInt()}% ${(hsl.l*100).roundToInt()}%",
        "HSV" to "${hsv.h.roundToInt() % 360}° ${(hsv.s*100).roundToInt()}% ${(hsv.v*100).roundToInt()}%",
        stringResource(R.string.colour_cmyk) to "${(cmyk.c*100).roundToInt()} ${(cmyk.m*100).roundToInt()} ${(cmyk.y*100).roundToInt()} ${(cmyk.k*100).roundToInt()}",
        "CIE Lab" to "${lab.l.roundToInt()} ${lab.a.roundToInt()} ${lab.b.roundToInt()}",
    )
    formats.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth()) {
            pair.forEach { (label, value) ->
                Column(Modifier.weight(1f).height(44.dp).pressable(label = "$label $value") { copyText(context, value) }.padding(end = 8.dp), verticalArrangement = Arrangement.Center) {
                    FitText(label, style = AppType.small, color = appColors.muted, minSize = 10.sp)
                    FitText(value, style = AppType.label.copy(fontWeight = FontWeight.ExtraBold), color = appColors.text, minSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun NameSearch(query: String, onQuery: (String) -> Unit, list: NameList, onList: (NameList) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Search, null, Modifier.size(20.dp), tint = appColors.muted)
            val placeholder = stringResource(R.string.colour_search)
            BasicTextField(query, onQuery, Modifier.weight(1f), singleLine = true, textStyle = AppType.body.copy(color = appColors.text), cursorBrush = SolidColor(appColors.text), decorationBox = { inner ->
                Box { if (query.isEmpty()) FitText(placeholder, style = AppType.body, color = appColors.muted, minSize = 12.sp); inner() }
            })
        }
        ListPicker(stringResource(R.string.colour_list), NameList.entries, list, onList, ToolPalettes.Colours, showTitle = false, label = { stringResource(it.label) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColourTypeSheet(initial: Rgb, onDone: (Rgb) -> Unit, onDismiss: () -> Unit) {
    var format by remember { mutableStateOf(TypeFormat.HEX) }
    var active by remember { mutableIntStateOf(0) }
    var fresh by remember(format) { mutableStateOf(true) }
    var fields by remember(format) { mutableStateOf(when (format) {
        TypeFormat.HEX -> listOf(initial.hex.removePrefix("#"))
        TypeFormat.RGB -> listOf(initial.r.toString(), initial.g.toString(), initial.b.toString())
        TypeFormat.HSL -> initial.hsl().let { listOf((it.h.roundToInt() % 360).toString(), (it.s*100).roundToInt().toString(), (it.l*100).roundToInt().toString()) }
        TypeFormat.CMYK -> initial.cmyk().let { listOf((it.c*100).roundToInt().toString(), (it.m*100).roundToInt().toString(), (it.y*100).roundToInt().toString(), (it.k*100).roundToInt().toString()) }
    }) }
    val parsed = Rgb.parseTyped(format.name, fields)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.background) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeFormat.entries.forEach { f ->
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (format == f) ToolPalettes.Colours.tint(appColors.isDark) else appColors.surface)
                        .pressable(label = f.name) { format = f; active = 0; fresh = true }, contentAlignment = Alignment.Center) {
                        Text(f.name, style = AppType.button, color = appColors.text)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(56.dp).height(64.dp).clip(RoundedCornerShape(12.dp)).background((parsed ?: initial).color()).border(1.dp, appColors.outline, RoundedCornerShape(12.dp)))
                fields.forEachIndexed { i, value ->
                    val label = when (format) { TypeFormat.HEX -> "HEX"; TypeFormat.RGB -> listOf("R","G","B")[i]; TypeFormat.HSL -> listOf("H","S","L")[i]; TypeFormat.CMYK -> listOf("C","M","Y","K")[i] }
                    Column(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).border(if (i == active) 2.dp else 1.dp, if (i == active) ToolPalettes.Colours.accent else appColors.outline, RoundedCornerShape(20.dp))
                        .pressable(label = label) { active = i; fresh = true }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(label, style = AppType.small, color = appColors.muted)
                        FitText(value, style = AppType.title, color = appColors.text, minSize = 12.sp)
                    }
                }
            }
            if (format == TypeFormat.HEX) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    "ABCDEF".forEach { c ->
                        Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(appColors.surface2).pressable(label = c.toString()) { fields = listOf(((if (fresh) "" else fields[0]) + c).take(6)); fresh = false }, contentAlignment = Alignment.Center) { Text(c.toString(), style = AppType.button, color = appColors.text) }
                    }
                }
            }
            val pad = plainPadRows(false).map { row -> row.map { if (format == TypeFormat.HEX && it.code == '.') it.copy(enabled = false) else it } }
            NumberPad(pad, onKey = { key ->
                val old = if (fresh && key != '<') "" else fields[active]
                val next = when (key) { 'C' -> ""; '<' -> old.dropLast(1); '.' -> if ('.' in old) old else "$old."; else -> old + key }
                fields = fields.toMutableList().also { it[active] = next.take(6) }
                fresh = false
            }, keyHeight = 48.dp, accent = ToolPalettes.Colours.accent)
            PillButton(stringResource(if (active < fields.lastIndex) R.string.key_next else R.string.colour_done), {
                if (active < fields.lastIndex) { active++; fresh = true } else parsed?.let(onDone)
            }, Modifier.fillMaxWidth(), ToolPalettes.Colours.accent, ToolPalettes.Colours.onAccent, enabled = active < fields.lastIndex || parsed != null)
        }
    }
}
