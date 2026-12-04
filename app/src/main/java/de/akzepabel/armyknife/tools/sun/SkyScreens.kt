package de.akzepabel.armyknife.tools.sun

import android.hardware.GeomagneticField
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.compass.headingReadings
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What's coming up takes a moment to find, and the Night tab and the list both want it: found once per place and day. */
internal object SkyHappenings {
    private val lock = Mutex()
    private var key: Pair<SunPlace, LocalDate>? = null
    private var list: List<SkyHappening> = emptyList()

    suspend fun get(place: SunPlace, today: LocalDate): List<SkyHappening> = lock.withLock {
        val k = place to today
        if (key != k) {
            list = withContext(Dispatchers.Default) { SkyCalc.happenings(place, today.atStartOfDay(place.zone).toInstant()) }
            key = k
        }
        list
    }
}

@Composable
private fun rememberHappenings(place: SunPlace, now: Long): List<SkyHappening>? {
    val today = Instant.ofEpochMilli(now).atZone(place.zone).toLocalDate()
    val all by produceState<List<SkyHappening>?>(null, place, today) { value = SkyHappenings.get(place, today) }
    return all?.filter { it.at.toEpochMilli() >= now }
}

@Composable
internal fun rememberDateFormat(skeleton: String): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, skeleton) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale) }
}

/** "SW": a bearing as one of eight points, from the compass's sixteen. */
@Composable
internal fun point8(azimuth: Double): String {
    val points = stringArrayResource(R.array.compass_points_16)
    val a = (azimuth % 360 + 360) % 360
    return points[(((a + 22.5) / 45).toInt() % 8) * 2]
}

/** One decimal, as the locale writes it. */
@Composable
internal fun oneDecimal(v: Double): String {
    val locale = LocalConfiguration.current.locales[0]
    return String.format(locale, "%.1f", abs(v)).let { if (v < 0) "−$it" else it }
}

@Composable
private fun durationText(d: Duration): String {
    val minutes = d.toMinutes().toInt()
    return if (minutes >= 60) stringResource(R.string.sun_day_length, minutes / 60, minutes % 60) else stringResource(R.string.sun_minutes, minutes)
}

@Composable
private fun CardColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).then(modifier), content = content)
}

/** A one-row card that opens a page, like the season card. */
@Composable
internal fun SkyLinkRow(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onOpen: () -> Unit) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)
            .pressable(label = title, onClick = onOpen).padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(palette.tint(dark)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = palette.ink(dark))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
            Text(sub, style = AppType.small, color = appColors.muted)
        }
        Icon(AppIcons.Forward, null, Modifier.size(20.dp), tint = palette.ink(dark))
    }
}

// ---- The Night tab ----

/** The night on one axis with the dark time up top. Drawn from [night]; "Moon rises" follows the Moon card below. */
@Composable
internal fun NightCard(night: SkyNight, place: SunPlace, moonFraction: Double) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val clock = rememberClockFormat()
    val locale = LocalConfiguration.current.locales[0]
    val time = { t: Instant -> clock(t, place.zone) }
    val lit = (moonFraction * 100).roundToInt()
    val span = night.heroSpan
    val label = stringResource(
        when (night.kind) {
            NightKind.MOONLESS -> R.string.sky_moonless
            NightKind.MOON_ALL_NIGHT -> R.string.sky_dark
            NightKind.NO_FULL_DARK -> R.string.sky_no_full_dark
            NightKind.NO_NIGHT -> R.string.sky_no_night
        },
    )
    val hero = if (span != null) time(span.from) + " – " + time(span.to) else stringResource(R.string.sun_midnight_sun)
    val lowest = night.lowest
    val lowestDegrees = abs(lowest.altitude).roundToInt()
    val sub = when (night.kind) {
        NightKind.MOONLESS -> {
            val length = durationText(span!!.length)
            val rise = night.moonRise
            val set = night.moonSet
            when {
                rise != null && abs(Duration.between(rise, span.to).toMinutes()) <= 1 -> stringResource(R.string.sky_moon_rises, length, time(rise), lit)
                set != null && abs(Duration.between(set, span.from).toMinutes()) <= 1 -> stringResource(R.string.sky_moon_sets, length, time(set), lit)
                else -> stringResource(R.string.sky_moon_away, length)
            }
        }
        NightKind.MOON_ALL_NIGHT -> stringResource(R.string.sky_moon_all_night, lit)
        NightKind.NO_FULL_DARK -> stringResource(R.string.sky_lowest, lowestDegrees, time(lowest.at))
        NightKind.NO_NIGHT -> stringResource(R.string.sky_lowest_up, lowest.altitude.roundToInt(), time(lowest.at))
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label.uppercase(locale), style = AppType.overline, color = ink, maxLines = 1)
        FitText(hero, style = AppType.numeric.copy(fontSize = 34.sp), color = ink, minSize = 21.sp)
        Text(sub, style = AppType.small, color = ink)
        NightChart(night, place)
    }
}

