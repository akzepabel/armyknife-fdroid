package de.akzepabel.armyknife.tools.lookup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.groupThousands
import de.akzepabel.armyknife.tools.worldclock.utcOffsetText
import de.akzepabel.armyknife.tools.worldclock.zoneShort
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** One thing found: an airport, an airline or an aircraft type. */
internal sealed class AvHit(val id: String) {
    class Port(val a: Airport) : AvHit("p:" + a.key)
    class Line(val a: Airline) : AvHit("l:" + a.key + ":" + a.icao.firstOrNull() + ":" + a.name)
    class Craft(val t: AircraftType) : AvHit("c:" + t.icao + ":" + t.iata)
    /** A nationality mark, with the [registration] typed (empty when found by the country's name). */
    class Mark(val m: NationalityMark, val registration: String) : AvHit("m:" + m.prefix + ":" + m.country)
}

/**
 * Everything [query] could be. A registration with a hyphen (D-EABC) is a nationality mark first.
 * Codes next, in the order their length suggests (two characters an airline; three an airport, then
 * an airline's ICAO code, then an aircraft's IATA code; four an airport's ICAO code, then an aircraft
 * type), then a mark without hyphen (N12345, HB), then names: countries' marks, airports, airlines,
 * aircraft models.
 */
internal fun aviationSearch(query: String, ports: AirportIndex, lines: AirlineIndex, crafts: AircraftIndex, marks: MarkIndex, locale: Locale): List<AvHit> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val port = ports.find(q)?.takeIf { AirportIndex.looksLikeCode(q) }?.let { listOf(AvHit.Port(it)) }.orEmpty()
    val line = lines.find(q).map { AvHit.Line(it) }
    val craft = crafts.find(q).map { AvHit.Craft(it) }
    val mark = marks.find(q).map { AvHit.Mark(it, NationalityMark.normalRegistration(q)) }
    val codes = if (q.length == 2) line + craft + port else port + line + craft
    val exact = if ('-' in q) mark + codes else codes + mark
    val named = marks.search(q, locale).map { AvHit.Mark(it, "") } + ports.search(q, locale, limit = 40).map { AvHit.Port(it) } +
        lines.search(q).map { AvHit.Line(it) } + crafts.search(q).map { AvHit.Craft(it) }
    return (exact + named).distinctBy { it.id }.take(80)
}

/** Luftfahrt's lists: all at once (the default, and what a search from elsewhere opens), or one kind. */
internal enum class AvList { ALL, AIRPORTS, AIRLINES, AIRCRAFT, MARKS }

/**
 * [query] in one [kind] of list; with nothing typed the whole list (airports: the phone's country's). In the marks a
 * country's name counts from two letters (the mixed search waits for four, so "FRA" stays Frankfurt).
 */
internal fun aviationList(
    kind: AvList, query: String, ports: AirportIndex, lines: AirlineIndex, crafts: AircraftIndex, marks: MarkIndex,
    locale: Locale, homeIso: String,
): List<AvHit> {
    val q = query.trim()
    val german = locale.language == "de"
    val hits = when (kind) {
        AvList.ALL -> return if (q.isEmpty()) ports.all.filter { it.iso == homeIso }.sortedBy { it.town }.map { AvHit.Port(it) }
            else aviationSearch(q, ports, lines, crafts, marks, locale)
        AvList.AIRPORTS -> if (q.isEmpty()) ports.all.filter { it.iso == homeIso }.sortedBy { it.town }.map { AvHit.Port(it) }
            else (listOfNotNull(ports.find(q)) + ports.search(q, locale, limit = 200)).map { AvHit.Port(it) }
        AvList.AIRLINES -> if (q.isEmpty()) lines.all.sortedBy { fold(it.name(german)) }.map { AvHit.Line(it) }
            else (lines.find(q) + lines.search(q, limit = 200)).map { AvHit.Line(it) }
        AvList.AIRCRAFT -> if (q.isEmpty()) crafts.all.sortedBy { it.icao }.map { AvHit.Craft(it) }
            else (crafts.find(q) + crafts.search(q, limit = 200)).map { AvHit.Craft(it) }
        AvList.MARKS -> if (q.isEmpty()) marks.all.sortedBy { fold(it.country(locale)) }.map { AvHit.Mark(it, "") }
            else {
                val f = fold(q)
                val named = if (f.length < 2) emptyList() else marks.all.filter { m ->
                    m.prefix.startsWith(q.uppercase()) || listOf(fold(m.country(locale)), fold(m.country)).any { n -> n.startsWith(f) || n.split(' ', '-').any { it.startsWith(f) } }
                }
                marks.find(q).map { AvHit.Mark(it, NationalityMark.normalRegistration(q)) } + named.map { AvHit.Mark(it, "") }
            }
    }
    return hits.distinctBy { it.id }
}

