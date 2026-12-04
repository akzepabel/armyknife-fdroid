package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.utcOffsetText
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.map.LandShapes
import de.akzepabel.armyknife.ui.map.MapDot
import de.akzepabel.armyknife.ui.map.MapState
import de.akzepabel.armyknife.ui.map.WorldMap
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale
import kotlin.math.cos

/** South, north, west and east edges of what a country's map shows; west and east may lie past ±180. */
private data class Frame(val south: Double, val north: Double, val west: Double, val east: Double)

/**
 * The part of the country around its capital: the outline holding the capital (else the nearest,
 * else the largest), and every other within 12° of what's taken so far, so Russia keeps Kaliningrad
 * and Chukotka (across the date line) but France not French Guiana. Just the capital where the map
 * has no outline (Vatican City, Tuvalu).
 */
private fun frame(land: LandShapes, iso: String, lat: Double?, lon: Double?): Frame? {
    val own = land.rings.filter { it.iso == iso }
    if (own.isEmpty()) return if (lat != null && lon != null) Frame(lat, lat, lon, lon) else null
    val anchor = lon ?: own.maxBy { it.lon.size }.lon.average()
    // each outline on the capital's side of the date line
    val boxes = own.map { r ->
        val mid = (r.lon.min() + r.lon.max()) / 2.0
        val turn = if (mid - anchor > 180) -360.0 else if (anchor - mid > 180) 360.0 else 0.0
        Frame(r.lat.min().toDouble(), r.lat.max().toDouble(), r.lon.min() + turn, r.lon.max() + turn)
    }
    fun gap(a: Frame, b: Frame) = maxOf(a.west - b.east, b.west - a.east, a.south - b.north, b.south - a.north, 0.0)
    val start = if (lat != null && lon != null) {
        boxes.firstOrNull { lat in it.south..it.north && lon in it.west..it.east }
            ?: boxes.minBy { gap(it, Frame(lat, lat, lon, lon)) }
    } else boxes[own.indices.maxBy { own[it].lon.size }]
    var taken = start
    val rest = (boxes - start).toMutableList()
    while (true) {
        val near = rest.filter { gap(it, taken) <= 12 }
        if (near.isEmpty()) break
        rest -= near.toSet()
        taken = near.fold(taken) { f, b -> Frame(minOf(f.south, b.south), maxOf(f.north, b.north), minOf(f.west, b.west), maxOf(f.east, b.east)) }
    }
    return taken
}

/** A map of [f] in a [w] × [h] px view with room around it, at least 12° wide; latitude stretched for its middle. */
private fun fitFrame(f: Frame, w: Float, h: Float, room: Double): MapState {
    val mid = (f.south + f.north) / 2
    val stretch = 1 / cos(Math.toRadians(mid))
    val spanX = maxOf((f.east - f.west) * room, 12.0)
    val spanY = maxOf((f.north - f.south) * room * stretch, 6.0)
    return MapState((f.west + f.east) / 2, mid, minOf(w / spanX, h / spanY).toFloat(), mid)
}

/** The country marked on the world map, its capital dotted; a small one gets the big marked dot so it's found. */
@Composable
private fun CountryMap(iso: String, facts: CountryFacts?, room: Double, interactive: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val land = remember { LandShapes.get(context) }
    val box = remember(iso) { frame(land, iso, facts?.lat, facts?.lon) } ?: return
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val state = remember(iso, w, h) { fitFrame(box, w, h, room) }
        val small = maxOf(box.east - box.west, box.north - box.south) * state.scale < with(density) { 12.dp.toPx() }
        val capital = if (facts?.lat != null && facts.lon != null) listOf(MapDot("capital", facts.lat, facts.lon, strong = true)) else emptyList()
        WorldMap(
            state, plateMapColors(), Modifier.fillMaxSize(),
            highlight = setOf(iso),
            dots = capital, marked = if (small) "capital" else null,
            interactive = interactive,
        )
    }
}

/** The country's map in the card: still, a tap opens it full screen. */
@Composable
internal fun CountryLocator(iso: String, facts: CountryFacts?, name: String, onOpen: () -> Unit) {
    val describe = stringResource(R.string.almanac_map, name)
    Box(
        Modifier.fillMaxWidth().height(152.dp).clip(RoundedCornerShape(20.dp))
            .pressable(label = stringResource(R.string.almanac_full_map), onClick = onOpen)
            .semantics { contentDescription = describe },
    ) {
        CountryMap(iso, facts, 1.5, interactive = false, modifier = Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(Color(0x8C111214)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Expand, null, Modifier.size(16.dp), tint = Color.White)
        }
    }
}