@Composable
private fun NightChart(night: SkyNight, place: SunPlace) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val accent = palette.accent
    val names = stringArrayResource(R.array.sky_planets)
    data class Bar(val name: String, val faint: List<TimeSpan>, val solid: List<TimeSpan>, val color: Color, val dim: Boolean)
    val moonColor = if (dark) Color(0xFFE9E4D6) else Color(0xFF8A6A20)
    val moonName = stringResource(R.string.sky_moon)
    val darkName = stringResource(R.string.sky_dark)
    val rows = buildList {
        if (night.moonless.isNotEmpty()) add(Bar(darkName, emptyList(), night.moonless, accent, false))
        add(Bar(moonName, emptyList(), night.moonUp, moonColor, false))
        night.planets.sortedWith(compareBy({ !it.visible }, { it.up.firstOrNull()?.from })).forEach { add(Bar(names[it.planet.ordinal], it.up, it.dark, ink, !it.visible)) }
    }
    val measurer = rememberTextMeasurer()
    val rowHeight = 22.dp
    val chartHeight = rowHeight * rows.size + 4.dp
    val description = stringResource(R.string.sky_night_chart)
    val nightFills = if (dark) listOf(0.18f, 0.16f, 0.16f, 0.18f).map { Color.Black.copy(alpha = it) } else listOf(0.07f, 0.08f, 0.10f, 0.13f).map { ink.copy(alpha = it) }
    val ticks = remember(night) { SkyCalc.ticks(night.start, night.end, place.zone) }
    val labelStyle = AppType.small.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ink)
    val tickStyle = AppType.numeric.copy(fontSize = 11.sp, color = ink)
    Canvas(Modifier.fillMaxWidth().height(chartHeight + 18.dp).padding(top = 4.dp).semantics { contentDescription = description }) {
        val left = 62.dp.toPx()
        val width = size.width - left
        val plot = chartHeight.toPx()
        val total = Duration.between(night.start, night.end).toMillis().toFloat()
        fun x(t: Instant) = left + Duration.between(night.start, t).toMillis() / total * width
        night.below.forEachIndexed { i, spans ->
            spans.forEach { s -> drawRect(nightFills[i], Offset(x(s.from), 0f), Size(x(s.to) - x(s.from), plot)) }
        }
        ticks.forEach { (at, hour) ->
            drawLine(ink.copy(alpha = 0.15f), Offset(x(at), 0f), Offset(x(at), plot), 1.dp.toPx())
            val m = measurer.measure("%02d".format(hour), tickStyle)
            drawText(m, topLeft = Offset(x(at) - m.size.width / 2f, plot + 2.dp.toPx()))
        }
        val barHeight = 10.dp.toPx()
        rows.forEachIndexed { i, row ->
            val top = i * rowHeight.toPx() + 6.dp.toPx()
            val text = measurer.measure(row.name, labelStyle.copy(color = if (row.dim) ink.copy(alpha = 0.6f) else ink), maxLines = 1)
            drawText(text, topLeft = Offset(0f, top + barHeight / 2 - text.size.height / 2f))
            fun bars(list: List<TimeSpan>, alpha: Float) = list.forEach { s ->
                val from = x(s.from)
                val w = (x(s.to) - from).coerceAtLeast(4.dp.toPx())
                drawRoundRect(row.color.copy(alpha = alpha), Offset(from, top), Size(w, barHeight), CornerRadius(barHeight / 2))
            }
            bars(row.faint, 0.3f)
            bars(row.solid, 1f)
        }
    }
}

