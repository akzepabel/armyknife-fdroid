package de.akzepabel.armyknife.tools.sun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.shredzone.commons.suncalc.MoonPosition
import org.shredzone.commons.suncalc.SunPosition

/** About twenty years ahead in central Europe: the moon's are seen far more often than the sun's. */
private fun listSize(body: EclipseBody) = if (body == EclipseBody.SUN) 8 else 16

/** The next two of the sun's or the moon's eclipses here worth going out for, in date order; opens the list. */
@Composable
internal fun EclipseCard(place: SunPlace, from: Instant, body: EclipseBody, onOpen: () -> Unit) {
    val next by produceState<List<EclipseItem>?>(null, place, from, body) {
        value = withContext(Dispatchers.Default) { EclipseCalc.next(place, from, body) }
    }
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMMyyyy"), locale) }
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)
            .pressable(label = stringResource(R.string.eclipse_open_worldwide), onClick = onOpen)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(if (body == EclipseBody.SUN) R.string.eclipse_solar_here else R.string.eclipse_lunar_here).uppercase(locale), style = AppType.overline, color = appColors.muted, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.eclipse_all), style = AppType.label, color = ink)
            Icon(AppIcons.Forward, null, Modifier.size(18.dp), tint = ink)
        }
        val list = next
        if (list == null) Text(stringResource(R.string.eclipse_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(vertical = 8.dp))
        else list.forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(color = appColors.background)
            // the countdown on a line of its own: beside the date it squeezed "34 %" apart
            EclipseRow(e, e.localVisibleAt.atZone(place.zone).format(dateFormat), appColors.text, below = untilText(from, e, place))
        }
    }
}

/** Every eclipse of the sun or the moon seen from the place, a card per year; a row opens to show its course. */
@Composable
internal fun ColumnScope.EclipseListContent(place: SunPlace, from: Instant, body: EclipseBody) {
    val events by produceState<List<EclipseItem>?>(null, place, from, body) {
        value = withContext(Dispatchers.Default) { EclipseCalc.visible(place, from, body).take(listSize(body)).toList() }
    }
    var open by rememberSaveable(place, from) { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val dayFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val clock = rememberClockFormat()
    val ink = ToolPalettes.Sun.ink(appColors.isDark)
    LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
        val list = events
        if (list == null) item { Text(stringResource(R.string.eclipse_finding), style = AppType.body, color = appColors.muted, modifier = Modifier.padding(4.dp)) }
        else list.groupBy { it.localVisibleAt.atZone(place.zone).year }.forEach { (year, items) ->
            item(key = "y$year") {
                Text(year.toString(), style = AppType.overline.copy(fontSize = 12.sp), color = ink, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp))
            }
            item(key = "c$year") {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp)) {
                    items.forEachIndexed { i, e ->
                        val key = "${e.body}${e.globalPeak.toEpochMilli()}"
                        if (i > 0) HorizontalDivider(color = appColors.background)
                        val color = when (e.localType) {
                            EclipseType.PENUMBRAL -> appColors.muted
                            EclipseType.TOTAL -> ink
                            else -> appColors.text
                        }
                        val label = stringResource(R.string.eclipse_event_details)
                        Box(Modifier.pressable(label = label) { open = if (open == key) null else key }) {
                            EclipseRow(e, e.localVisibleAt.atZone(place.zone).format(dayFormat), color) {
                                // the maximum, or when the sun or moon comes up or goes down if the maximum can't be seen
                                val (at, what) = when {
                                    e.localPeak != null -> e.localPeak to R.string.eclipse_maximum
                                    e.horizon != null -> e.horizon.at to horizonLabel(e.body, e.horizon.rises)
                                    else -> e.localVisibleAt to R.string.eclipse_maximum
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(clock(at, place.zone), style = AppType.numeric.copy(fontSize = 18.sp), color = color, maxLines = 1)
                                    Text(stringResource(what), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1)
                                }
                            }
                        }
                        if (open == key) EclipseCourse(e, place)
                    }
                }
            }
        }
        item(key = "source") {
            Text(stringResource(R.string.eclipse_source), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
        }
    }
}

