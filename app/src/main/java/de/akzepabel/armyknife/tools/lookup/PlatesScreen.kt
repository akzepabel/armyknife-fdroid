package de.akzepabel.armyknife.tools.lookup

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.map.MapColors
import de.akzepabel.armyknife.ui.map.MapDot
import de.akzepabel.armyknife.ui.map.MapShape
import de.akzepabel.armyknife.ui.map.MapState
import de.akzepabel.armyknife.ui.map.WorldMap
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale
import kotlinx.coroutines.flow.drop

private fun countryName(sign: String, locale: Locale) =
    plateIso(sign)?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(locale) } ?: sign

/** "Old code, now Hochsauerlandkreis · Nordrhein-Westfalen · Germany" */
@Composable
private fun plateDetail(p: Plate, withCountry: Boolean, locale: Locale): String = buildList {
    // the same for every country: no longer issued, or (Germany) an old district's code issued again; then where it belongs now
    if (!p.current) add(stringResource(R.string.plates_old))
    p.againSince?.let { add(stringResource(R.string.plates_again, it)) }
    if (p.region.isNotEmpty()) add(p.region.split(" · ").map { regionWord(it) }.joinToString(" · "))
    if (withCountry) add(countryName(p.sign, locale))
}.joinToString(" · ")

/** Special series (authorities, diplomats, federal numbers): codes without a region on the map; France's overseas départements are regions. */
private fun isSpecial(p: Plate) = p.lat == null && !(p.sign == "F" && p.code.all(Char::isDigit))

private val NATURAL_PARTS = Regex("\\d+|\\D+")

/** Text with its numbers compared as numbers: "0 10" < "0 11" < "0 100". */
private val NaturalOrder = Comparator<String> { a, b ->
    val pa = NATURAL_PARTS.findAll(a).map { it.value }.toList()
    val pb = NATURAL_PARTS.findAll(b).map { it.value }.toList()
    for (k in 0 until minOf(pa.size, pb.size)) {
        val x = pa[k]
        val y = pb[k]
        val c = if (x[0].isDigit() && y[0].isDigit()) compareValues(x.toBigInteger(), y.toBigInteger()) else x.compareTo(y)
        if (c != 0) return@Comparator c
    }
    pa.size - pb.size
}

@Composable
internal fun plateMapColors(): MapColors = if (appColors.isDark) {
    MapColors(Color(0xFF162230), Color(0xFF2C2840), Color(0xFF1E2129), Color(0xFF4A4560), LookupPalette.ink(true).copy(alpha = 0.55f), LookupPalette.ink(true))
} else {
    // the other codes faint, so the shown one stands out among hundreds
    MapColors(Color(0xFFD6E6EE), Color.White, Color(0xFFECE8DF), Color(0xFFB8B0CC), LookupPalette.accent.copy(alpha = 0.45f), LookupPalette.accent)
}

/** South, north, west and east edges. */
private data class MapBox(val lat0: Double, val lat1: Double, val lon0: Double, val lon1: Double)

/**
 * What the country's map shows: its areas, else its dots; overseas areas (and their dots) only
 * when one of them is [shown]'s.
 */
private fun mapBox(dots: List<MapDot>, shapes: List<MapShape>, far: Set<String>, shown: Plate?): MapBox? {
    val farShown = shown?.areas.orEmpty().filter { it in far }
    val fit = if (farShown.isNotEmpty()) shapes.filter { it.key in farShown } else shapes.filter { it.key !in far }
    if (fit.isNotEmpty()) return MapBox(fit.minOf { it.south.toDouble() }, fit.maxOf { it.north.toDouble() }, fit.minOf { it.west.toDouble() }, fit.maxOf { it.east.toDouble() })
    if (dots.isEmpty()) return null
    return MapBox(dots.minOf { it.lat }, dots.maxOf { it.lat }, dots.minOf { it.lon }, dots.maxOf { it.lon })
}