/** Planets in the dark sky first, then in their own card those that aren't; a row opens to its times. */
@Composable
internal fun PlanetCards(night: SkyNight, place: SunPlace) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val visible = night.planets.filter { it.visible }.sortedBy { it.up.firstOrNull()?.from }
    val hidden = night.planets.filter { !it.visible }
    val locale = LocalConfiguration.current.locales[0]
    if (visible.isNotEmpty()) {
        CardColumn(Modifier.padding(horizontal = 16.dp)) {
            visible.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = appColors.background)
                PlanetRow(p, night, place, open == p.planet.name) { open = if (open == p.planet.name) null else p.planet.name }
            }
        }
    }
    if (hidden.isNotEmpty()) {
        Text(stringResource(R.string.sky_not_dark).uppercase(locale), style = AppType.overline, color = appColors.muted, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        CardColumn(Modifier.padding(horizontal = 16.dp)) {
            hidden.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = appColors.background)
                PlanetRow(p, night, place, open == p.planet.name) { open = if (open == p.planet.name) null else p.planet.name }
            }
        }
    }
}

@Composable
private fun PlanetRow(p: PlanetNight, night: SkyNight, place: SunPlace, open: Boolean, onToggle: () -> Unit) {
    val names = stringArrayResource(R.array.sky_planets)
    val clock = rememberClockFormat()
    // no break inside a time: "10:05 PM" stays together
    val time = { t: Instant -> clock(t, place.zone).replace(' ', '\u00A0') }
    val text = if (p.visible) appColors.text else appColors.muted
    val dotColor = if (p.visible) ToolPalettes.Sun.accent else appColors.muted
    val best = p.best
    val sub = if (p.visible) stringResource(R.string.sky_planet_best, best!!.altitude.roundToInt(), time(best.at), point8(best.azimuth))
    else stringResource(R.string.sky_planet_hidden, p.rise?.let { time(it.at) } ?: "—", p.set?.let { time(it.at) } ?: "—", p.elongation.roundToInt())
    // Darker sky edges tell apart a planet that comes up or goes down during the dark from one there all along.
    val twilight = night.below[1]
    val first = p.dark.firstOrNull()
    val last = p.dark.lastOrNull()
    val risesInDark = first != null && twilight.none { Duration.between(it.from, first.from).abs() <= Duration.ofMinutes(5) }
    val setsInDark = last != null && twilight.none { Duration.between(it.to, last.to).abs() <= Duration.ofMinutes(5) }
    val span = when {
        !p.visible -> ""
        risesInDark && setsInDark -> time(first!!.from) + "–" + time(last!!.to)
        risesInDark -> stringResource(R.string.sky_planet_from, time(first!!.from))
        setsInDark -> stringResource(R.string.sky_planet_until, time(last!!.to))
        else -> stringResource(R.string.sky_planet_all_night)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).pressable(label = names[p.planet.ordinal], onClick = onToggle).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Brighter is bigger: magnitude −5 to +6 onto a dot of 3 to 9 dp radius.
        Canvas(Modifier.size(24.dp)) { drawCircle(dotColor, (6.5f - p.magnitude.toFloat() * 0.7f).coerceIn(3f, 9f).dp.toPx()) }
        Column(Modifier.weight(1f)) {
            Text(names[p.planet.ordinal], style = AppType.label, color = text)
            Text(sub, style = AppType.small, color = appColors.muted)
        }
        if (span.isNotEmpty()) Text(span, style = AppType.numeric.copy(fontSize = 15.sp), color = text, maxLines = 1)
    }
    if (open) {
        Column(Modifier.fillMaxWidth().padding(start = 36.dp, bottom = 16.dp)) {
            Fact(stringResource(R.string.sky_rises), p.rise?.let { point8(it.azimuth) }.orEmpty(), p.rise?.let { time(it.at) } ?: "—")
            Fact(stringResource(R.string.sky_highest), p.highest?.let { stringResource(R.string.sky_high, it.altitude.roundToInt()) }.orEmpty(), p.highest?.let { time(it.at) } ?: "—")
            Fact(stringResource(R.string.sky_sets), p.set?.let { point8(it.azimuth) }.orEmpty(), p.set?.let { time(it.at) } ?: "—")
            Fact(stringResource(R.string.sky_brightness), "", stringResource(R.string.sky_mag, oneDecimal(p.magnitude)))
            Fact(stringResource(R.string.sky_constellation), "", p.constellation)
        }
    }
}