/** The country alone on a full-screen map; pinch or double-tap to look closer. */
@Composable
internal fun CountryMapScreen(iso: String, facts: CountryFacts?, name: String, onBack: () -> Unit) {
    ToolScaffold(name, onBack, header = { HeaderTitle(name) }) {
        CountryMap(iso, facts, 1.2, interactive = true, modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(28.dp)))
    }
}

/**
 * The country's flag at its own width:height, as large as fits a [width] × [height] box and placed
 * in it by [alignment]. Outlined so white edges show on the card; a flag that isn't a rectangle
 * (Nepal) gets no outline or rounded corners. Nothing if the country has no flag.
 */
@Composable
internal fun CountryFlag(iso: String, width: Dp, height: Dp, corner: Dp = 4.dp, alignment: Alignment = Alignment.Center) {
    val flag = countryFlags[iso] ?: return
    val w = minOf(width, height * flag.ratio)
    val shape = RoundedCornerShape(corner)
    val edge = if (flag.shaped) Modifier else Modifier.clip(shape).border(1.dp, appColors.text.copy(alpha = 0.15f), shape)
    Box(Modifier.size(width, height), contentAlignment = alignment) {
        Image(painterResource(flag.drawable), null, Modifier.size(w, w / flag.ratio).then(edge), contentScale = ContentScale.FillBounds)
    }
}

/** "17.1 million", "691,000", "882": three significant digits. */
internal fun people(n: Double, locale: Locale, million: (String) -> String): String =
    if (n >= 1e6) million(Almanac.number(Almanac.significant(n / 1e6, 3), locale)) else Almanac.number(Almanac.significant(n, 3), locale)

@Composable
private fun refName(key: String) = stringResource(
    when (key) {
        "berlin" -> R.string.almanac_ref_berlin
        "saarland" -> R.string.almanac_ref_saarland
        "bavaria" -> R.string.almanac_ref_bavaria
        "germany" -> R.string.almanac_ref_germany
        else -> R.string.almanac_ref_eu
    },
)

@Composable
private fun comparisonText(c: Comparison?): String? {
    c ?: return null
    val name = refName(c.ref.key)
    return when (val r = c.ratio) {
        Ratio.About -> stringResource(R.string.almanac_about, name)
        is Ratio.Times -> stringResource(R.string.almanac_times, r.n, name)
        is Ratio.Part -> stringResource(R.string.almanac_part, r.glyph, name)
        is Ratio.OneIn -> stringResource(R.string.almanac_one_in, r.n, name)
    }
}

/** The difference to the phone's time: "+8 h", "−5:30 h". */
private fun hoursApart(seconds: Int): String = utcOffsetText(seconds).removePrefix("UTC")

/**
 * The country's zones now, west to east: their offsets ("UTC+9", "UTC+2 … +12") and how many
 * there are. From the phone's time zone data.
 */
private fun zonesNow(iso: String, at: Instant): List<Int> =
    runCatching { android.icu.util.TimeZone.getAvailableIDs(iso).toList() }.getOrDefault(emptyList())
        .mapNotNull { id -> runCatching { ZoneId.of(id).rules.getOffset(at).totalSeconds }.getOrNull() }
        .distinct().sorted()

/** A label over its value, and a small line under it (a comparison, a code). */
@Composable
private fun Fact(label: String, value: String, modifier: Modifier, under: String? = null, aside: String? = null) {
    val dark = appColors.isDark
    Column(modifier) {
        Text(label, style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = AppType.tileTitle, color = appColors.text, modifier = Modifier.weight(1f, fill = false))
            if (aside != null) Text(aside, style = AppType.small, color = LookupPalette.ink(dark), modifier = Modifier.padding(bottom = 2.dp))
        }
        if (under != null) Text(under, style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark))
    }
}

/** Two facts side by side; a missing one leaves its half empty. */
@Composable
private fun FactRow(left: (@Composable (Modifier) -> Unit)?, right: (@Composable (Modifier) -> Unit)?) {
    if (left == null && right == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        left?.invoke(Modifier.weight(1f)) ?: Spacer(Modifier.weight(1f))
        right?.invoke(Modifier.weight(1f)) ?: Spacer(Modifier.weight(1f))
    }
}