/** A map fitted to [box] in a [w] × [h] px view, latitude stretched for its middle so the country keeps its shape. */
private fun fitMap(box: MapBox, w: Float, h: Float, margin: Double): MapState {
    val (lat0, lat1, lon0, lon1) = box
    val mid = (lat0 + lat1) / 2
    val stretch = 1 / kotlin.math.cos(Math.toRadians(mid))
    val scale = minOf(w / ((lon1 - lon0) * margin + 0.5), h / (((lat1 - lat0) * margin + 0.5) * stretch)).toFloat()
    return MapState((lon0 + lon1) / 2, mid, scale, mid)
}

/** The country with just the shown code marked, small, beside the plate; a tap opens the full map. */
@Composable
private fun MiniPlateMap(sign: String, dots: List<MapDot>, shapes: List<MapShape>, far: Set<String>, shown: Plate?, modifier: Modifier, onOpen: () -> Unit) {
    val marked = shown?.code
    // its size from layout, not from constraints: it sits in a row sized to the text beside it
    // (an intrinsic measurement, which BoxWithConstraints can't take part in)
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.clip(RoundedCornerShape(20.dp)).onSizeChanged { size = it }.pressable(label = stringResource(R.string.plates_open_map), onClick = onOpen)) {
        if (size != IntSize.Zero) {
            val box = mapBox(dots, shapes, far, shown) ?: return@Box
            val state = remember(sign, size, box) { fitMap(box, size.width.toFloat(), size.height.toFloat(), 1.1) }
            // only the shown code's area: hundreds of outlines would be a grey blur this small
            val own = remember(shapes, shown) { shapes.filter { it.key in shown?.areas.orEmpty() } }
            WorldMap(
                state, plateMapColors(), Modifier.fillMaxSize(),
                highlight = plateIso(sign)?.let { setOf(it) },
                // the area itself, solid: a dot would cover a département this small
                dots = if (own.isEmpty()) dots.filter { it.key == marked } else emptyList(), marked = marked,
                shapes = own, markedShapes = own.map { it.key }.toSet(), markedFill = 1f,
                interactive = false,
            )
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(26.dp).clip(CircleShape).background(Color(0x8C111214)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Expand, null, Modifier.size(14.dp), tint = Color.White)
        }
    }
}

/**
 * Every code of the country on a full-screen map, German districts and French départements as
 * areas; tap a dot or an area to show it in the card below, then back to the list at it. Pinch or
 * double-tap to look closer.
 */