/**
 * Aviation: airports by any of their codes, town or name, airlines by code or name, aircraft types
 * by designator or model. The one picked (or first found) on top with its code as on a bag tag; an
 * airport also with its local time, elevation, distance to another, runways and frequencies.
 * With nothing typed, the airports of the phone's country.
 */
@Composable
fun AirportsScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    val prefs = remember { lookupPrefs(context) }
    val ports = remember { AirportIndex.get(context) }
    val lines = remember { AirlineIndex.get(context) }
    val crafts = remember { AircraftIndex.get(context) }
    val marks = remember { MarkIndex.get(context) }
    var query by rememberSaveable { mutableStateOf(initial) }
    var kind by rememberSaveable { mutableStateOf(AvList.ALL) }
    val homeIso = locale.country.ifEmpty { "DE" }
    fun search(query: String, kind: AvList = AvList.ALL): List<AvHit> = aviationList(kind, query, ports, lines, crafts, marks, locale, homeIso)
    val hits: List<AvHit> = remember(query, kind, locale) { search(query, kind) }
    // the one whose page is open; a search from the look up's start or home opens on its best hit
    var picked by rememberSaveable { mutableStateOf(if (initial.isNotBlank()) search(initial).firstOrNull()?.id else null) }
    // kept while a page is open, so back finds the list where it was
    val list = rememberListTopOnChange(query + "|" + kind)
    val dark = appColors.isDark
    val title = stringResource(R.string.lookup_airports)
    // in a list of one kind its rows needn't say which kind they are
    val airlineWord = if (kind == AvList.ALL) stringResource(R.string.av_airline) else ""
    val aircraftWord = if (kind == AvList.ALL) stringResource(R.string.av_aircraft) else ""
    val markWord = if (kind == AvList.ALL) stringResource(R.string.av_mark) else ""
    val top = hits.firstOrNull { it.id == picked }
    if (top != null) {
        AviationPage(top, ports, prefs) { picked = null }
        return
    }
    ToolScaffold(
        title, onBack,
        header = {
            ListPicker(
                title, AvList.entries.toList(), kind, { kind = it }, LookupPalette, Modifier.weight(1f, fill = false), showTitle = false,
            ) {
                stringResource(when (it) {
                    AvList.ALL -> R.string.av_list_all
                    AvList.AIRPORTS -> R.string.av_list_airports
                    AvList.AIRLINES -> R.string.av_list_airlines
                    AvList.AIRCRAFT -> R.string.av_list_aircraft
                    AvList.MARKS -> R.string.av_list_marks
                })
            }
        },
    ) {
        LookupSearchField(
            query, { query = it },
            stringResource(when (kind) {
                AvList.ALL -> R.string.airports_hint
                AvList.AIRPORTS -> R.string.av_hint_airports
                AvList.AIRLINES -> R.string.av_hint_airlines
                AvList.AIRCRAFT -> R.string.av_hint_aircraft
                AvList.MARKS -> R.string.av_hint_marks
            }),
            Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Characters,
        )
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hits, key = { it.id }) { h ->
                val (code, name, sub) = when (h) {
                    is AvHit.Port -> Triple(h.a.key, h.a.name, listOf(if (h.a.iata.isEmpty()) "" else h.a.icao, h.a.town, if (h.a.iso != homeIso) h.a.country(locale) else ""))
                    is AvHit.Line -> Triple(h.a.key, h.a.name(german), listOf(airlineWord) + (h.a.icao - h.a.key) + h.a.country(locale))
                    is AvHit.Craft -> Triple(h.t.icao, h.t.model, listOf(aircraftWord, h.t.iata))
                    is AvHit.Mark -> Triple(h.m.prefix, h.m.country(locale), listOf(markWord, h.m.linesFor(h.registration).firstOrNull().orEmpty()))
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                        .pressable(label = "$code, $name") { picked = h.id }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FitText(code, style = AppType.title, color = LookupPalette.ink(dark), modifier = Modifier.widthIn(min = 56.dp, max = 64.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = AppType.button, color = appColors.text)
                        Text(sub.filter { it.isNotEmpty() }.joinToString(" · "), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (hits.isEmpty()) item {
                Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
            }
            item { AviationSources(ports) }
        }
    }
}

@Composable
private fun AviationSources(ports: AirportIndex) {
    Text(
        stringResource(R.string.airports_source, groupThousands(ports.all.size.toString())) + "\n" + stringResource(R.string.av_source),
        style = AppType.small,
        color = appColors.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** An airport, airline or aircraft type on its own page; an airport's distance, runways and frequencies below. Back returns to the list. */
@Composable
private fun AviationPage(top: AvHit, ports: AirportIndex, prefs: android.content.SharedPreferences, onBack: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    val dark = appColors.isDark
    val airlineWord = stringResource(R.string.av_airline)
    val aircraftWord = stringResource(R.string.av_aircraft)
    BackHandler(onBack = onBack)
    val shareText: () -> String = {
        when (top) {
            is AvHit.Port -> listOf(
                listOf(top.a.iata, top.a.icao).filter { it.isNotEmpty() }.joinToString(" / ") + ": " + top.a.name,
                listOf(top.a.town, top.a.country(locale)).filter { it.isNotEmpty() }.joinToString(", "),
            ).joinToString("\n")
            is AvHit.Line -> (top.a.iata + top.a.icao).joinToString(" / ") + ": " + top.a.name(german) +
                (if (top.a.callsigns.isNotEmpty()) " (" + top.a.callsigns.joinToString(", ") + ")" else "")
            is AvHit.Craft -> listOf(top.t.icao, top.t.iata).filter { it.isNotEmpty() }.joinToString(" / ") + ": " + top.t.model
            is AvHit.Mark -> (listOf(top.registration.ifEmpty { top.m.prefix } + ": " + top.m.country(locale)) + top.m.lines).joinToString("\n")
        }
    }
    val title = stringResource(R.string.lookup_airports)
    ToolScaffold(
        title, onBack,
        header = { HeaderTitle(title) },
        actions = { ShareGlyph(enabled = true, tint = LookupPalette.ink(dark), size = 48.dp) { shareText() } },
    ) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(
                    Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (top) {
                        is AvHit.Port -> {
                            TopRow(Modifier, top.a.key, top.a.name, listOf(top.a.town, top.a.country(locale)).filter { it.isNotEmpty() }.joinToString(" · "))
                            AirportFacts(top.a, locale)
                        }
                        is AvHit.Line -> {
                            TopRow(Modifier, top.a.key, top.a.name(german), (listOf(airlineWord) + top.a.country(locale)).filter { it.isNotEmpty() }.joinToString(" · "))
                            Facts(
                                listOfNotNull(
                                    (top.a.iata - top.a.key).takeIf { it.isNotEmpty() }?.let { "IATA" to it.joinToString(", ") },
                                    (top.a.icao - top.a.key).takeIf { it.isNotEmpty() }?.let { "ICAO" to it.joinToString(", ") },
                                    top.a.callsigns.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.av_callsign) to it.joinToString(", ") },
                                ),
                            )
                        }
                        is AvHit.Craft -> {
                            TopRow(Modifier, top.t.icao, top.t.model, aircraftWord)
                            if (top.t.iata.isNotEmpty()) Facts(listOf("IATA" to top.t.iata))
                        }
                        is AvHit.Mark -> {
                            TopRow(Modifier, top.m.prefix, top.m.country(locale), stringResource(R.string.av_mark))
                            top.m.linesFor(top.registration).firstOrNull()?.takeIf { top.registration != top.m.prefix }?.let { Facts(listOf(top.registration to it)) }
                        }
                    }
                }
            }
            if (top is AvHit.Port) airportDetails(top.a, ports, locale, prefs)
            if (top is AvHit.Mark) markLines(top)
            item { AviationSources(ports) }
        }
    }
}