/** One line of an opened planet or the moon: label, a muted note ("ESE", "34° high") and the value. */
@Composable
internal fun Fact(label: String, note: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = AppType.body.copy(fontSize = 15.sp), color = appColors.text, modifier = Modifier.weight(1f))
        if (note.isNotEmpty()) Text(note, style = AppType.small, color = appColors.muted, maxLines = 1)
        Text(value, style = AppType.numeric.copy(fontSize = 15.sp), color = appColors.text, maxLines = 1)
    }
}

// ---- Sky events ----

@Composable
private fun HappeningGlyph(h: SkyHappening, modifier: Modifier = Modifier) {
    val dark = appColors.isDark
    val sun = if (dark) Color(0xFFF1C76A) else Color(0xFFE8A028)
    val moonLit = if (dark) Color(0xFFE9E4D6) else Color(0xFFFFF4D6)
    val ink = ToolPalettes.Sun.ink(dark)
    val accent = ToolPalettes.Sun.accent
    val line = appColors.muted
    Canvas(modifier.size(40.dp).semantics { }) {
        fun u(v: Float) = v.dp.toPx()
        fun at(x: Float, y: Float) = Offset(u(x), u(y))
        when (h) {
            is SkyHappening.Meeting -> {
                if (h.moon) {
                    drawCircle(moonLit, u(10f), at(14f, 20f))
                    drawCircle(line, u(10f), at(14f, 20f), style = Stroke(u(1.5f)))
                    drawCircle(accent, u(5f), at(30f, 20f))
                } else {
                    drawCircle(ink, u(6f), at(14f, 20f))
                    drawCircle(accent, u(5f), at(26f, 20f))
                }
            }
            is SkyHappening.Opposition -> {
                drawLine(line, at(7f, 20f), at(33f, 20f), u(1.5f))
                drawCircle(sun, u(6f), at(7f, 20f))
                drawCircle(ink, u(5f), at(33f, 20f))
            }
            is SkyHappening.Elongation -> {
                drawLine(line, at(12f, 28f), at(30f, 10f), u(1.5f))
                drawCircle(sun, u(7f), at(12f, 28f))
                drawCircle(ink, u(4f), at(30f, 10f))
            }
            is SkyHappening.EarthDistance -> {
                val x = if (h.nearest) 25f else 35f
                drawLine(line, at(10f, 20f), at(x, 20f), u(1.5f))
                drawCircle(sun, u(8f), at(10f, 20f))
                drawCircle(ink, u(4f), at(x, 20f))
            }
            is SkyHappening.Transit -> {
                drawCircle(sun, u(16f), at(20f, 20f))
                drawCircle(ink, u(2.5f), at(26f, 16f))
            }
        }
    }
}

@Composable
private fun happeningTexts(h: SkyHappening, place: SunPlace): Pair<String, String> {
    val names = stringArrayResource(R.array.sky_planets)
    val clock = rememberClockFormat()
    return when (h) {
        is SkyHappening.Meeting -> stringResource(
            R.string.sky_meeting,
            if (h.moon) stringResource(R.string.sky_moon) else names[h.first!!.ordinal],
            oneDecimal(h.separation),
            names[h.second.ordinal],
        ) to stringResource(R.string.sky_high_at, h.altitude.roundToInt(), point8(h.azimuth))
        is SkyHappening.Opposition -> stringResource(R.string.sky_opposition, names[h.planet.ordinal]) to
            stringResource(R.string.sky_opposition_detail, h.altitude.roundToInt(), oneDecimal(h.magnitude), h.constellation)
        is SkyHappening.Elongation -> {
            val height = if (h.altitude <= 0) stringResource(R.string.sky_below_horizon) else stringResource(R.string.sky_high_at, h.altitude.roundToInt(), point8(h.azimuth))
            stringResource(R.string.sky_elongation, names[h.planet.ordinal]) to
                stringResource(if (h.morning) R.string.sky_elongation_morning else R.string.sky_elongation_evening, oneDecimal(h.degrees), height)
        }
        is SkyHappening.EarthDistance -> stringResource(if (h.nearest) R.string.sky_earth_near else R.string.sky_earth_far) to
            stringResource(R.string.sky_million_km, oneDecimal(h.km / 1e6))
        is SkyHappening.Transit -> {
            val zone = place.zone
            stringResource(R.string.sky_transit, names[h.planet.ordinal]) to
                stringResource(R.string.sky_transit_detail, clock(h.from, zone), clock(h.to, zone), h.lowest.roundToInt(), h.highest.roundToInt())
        }
    }
}