@Composable
private fun PlateMapScreen(
    sign: String,
    codes: List<Plate>,
    dots: List<MapDot>,
    shapes: List<MapShape>,
    far: Set<String>,
    shown: Plate?,
    onPick: (String) -> Unit,
    onList: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val title = stringResource(R.string.plates_map_title, countryName(sign, locale))
    ToolScaffold(title, onList, header = { HeaderTitle(title) }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(28.dp))) {
            val density = LocalDensity.current
            val w = with(density) { maxWidth.toPx() }
            val h = with(density) { maxHeight.toPx() }
            // fitted once, unless the picked code is overseas: then to it. Not again when the card
            // below changes the map's height: a tap would undo the zoom
            val box = mapBox(dots, shapes, far, shown.takeIf { p -> p?.areas.orEmpty().any { it in far } }) ?: return@BoxWithConstraints
            val state = remember(sign, box) { fitMap(box, w, h, 1.15) }
            WorldMap(
                state, plateMapColors(), Modifier.fillMaxSize(),
                highlight = plateIso(sign)?.let { setOf(it) },
                dots = dots, marked = shown?.code, label = shown?.code,
                shapes = shapes, markedShapes = shown?.areas.orEmpty().toSet(),
                onDot = onPick,
                onTap = if (shapes.isEmpty()) null else { lat, lon -> codeAt(codes, shapes, lat, lon)?.let(onPick) },
            )
            Text(
                stringResource(R.string.plates_map_hint),
                style = AppType.small,
                color = Color.White,
                modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x8C111214)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
            Text(
                stringResource(R.string.plates_map_credit) + (OUTLINES[sign]?.let { ", $it" } ?: ""),
                style = AppType.small.copy(fontSize = 10.sp),
                color = if (dark) Color(0x80FFFFFF) else Color(0x73000000),
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        if (shown != null) {
            // the plate above the name, so long names ("Nordrhein-Westfalen") get the full width
            Column(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlateView(sign, shown.code, 40.dp, topText = plateTopText(shown))
                Column {
                    Text(shown.placeIn(locale), style = placeStyle(AppType.button.copy(fontSize = 16.sp), sign), color = appColors.text)
                    val detail = plateDetail(shown, false, locale)
                    if (detail.isNotEmpty()) Text(detail, style = AppType.small, color = LookupPalette.ink(dark))
                    capitalLine(shown)?.let { Text(it, style = AppType.small, color = LookupPalette.ink(dark)) }
                }
                AreaFactsLines(shown)
            }
        }
        PillButton(stringResource(R.string.plates_show_in_list), onClick = onList, container = LookupPalette.accent, content = Color.White, modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
    }
}

/** Long place names ("Welternährungsprogramm") break at syllables, by German rules for German-speaking countries. */
private fun placeStyle(style: TextStyle, sign: String) = style.copy(
    hyphens = Hyphens.Auto,
    lineBreak = LineBreak.Paragraph,
    localeList = if (sign in setOf("D", "A", "CH")) LocaleList("de") else style.localeList,
)

/**
 * The code for a tapped spot: of the codes whose area it lies in, the one whose place is nearest,
 * current ones first (a district has its own code and the old ones of the towns in it).
 */
private fun codeAt(codes: List<Plate>, shapes: List<MapShape>, lat: Double, lon: Double): String? {
    val key = shapes.firstOrNull { it.contains(lat, lon) }?.key ?: return null
    val stretch = kotlin.math.cos(Math.toRadians(lat))
    return codes.filter { key in it.areas && it.lat != null }
        .minWithOrNull(compareBy<Plate>({ !it.current }, { (it.lat!! - lat).let { d -> d * d } + ((it.lon!! - lon) * stretch).let { d -> d * d } }))?.code
}

/** What a German or French special series means, which its plate alone doesn't say: no seals, the diplomats' numbers, temporary plates. */
@StringRes
private fun specialNote(sign: String, code: String): Int? = when (sign) {
    "D" -> when {
        code.startsWith("0 ") -> R.string.plate_how_d_diplomat
        code.firstOrNull()?.isDigit() == true || code.startsWith("Y") || code == "X" -> R.string.plate_how_d_plain
        else -> null
    }
    "F" -> when {
        code.endsWith(" CD") || code in setOf("CMD", "CD", "C", "K", "E", "S", "U") -> R.string.plate_how_f_diplomat
        code == "W" || code == "WW" -> R.string.plate_how_f_temp
        code.firstOrNull()?.isDigit() == false -> R.string.plate_how_f_own
        else -> null
    }
    else -> null
}

/** Whose outlines a country's areas are, credited on its map. */
private val OUTLINES = mapOf("D" to "BKG", "F" to "IGN", "A" to "Statistik Austria", "CH" to "swisstopo", "I" to "ISTAT", "PL" to "GUGiK")

/** "District town: Güstrow", "Prefecture: Mont-de-Marsan", "Capital: Chur" */
@Composable
private fun capitalLine(p: Plate): String? = p.capital.takeIf { it.isNotEmpty() }?.let {
    val label = when (p.sign) {
        "F" -> R.string.plates_capital_f
        "A" -> R.string.plates_capital_a
        "CH" -> R.string.plates_capital_ch
        "I", "TR" -> R.string.plates_capital_p
        "UA", "RUS" -> R.string.plates_capital_r
        else -> R.string.plates_capital_d
    }
    stringResource(label, it)
}

/**
 * The area's few facts, a line each (a code can stand for several districts): its name where the
 * code's place isn't it, inhabitants and size; a tap opens its Wikipedia article.
 */
@Composable
private fun AreaFactsLines(p: Plate) {
    if (p.areas.isEmpty()) return
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    // only areas with something to tell: numbers or an article
    val facts = remember(p) { AreaFacts.all(context).let { all -> p.areas.mapNotNull { all[it] } }.filter { it.people > 0 || it.km2 > 0 || it.wikiDe.isNotEmpty() || it.wikiEn.isNotEmpty() } }
    val uri = LocalUriHandler.current
    val dark = appColors.isDark
    val numbers = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
    Column {
        for (f in facts) {
            val line = listOfNotNull(
                f.name.takeIf { facts.size > 1 || it != p.place },
                f.people.takeIf { it > 0 }?.let { stringResource(R.string.plates_people, numbers.format(it)) },
                f.km2.takeIf { it > 0 }?.let { stringResource(R.string.plates_km2, numbers.format(it)) },
            ).joinToString(" · ")
            val link = f.wikipedia(german)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .then(if (link == null) Modifier else Modifier.pressable(label = f.name) { runCatching { uri.openUri(link) } })
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(line, style = AppType.small, color = appColors.text, modifier = Modifier.weight(1f))
                if (link != null) Text("Wikipedia ↗", style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
            }
        }
    }
}

/** The few words among German regions that aren't names: "bundesweit", "Diplomatisches Korps"… */
@Composable
private fun regionWord(s: String) = when (s) {
    "bundesweit" -> stringResource(R.string.plates_region_federal)
    "landesweit" -> stringResource(R.string.plates_region_national)
    "Überseegebiet" -> stringResource(R.string.plates_region_overseas)
    "in Deutschland" -> stringResource(R.string.plates_region_in_germany)
    "Diplomatisches Korps" -> stringResource(R.string.plates_region_diplomats)
    "Internationale Organisation" -> stringResource(R.string.plates_region_organisation)
    else -> s
}

/** Ireland's plates carry the county in Irish above the number: "Dublin (Baile Átha Cliath)" → the part in brackets. */
private fun plateTopText(p: Plate) = if (p.sign == "IRL") p.place.substringAfter('(', "").substringBefore(')') else ""

/**
 * A list state that goes back to the top whenever [query] changes: a keyed list otherwise keeps its
 * old first item in view, so the best match ends up above the screen. [initial] is the first item shown.
 */
@Composable
internal fun rememberListTopOnChange(query: String, initial: Int = 0): LazyListState {
    val state = rememberLazyListState(initial)
    val current by rememberUpdatedState(query)
    LaunchedEffect(state) { snapshotFlow { current }.drop(1).collect { state.scrollToItem(0) } }
    return state
}

/** Countries whose regional codes are no longer issued at all. */
private val OldOnly = setOf("SK")

/** Number plates: the countries as a list, each in its own plate look; searching covers them all. */
@Composable
fun PlatesScreen(onBack: () -> Unit, initial: String, onCountry: (String) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val home = rememberHomeSign()
    val index = remember { PlateIndex.get(context) }
    var query by rememberSaveable { mutableStateOf(initial) }
    val hits = remember(query, home) { if (query.isBlank()) emptyList() else index.search(query, null, home) }
    val countries = remember(home, locale) {
        PlateCountries.map { it.first }.sortedWith(compareBy({ if (it == home) 0 else 1 }, { fold(countryName(it, locale)) }))
    }
    val counts = remember { index.all.groupingBy { it.sign }.eachCount() }
    val dark = appColors.isDark

    val title = stringResource(R.string.lookup_plates)
    ToolScaffold(title, onBack, header = { LookupSearchField(query, { query = it }, stringResource(R.string.plates_hint), caps = KeyboardCapitalization.Characters) }) {
        LazyColumn(Modifier.weight(1f), rememberListTopOnChange(query), contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (query.isBlank()) {
                item { Overline(stringResource(R.string.plates_countries), Modifier.padding(bottom = 2.dp)) }
                items(countries, key = { it }) { sign ->
                    val n = counts[sign] ?: 0
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                            .pressable(label = countryName(sign, locale)) { onCountry(sign) }
                            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(Modifier.width(104.dp)) { PlateView(sign, null, 32.dp, compact = true) }
                        Column(Modifier.weight(1f)) {
                            Text(countryName(sign, locale), style = AppType.button.copy(fontSize = 16.sp), color = appColors.text)
                            Text(
                                pluralStringResource(if (sign in OldOnly) R.plurals.plates_count_old else R.plurals.plates_count, n, n),
                                style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted,
                            )
                        }
                        Icon(AppIcons.Chevron, null, Modifier.size(18.dp), tint = appColors.muted)
                    }
                }
            } else {
                items(hits.take(200), key = { it.sign + it.code + it.place }) { p ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                            .pressable(label = p.code + ", " + p.placeIn(locale)) { onCountry(p.sign + ":" + p.code) }
                            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(Modifier.width(104.dp)) { PlateView(p.sign, p.code, 32.dp, compact = true) }
                        Column(Modifier.weight(1f)) {
                            Text(p.placeIn(locale), style = placeStyle(AppType.button, p.sign), color = appColors.text)
                            Text(plateDetail(p, true, locale), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                        }
                    }
                }
                if (hits.isEmpty()) item {
                    Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
                }
            }
            item {
                Text(stringResource(R.string.plates_sources), style = AppType.small.copy(fontSize = 11.sp, lineHeight = 15.sp), color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp))
            }
        }
    }
}

