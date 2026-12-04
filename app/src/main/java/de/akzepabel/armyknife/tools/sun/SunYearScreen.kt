package de.akzepabel.armyknife.tools.sun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import de.akzepabel.armyknife.ui.components.Vibration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/**
 * The year at [place]: daylight day by day (sunrise to sunset, civil twilight around it, in clock
 * time, so summer time shows as a step), the extremes, and the solstices and equinoxes.
 */
@Composable
internal fun SunYearContent(year: Int, place: SunPlace, now: Long) {
    // A year is 730 sun computations: off the main thread, kept while the screen shows.
    // The last year stays up while the next one is computed, so nothing blinks.
    val data by produceState<SunYear?>(null, year, place) {
        value = withContext(Dispatchers.Default) { SunCalc.year(year, place.zone, place.lat, place.lon) }
    }
    YearChart(year, data, place, now)
    val y = data ?: return
    val locale = LocalConfiguration.current.locales[0]
    val clock = rememberClockFormat()
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val rangeFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"), locale) }
    data class Stat(val label: String, val date: String, val value: String)
    fun Spell.range(allYear: String) = if (days >= y.days.size) allYear else from.format(rangeFormat) + " – " + to.format(rangeFormat)
    fun length(d: java.time.Duration) = d.toMinutes().toInt()
    val allYear = stringResource(R.string.sun_all_year)
    val res = androidx.compose.ui.platform.LocalResources.current
    val stats = buildList {
        y.midnightSun?.let { add(Stat(res.getString(R.string.sun_midnight_sun), it.range(allYear), res.getQuantityString(R.plurals.sun_days, it.days, it.days))) }
        y.polarNight?.let { add(Stat(res.getString(R.string.sun_polar_night), it.range(allYear), res.getQuantityString(R.plurals.sun_days, it.days, it.days))) }
        y.longest?.let { (date, d) -> add(Stat(res.getString(R.string.sun_longest), date.format(dateFormat), res.getString(R.string.sun_day_length, length(d) / 60, length(d) % 60))) }
        y.shortest?.let { (date, d) -> add(Stat(res.getString(R.string.sun_shortest), date.format(dateFormat), res.getString(R.string.sun_day_length, length(d) / 60, length(d) % 60))) }
        fun at(label: Int, z: ZonedDateTime?) = z?.let { add(Stat(res.getString(label), it.format(dateFormat), clock(it.toInstant(), place.zone))) }
        at(R.string.sun_earliest_rise, y.earliestRise)
        at(R.string.sun_latest_rise, y.latestRise)
        at(R.string.sun_earliest_set, y.earliestSet)
        at(R.string.sun_latest_set, y.latestSet)
    }
    Rows(stats.map { Triple(it.label, it.date, it.value) }, now = null)
    val names = stringArrayResource(if (place.lat < 0) R.array.sun_seasons_south else R.array.sun_seasons_north)
    Rows(y.seasons.map { Triple(names[it.quarter], it.at.format(dateFormat), clock(it.at.toInstant(), place.zone)) }, now, y.seasons.map { it.at.toInstant().toEpochMilli() })
    YearSkyContent(year, place, now)
}

/** Label with its date underneath, the value on the right; rows whose time is before [now] greyed out. */
@Composable
private fun Rows(rows: List<Triple<String, String, String>>, now: Long?, times: List<Long> = emptyList()) {
    if (rows.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
        rows.forEachIndexed { i, (label, date, value) ->
            val past = now != null && times.getOrNull(i)?.let { it < now } == true
            val color = if (past) appColors.muted else appColors.text
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = AppType.label.copy(fontSize = 15.sp), color = color)
                    Text(date, style = AppType.small, color = appColors.muted)
                }
                Text(value, style = AppType.numeric.copy(fontSize = 16.sp), color = color, maxLines = 1)
            }
            if (i < rows.lastIndex) HorizontalDivider(color = appColors.background, thickness = 1.dp)
        }
    }
}

/**
 * Hours 0–24 down, the days of the year across; daylight light, civil twilight around it, today
 * marked. Press and drag to move the bar to any day: while held, that day's times show over the chart.
 */