/** The code as on a bag tag, the name and what it is. */
@Composable
private fun TopRow(modifier: Modifier, code: String, name: String, sub: String) {
    val dark = appColors.isDark
    Row(modifier.padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.widthIn(min = 92.dp).heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(code, style = AppType.title.copy(fontSize = if (code.length > 3) 28.sp else 34.sp, letterSpacing = 1.sp), color = LookupPalette.ink(dark), maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = AppType.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = appColors.text)
            // long German words (Nationalitätszeichen) break at a syllable, not mid-letter
            Text(sub, style = AppType.label.copy(hyphens = Hyphens.Auto), color = appColors.text)
        }
    }
}

/** Label and value lines, the labels in a column of their own. */
@Composable
private fun Facts(rows: List<Pair<String, String>>) {
    if (rows.isEmpty()) return
    val dark = appColors.isDark
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (label, value) ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(label, style = AppType.label, color = LookupPalette.ink(dark), modifier = Modifier.width(112.dp))
                Text(value, style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AirportFacts(a: Airport, locale: Locale) {
    val context = LocalContext.current
    val zone = remember(a.zone) { runCatching { ZoneId.of(a.zone) }.getOrNull() }
    // the time there, moved on every minute
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = Instant.now()
        }
    }
    val time = zone?.let {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        DateTimeFormatter.ofPattern(pattern, locale).format(now.atZone(it)) + " · " + zoneShort(it, now, locale) + " · " + utcOffsetText(it.rules.getOffset(now).totalSeconds)
    }
    Facts(
        listOfNotNull(
            a.icao.takeIf { it.isNotEmpty() && a.iata.isNotEmpty() }?.let { "ICAO" to it },
            a.local.takeIf { it.isNotEmpty() }?.let { stringResource(if (a.iso == "US") R.string.av_faa else R.string.av_national) to it },
            a.gps.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.av_gps) to it },
            time?.let { stringResource(R.string.av_local_time) to it },
            a.elevationFt?.let { stringResource(R.string.av_elevation) to metres(it) + " · " + groupThousands(it.toString()) + " ft" },
            stringResource(R.string.av_position) to "%.4f, %.4f".format(Locale.ROOT, a.lat, a.lon),
        ),
    )
}