/** Dimmed when it can hardly be seen: Mercury under 5° at dawn or dusk. */
private fun SkyHappening.faint() = this is SkyHappening.Elongation && altitude < SkyCalc.MIN_ALTITUDE

@Composable
private fun untilDays(from: Instant, at: Instant, place: SunPlace): String {
    val days = ChronoUnit.DAYS.between(from.atZone(place.zone).toLocalDate(), at.atZone(place.zone).toLocalDate()).toInt()
    val months = (days / 30.44).roundToInt()
    val years = (days / 365.25).roundToInt()
    return when {
        days < 45 -> pluralStringResource(R.plurals.eclipse_in_days, days, days)
        months < 24 -> pluralStringResource(R.plurals.eclipse_in_months, months, months)
        else -> pluralStringResource(R.plurals.eclipse_in_years, years, years)
    }
}

/** The next two on the Night tab; opens the list. */
@Composable
internal fun SkyEventsCard(place: SunPlace, now: Long, onOpen: () -> Unit) {
    val list = rememberHappenings(place, now)
    val locale = LocalConfiguration.current.locales[0]
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    val dateFormat = rememberDateFormat("EEEdMMM")
    val clock = rememberClockFormat()
    CardColumn(Modifier.pressable(label = stringResource(R.string.sky_events), onClick = onOpen).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.sky_events_here).uppercase(locale), style = AppType.overline, color = appColors.muted, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.eclipse_all), style = AppType.label, color = ink)
            Icon(AppIcons.Forward, null, Modifier.size(18.dp), tint = ink)
        }
        if (list == null) Text(stringResource(R.string.sky_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(vertical = 8.dp))
        else list.take(2).forEachIndexed { i, h ->
            if (i > 0) HorizontalDivider(color = appColors.background)
            val (what, _) = happeningTexts(h, place)
            val at = h.at.atZone(place.zone)
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HappeningGlyph(h)
                Column(Modifier.weight(1f)) {
                    Text(at.format(dateFormat) + " · " + clock(h.at, place.zone), style = AppType.label, color = appColors.text)
                    Text(what, style = AppType.small, color = appColors.muted)
                    Text(untilDays(Instant.ofEpochMilli(now), h.at, place), style = AppType.small, color = ink)
                }
            }
        }
    }
}

/** Everything coming up, a card per year. */
@Composable
internal fun ColumnScope.SkyEventsContent(place: SunPlace, now: Long) {
    val list = rememberHappenings(place, now)
    val dateFormat = rememberDateFormat("EEEdMMM")
    val clock = rememberClockFormat()
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
        if (list == null) item { Text(stringResource(R.string.sky_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(4.dp)) }
        else list.groupBy { it.at.atZone(place.zone).year }.forEach { (year, items) ->
            item(key = "y$year") {
                Text(year.toString(), style = AppType.overline.copy(fontSize = 12.sp), color = ink, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
            }
            item(key = "c$year") {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp)) {
                    items.forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider(color = appColors.background)
                        val (what, detail) = happeningTexts(h, place)
                        val color = if (h.faint()) appColors.muted else appColors.text
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HappeningGlyph(h)
                            Column(Modifier.weight(1f)) {
                                Text(h.at.atZone(place.zone).format(dateFormat), style = AppType.label, color = color)
                                Text(what, style = AppType.body.copy(fontSize = 14.sp), color = color)
                                Text(detail, style = AppType.small, color = appColors.muted)
                            }
                            Text(clock(h.at, place.zone), style = AppType.numeric.copy(fontSize = 18.sp), color = color, maxLines = 1)
                        }
                    }
                }
            }
        }
        item(key = "source") {
            Text(stringResource(R.string.eclipse_source), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
        }
    }
}

// ---- Shooting stars ----