@Composable
private fun YearChart(year: Int, data: SunYear?, place: SunPlace, now: Long) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val night = if (dark) Color.Black.copy(alpha = 0.45f) else ink.copy(alpha = 0.16f)
    val twilight = if (dark) Color(0x2EF1C76A) else Color.White.copy(alpha = 0.45f)
    val daylight = if (dark) Color(0x8CF1C76A) else Color.White
    val locale = LocalConfiguration.current.locales[0]
    val today = Instant.ofEpochMilli(now).atZone(place.zone).toLocalDate()
    val label = stringResource(R.string.sun_year_chart)
    // Where the finger is, 0..1 across the year; null when not pressed.
    var held by remember { mutableStateOf<Float?>(null) }
    // The overlay's size, so it centres on the bar and the bar starts below it.
    var cardSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val days = data?.days
    val heldDay = held?.let { f -> days?.let { it[(f * it.size).toInt().coerceIn(0, it.lastIndex)] } }
    LaunchedEffect(heldDay?.date?.monthValue) { if (heldDay != null) Vibration.tick() }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(start = 12.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(22.dp).height(220.dp), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(0, 6, 12, 18, 24).forEach { Text("$it", style = AppType.small.copy(fontSize = 11.sp), color = ink, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) }
            }
            BoxWithConstraints(Modifier.weight(1f).height(220.dp)) {
                val chartWidth = constraints.maxWidth.toFloat()
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = label }.pointerInput(Unit) {
                        // Press: the bar jumps under the finger and follows it; let go: back to today.
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            held = (down.position.x / size.width).coerceIn(0f, 1f)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                held = (change.position.x / size.width).coerceIn(0f, 1f)
                                change.consume()
                            }
                            held = null
                        }
                    },
                ) {
                    drawRoundRect(night, cornerRadius = CornerRadius(8.dp.toPx()))
                    val list = days ?: return@Canvas
                    val n = list.size
                    fun x(i: Int) = (i + 0.5f) / n * size.width
                    fun y(h: Double) = (h.coerceIn(0.0, 24.0) / 24.0 * size.height).toFloat()
                    fun band(top: (DaySpan) -> Double, bottom: (DaySpan) -> Double) = Path().apply {
                        list.forEachIndexed { i, d -> if (i == 0) moveTo(x(i), y(top(d))) else lineTo(x(i), y(top(d))) }
                        for (i in list.indices.reversed()) lineTo(x(i), y(bottom(list[i])))
                        close()
                    }
                    drawPath(band({ it.dawn }, { it.dusk }), twilight)
                    drawPath(band({ it.rise }, { it.set }), daylight)
                    for (h in listOf(6.0, 12.0, 18.0)) drawLine(ink.copy(alpha = 0.15f), Offset(0f, y(h)), Offset(size.width, y(h)), 1.dp.toPx())
                    val barDay = heldDay?.let { list.indexOf(it) } ?: if (today.year == year) today.dayOfYear - 1 else null
                    if (barDay != null) {
                        val bx = x(barDay)
                        val top = if (heldDay != null) cardSize.height + 8.dp.toPx() else 0f
                        drawLine(palette.accent, Offset(bx, top), Offset(bx, size.height), (if (heldDay != null) 3.5 else 2.5).dp.toPx())
                    }
                }
                if (heldDay != null) {
                    // At the top like a tooltip, centred on the bar (kept inside the chart); the bar hangs below it.
                    val barX = (days!!.indexOf(heldDay) + 0.5f) / days.size * chartWidth
                    val left = (barX - cardSize.width / 2f).coerceIn(0f, (chartWidth - cardSize.width).coerceAtLeast(0f))
                    DayOverlay(
                        heldDay, place,
                        Modifier.widthIn(max = 240.dp).onSizeChanged { cardSize = it }.offset { IntOffset(left.toInt(), 0) },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            (1..12).forEach { m ->
                Text(java.time.Month.of(m).getDisplayName(TextStyle.NARROW, locale), style = AppType.small.copy(fontSize = 11.sp), color = ink, maxLines = 1)
            }
        }
    }
}

/** The held day: its date, sunrise and sunset, day length and civil twilight. */
@Composable
private fun DayOverlay(day: DaySpan, place: SunPlace, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val clock = rememberClockFormat()
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMMM"), locale) }
    fun time(z: ZonedDateTime?) = z?.let { clock(it.toInstant(), place.zone) } ?: "—"
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(appColors.surface).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(day.date.format(dateFormat), style = AppType.label, color = appColors.text, maxLines = 1)
        Text(
            when {
                day.alwaysUp -> stringResource(R.string.sun_midnight_sun)
                day.alwaysDown -> stringResource(R.string.sun_polar_night)
                else -> stringResource(R.string.home_sun_times, time(day.sun.up), time(day.sun.down))
            },
            style = AppType.numeric.copy(fontSize = 16.sp),
            color = appColors.text,
            maxLines = 1,
        )
        if (!day.alwaysUp && !day.alwaysDown) {
            val minutes = day.length.toMinutes().toInt()
            Text(stringResource(R.string.sun_day_length, minutes / 60, minutes % 60), style = AppType.small, color = appColors.muted, maxLines = 1)
        }
        // Dawn and dusk each in time order (astronomical, nautical, civil in the morning; the reverse
        // in the evening), the deeper ones fainter: the order speaks for itself, no labels needed.
        Twilight(stringResource(R.string.sun_year_dawn), listOf(day.astronomical.up to 0.55f, day.nautical.up to 0.75f, day.civil.up to 1f), ::time)
        Twilight(stringResource(R.string.sun_year_dusk), listOf(day.civil.down to 1f, day.nautical.down to 0.75f, day.astronomical.down to 0.55f), ::time)
    }
}

@Composable
private fun Twilight(label: String, times: List<Pair<ZonedDateTime?, Float>>, time: (ZonedDateTime?) -> String) {
    Column(Modifier.padding(top = 2.dp)) {
        Text(label, style = AppType.small, color = appColors.muted, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            times.forEach { (at, alpha) ->
                Text(time(at), style = AppType.numeric.copy(fontSize = 15.sp), color = appColors.text.copy(alpha = alpha), maxLines = 1)
            }
        }
    }
}