/** The glyph, the date, what kind of eclipse and how much of it, [below] that in the Sun colour, and [trailing] on the right. */
@Composable
private fun EclipseRow(e: EclipseItem, date: String, color: Color, below: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EclipseGlyph(e, Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            Text(date, style = AppType.label.copy(fontSize = 16.sp), color = color)
            Text(whatText(e), style = AppType.small, color = appColors.muted)
            below?.let { Text(it, style = AppType.small, color = ToolPalettes.Sun.ink(appColors.isDark)) }
        }
        trailing()
    }
}

/** "Sun · partial · 34 % · total elsewhere" */
@Composable
private fun whatText(e: EclipseItem): String {
    val types = stringArrayResource(R.array.eclipse_types)
    val parts = mutableListOf(
        stringResource(if (e.body == EclipseBody.SUN) R.string.eclipse_solar_short else R.string.eclipse_lunar_short),
        types[e.localType.ordinal],
    )
    if (e.localCoverage != null && e.localType != EclipseType.TOTAL) parts += stringResource(R.string.eclipse_percent, percent(e.localCoverage))
    if (e.localType == EclipseType.PENUMBRAL) parts += stringResource(R.string.eclipse_faint)
    if (e.body == EclipseBody.SUN && e.globalType != e.localType) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        // A town if one is within 500 km of the point of greatest eclipse, else its coordinates.
        val where = if (e.globalLat != null && e.globalLon != null) remember(e.globalLat, e.globalLon, locale) {
            val (town, km) = TownIndex.get(context).nearest(e.globalLat, e.globalLon)
            if (km <= 500) town.name(locale) else SunPlaces.shortCoordinates(e.globalLat, e.globalLon)
        } else null
        parts += if (where != null) stringResource(R.string.eclipse_elsewhere_at, types[e.globalType.ordinal], where)
        else stringResource(R.string.eclipse_elsewhere, types[e.globalType.ordinal])
    }
    return parts.joinToString(" · ")
}

private fun percent(fraction: Double): String {
    val p = (fraction.coerceIn(0.0, 1.0) * 100).roundToInt()
    return if (fraction > 0 && p == 0) "<1" else p.toString()
}

/** "in 9 months": days up to six weeks, then months up to two years, then years. */
@Composable
private fun untilText(from: Instant, e: EclipseItem, place: SunPlace): String {
    val days = ChronoUnit.DAYS.between(from.atZone(place.zone).toLocalDate(), e.localVisibleAt.atZone(place.zone).toLocalDate()).toInt()
    val months = (days / 30.44).roundToInt()
    val years = (days / 365.25).roundToInt()
    return when {
        days < 45 -> pluralStringResource(R.plurals.eclipse_in_days, days, days)
        months < 24 -> pluralStringResource(R.plurals.eclipse_in_months, months, months)
        else -> pluralStringResource(R.plurals.eclipse_in_years, years, years)
    }
}

private fun horizonLabel(body: EclipseBody, rises: Boolean) = when {
    body == EclipseBody.SUN && rises -> R.string.eclipse_sunrise
    body == EclipseBody.SUN -> R.string.eclipse_sunset
    rises -> R.string.eclipse_moonrise
    else -> R.string.eclipse_moonset
}

private fun stageLabel(e: EclipseItem, stage: EclipseStage): Int {
    val annular = e.localType == EclipseType.ANNULAR || e.globalType == EclipseType.ANNULAR
    return when (stage) {
        EclipseStage.PENUMBRAL_BEGIN -> R.string.eclipse_penumbral_begin
        EclipseStage.PARTIAL_BEGIN -> if (e.body == EclipseBody.SUN) R.string.eclipse_begins else R.string.eclipse_partial_begin
        EclipseStage.TOTAL_BEGIN -> if (annular) R.string.eclipse_annular_begin else R.string.eclipse_total_begin
        EclipseStage.PEAK -> R.string.eclipse_maximum
        EclipseStage.TOTAL_END -> if (annular) R.string.eclipse_annular_end else R.string.eclipse_total_end
        EclipseStage.PARTIAL_END -> if (e.body == EclipseBody.SUN) R.string.eclipse_ends else R.string.eclipse_partial_end
        EclipseStage.PENUMBRAL_END -> R.string.eclipse_penumbral_end
    }
}

private val copperLight = Color(0xFFA4502E)
private val copperDark = Color(0xFFC46A44)