/** One country: its plate, how to read it, and its codes. [target] is "D" or "D:HSK" to show one code. */
@Composable
fun PlateCountryScreen(onBack: () -> Unit, target: String) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    val sign = target.substringBefore(':')
    val index = remember { PlateIndex.get(context) }
    // the regions A to Z (numbers as numbers), then the special series: authorities, diplomats, federal numbers
    val codes = remember(sign) { index.all.filter { it.sign == sign }.sortedWith(compareBy<Plate> { isSpecial(it) }.thenBy(NaturalOrder) { plateFold(it.code) }) }
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(target.substringAfter(':', "").ifEmpty { null }) }
    val hits = remember(query, sign) { if (query.isBlank()) codes else index.search(query, sign) }
    val shown = codes.firstOrNull { it.code == picked } ?: codes.firstOrNull { it.code == plateStyle(sign).sample }
    // opened for one code: the list starts at it
    val list = rememberListTopOnChange(query, remember { codes.indexOfFirst { it.code == picked }.coerceAtLeast(0) })
    val dark = appColors.isDark
    // where the codes are: every one with a place as a dot
    val dots = remember(sign) { codes.filter { it.lat != null && it.lon != null }.map { MapDot(it.code, it.lat!!, it.lon!!) } }
    // German districts and French départements as areas
    val areas = remember { PlateAreas.get(context) }
    val shapes = remember(sign) { codes.flatMap { it.areas }.distinct().mapNotNull { areas.all[it] } }
    var fullMap by rememberSaveable { mutableStateOf(false) }
    // the card folds as the list scrolls up; a code picked shows in it, the list stays where it is
    val card = rememberCollapsingCard(list, picked)
    // back from the full map: the list at the code picked there
    LaunchedEffect(fullMap) {
        if (!fullMap) hits.indexOfFirst { it.code == picked }.takeIf { it >= 0 }?.let { list.scrollToItem(it) }
    }
    if (fullMap) {
        BackHandler { fullMap = false }
        PlateMapScreen(sign, codes, dots, shapes, areas.far, shown, onPick = { picked = it }, onList = { fullMap = false })
        return
    }

    val title = countryName(sign, locale)
    // the glyph in the plate card and holding the card share "D · HH: Hamburg, Hamburg"
    val plateText = { shown?.let { p -> "${p.sign} · ${p.code}: " + listOf(p.place, p.region).filter { it.isNotEmpty() }.distinct().joinToString(", ") } }
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card) {
            Box {
                Column(
                    Modifier.holdToCopy { plateText() }.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlateView(sign, shown?.code, 40.dp, topText = shown?.let(::plateTopText).orEmpty())
                        if (shown != null) {
                            Column {
                                Text(shown.placeIn(locale), style = placeStyle(AppType.title.copy(fontSize = 18.sp, lineHeight = 22.sp), sign), color = appColors.text, modifier = Modifier.cardHead(card))
                                val detail = plateDetail(shown, false, locale)
                                if (detail.isNotEmpty()) Text(detail, style = AppType.small, color = LookupPalette.ink(dark))
                                capitalLine(shown)?.let { Text(it, style = AppType.small, color = LookupPalette.ink(dark)) }
                            }
                            if (german && shown.note.isNotEmpty()) Text(shown.note, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                            specialNote(sign, shown.code)?.let { Text(stringResource(it), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = LookupPalette.ink(dark)) }
                        }
                    }
                    if (dots.size > 1) MiniPlateMap(sign, dots, shapes, areas.far, shown, Modifier.width(112.dp).fillMaxHeight().heightIn(min = 112.dp)) { fullMap = true }
                }
                // below the map, so it gets the card's full width
                if (shown != null) AreaFactsLines(shown)
                }
                ShareGlyph(enabled = shown != null, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)) { plateText() }
            }
        }
        if (codes.size > 8) LookupSearchField(query, { query = it }, stringResource(R.string.plates_search_in, codes.size), Modifier.padding(top = 12.dp), caps = KeyboardCapitalization.Characters)
        val firstSpecial = if (query.isBlank()) hits.indexOfFirst(::isSpecial) else -1
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(hits, key = { _, it -> it.code + it.place }) { i, p ->
                val on = p == shown
                // the heading sits in the first special row's item, so list positions stay those of the codes
                if (i == firstSpecial && i > 0) Overline(stringResource(R.string.plates_special), Modifier.padding(top = 12.dp, bottom = 8.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(if (on) LookupPalette.tint(dark) else appColors.surface)
                        .pressable(label = p.code + ", " + p.placeIn(locale)) { picked = p.code }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FitText(p.code, style = AppType.title, color = LookupPalette.ink(dark), modifier = Modifier.width(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.placeIn(locale), style = placeStyle(AppType.button, p.sign), color = appColors.text)
                        val detail = plateDetail(p, false, locale)
                        if (detail.isNotEmpty()) Text(detail, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                    }
                }
            }
            if (hits.isEmpty()) item {
                Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            }
        }
        }
    }
}