/** The almanac part of a country's card: capital and its time, inhabitants, area, currency, languages, road side, zones. */
@Composable
internal fun ColumnScope.AlmanacFacts(iso: String, facts: CountryFacts?, almanac: Almanac, locale: Locale) {
    val context = LocalContext.current
    // the time there, moved on every minute
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = Instant.now()
        }
    }
    val offsets = remember(iso, now) { zonesNow(iso, now) }
    val zone = remember(facts) {
        facts?.zone?.takeIf { it.isNotEmpty() }?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: runCatching { android.icu.util.TimeZone.getAvailableIDs(iso).singleOrNull()?.let(ZoneId::of) }.getOrNull()
    }
    val million = stringResource(R.string.almanac_million)
    val capital = facts?.capital(locale)?.takeIf { it.isNotEmpty() }
    val time = zone?.let {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        DateTimeFormatter.ofPattern(pattern, locale).format(now.atZone(it))
    }
    val apart = zone?.let { it.rules.getOffset(now).totalSeconds - ZoneId.systemDefault().rules.getOffset(now).totalSeconds }
    val apartText = apart?.let { if (it == 0) stringResource(R.string.almanac_same_time) else stringResource(R.string.almanac_hours, hoursApart(it)) }
    val capitalFact = capital?.let { c -> @Composable { m: Modifier -> Fact(stringResource(if (" · " in c) R.string.almanac_capitals else R.string.almanac_capital), c, m) } }
    val timeFact = time?.let { t -> @Composable { m: Modifier -> Fact(stringResource(R.string.almanac_time_there), t, m, aside = apartText) } }
    if (iso in countryFlags) {
        // the flag in the left half, capital and its time stacked beside it
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // as wide as its half, no taller than 120 dp: a square or upright flag keeps to the left
            BoxWithConstraints(Modifier.weight(1f)) {
                CountryFlag(iso, maxWidth, minOf(maxWidth / countryFlags.getValue(iso).ratio, 120.dp), corner = 12.dp, alignment = Alignment.CenterStart)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                capitalFact?.invoke(Modifier)
                timeFact?.invoke(Modifier)
            }
        }
    } else {
        FactRow(capitalFact, timeFact)
    }
    FactRow(
        facts?.population?.let { p ->
            { m ->
                Fact(
                    stringResource(R.string.almanac_inhabitants, facts.year).trimEnd(' ', '·'),
                    people(p.toDouble(), locale) { million.format(it) }, m,
                    under = comparisonText(Almanac.compare(p.toDouble(), almanac.refs, { it.population.toDouble() }, locale)),
                )
            }
        },
        facts?.km2?.let { a ->
            { m ->
                Fact(
                    stringResource(R.string.almanac_area), people(a, locale) { million.format(it) } + " km²", m,
                    under = comparisonText(Almanac.compare(a, almanac.refs, { it.km2 }, locale)),
                )
            }
        },
    )
    val currencies = facts?.currencies.orEmpty()
    val languages = facts?.languages(locale).orEmpty()
    FactRow(
        currencies.firstOrNull()?.let { code ->
            { m ->
                val name = runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull() ?: code
                Fact(stringResource(R.string.almanac_currency), name.replaceFirstChar { it.titlecase(locale) }, m, under = currencies.joinToString(" · "))
            }
        },
        languages.takeIf { it.isNotEmpty() }?.let { l ->
            { m ->
                Fact(
                    stringResource(if (l.size > 1) R.string.almanac_languages else R.string.almanac_language),
                    l.take(4).joinToString(", "), m,
                    under = if (l.size > 4) stringResource(R.string.almanac_more, l.size - 4) else null,
                )
            }
        },
    )
    FactRow(
        facts?.drive?.let { d -> { m -> Fact(stringResource(R.string.almanac_driving), stringResource(if (d == 'L') R.string.almanac_left else R.string.almanac_right), m) } },
        offsets.takeIf { it.isNotEmpty() }?.let { o ->
            { m ->
                Fact(
                    if (o.size > 1) stringResource(R.string.almanac_zones, o.size) else stringResource(R.string.almanac_zone),
                    if (o.size > 1) utcOffsetText(o.first()) + " … " + utcOffsetText(o.last()).removePrefix("UTC") else utcOffsetText(o.first()),
                    m,
                )
            }
        },
    )
}

/** The facts as lines for sharing: "Capital: Tokyo". */
internal fun almanacText(facts: CountryFacts?, locale: Locale, label: (Int) -> String, million: String): List<String> {
    facts ?: return emptyList()
    return listOfNotNull(
        facts.capital(locale).takeIf { it.isNotEmpty() }?.let { label(R.string.almanac_capital) + ": " + it },
        facts.population?.let { label(R.string.almanac_inhabitants).format(facts.year).trimEnd(' ', '·') + ": " + people(it.toDouble(), locale) { n -> million.format(n) } },
        facts.km2?.let { label(R.string.almanac_area) + ": " + people(it, locale) { n -> million.format(n) } + " km²" },
        facts.currencies.takeIf { it.isNotEmpty() }?.let { label(R.string.almanac_currency) + ": " + it.joinToString(" · ") },
        facts.languages(locale).takeIf { it.isNotEmpty() }?.let { label(R.string.almanac_languages) + ": " + it.joinToString(", ") },
        facts.drive?.let { label(R.string.almanac_driving) + ": " + label(if (it == 'L') R.string.almanac_left else R.string.almanac_right) },
    )
}