@Composable
private fun MeteorGlyph() {
    val accent = ToolPalettes.Sun.accent
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    Canvas(Modifier.size(40.dp)) {
        fun at(x: Float, y: Float) = Offset(x.dp.toPx(), y.dp.toPx())
        val tail = at(5f, 33f)
        val head = at(29f, 11f)
        drawLine(Brush.linearGradient(listOf(accent.copy(alpha = 0f), accent), tail, head), tail, head, 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(ink, 3.dp.toPx(), head)
    }
}

@Composable
private fun MeteorShower.name() = if (LocalConfiguration.current.locales[0].language == "de") nameDe else nameEn

@Composable
private fun MeteorShower.zhrText() = if (variable) stringResource(R.string.sky_meteor_variable) else zhr

/** "Thu 13 Aug · 10:00", without the hour when the calendar's figures only give the day. */
@Composable
private fun meteorPeakText(n: MeteorNight, place: SunPlace): String {
    val date = n.peak.atZone(place.zone).format(rememberDateFormat("EEEdMMM"))
    return if (n.shower.hourKnown) date + " · " + rememberClockFormat()(n.peak, place.zone).replace(' ', ' ') else date
}

/** "Radiant 64° high at 03:40 · NE · no moon". */
@Composable
private fun meteorRadiantText(n: MeteorNight, place: SunPlace): String {
    val radiant = stringResource(R.string.sky_meteor_radiant, n.best.altitude.roundToInt(), rememberClockFormat()(n.best.at, place.zone).replace(' ', ' '), point8(n.best.azimuth))
    val moon = n.moonLit?.let { stringResource(R.string.sky_meteor_moon, it) } ?: stringResource(R.string.sky_meteor_no_moon)
    return "$radiant · $moon"
}

/** What's active on the night shown, biggest first, then the next big peak; opens the year's list. */
@Composable
internal fun MeteorCard(date: LocalDate, place: SunPlace, onOpen: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    val sky by produceState<MeteorSky?>(null, date, place) {
        value = withContext(Dispatchers.Default) { MeteorCalc.sky(MeteorCalc.showers(context), place, date) }
    }
    CardColumn(Modifier.pressable(label = stringResource(R.string.sky_meteors), onClick = onOpen).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.sky_meteors).uppercase(locale), style = AppType.overline, color = appColors.muted, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.eclipse_all), style = AppType.label, color = ink)
            Icon(AppIcons.Forward, null, Modifier.size(18.dp), tint = ink)
        }
        val s = sky
        if (s == null) Text(stringResource(R.string.sky_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(vertical = 8.dp))
        else {
            if (s.active.isEmpty()) Text(stringResource(R.string.sky_meteors_none), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(vertical = 8.dp))
            s.active.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(color = appColors.background)
                val n = a.night
                val zhr = n.shower.zhrText()
                MeteorCardRow(
                    n.shower.name(),
                    if (a.atPeak) stringResource(R.string.sky_meteor_peak_tonight, zhr)
                    else stringResource(R.string.sky_meteor_peak, n.peak.atZone(place.zone).format(rememberDateFormat("dMMM")), zhr),
                    // Off the peak the radiant has drifted from where the list gives it, so only the peak night shows its height.
                    if (a.atPeak) meteorRadiantText(n, place) else null,
                )
            }
            s.next?.let { n ->
                if (s.active.isNotEmpty()) HorizontalDivider(color = appColors.background)
                MeteorCardRow(n.shower.name(), stringResource(R.string.sky_meteor_next, n.peak.atZone(place.zone).format(rememberDateFormat("EEEdMMM")), n.shower.zhrText()), null)
            }
        }
    }
}

@Composable
private fun MeteorCardRow(name: String, sub: String, extra: String?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MeteorGlyph()
        Column(Modifier.weight(1f)) {
            Text(name, style = AppType.label, color = appColors.text)
            Text(sub, style = AppType.small, color = appColors.muted)
            if (extra != null) Text(extra, style = AppType.small, color = ToolPalettes.Sun.ink(appColors.isDark))
        }
    }
}