/**
 * A country's sockets: their faces and letters, voltage and frequency (a tap shows every socket
 * type); then, plug by plug from home, which of its sockets it goes into, and, where the voltage
 * differs, a warning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PowerBlock(there: Power, home: Power?, homeName: String, isHome: Boolean) {
    val dark = appColors.isDark
    var all by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.countries_power), style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).pressable(label = stringResource(R.string.power_all_title)) { all = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            there.sockets.forEach { type ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SocketIcon(type, 40.dp, appColors.surface, appColors.text)
                    Text("$type", style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
                }
            }
            Column(Modifier.padding(start = 8.dp)) {
                Text(
                    listOf(there.volts.joinToString(" / ") { "$it V" }, there.hertz.joinToString(" / ") { "$it Hz" }).filter { it.isNotBlank() }.joinToString(" · "),
                    style = AppType.numeric.copy(fontSize = 18.sp), color = appColors.text,
                )
                Text(stringResource(R.string.power_all) + " ›", style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
            }
        }
        if (home != null && !isHome) {
            // plug by plug: where a country has several kinds of socket, a plug may fit only some
            val lines = home.plugs.map { plug ->
                val fits = Power.socketsFor(plug, there)
                when {
                    fits.size == there.sockets.size -> stringResource(R.string.power_fit_all, "$plug")
                    fits.isNotEmpty() -> stringResource(R.string.power_fit_some, "$plug", fits.joinToString(", "), (there.sockets - fits.toSet()).joinToString(", "))
                    else -> stringResource(R.string.power_fit_none, "$plug")
                }
            }
            Text(
                stringResource(R.string.power_plugs_from, homeName) + "\n" + lines.joinToString("\n"),
                style = AppType.label.copy(lineHeight = 20.sp), color = LookupPalette.ink(dark),
            )
            if (home.low != there.low && there.volts.isNotEmpty()) {
                Text(stringResource(R.string.power_voltage, homeName), style = AppType.label.copy(lineHeight = 20.sp), color = LookupPalette.ink(dark))
            }
        }
    }
    if (all) AllSockets(there) { all = false }
}

/** Every socket type, A to O: its face, what it is and where, which plugs it takes; the country's own marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllSockets(there: Power, onDismiss: () -> Unit) {
    val dark = appColors.isDark
    val about = stringArrayResource(R.array.socket_types)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Text(stringResource(R.string.power_all_title), style = AppType.screenTitle, color = appColors.text, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Power.TYPES) { type ->
                val here = type in there.sockets
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (here) LookupPalette.tint(dark) else appColors.background)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SocketIcon(type, 48.dp, appColors.surface, appColors.text)
                        Text("$type", style = AppType.button, color = LookupPalette.ink(dark))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(about[type - 'A'], style = AppType.button.copy(lineHeight = 20.sp), color = appColors.text)
                        val fit = if (type == Power.EUROPLUG) stringResource(R.string.power_plug_only, Power.fitsInto(type).joinToString(", "))
                        else stringResource(R.string.power_takes, Power.takes(type).joinToString(", "))
                        Text(fit, style = AppType.small, color = LookupPalette.ink(dark))
                    }
                }
            }
        }
    }
}

/** Between several codes of one kind ("ENG · NIR · SCO · WAL"): lines break only after a dot. */
private const val Several = "\u00A0· "