/** The list's lines for a mark as they stand, those that hold the registration typed in the accent. */
private fun LazyListScope.markLines(h: AvHit.Mark) {
    if (h.m.lines.isEmpty()) return
    item(key = "registrations") {
        val dark = appColors.isDark
        val holding = remember(h) { h.m.linesFor(h.registration).toSet() }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Overline(stringResource(R.string.av_registrations), Modifier.padding(top = 8.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                h.m.lines.forEach { l ->
                    Text(l, style = AppType.label, color = if (l in holding && h.registration != h.m.prefix) LookupPalette.ink(dark) else appColors.text)
                }
            }
        }
    }
}

private fun metres(ft: Int) = groupThousands((ft * 0.3048).roundToInt().toString()) + " m"

/** Distance to another airport, the runways and the frequencies, under the airport's card. */
private fun LazyListScope.airportDetails(a: Airport, ports: AirportIndex, locale: Locale, prefs: android.content.SharedPreferences) {
    item(key = "distance") {
        val dark = appColors.isDark
        var to by rememberSaveable { mutableStateOf(prefs.getString("airport_to", "") ?: "") }
        val other = remember(to, a) { ports.search(to, locale, limit = 2).firstOrNull { it !== a } }
        val label = stringResource(R.string.av_distance_to)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = AppType.label, color = appColors.muted)
                BasicTextField(
                    to,
                    { to = it.take(40); prefs.edit { putString("airport_to", to) } },
                    singleLine = true,
                    textStyle = AppType.title.copy(fontSize = 18.sp, color = appColors.text),
                    cursorBrush = SolidColor(LookupPalette.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                    modifier = Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).background(appColors.surface2).padding(horizontal = 8.dp, vertical = 8.dp)
                        .semantics { contentDescription = label },
                    decorationBox = { inner ->
                        if (to.isEmpty()) Text(stringResource(R.string.av_distance_hint), style = AppType.title.copy(fontSize = 18.sp), color = appColors.muted)
                        inner()
                    },
                )
            }
            if (other != null) {
                Text(listOf(other.name, other.town).filter { it.isNotEmpty() }.joinToString(" · "), style = AppType.small, color = appColors.muted)
                val km = a.kmTo(other)
                Text(groupThousands(km.roundToInt().toString()) + " km", style = AppType.title, color = appColors.text)
                Text(
                    stringResource(R.string.av_great_circle, groupThousands((km / 1.852).roundToInt().toString()), groupThousands((km / 1.609344).roundToInt().toString())),
                    style = AppType.small,
                    color = LookupPalette.ink(dark),
                )
            }
        }
    }
    item(key = "runways") { RunwaysAndFrequencies(a) }
}