/** The next peak of every shower that can be seen from here, a card per year. */
@Composable
internal fun ColumnScope.MeteorListContent(place: SunPlace, now: Long) {
    val context = LocalContext.current
    val today = Instant.ofEpochMilli(now).atZone(place.zone).toLocalDate()
    val list by produceState<List<MeteorNight>?>(null, place, today) {
        value = withContext(Dispatchers.Default) { MeteorCalc.year(MeteorCalc.showers(context), place, today) }
    }
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    val dayMonth = rememberDateFormat("dMMM")
    LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
        val all = list
        if (all == null) item { Text(stringResource(R.string.sky_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(4.dp)) }
        else all.groupBy { it.peak.atZone(place.zone).year }.forEach { (year, items) ->
            item(key = "y$year") {
                Text(year.toString(), style = AppType.overline.copy(fontSize = 12.sp), color = ink, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
            }
            item(key = "c$year") {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp)) {
                    items.forEachIndexed { i, n ->
                        if (i > 0) HorizontalDivider(color = appColors.background)
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MeteorGlyph()
                            Column(Modifier.weight(1f)) {
                                Text(meteorPeakText(n, place), style = AppType.label, color = appColors.text)
                                Text(n.shower.name(), style = AppType.body.copy(fontSize = 14.sp), color = appColors.text)
                                Text(
                                    stringResource(R.string.sky_meteor_zhr_active, n.shower.zhrText(), n.shower.from.atYear(year).format(dayMonth), n.shower.to.atYear(year).format(dayMonth)),
                                    style = AppType.small,
                                    color = appColors.muted,
                                )
                                Text(
                                    stringResource(R.string.sky_meteor_night, n.night.plusDays(1).format(dayMonth), meteorRadiantText(n, place)),
                                    style = AppType.small,
                                    color = appColors.muted,
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "source") {
            Column(Modifier.padding(start = 4.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.sky_meteor_source), style = AppType.small, color = appColors.muted)
            }
        }
    }
}

// ---- Clock and sun ----

@Composable
private fun minSec(minutes: Double): String {
    val total = abs(minutes * 60).roundToInt()
    return if (total >= 3600) stringResource(R.string.sky_h_min, total / 3600, total % 3600 / 60)
    else stringResource(R.string.sky_min_sec, total / 60, total % 60)
}

/** "10 min before 12:00", from the offset in minutes. */
@Composable
internal fun noonNote(offset: Double): String {
    val minutes = abs(offset).roundToInt()
    val amount = (if (minutes >= 60) stringResource(R.string.sun_day_length, minutes / 60, minutes % 60) else stringResource(R.string.sun_minutes, minutes)).replace(' ', '\u00A0')
    return when {
        minutes == 0 -> stringResource(R.string.sky_noon_exact)
        offset < 0 -> stringResource(R.string.sky_noon_before, amount)
        else -> stringResource(R.string.sky_noon_after, amount)
    }
}

/** Why the sun's highest point isn't at 12:00, part by part: folded out under that row of the day card. */
@Composable
internal fun NoonParts(date: LocalDate, place: SunPlace, ink: Color) {
    val c = remember(date, place) { SkyCalc.clock(date, place) }
    val faint = ink.copy(alpha = 0.75f)
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 8.dp)) {
        Text(noonNote(c.noonOffset), style = AppType.label.copy(fontSize = 15.sp), color = ink)
        @Composable
        fun Part(label: String, value: String) {
            HorizontalDivider(color = ink.copy(alpha = 0.12f), thickness = 1.dp, modifier = Modifier.padding(top = 12.dp))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, style = AppType.body.copy(fontSize = 15.sp), color = ink, modifier = Modifier.weight(1f))
                Text(value, style = AppType.numeric.copy(fontSize = 16.sp), color = ink, maxLines = 1)
            }
        }
        @Composable
        fun signed(minutes: Double) = stringResource(if (minutes < 0) R.string.sky_earlier else R.string.sky_later, minSec(minutes))
        Part(stringResource(R.string.sky_equation_of_time), signed(-c.equationOfTime))
        Part(stringResource(R.string.sky_place_in_zone), signed(c.place))
        if (c.summer != 0.0) Part(stringResource(R.string.sky_summer_time), signed(c.summer))
    }
}

// ---- The year's additions ----

