package de.akzepabel.armyknife.tools.lookup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.freshestKnownLocation
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.map.MapShape
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * German PLZ, streets and Vorwahlen in one field, offline: a PLZ or a Vorwahl gets a card, a street
 * its towns (nearest first when the phone knows where it is), a street with a place or PLZ the
 * one. Empty, it shows where the phone is. Each card has a small map; tapped, the map fills the
 * screen, with OpenStreetMap behind it on request (online).
 */
@Composable
fun PostcodesScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val palette = LookupSection.POSTCODES.palette
    val dark = appColors.isDark
    val title = stringResource(R.string.lookup_postcodes)
    val places by produceState<PlzPlaces?>(null) { value = withContext(Dispatchers.IO) { PlzPlaces.get(context) } }
    val streets by produceState<PlzStreets?>(null, places) {
        if (places != null) value = withContext(Dispatchers.IO) { PlzStreets.get(context) }
    }
    val outlines = rememberPlzOutlines()
    var query by rememberSaveable { mutableStateOf(initial) }
    var pickedKey by rememberSaveable { mutableStateOf("") }
    var showMap by rememberSaveable { mutableStateOf(false) }

    // where the phone is: a fresh cached fix at once, GPS while the screen is open
    val access = rememberLocationAccess()
    val fix = if (access.allowed) rememberGpsFix(access) ?: remember { freshestKnownLocation(context) } else null
    val near = fix?.let { (it.latitude * 100).toInt() / 100.0 to (it.longitude * 100).toInt() / 100.0 }
    val herePlz = remember(fix?.latitude, fix?.longitude, outlines, places) {
        val p = places ?: return@remember null
        val o = outlines ?: return@remember null
        fix?.let { f -> o.first.plz.entries.firstOrNull { it.value.contains(f.latitude, f.longitude) }?.key?.let(p::plzIndex)?.takeIf { it >= 0 } }
    }

    val result by produceState<PlzResult?>(null, query, places, streets, near) {
        val p = places ?: return@produceState
        delay(120)
        value = withContext(Dispatchers.Default) { searchPlz(query, p, streets, near) }
    }
    val rows = result?.rows.orEmpty()
    val picked = rows.firstOrNull { hitKey(it) == pickedKey }
    val hit: PlzHit? = picked ?: result?.card ?: if (query.isBlank()) herePlz?.let { PlzHit.Code(it) } else null
    val isHere = picked == null && result?.card == null && query.isBlank() && hit != null

    val list = rememberLazyListState()
    val card = rememberCollapsingCard(list, pickedKey + query)
    val p = places

    if (showMap && p != null && hit != null) {
        BackHandler { showMap = false }
        PlzMapScreen(p, outlines, hit, fix?.let { it.latitude to it.longitude }, onPick = { code ->
            query = code
            pickedKey = ""
        }, onList = { showMap = false })
        return
    }

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            if (p != null && hit != null) CollapsingCardBox(card, reportEntry = hitKey(hit)) {
                Box(Modifier.padding(top = 16.dp)) {
                    PlzCard(p, hit, isHere, outlines, Modifier.cardHead(card)) { showMap = true }
                }
            }
            LookupSearchField(
                query,
                { query = it; pickedKey = ""; card.reveal() },
                stringResource(R.string.plz_hint),
                Modifier.padding(top = if (hit != null) 12.dp else 16.dp),
                cursor = palette.accent,
            )
            if (query.isBlank() && hit == null && !(access.allowed && fix != null)) {
                PillButton(
                    stringResource(R.string.plz_here), { if (!access.allowed) access.request() else if (!access.gpsOn) access.openLocationSettings() },
                    Modifier.padding(top = 12.dp).fillMaxWidth(), container = palette.tint(dark), content = palette.ink(dark), icon = AppIcons.MyLocation,
                )
            }
            val r = result
            val count = NumberFormat.getIntegerInstance().format(r?.total ?: 0)
            val head = when {
                p == null || r == null || rows.isEmpty() -> null
                r.inPlz >= 0 -> pluralStringResource(R.plurals.plz_rows_in_plz, r.total, count, p.plz(r.inPlz))
                r.streetName != null -> pluralStringResource(R.plurals.plz_rows_street, r.total, r.streetName, count)
                else -> null
            }
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p != null && hit != null && picked == null || p != null && picked != null) item(key = "facts") { PlzFacts(p!!, hit!!) }
                if (p != null && r != null && rows.isNotEmpty()) {
                    if (head != null) item(key = "head") {
                        Text(head.uppercase(), style = AppType.small.copy(fontSize = 12.sp, letterSpacing = 1.sp), color = appColors.muted, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                    }
                    itemsIndexed(rows, key = { i, it -> hitKey(it) + "#" + i }) { _, h ->
                        val on = picked != null && hitKey(h) == pickedKey
                        PlzRow(p, h, on, r.streetName != null, near) { pickedKey = hitKey(h) }
                    }
                }
                if (r != null && query.isNotBlank() && rows.isEmpty() && r.card == null) item(key = "none") {
                    Text(stringResource(R.string.plz_none), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                item(key = "source") {
                    Text(stringResource(R.string.plz_source, p?.date?.let { d -> runCatching { java.time.LocalDate.parse(d).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)) }.getOrDefault(d) }.orEmpty()), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}

private fun hitKey(h: PlzHit): String = when (h) {
    is PlzHit.Code -> "p${h.plz}"
    is PlzHit.Vorwahl -> "o${h.onb}"
    is PlzHit.Place -> "g${h.gem}"
    is PlzHit.Street -> "s${h.street.gem}:${h.street.name}"
}

private fun vorwahlLine(p: PlzPlaces, onb: IntArray) = onb.joinToString(", ") { p.vorwahl(it) + " " + p.onbName[it] }

@Composable
private fun kreisText(p: PlzPlaces, gem: Int) = if (p.kreisfrei(gem)) stringResource(R.string.plz_kreisfrei) else p.kreis(gem)

/** The big line of a card and its name beside it: "85435" "Erding". */
private fun cardTitle(p: PlzPlaces, h: PlzHit): Pair<String, String> = when (h) {
    is PlzHit.Code -> p.plz(h.plz) to p.plzPlace(h.plz)
    is PlzHit.Vorwahl -> p.vorwahl(h.onb) to p.onbName[h.onb]
    is PlzHit.Place -> p.gemName[h.gem] to ""
    is PlzHit.Street -> h.street.plz.joinToString(" · ") { p.plz(it) } to p.gemName[h.street.gem]
}

/** The areas a card's map shows: the PLZ areas, the Gemeinde, and street middles. */
private class MapFocus(val plz: List<MapShape>, val gem: MapShape?, val dots: List<Pair<Double, Double>>)

private fun focusOf(p: PlzPlaces, shapes: PlzShapes, h: PlzHit): MapFocus = when (h) {
    is PlzHit.Code -> MapFocus(listOfNotNull(shapes.plz[p.plz(h.plz)]), null, emptyList())
    is PlzHit.Vorwahl -> MapFocus(p.onbPlz[h.onb].asList().mapNotNull { shapes.plz[p.plz(it)] }, null, emptyList())
    is PlzHit.Place -> MapFocus(p.gemPlz[h.gem].asList().mapNotNull { shapes.plz[p.plz(it)] }, shapes.gem[p.gemAgs[h.gem]], emptyList())
    is PlzHit.Street -> MapFocus(h.street.plz.asList().mapNotNull { shapes.plz[p.plz(it)] }, shapes.gem[p.gemAgs[h.street.gem]], listOf(h.street.lat to h.street.lon))
}

/** South, west, north, east of what a map should show first. */
private fun focusBox(f: MapFocus): DoubleArray? {
    val all = f.plz + listOfNotNull(f.gem)
    if (all.isEmpty() && f.dots.isEmpty()) return null
    val s = (all.map { it.south.toDouble() } + f.dots.map { it.first }).min()
    val n = (all.map { it.north.toDouble() } + f.dots.map { it.first }).max()
    val w = (all.map { it.west.toDouble() } + f.dots.map { it.second }).min()
    val e = (all.map { it.east.toDouble() } + f.dots.map { it.second }).max()
    // a street: around it, not the whole PLZ
    return if (f.dots.size == 1 && (n - s) > 0.04) {
        val (la, lo) = f.dots[0]
        doubleArrayOf(la - 0.012, lo - 0.018, la + 0.012, lo + 0.018)
    } else doubleArrayOf(s, w, n, e)
}

@Composable
internal fun plzMapColors(): PlzMapColors {
    val dark = appColors.isDark
    val accent = if (dark) LookupSection.POSTCODES.palette.ink(true) else LookupSection.POSTCODES.palette.accent
    return if (dark) PlzMapColors(Color(0xFF1E2129), Color(0x47F1EFEA), Color(0x73F1EFEA), accent, Color(0x99F1EFEA), accent)
    else PlzMapColors(Color(0xFFF6F4EF), Color(0x3817181A), Color(0x7317181A), accent, Color(0x8C17181A), accent)
}

@Composable
private fun PlzCard(p: PlzPlaces, h: PlzHit, here: Boolean, outlines: Triple<PlzShapes, OutlineCells, OutlineCells>?, headModifier: Modifier, onMap: () -> Unit) {
    val palette = LookupSection.POSTCODES.palette
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val kind = stringResource(
        when {
            here -> R.string.plz_kind_here
            h is PlzHit.Code -> R.string.plz_kind_code
            h is PlzHit.Vorwahl -> R.string.plz_kind_vorwahl
            h is PlzHit.Place -> R.string.plz_kind_place
            else -> R.string.plz_kind_street
        },
    )
    val (big, name) = cardTitle(p, h)
    val sub = (h as? PlzHit.Street)?.street?.name
    val share = listOfNotNull(sub, "$big $name".trim()).joinToString(", ")
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(headModifier.padding(end = 28.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(kind.uppercase(), style = AppType.small.copy(fontSize = 12.sp, letterSpacing = 1.sp), color = ink)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(big, style = AppType.title.copy(fontSize = 28.sp, lineHeight = 36.sp, fontFeatureSettings = "tnum"), color = appColors.text, modifier = Modifier.weight(1f, fill = false))
                    if (name.isNotEmpty()) Text(name, style = AppType.title.copy(fontSize = 18.sp, lineHeight = 26.sp), color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (sub != null) Text(sub, style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = ink)
            }
            if (outlines != null) {
                val focus = remember(h, outlines) { focusOf(p, outlines.first, h) }
                val box = remember(focus) { focusBox(focus) }
                if (box != null) BoxWithConstraints(
                    Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).pressable(label = stringResource(R.string.plates_open_map), onClick = onMap),
                ) {
                    val density = LocalDensity.current
                    val w = with(density) { maxWidth.toPx() }
                    val hpx = with(density) { maxHeight.toPx() }
                    val state = remember(box, w) { PlzMapState.fit(box[0], box[1], box[2], box[3], w, hpx, with(density) { 12.dp.toPx() }) }
                    PlzMap(
                        state, plzMapColors(), Modifier.fillMaxSize(), outlines.second, outlines.third,
                        markedPlz = focus.plz, markedGem = focus.gem, dots = focus.dots, interactive = false,
                    )
                    Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(26.dp).clip(CircleShape).background(Color(0x8C111214)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Expand, null, Modifier.size(14.dp), tint = Color.White)
                    }
                }
            }
        }
        ShareGlyph(enabled = true, tint = ink, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { share }
    }
}

@Composable
private fun PlzFacts(p: PlzPlaces, h: PlzHit) {
    val gemeinde = stringResource(R.string.plz_fact_gemeinde)
    val gemeinden = stringResource(R.string.plz_fact_gemeinden)
    val kreis = stringResource(R.string.plz_fact_kreis)
    val land = stringResource(R.string.plz_fact_land)
    val vorwahl = stringResource(R.string.plz_fact_vorwahl)
    val plz = stringResource(R.string.plz_fact_plz)
    val facts: List<Pair<String, String>> = when (h) {
        is PlzHit.Code -> {
            val g = p.plzGem[h.plz]
            buildList {
                if (g.size == 1) add(gemeinde to p.gemName[g[0]]) else if (g.isNotEmpty()) add(gemeinden to g.joinToString(", ") { p.gemName[it] })
                if (g.isNotEmpty()) {
                    add(kreis to g.map { p.gemKreis[it] }.distinct().joinToString(", ") { k -> g.first { p.gemKreis[it] == k }.let { gi -> if (p.kreisfrei(gi)) "" else p.kreis(gi) } }.trim(',', ' ').ifEmpty { "" })
                    add(land to g.map { p.land(it) }.distinct().joinToString(", "))
                }
                if (p.plzOnb[h.plz].isNotEmpty()) add(vorwahl to vorwahlLine(p, p.plzOnb[h.plz]))
            }
        }
        is PlzHit.Vorwahl -> buildList {
            val g = p.onbGem[h.onb]
            if (g.isNotEmpty()) add((if (g.size == 1) gemeinde else gemeinden) to g.joinToString(", ") { p.gemName[it] })
            if (p.onbPlz[h.onb].isNotEmpty()) add(plz to p.onbPlz[h.onb].joinToString(", ") { p.plz(it) })
            if (g.isNotEmpty()) add(land to g.map { p.land(it) }.distinct().joinToString(", "))
        }
        is PlzHit.Place -> listOf(
            plz to p.gemPlz[h.gem].joinToString(", ") { p.plz(it) },
            kreis to (if (p.kreisfrei(h.gem)) "" else p.kreis(h.gem)),
            land to p.land(h.gem),
            vorwahl to vorwahlLine(p, p.gemOnb[h.gem]),
        )
        is PlzHit.Street -> {
            val s = h.street
            listOf(
                gemeinde to p.gemName[s.gem],
                kreis to (if (p.kreisfrei(s.gem)) "" else p.kreis(s.gem)),
                land to p.land(s.gem),
                vorwahl to (if (s.onb >= 0) p.vorwahl(s.onb) + " " + p.onbName[s.onb] else ""),
            )
        }
    }
    val kreisfrei = stringResource(R.string.plz_kreisfrei)
    // a city that is its own district says so instead of naming itself again
    FactsCard(facts.map { (k, v) -> k to if (k == kreis && v.isEmpty()) kreisfrei else v }.filter { it.second.isNotEmpty() })
}

@Composable
private fun PlzRow(p: PlzPlaces, h: PlzHit, on: Boolean, oneStreet: Boolean, near: Pair<Double, Double>?, onClick: () -> Unit) {
    val palette = LookupSection.POSTCODES.palette
    val dark = appColors.isDark
    val (name, sub) = when (h) {
        is PlzHit.Code -> (p.plz(h.plz) + " " + p.plzPlace(h.plz)) to p.plzGem[h.plz].joinToString(", ") { p.gemName[it] }
        is PlzHit.Vorwahl -> (p.vorwahl(h.onb) + " " + p.onbName[h.onb]) to p.onbGem[h.onb].take(6).joinToString(", ") { p.gemName[it] }
        is PlzHit.Place -> p.gemName[h.gem] to listOf(plzSpan(p, p.gemPlz[h.gem]), kreisText(p, h.gem)).filter { it.isNotEmpty() }.joinToString(" · ")
        is PlzHit.Street -> {
            val s = h.street
            val codes = s.plz.joinToString(", ") { p.plz(it) }
            if (oneStreet) p.gemName[s.gem] to listOf(codes, kreisText(p, s.gem)).filter { it.isNotEmpty() }.joinToString(" · ")
            else s.name to listOf("$codes ${p.gemName[s.gem]}".trim(), kreisText(p, s.gem)).filter { it.isNotEmpty() }.joinToString(" · ")
        }
    }
    val km = (h as? PlzHit.Street)?.street?.let { s -> near?.let { roughKm(it.first, it.second, s.lat, s.lon) } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp))
            .background(if (on) palette.tint(dark) else appColors.surface)
            .pressable(role = Role.RadioButton, label = name, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = on }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = appColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (km != null) Text(stringResource(R.string.plz_km, NumberFormat.getNumberInstance().apply { maximumFractionDigits = if (km < 10) 1 else 0 }.format(km)), style = AppType.small.copy(fontSize = 13.sp, fontFeatureSettings = "tnum"), color = appColors.muted)
    }
}