/** The sun or moon as the eclipse leaves it at its height: covered by the share it gets here, a total lunar one copper. */
@Composable
private fun EclipseGlyph(e: EclipseItem, modifier: Modifier) {
    val dark = appColors.isDark
    val sunDisc = if (dark) Color(0xFFF1C76A) else Color(0xFFE8A028)
    val sunShade = if (dark) Color(0xFF3A3B40) else Color(0xFF2B2A30)
    val moonLit = if (dark) Color(0xFFE9E4D6) else Color(0xFFFFF4D6)
    val moonShadow = if (dark) Color(0xFF111214) else Color(0xFF3B3A44)
    val outline = if (dark) Color.Transparent else Color(0xFFC9C3B6)
    val coverage = e.localCoverage ?: e.globalCoverage ?: 0.3
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2 * 0.75f
        fun DrawScope.shadow(color: Color, radius: Float, offset: Double) = clipPath(Path().apply { addOval(Rect(c, r)) }) {
            drawCircle(color, radius, Offset(c.x - offset.toFloat() * r, c.y))
        }
        if (e.body == EclipseBody.SUN) when (e.localType) {
            EclipseType.TOTAL -> {
                drawCircle(sunShade, r, c)
                drawCircle(sunDisc, r * 1.2f, c, style = Stroke(2.dp.toPx()))
            }
            EclipseType.ANNULAR -> {
                drawCircle(sunDisc, r, c)
                drawCircle(sunShade, r * 0.85f, c)
            }
            else -> {
                drawCircle(sunDisc, r, c)
                shadow(sunShade, r * 1.03f, shadowOffset(coverage.coerceAtMost(0.98), 1.0, 1.03))
            }
        } else {
            when (e.localType) {
                EclipseType.TOTAL -> drawCircle(if (dark) copperDark else copperLight, r, c)
                EclipseType.PENUMBRAL -> {
                    drawCircle(moonLit, r, c)
                    drawCircle(moonShadow.copy(alpha = 0.18f), r, c)
                }
                else -> {
                    drawCircle(moonLit, r, c)
                    // the earth's shadow is much larger than the moon
                    shadow(moonShadow.copy(alpha = 0.85f), r * 1.73f, shadowOffset(coverage.coerceAtLeast(0.06), 1.0, 1.73))
                }
            }
            drawCircle(outline, r, c, style = Stroke(1.dp.toPx()))
        }
    }
}

/**
 * An opened row: the height of the sun or moon through the eclipse over the horizon, its phases as
 * bands, then every contact (those below the horizon greyed) with the rise or set in between.
 */