/** The analemma: where the sun stands at 12:00 standard time on every day of the year, then the clock's and Earth's extremes. */
@Composable
internal fun YearSkyContent(year: Int, place: SunPlace, now: Long) {
    val data by produceState<YearSky?>(null, year, place) { value = withContext(Dispatchers.Default) { SkyCalc.year(year, place) } }
    val y = data ?: return
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val accent = palette.accent
    val tint = palette.tint(dark)
    val locale = LocalConfiguration.current.locales[0]
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.sky_analemma)
    val zone = place.zone
    val todayDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val labelStyle = AppType.small.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ink)
    val tickStyle = AppType.numeric.copy(fontSize = 11.sp, color = ink)
    val months = remember(locale) { (1..12).map { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.NARROW, locale) } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tint).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(description.uppercase(locale), style = AppType.overline, color = ink)
        val mean = remember(y) {
            // the circular mean, so a place whose sun passes due north doesn't wrap around
            val rad = y.analemma.map { Math.toRadians(it.azimuth) }
            (Math.toDegrees(atan2(rad.sumOf { sin(it) }, rad.sumOf { cos(it) })) + 360) % 360
        }
        val meanPoint = point8(mean)
        Canvas(Modifier.fillMaxWidth().height(300.dp).semantics { contentDescription = description }) {
            val offs = y.analemma.map { ((it.azimuth - mean + 540) % 360) - 180 }
            val minX = offs.min()
            val maxX = offs.max()
            val minA = y.analemma.minOf { it.altitude }
            val maxA = y.analemma.maxOf { it.altitude }
            val left = 40.dp.toPx()
            val right = size.width - 24.dp.toPx()
            val bottom = size.height - 24.dp.toPx()
            val top = 8.dp.toPx()
            fun px(off: Double) = (left + (off - minX) / (maxX - minX) * (right - left)).toFloat()
            fun py(a: Double) = (bottom - (a - minA) / (maxA - minA) * (bottom - top)).toFloat()
            // Altitude lines every 20°.
            var g = (floor(minA / 20) + 1) * 20
            while (g < maxA) {
                drawLine(ink.copy(alpha = 0.15f), Offset(left - 8.dp.toPx(), py(g)), Offset(size.width, py(g)), 1.dp.toPx())
                val m = measurer.measure(g.roundToInt().toString() + "°", tickStyle)
                drawText(m, topLeft = Offset(0f, py(g) - m.size.height / 2f))
                g += 20
            }
            val path = Path()
            y.analemma.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(px(offs[i]), py(p.altitude)) else path.lineTo(px(offs[i]), py(p.altitude))
            }
            path.close()
            drawPath(path, ink, style = Stroke(2.5.dp.toPx()))
            y.analemma.forEachIndexed { i, p ->
                if (p.date.dayOfMonth == 1) {
                    val x = px(offs[i])
                    val yy = py(p.altitude)
                    drawCircle(ink, 2.5.dp.toPx(), Offset(x, yy))
                    val m = measurer.measure(months[p.date.monthValue - 1], labelStyle)
                    val toRight = offs[i] >= (minX + maxX) / 2
                    drawText(m, topLeft = Offset(if (toRight) x + 8.dp.toPx() else x - 8.dp.toPx() - m.size.width, yy - m.size.height / 2f))
                }
            }
            y.analemma.indexOfFirst { it.date == todayDate }.takeIf { it >= 0 }?.let { i ->
                val c = Offset(px(offs[i]), py(y.analemma[i].altitude))
                drawCircle(tint, 10.dp.toPx(), c)
                drawCircle(accent, 7.dp.toPx(), c)
            }
            val m = measurer.measure(meanPoint, labelStyle)
            drawText(m, topLeft = Offset((left + right) / 2 - m.size.width / 2f, size.height - m.size.height.toFloat()))
        }
    }
    val dateFormat = rememberDateFormat("EEEdMMM")
    val clock = rememberClockFormat()
    data class Row4(val label: String, val date: String, val value: String)
    val rows = buildList {
        add(Row4(stringResource(R.string.sky_sun_ahead), y.ahead.first.format(dateFormat), minSec(y.ahead.second)))
        add(Row4(stringResource(R.string.sky_sun_behind), y.behind.first.format(dateFormat), minSec(y.behind.second)))
        y.perihelion?.let { (at, km) -> add(Row4(stringResource(R.string.sky_earth_near), at.atZone(zone).format(dateFormat) + " · " + clock(at, zone), stringResource(R.string.sky_million_km, oneDecimal(km / 1e6)))) }
        y.aphelion?.let { (at, km) -> add(Row4(stringResource(R.string.sky_earth_far), at.atZone(zone).format(dateFormat) + " · " + clock(at, zone), stringResource(R.string.sky_million_km, oneDecimal(km / 1e6)))) }
    }
    CardColumn(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(r.label, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
                    Text(r.date, style = AppType.small, color = appColors.muted)
                }
                Text(r.value, style = AppType.numeric.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1)
            }
            if (i < rows.lastIndex) HorizontalDivider(color = appColors.background)
        }
    }
}