@Composable
private fun RunwaysAndFrequencies(a: Airport) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var details by remember { mutableStateOf<AirportDetails?>(null) }
    LaunchedEffect(Unit) { details = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AirportDetails.get(context) } }
    val d = details ?: return
    val dark = appColors.isDark
    val runways = d.runways(a)
    val frequencies = d.frequencies(a)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (runways.isNotEmpty()) {
            Overline(stringResource(R.string.av_runways), Modifier.padding(top = 8.dp))
            val lit = stringResource(R.string.av_lit)
            runways.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FitText(r.ends, style = AppType.title.copy(fontSize = 16.sp), color = LookupPalette.ink(dark), modifier = Modifier.width(88.dp))
                    Column(Modifier.weight(1f)) {
                        Text(metres(r.lengthFt) + (r.widthFt?.let { " × " + metres(it) } ?: ""), style = AppType.button, color = appColors.text)
                        Text(
                            listOf(surfaceName(r.surface), if (r.lit) lit else "", groupThousands(r.lengthFt.toString()) + " ft").filter { it.isNotEmpty() }.joinToString(" · "),
                            style = AppType.small.copy(fontSize = 12.sp),
                            color = appColors.muted,
                        )
                    }
                }
            }
        }
        if (frequencies.isNotEmpty()) {
            Overline(stringResource(R.string.av_frequencies), Modifier.padding(top = 8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
                frequencies.forEach { f ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FitText(f.type, style = AppType.label, color = LookupPalette.ink(dark), modifier = Modifier.width(56.dp))
                        Text(f.description, style = AppType.small, color = appColors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(mhz(f.mhz, locale), style = AppType.title.copy(fontSize = 16.sp), color = appColors.text)
                    }
                }
            }
        }
    }
}

/** MHz with three decimals, as radios show them (118.030), in the app's decimal sign. */
private fun mhz(s: String, locale: Locale): String =
    s.toDoubleOrNull()?.let { String.format(locale, "%.3f", it) } ?: s

@Composable
private fun surfaceName(s: String): String = when (s) {
    "asphalt" -> stringResource(R.string.av_surface_asphalt)
    "concrete" -> stringResource(R.string.av_surface_concrete)
    "grass" -> stringResource(R.string.av_surface_grass)
    "gravel" -> stringResource(R.string.av_surface_gravel)
    "earth" -> stringResource(R.string.av_surface_earth)
    "water" -> stringResource(R.string.av_surface_water)
    else -> ""
}