@Composable
private fun EclipseCourse(e: EclipseItem, place: SunPlace) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val clock = rememberClockFormat()
    val locale = LocalConfiguration.current.locales[0]
    val weekday = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEE"), locale) }
    val first = e.contacts.first().at
    val last = e.contacts.last().at
    val pad = (last.toEpochMilli() - first.toEpochMilli()) / 5
    val x0 = first.toEpochMilli() - pad
    val x1 = last.toEpochMilli() + pad
    // the true altitude: refraction would put a kink into the curve where it meets the horizon
    val curve = remember(e, place) {
        (0..80).map { i ->
            val at = Instant.ofEpochMilli(x0 + (x1 - x0) * i / 80).atZone(place.zone)
            if (e.body == EclipseBody.SUN) SunPosition.compute().on(at).at(place.lat, place.lon).execute().trueAltitude
            else MoonPosition.compute().on(at).at(place.lat, place.lon).execute().trueAltitude
        }
    }
    fun stage(s: EclipseStage) = e.contacts.firstOrNull { it.stage == s }?.at?.toEpochMilli()
    val grey = if (dark) Color(0xFFA0A0B4) else Color(0xFF3C3A44)
    val copper = if (dark) copperDark else copperLight
    val bands = if (e.body == EclipseBody.MOON) listOf(
        Triple(stage(EclipseStage.PENUMBRAL_BEGIN), stage(EclipseStage.PENUMBRAL_END), grey.copy(alpha = 0.08f)),
        Triple(stage(EclipseStage.PARTIAL_BEGIN), stage(EclipseStage.PARTIAL_END), grey.copy(alpha = 0.16f)),
        Triple(stage(EclipseStage.TOTAL_BEGIN), stage(EclipseStage.TOTAL_END), copper.copy(alpha = 0.3f)),
    ) else listOf(
        Triple(stage(EclipseStage.PARTIAL_BEGIN), stage(EclipseStage.PARTIAL_END), grey.copy(alpha = 0.14f)),
        Triple(stage(EclipseStage.TOTAL_BEGIN), stage(EclipseStage.TOTAL_END), grey.copy(alpha = 0.28f)),
    )
    val peak = e.contacts.first { it.stage == EclipseStage.PEAK }.at.toEpochMilli()
    val nightFill = if (dark) Color.Black.copy(alpha = 0.3f) else ink.copy(alpha = 0.08f)
    val tint = palette.tint(dark)
    val course = stringResource(R.string.eclipse_course)

    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = course }) {
            drawRect(tint)
            fun x(ms: Long) = (ms - x0).toFloat() / (x1 - x0) * size.width
            val top = maxOf(curve.max(), 8.0) + 6
            val bottom = minOf(curve.min(), -8.0) - 6
            fun y(a: Double) = ((top - a) / (top - bottom) * size.height).toFloat()
            bands.forEach { (from, to, color) -> if (from != null && to != null) drawRect(color, Offset(x(from), 0f), Size(x(to) - x(from), size.height)) }
            val horizon = y(0.0)
            drawRect(nightFill, Offset(0f, horizon), Size(size.width, size.height - horizon))
            drawLine(ink.copy(alpha = 0.5f), Offset(0f, horizon), Offset(size.width, horizon), 1.5.dp.toPx())
            val path = Path()
            curve.forEachIndexed { i, a -> if (i == 0) path.moveTo(i / 80f * size.width, y(a)) else path.lineTo(i / 80f * size.width, y(a)) }
            drawPath(path, ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val pk = Offset(x(peak), y(curve[((peak - x0) * 80 / (x1 - x0)).toInt().coerceIn(0, 80)]))
            drawCircle(tint, 10.dp.toPx(), pk)
            drawCircle(palette.accent, 7.dp.toPx(), pk)
        }

        val day = e.localVisibleAt.atZone(place.zone).toLocalDate()
        // a contact on the day before or after carries its weekday
        fun time(at: Instant) = clock(at, place.zone).let { if (at.atZone(place.zone).toLocalDate() == day) it else at.atZone(place.zone).format(weekday) + " " + it }
        data class Line(val at: Instant, val label: String, val note: String, val dot: Color, val strong: Boolean, val up: Boolean)
        val below = stringResource(R.string.eclipse_below_horizon)
        val lines = e.contacts.map { c ->
            val isPeak = c.stage == EclipseStage.PEAK
            val note = when {
                !c.above -> below
                isPeak -> listOfNotNull(
                    e.localCoverage?.takeIf { e.localType != EclipseType.TOTAL }?.let { stringResource(R.string.eclipse_percent, percent(it)) },
                    e.peakAltitude?.let { stringResource(R.string.eclipse_high, it.roundToInt()) },
                ).joinToString(" · ")
                else -> ""
            }
            val dot = when (c.stage) {
                EclipseStage.PEAK -> palette.accent
                EclipseStage.TOTAL_BEGIN, EclipseStage.TOTAL_END -> if (e.body == EclipseBody.MOON) copper else ink
                EclipseStage.PARTIAL_BEGIN, EclipseStage.PARTIAL_END -> grey.copy(alpha = 0.7f)
                else -> grey.copy(alpha = 0.3f)
            }
            Line(c.at, stringResource(stageLabel(e, c.stage)), note, dot, isPeak, c.above)
        } + listOfNotNull(e.horizon?.let { Line(it.at, stringResource(horizonLabel(e.body, it.rises)), "", Color.Transparent, false, true) })
        lines.sortedBy { it.at }.forEach { l ->
            val color = if (l.up) appColors.text else appColors.muted
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(l.dot))
                Text(l.label, style = if (l.strong) AppType.label.copy(fontSize = 15.sp) else AppType.body.copy(fontSize = 15.sp), color = color, modifier = Modifier.weight(1f))
                if (l.note.isNotEmpty()) Text(l.note, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1)
                Text(time(l.at), style = AppType.numeric.copy(fontSize = 16.sp), color = color, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 48.dp))
            }
        }
    }
}