/** Every code a country goes by: ISO, internet, vehicle, Olympics, FIFA and phone; any of them finds it. */
@Composable
fun CountryCodesScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val index = remember { CountryCodeIndex.get(context) }
    val calling = remember { CallingCodeIndex.get(context) }
    var query by rememberSaveable { mutableStateOf(initial) }
    val almanac = remember { Almanac.get(context) }
    // "+41", "0041", "41": by calling code, exact first; anything else by name or any other code
    fun search(query: String): List<CountryCodes> {
        val q = query.trim()
        val digits = q.removePrefix("+").let { if (q.startsWith("00")) q.drop(2) else it }.replace(" ", "")
        return if (digits.isNotEmpty() && digits.all(Char::isDigit)) {
            calling.search(q, locale).mapNotNull { c -> index.all.firstOrNull { it.iso == c.iso } }.distinct()
        } else {
            // a capital ("Tokio") finds its country first
            val byCapital = almanac.byCapital(q, ::fold).mapNotNull { f -> index.all.firstOrNull { it.iso == f.iso } }
            (byCapital + index.search(query, locale)).distinct()
        }
    }
    val hits = remember(query, locale) { search(query) }
    // the country's own page; a search from the look up's start or home opens on its best hit
    var shown by rememberSaveable { mutableStateOf(if (initial.isNotBlank()) search(initial).firstOrNull()?.iso else null) }
    // kept while a country's page is open, so back finds the list where it was
    val list = rememberListTopOnChange(query)
    val dark = appColors.isDark
    fun callingOf(c: CountryCodes) = calling.all.firstOrNull { it.iso == c.iso }
    fun phone(c: CountryCodes) = callingOf(c)?.let { "+" + it.code }.orEmpty()

    val country = shown?.let { iso -> index.all.firstOrNull { it.iso == iso } }
    if (country != null) {
        CountryPage(country, almanac, query, phone(country), onBack = { shown = null })
        return
    }
    val title = stringResource(R.string.lookup_countries)
    ToolScaffold(
        title, onBack,
        header = { LookupSearchField(query, { query = it }, stringResource(R.string.countries_hint), caps = KeyboardCapitalization.Characters) },
    ) {
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hits, key = { it.iso }) { c ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                        .pressable(label = c.name(locale)) { shown = c.iso }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // every flag fits the same box, so the names line up
                    CountryFlag(c.iso, 36.dp, 24.dp)
                    Column(Modifier.weight(1f)) {
                        Text(c.name(locale).replace("-", "-\u200B"), style = AppType.button, color = appColors.text)
                        Text(
                            (listOfNotNull(almanac[c.iso]?.capital(locale)) + listOf(c.iso, c.domain) + phone(c)).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = AppType.small, color = LookupPalette.ink(dark),
                        )
                    }
                }
            }
            if (hits.isEmpty()) item {
                Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            }
            item { CountrySources() }
        }
    }
}