/** "85435" or "80331–81929" */
private fun plzSpan(p: PlzPlaces, list: IntArray): String = when (list.size) {
    0 -> ""
    1 -> p.plz(list[0])
    else -> p.plz(list.min()) + "–" + p.plz(list.max())
}

/**
 * The map on the whole screen: outlines offline, OpenStreetMap behind them on request (online).
 * A tap shows the PLZ there; "Show in the list" goes back with it.
 */
@Composable
private fun PlzMapScreen(
    p: PlzPlaces,
    outlines: Triple<PlzShapes, OutlineCells, OutlineCells>?,
    start: PlzHit,
    here: Pair<Double, Double>?,
    onPick: (String) -> Unit,
    onList: () -> Unit,
) {
    val palette = LookupSection.POSTCODES.palette
    val dark = appColors.isDark
    var shown by remember { mutableStateOf(start) }
    var osm by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val (big, name) = cardTitle(p, shown)
    val title = ((shown as? PlzHit.Street)?.street?.name?.let { "$it, " } ?: "") + if (shown is PlzHit.Street) name else "$big $name".trim()
    ToolScaffold(title, onList, header = { HeaderTitle(title) }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(28.dp))) {
            val density = LocalDensity.current
            val w = with(density) { maxWidth.toPx() }
            val h = with(density) { maxHeight.toPx() }
            if (outlines != null) {
                val focus = remember(shown) { focusOf(p, outlines.first, shown) }
                val state = remember(start) {
                    focusBox(focusOf(p, outlines.first, start))?.let { b -> PlzMapState.fit(b[0], b[1], b[2], b[3], w, h, with(density) { 32.dp.toPx() }) }
                        ?: PlzMapState.fit(47.3, 5.9, 55.1, 15.0, w, h, 0f)
                }
                val labels = remember(outlines) { p.plzCode.indices.map { PlzLabel(p.plz(it), p.plzLat[it] / 1e5, p.plzLon[it] / 1e5) } }
                PlzMap(
                    state, plzMapColors(), Modifier.fillMaxSize(), outlines.second, outlines.third,
                    markedPlz = focus.plz, markedGem = focus.gem, dots = focus.dots, here = here,
                    labels = if (!osm && state.scale > 2.5) labels else emptyList(), osm = osm, onTilesFailed = { failed = it },
                    onTap = { la, lo ->
                        outlines.first.plz.entries.firstOrNull { it.value.contains(la, lo) }?.key?.let(p::plzIndex)?.takeIf { it >= 0 }?.let { shown = PlzHit.Code(it) }
                    },
                )
                if (here != null) Box(
                    Modifier.align(Alignment.TopEnd).padding(12.dp).size(44.dp).clip(CircleShape).background(Color(0x9E111214))
                        .pressable(label = stringResource(R.string.plz_here)) {
                            val s = 160.0
                            state.scale = s
                            state.x = worldX(here.second)
                            state.y = worldY(here.first)
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.MyLocation, null, Modifier.size(22.dp), tint = Color.White) }
            }
            // where the map comes from: own outlines (offline) or OpenStreetMap behind them (online)
            Row(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(50)).background(Color(0x9E111214)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(false to stringResource(R.string.plz_map_outlines), true to "OpenStreetMap").forEach { (value, label) ->
                    val on = osm == value
                    Box(
                        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.Transparent)
                            .pressable(role = Role.RadioButton, label = label) { osm = value }
                            .semantics { selected = on }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = AppType.small.copy(fontSize = 13.sp), color = if (on) Color(0xFF17181A) else Color.White) }
                }
            }
            Text(
                stringResource(if (osm && failed) R.string.sky_path_map_failed else R.string.sky_path_attribution),
                style = AppType.small.copy(fontSize = 10.sp),
                color = if (osm || !dark) Color(0xB3000000) else Color(0x80FFFFFF),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50))
                    .background(if (osm) Color(0xCCFFFFFF) else Color.Transparent).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text("$big $name".trim(), style = AppType.title.copy(fontSize = 19.sp, lineHeight = 24.sp), color = appColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = when (val s = shown) {
                is PlzHit.Street -> listOfNotNull(s.street.name, kreisText(p, s.street.gem), s.street.onb.takeIf { it >= 0 }?.let { stringResource(R.string.plz_fact_vorwahl) + " " + p.vorwahl(it) })
                is PlzHit.Code -> listOfNotNull(p.plzGem[s.plz].firstOrNull()?.let { kreisText(p, it) }, p.plzOnb[s.plz].firstOrNull()?.let { stringResource(R.string.plz_fact_vorwahl) + " " + p.vorwahl(it) })
                is PlzHit.Place -> listOf(kreisText(p, s.gem), p.land(s.gem))
                is PlzHit.Vorwahl -> listOf(p.onbGem[s.onb].take(4).joinToString(", ") { p.gemName[it] })
            }.filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = AppType.small.copy(fontSize = 13.sp, lineHeight = 18.sp), color = palette.ink(dark), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PillButton(
            stringResource(R.string.plates_show_in_list),
            onClick = {
                if (shown != start) (shown as? PlzHit.Code)?.let { onPick(p.plz(it.plz)) }
                onList()
            },
            container = palette.accent, content = Color.White, modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
        )
    }
}