@Composable
private fun CountrySources() {
    Text(stringResource(R.string.countries_sources), style = AppType.small.copy(fontSize = 11.sp, lineHeight = 15.sp), color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp))
}

/**
 * One country on its own page: where it is and a few facts, what to dial, its codes (the one
 * [query] asked for stands out) and its sockets. Back returns to the list as it was.
 */
@Composable
private fun CountryPage(c: CountryCodes, almanac: Almanac, query: String, phone: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val res = LocalResources.current
    val dark = appColors.isDark
    val homeIso = locale.country.ifEmpty { "DE" }
    val power = remember { Power.all(context) }
    val all = remember { CallingCodeIndex.get(context).all }
    val home = all.firstOrNull { it.iso == homeIso } ?: all.first { it.iso == "DE" }
    val name = c.name(locale)
    val million = stringResource(R.string.almanac_million)
    var fullMap by rememberSaveable { mutableStateOf(false) }
    if (fullMap) {
        BackHandler { fullMap = false }
        CountryMapScreen(c.iso, almanac[c.iso], name) { fullMap = false }
        return
    }
    BackHandler(onBack = onBack)
    // the glyph in the header and holding the card share its facts and codes
    val countryText = {
        (listOf(name) + almanacText(almanac[c.iso], locale, res::getString, million) + listOf(
            R.string.countries_iso to c.iso, R.string.countries_iso3 to c.iso3, R.string.countries_domain to c.domain,
            R.string.countries_vehicle to c.vehicle.joinToString(" "), R.string.countries_ioc to c.ioc.joinToString(" "),
            R.string.countries_fifa to c.fifa.joinToString(" "), R.string.countries_phone to phone,
        ).filter { it.second.isNotEmpty() }.map { (label, v) -> res.getString(label) + ": " + v }).joinToString("\n")
    }
    ToolScaffold(
        name, onBack,
        header = { HeaderTitle(name) },
        actions = { ShareGlyph(enabled = true, tint = LookupPalette.ink(dark), size = 48.dp) { countryText() } },
    ) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp)) {
            item {
                val asked = query.trim().removePrefix(".").uppercase()
                Column(
                    Modifier.holdToCopy { countryText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // where it is and a few facts, then the codes
                    CountryLocator(c.iso, almanac[c.iso], name) { fullMap = true }
                    AlmanacFacts(c.iso, almanac[c.iso], almanac, locale)
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(LookupPalette.ink(dark).copy(alpha = 0.25f)))
                    val cells = listOf(
                        R.string.countries_iso to c.iso, R.string.countries_iso3 to c.iso3, R.string.countries_domain to c.domain,
                        R.string.countries_vehicle to c.vehicle.joinToString(Several), R.string.countries_ioc to c.ioc.joinToString(Several),
                        R.string.countries_fifa to c.fifa.joinToString(Several), R.string.countries_phone to phone,
                    ).filter { it.second.isNotEmpty() }
                    cells.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, value) ->
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(label), style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
                                    val hit = value.removePrefix(".").uppercase().split(Several).contains(asked)
                                    // the code asked for stands out: the tool colour, lighter in dark mode
                                    val mark = if (dark) LookupPalette.ink(dark) else LookupPalette.accent
                                    Text(value, style = AppType.numeric.copy(fontSize = 21.sp), color = if (hit) mark else appColors.text)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    power[c.iso]?.let { PowerBlock(it, power[homeIso], home.name(locale), c.iso == homeIso) }
                }
            }
            item { CountrySources() }
        }
    }
}
