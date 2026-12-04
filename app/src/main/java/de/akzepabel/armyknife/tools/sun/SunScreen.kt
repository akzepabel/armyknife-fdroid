package de.akzepabel.armyknife.tools.sun

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.worldclock.Cities
import de.akzepabel.armyknife.tools.worldclock.cityById
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.tools.worldclock.zoneShort
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.Collator
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.shredzone.commons.suncalc.MoonPhase

/** A place to compute for: coordinates and its zone. */
internal data class SunPlace(val lat: Double, val lon: Double, val zone: ZoneId)

/** Sun and moon times, eclipses, and the year at a glance for here or a chosen place. */
@Composable
fun SunScreen(onBack: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val placeId by SunStore.place.collectAsState()
    val lastHere by SunStore.lastHere.collectAsState()
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    var yearOffset by rememberSaveable { mutableIntStateOf(0) }
    // What's open over the two tabs: the year, the lists, the sun path, the clock; empty for the tabs themselves.
    var page by rememberSaveable { mutableStateOf("") }
    // Null until the place is known: then Night while the sun is down, else Day.
    var nightTab by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var onMap by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val here = placeId == SunStore.HERE
    val access = rememberLocationAccess()
    val fix = if (here) rememberGpsFix(access) else null
    LaunchedEffect(fix?.latitude, fix?.longitude, fix?.time) { fix?.let { SunStore.rememberHere(it.latitude, it.longitude, it.time) } }
    val place = if (here) {
        // Rounded to about 1 km: enough for sun times, and location jitter doesn't recompute the year.
        (fix?.let { Math.round(it.latitude * 100) / 100.0 to Math.round(it.longitude * 100) / 100.0 } ?: lastHere)
            ?.let { SunPlace(it.first, it.second, ZoneId.systemDefault()) }
    } else {
        // a town from the big list is read off the main thread; cities and map spots right away.
        // The initial value only counts on first composition, so set it again whenever the place changes.
        val chosen by produceState(SunPlaces.quickPosition(placeId), placeId) {
            value = SunPlaces.quickPosition(placeId) ?: withContext(Dispatchers.Default) { SunPlaces.position(context, placeId) }
        }
        chosen?.let { SunPlace(it.first, it.second, it.third) }
    }

    // Where the sun and moon maps are centred: Here exactly as the phone has it (and following it), not rounded.
    val centre = if (here) fix?.let { it.latitude to it.longitude } ?: place?.let { it.lat to it.lon } else place?.let { it.lat to it.lon }

    // The minute, so "now" on the curve and the greyed-out past move along.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }

    val nearFormat = stringResource(R.string.sun_near)
    val chosenName by produceState("", placeId, locale) {
        if (!here) value = withContext(Dispatchers.Default) { SunPlaces.name(context, placeId, locale) { nearFormat.format(it) } }
    }
    val placeName = if (here) stringResource(R.string.sun_here) else chosenName
    val zone = place?.zone ?: ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val date = today.plusDays(dayOffset.toLong())
    val eclipseFrom = if (date == today) Instant.ofEpochMilli(now / 300_000 * 300_000)
    else date.atStartOfDay(zone).toInstant()
    val nowAt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
    val sunDown = place?.let { SunCalc.altitude(nowAt, it.lat, it.lon) < SkyCalc.SUNSET_ALTITUDE } == true
    LaunchedEffect(place != null) { if (place != null && nightTab == null) nightTab = sunDown }
    val night = nightTab ?: sunDown
    // In the small hours "tonight" began yesterday evening, so stepping starts from that night.
    val nightDate = (if (sunDown && nowAt.hour < 12) today.minusDays(1) else today).plusDays(dayOffset.toLong())
    BackHandler(page.isNotEmpty()) { page = "" }
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val named = listOf(stringResource(R.string.worldclock_today), stringResource(R.string.worldclock_tomorrow), stringResource(R.string.worldclock_yesterday))
    val dayLabel = when (dayOffset) {
        0 -> named[0]
        1 -> named[1]
        -1 -> named[2]
        else -> date.format(dateFormat)
    }

    @Composable
    fun SubPage(title: String, body: @Composable androidx.compose.foundation.layout.ColumnScope.(SunPlace) -> Unit) {
        ToolScaffold(title, { page = "" }, header = { FitText(title, style = AppType.screenTitle, color = appColors.text, minSize = 12.sp, modifier = Modifier.weight(1f)) }, actions = { PlaceChip(placeName) { picking = true } }) {
            val p = place
            if (p == null) NeedLocation(access, onChoose = { picking = true }) else body(p)
        }
    }

    @Composable
    fun androidx.compose.foundation.layout.ColumnScope.Scrolling(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

    when (page) {
        "solar", "lunar" -> {
            val body = if (page == "solar") EclipseBody.SUN else EclipseBody.MOON
            SubPage(stringResource(if (page == "solar") R.string.eclipse_solar else R.string.eclipse_lunar)) { EclipseListContent(it, eclipseFrom, body) }
        }
        "year" -> {
            val year = today.year + yearOffset
            SubPage(stringResource(R.string.sun_the_year)) { p ->
                Scrolling {
                    StepperRow(
                        label = year.toString(),
                        onPrev = { yearOffset-- }, onLabel = { yearOffset = 0 }, onNext = { yearOffset++ },
                        prev = stringResource(R.string.sun_prev_year), next = stringResource(R.string.sun_next_year),
                    )
                    SunYearContent(year, p, now)
                }
            }
        }
        "path" -> SubPage(stringResource(R.string.sky_path)) { p ->
            val (lat, lon) = centre ?: (p.lat to p.lon)
            SkyPathContent(SkyBody.SUN, date, p, lat, lon, here, now, dayLabel) {
                StepperRow(
                    label = dayLabel,
                    onPrev = { dayOffset-- }, onLabel = { dayOffset = 0 }, onNext = { dayOffset++ },
                    prev = stringResource(R.string.sun_prev_day), next = stringResource(R.string.sun_next_day),
                )
            }
        }
        "moonpath" -> SubPage(stringResource(R.string.moon_path)) { p ->
            val (lat, lon) = centre ?: (p.lat to p.lon)
            val nightLabel = if (dayOffset == 0) stringResource(R.string.sun_tonight)
            else nightDate.format(dateFormat) + " – " + nightDate.plusDays(1).format(dateFormat)
            SkyPathContent(SkyBody.MOON, nightDate, p, lat, lon, here, now, nightLabel) {
                StepperRow(
                    label = nightLabel,
                    onPrev = { dayOffset-- }, onLabel = { dayOffset = 0 }, onNext = { dayOffset++ },
                    prev = stringResource(R.string.sky_prev_night), next = stringResource(R.string.sky_next_night),
                )
            }
        }
        "events" -> SubPage(stringResource(R.string.sky_events)) { SkyEventsContent(it, now) }
        "meteors" -> SubPage(stringResource(R.string.sky_meteors)) { MeteorListContent(it, now) }
        else -> {
            val res = LocalResources.current
            val clock = rememberClockFormat()
            ToolScaffold(
                stringResource(R.string.tool_sun), onBack,
                header = {
                    Segmented(
                        listOf(false, true),
                        night,
                        { nightTab = it; if (it != night) dayOffset = 0 },
                        { stringResource(if (it) R.string.sun_tab_night else R.string.sun_tab_day) },
                        modifier = Modifier.weight(1f),
                        height = 48.dp,
                    )
                },
                actions = { PlaceChip(placeName, maxWidth = 136.dp) { picking = true } },
            ) {
                Scrolling {
                    val nightLabel = if (dayOffset == 0) stringResource(R.string.sun_tonight)
                    else nightDate.format(dateFormat) + " – " + nightDate.plusDays(1).format(dateFormat)
                    StepperRow(
                        label = if (night) nightLabel else dayLabel,
                        onPrev = { dayOffset-- }, onLabel = { dayOffset = 0 }, onNext = { dayOffset++ },
                        prev = stringResource(if (night) R.string.sky_prev_night else R.string.sun_prev_day),
                        next = stringResource(if (night) R.string.sky_next_night else R.string.sun_next_day),
                    )
                    val p = place
                    if (p == null) {
                        NeedLocation(access, onChoose = { picking = true })
                    } else {
                        if (p.zone != ZoneId.systemDefault()) {
                            val zoneName = zoneShort(p.zone, Instant.ofEpochMilli(now), locale)
                            Text(stringResource(R.string.sun_zone, zoneName), style = AppType.small, color = appColors.muted)
                        }
                        if (night) NightTab(nightDate, p, now, eclipseFrom, onMoonPath = { page = "moonpath" }, onEvents = { page = "events" }, onMeteors = { page = "meteors" }, onLunar = { page = "lunar" })
                        else {
                            val day = remember(date, p) { SunCalc.day(date, p.zone, p.lat, p.lon) }
                            val yesterday = remember(date, p) { SunCalc.day(date.minusDays(1), p.zone, p.lat, p.lon) }
                            DayCard(day, yesterday, p, now, isToday = dayOffset == 0, share = { sunShareText(p, date, placeName, res, locale, clock) })
                            PhotoLightCard(day, now)
                            val sunNow = SunCalc.sunPosition(nowAt, p.lat, p.lon)
                            SkyLinkRow(
                                stringResource(R.string.sky_path),
                                if (sunNow.altitude > 0) stringResource(R.string.sky_sun_now, sunNow.altitude.roundToInt(), bearingText(sunNow.azimuth).substringBefore(' ')) else stringResource(R.string.sky_sun_now_down),
                                AppIcons.Compass,
                            ) { page = "path" }
                            SeasonCard(p, if (dayOffset == 0) nowAt else date.atStartOfDay(p.zone), today) {
                                yearOffset = date.year - today.year
                                page = "year"
                            }
                            EclipseCard(p, eclipseFrom, EclipseBody.SUN) { page = "solar" }
                        }
                    }
                }
            }
        }
    }
    if (picking) PlaceSheet(onPick = { SunStore.choose(it); picking = false }, onMap = { picking = false; onMap = true }, onDismiss = { picking = false })
    if (onMap) {
        BackHandler { onMap = false }
        SunMapPicker(
            place?.lat ?: 50.0, place?.lon ?: 10.0,
            onUse = { SunStore.choose(it); onMap = false },
            onBack = { onMap = false },
        )
    }
}

/** The place being shown, in the header; tap to choose another. */
@Composable
private fun PlaceChip(placeName: String, maxWidth: androidx.compose.ui.unit.Dp = 170.dp, onClick: () -> Unit) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    Row(
        // narrow enough that the screen's title or tabs always fit beside it
        Modifier.widthIn(max = maxWidth).heightIn(min = 44.dp).clip(CircleShape).background(appColors.surface)
            .pressable(label = stringResource(R.string.sun_choose_place), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(AppIcons.Pin, null, Modifier.size(16.dp), tint = palette.ink(dark))
        Text(placeName.ifEmpty { stringResource(R.string.sun_choose_place) }, style = AppType.button, color = palette.ink(dark), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Previous, the day or year in between (tap: back to now), next; the middle takes the width, so nothing moves while stepping. */
@Composable
private fun StepperRow(label: String, onPrev: () -> Unit, onLabel: () -> Unit, onNext: () -> Unit, prev: String, next: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircleIconButton(AppIcons.Back, prev, onPrev, size = 48.dp, iconSize = 18.dp, container = appColors.surface)
        // as tall as the buttons beside it, the label centred in it
        Box(
            Modifier.weight(1f).height(48.dp).clip(CircleShape).background(appColors.surface).pressable(label = label, onClick = onLabel).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            FitText(label, style = AppType.button, color = ToolPalettes.Sun.ink(appColors.isDark), minSize = 11.sp)
        }
        CircleIconButton(AppIcons.Forward, next, onNext, size = 48.dp, iconSize = 18.dp, container = appColors.surface)
    }
}

@Composable
private fun NeedLocation(access: de.akzepabel.armyknife.tools.LocationAccess, onChoose: () -> Unit) {
    val palette = ToolPalettes.Sun
    val network by LocationSettings.network.collectAsState()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            when {
                !access.allowed && access.denied -> stringResource(R.string.compass_position_denied)
                !access.allowed -> stringResource(if (network) R.string.sun_need_location_network else R.string.sun_need_location)
                !access.gpsOn -> stringResource(R.string.compass_position_gps_off)
                else -> stringResource(R.string.spot_searching)
            },
            style = AppType.body,
            color = appColors.text,
        )
        if (!access.allowed || !access.gpsOn) {
            PillButton(
                stringResource(when {
                    !access.allowed && access.denied -> R.string.camera_open_settings
                    !access.allowed -> R.string.sun_use_location
                    else -> R.string.compass_position_turn_on
                }),
                onClick = if (!access.allowed) access.request else access.openLocationSettings,
                icon = AppIcons.Pin,
                container = palette.accent,
                content = palette.onAccent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PillButton(
            stringResource(R.string.sun_choose_place),
            onClick = onChoose,
            container = palette.tint(appColors.isDark),
            content = palette.ink(appColors.isDark),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** "ESE 104°": a bearing as a 16-point direction and degrees. */
@Composable
internal fun bearingText(azimuth: Double): String {
    val points = stringArrayResource(R.array.compass_points_16)
    val deg = azimuth.roundToInt() % 360
    return points[((azimuth + 11.25) / 22.5).toInt() % 16] + " " + deg + "°"
}

/** "2 h 14 min", or "42 min" under an hour. */
@Composable
private fun untilText(d: Duration): String {
    val minutes = d.toMinutes().coerceAtLeast(0).toInt()
    return if (minutes >= 60) stringResource(R.string.sun_day_length, minutes / 60, minutes % 60) else stringResource(R.string.sun_minutes, minutes)
}

/** Golden and blue hour as bands on the curve: where the curve runs through them, that light is on. */
internal fun goldenBand(dark: Boolean) = if (dark) Color(0x38F1C76A) else Color(0x47E8A028)
internal fun blueBand(dark: Boolean) = if (dark) Color(0x4D6E96E6) else Color(0x38466EC8)

/**
 * The sun's height through the day as a curve over the horizon, with now marked and golden and blue
 * hour as bands; above it the time until the next sunrise or sunset (today), below rise and set with
 * where they happen, and the day length.
 */
@Composable
private fun DayCard(day: SunDay, yesterday: SunDay, place: SunPlace, now: Long, isToday: Boolean, share: () -> String = { "" }) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val clock = rememberClockFormat()
    val start = day.date.atStartOfDay(day.zone)
    val end = day.date.plusDays(1).atStartOfDay(day.zone)
    val dayMs = Duration.between(start, end).toMillis()
    // Every 15 minutes of that day; the curve only changes with the day and the place.
    val curve = remember(day.date, place) {
        (0..96).map { i -> SunCalc.altitude(start.plusSeconds(i * dayMs / 96 / 1000), place.lat, place.lon) }
    }
    val nowAlt = if (now in start.toInstant().toEpochMilli() until end.toInstant().toEpochMilli())
        SunCalc.altitude(ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), day.zone), place.lat, place.lon) else null
    val nightFill = if (dark) Color.Black.copy(alpha = 0.3f) else ink.copy(alpha = 0.08f)
    val curveLabel = stringResource(R.string.sun_curve)
    val golden = goldenBand(dark)
    val blue = blueBand(dark)
    val next = if (isToday) remember(now / 60_000, place) { SunCalc.nextSunEvent(ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), day.zone), place.lat, place.lon) } else null

    // the glyph in the card's corner shares the whole day; the countdown keeps clear of it
    Box {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (next != null) {
            val until = untilText(Duration.between(Instant.ofEpochMilli(now), next.at.toInstant()))
            Text(
                stringResource(if (next.rise) R.string.sun_countdown_rise else R.string.sun_countdown_set, until),
                style = AppType.label.copy(fontSize = 15.sp),
                color = ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 36.dp),
            )
        }
        Canvas(Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = curveLabel }) {
            // One scale all year: the top is the summer-solstice noon, so a winter day visibly
            // stays lower. The curve runs on below the horizon down to -30°; golden and blue
            // hour always stay in view.
            val top = maxOf(SunCalc.yearMaxAltitude(place.lat), 6.0) + 4
            val bottom = -30.0
            fun y(a: Double) = ((top - a) / (top - bottom) * size.height).toFloat()
            val horizon = y(0.0)
            drawRoundRect(nightFill, Offset(0f, horizon), Size(size.width, size.height - horizon), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
            drawRect(golden, Offset(0f, y(6.0)), Size(size.width, y(-4.0) - y(6.0)))
            drawRect(blue, Offset(0f, y(-4.0)), Size(size.width, y(-6.0) - y(-4.0)))
            val path = Path()
            curve.forEachIndexed { i, a ->
                val x = i / 96f * size.width
                if (i == 0) path.moveTo(x, y(a)) else path.lineTo(x, y(a))
            }
            clipRect { drawPath(path, ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)) }
            drawLine(ink.copy(alpha = 0.5f), Offset(0f, horizon), Offset(size.width, horizon), 1.5.dp.toPx())
            if (nowAlt != null) {
                val x = (now - start.toInstant().toEpochMilli()).toFloat() / dayMs * size.width
                drawCircle(palette.tint(dark), 12.dp.toPx(), Offset(x, y(nowAlt)))
                drawCircle(palette.accent, 9.dp.toPx(), Offset(x, y(nowAlt)))
            }
        }
        val (riseText, setText) = when {
            day.alwaysUp -> stringResource(R.string.sun_midnight_sun) to ""
            day.alwaysDown -> stringResource(R.string.sun_polar_night) to ""
            else -> (day.sun.up?.let { clock(it.toInstant(), day.zone) } ?: "—") to (day.sun.down?.let { clock(it.toInstant(), day.zone) } ?: "—")
        }
        val lengthText = when {
            day.alwaysUp -> stringResource(R.string.sun_all_day)
            day.alwaysDown -> stringResource(R.string.sun_no_sunrise)
            else -> stringResource(R.string.sun_day_length, day.dayLength.toHours().toInt(), (day.dayLength.toMinutes() % 60).toInt())
        }
        Row {
            Column(Modifier.alignBy(FirstBaseline), horizontalAlignment = Alignment.Start) {
                Text(riseText, style = AppType.numeric.copy(fontSize = 21.sp), color = ink, maxLines = 1)
                day.riseAzimuth?.let { Direction(it, R.string.sun_rises_at, ink) }
            }
            Text(lengthText, style = AppType.small, color = ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp).alignByBaseline())
            Column(Modifier.alignBy(FirstBaseline), horizontalAlignment = Alignment.End) {
                Text(setText, style = AppType.numeric.copy(fontSize = 21.sp), color = ink, maxLines = 1)
                day.setAzimuth?.let { Direction(it, R.string.sun_sets_at, ink) }
            }
        }
        val diff = (day.dayLength.toMinutes() - yesterday.dayLength.toMinutes()).toInt()
        Text(
            when {
                diff > 0 -> stringResource(R.string.sun_longer, diff)
                diff < 0 -> stringResource(R.string.sun_shorter, -diff)
                else -> stringResource(R.string.sun_same)
            },
            style = AppType.small,
            color = ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        DawnToDusk(day, place, now, ink)
    }
    ShareGlyph(tint = ink, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp), text = share)
    }
}

/**
 * Dawn to dusk, row by row, on the day card; times already past today are dimmed. The highest
 * point folds open to show why it isn't at 12:00.
 */
@Composable
private fun DawnToDusk(day: SunDay, place: SunPlace, now: Long, ink: Color) {
    val palette = ToolPalettes.Sun
    val clock = rememberClockFormat()
    val twilight = if (appColors.isDark) Color(0xFF8A8C9C) else Color(0xFF7A7C8E)
    data class TimeRow(val label: String, val at: ZonedDateTime?, val dot: Color, val strong: Boolean = false)
    val rows = listOf(
        TimeRow(stringResource(R.string.sun_astronomical_dawn), day.astronomical.up, twilight.copy(alpha = 0.5f)),
        TimeRow(stringResource(R.string.sun_nautical_dawn), day.nautical.up, twilight),
        TimeRow(stringResource(R.string.sun_civil_dawn), day.civil.up, Color(0xFFF1C76A)),
        TimeRow(stringResource(R.string.sun_rise), day.sun.up, palette.accent, true),
        TimeRow(stringResource(R.string.sun_noon, day.noonAltitude.roundToInt()), day.noon, palette.accent, true),
        TimeRow(stringResource(R.string.sun_set), day.sun.down, palette.accent, true),
        TimeRow(stringResource(R.string.sun_civil_dusk), day.civil.down, Color(0xFFF1C76A)),
        TimeRow(stringResource(R.string.sun_nautical_dusk), day.nautical.down, twilight),
        TimeRow(stringResource(R.string.sun_astronomical_dusk), day.astronomical.down, twilight.copy(alpha = 0.5f)),
    )
    val noonRow = rows[4]
    var noonOpen by rememberSaveable { mutableStateOf(false) }
    Column {
        rows.forEach { r ->
            HorizontalDivider(color = ink.copy(alpha = 0.12f), thickness = 1.dp)
            val past = r.at != null && r.at.toInstant().toEpochMilli() < now
            val color = if (past) ink.copy(alpha = 0.6f) else ink
            val timeText = r.at?.let { clock(it.toInstant(), day.zone) } ?: "—"
            val folds = r === noonRow && day.noon != null
            Row(
                // holding a row copies it: "Sunrise: 07:36"
                Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .holdToCopy(onClick = if (folds) ({ noonOpen = !noonOpen }) else null) { r.label + ": " + timeText }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(r.dot))
                Text(r.label, style = if (r.strong) AppType.label.copy(fontSize = 15.sp) else AppType.body.copy(fontSize = 15.sp), color = color, modifier = Modifier.weight(1f))
                Text(timeText, style = AppType.numeric.copy(fontSize = 16.sp), color = color, maxLines = 1)
                if (folds) Icon(if (noonOpen) AppIcons.ChevronUp else AppIcons.ChevronDown, null, Modifier.size(18.dp), tint = ink)
            }
            if (folds && noonOpen) NoonParts(day.date, place, ink)
        }
    }
}

/** The Night tab: the night on one axis, the moon, the planets, shooting stars, what's coming up and the moon's eclipses. */
@Composable
private fun NightTab(date: LocalDate, place: SunPlace, now: Long, eclipseFrom: Instant, onMoonPath: () -> Unit, onEvents: () -> Unit, onMeteors: () -> Unit, onLunar: () -> Unit) {
    // The last night stays up while the next is worked out, so stepping doesn't blink.
    val sky by produceState<SkyNight?>(null, date, place) {
        value = withContext(Dispatchers.Default) { SkyCalc.night(date, place) }
    }
    val n = sky
    if (n == null) {
        Text(stringResource(R.string.sky_finding), style = AppType.body, color = appColors.muted)
    } else {
        // One moment for the night's moon, so the chart's card and the Moon card agree on how much is lit.
        val moonAt = n.start.plus(Duration.ofHours(1)).atZone(place.zone)
        NightCard(n, place, remember(moonAt) { SunCalc.moon(moonAt).fraction })
        MoonCard(place, moonAt, n.moon)
        MoonPhasesCard(moonAt, place.lat < 0)
        val moonNow = remember(now / 60_000, place) { SunCalc.moonPosition(Instant.ofEpochMilli(now).atZone(place.zone), place.lat, place.lon) }
        SkyLinkRow(
            stringResource(R.string.moon_path),
            if (moonNow.altitude > 0) stringResource(R.string.moon_path_now, moonNow.altitude.roundToInt(), bearingText(moonNow.azimuth).substringBefore(' '))
            else stringResource(R.string.moon_path_now_down),
            AppIcons.Moon,
            onMoonPath,
        )
        PlanetCards(n, place)
    }
    MeteorCard(date, place, onMeteors)
    SkyEventsCard(place, now, onEvents)
    EclipseCard(place, eclipseFrom, EclipseBody.MOON, onLunar)
}

/** An arrow turned to [azimuth] (north up) and "ESE 104°". */
@Composable
private fun Direction(azimuth: Double, description: Int, color: Color) {
    val text = bearingText(azimuth)
    val label = stringResource(description, text)
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(AppIcons.ArrowUp, null, Modifier.size(14.dp).graphicsLayer { rotationZ = azimuth.toFloat() }, tint = color)
        Text(text, style = AppType.small, color = color, maxLines = 1)
    }
}

/** Blue and golden hour, morning and evening; a time span already over today is greyed out. */
@Composable
private fun PhotoLightCard(day: SunDay, now: Long) {
    val clock = rememberClockFormat()
    val locale = LocalConfiguration.current.locales[0]
    fun range(span: Span) = if (span.start == null || span.end == null) "—" else clock(span.start.toInstant(), day.zone) + "–" + clock(span.end.toInstant(), day.zone)
    val muted = appColors.muted
    val text = appColors.text
    fun color(span: Span) = if (span.end != null && span.end.toInstant().toEpochMilli() < now) muted else text
    val dark = appColors.isDark
    data class Light(val label: String, val dot: Color, val morning: Span, val evening: Span)
    val rows = listOf(
        Light(stringResource(R.string.sun_blue_hour), if (dark) Color(0xFF8AA8F0) else Color(0xFF5B7FD0), day.blueMorning, day.blueEvening),
        Light(stringResource(R.string.sun_golden_hour), Color(0xFFE8A028), day.goldenMorning, day.goldenEvening),
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.sun_photo_light).uppercase(locale), style = AppType.overline, color = appColors.muted, maxLines = 1)
        rows.forEach { r ->
            // Name on its own line, morning and evening side by side: fits at any font size.
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(r.dot))
                    Text(r.label, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
                }
                Row(Modifier.fillMaxWidth().padding(start = 20.dp)) {
                    LightTime(stringResource(R.string.sun_morning), range(r.morning), color(r.morning), Modifier.weight(1f))
                    LightTime(stringResource(R.string.sun_evening), range(r.evening), color(r.evening), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LightTime(label: String, time: String, color: Color, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = AppType.small, color = appColors.muted, maxLines = 1)
        FitText(time, style = AppType.numeric.copy(fontSize = 16.sp), color = color, minSize = 12.sp)
    }
}

/** The moon tonight; tapping it opens the same facts a planet shows, with its age and distance. */
@Composable
private fun MoonCard(place: SunPlace, at: ZonedDateTime, night: MoonNight) {
    val clock = rememberClockFormat()
    val phases = stringArrayResource(R.array.moon_phases)
    val moon = remember(at) { SunCalc.moon(at) }
    val name = phases[moon.phase.ordinal]
    val time = { m: SkyMoment? -> m?.let { clock(it.at, place.zone) } ?: "—" }
    var open by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().pressable(label = name) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MoonDisc(moon, place.lat < 0, Modifier.size(40.dp).semantics { contentDescription = name })
            Column(Modifier.weight(1f)) {
                Text(name, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
                Text(stringResource(R.string.moon_lit, (moon.fraction * 100).roundToInt()), style = AppType.small, color = appColors.muted)
            }
            Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, Modifier.size(20.dp), tint = appColors.muted)
        }
        if (open) {
            val km = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
            // day and month only, so "Nearest", the date and the distance share one line
            val dayFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"), locale) }
            @Composable
            fun distance(v: Double) = stringResource(R.string.sky_km, km.format(Math.round(v)))
            fun date(i: Instant) = i.atZone(place.zone).format(dayFormat)
            Column(Modifier.fillMaxWidth()) {
                Fact(stringResource(R.string.sky_rises), night.rise?.let { point8(it.azimuth) }.orEmpty(), time(night.rise))
                Fact(stringResource(R.string.sky_highest), night.highest?.let { stringResource(R.string.sky_high, it.altitude.roundToInt()) }.orEmpty(), time(night.highest))
                Fact(stringResource(R.string.sky_sets), night.set?.let { point8(it.azimuth) }.orEmpty(), time(night.set))
                Fact(stringResource(R.string.sky_moon_age), "", stringResource(R.string.sky_moon_days, oneDecimal(night.ageDays)))
                Fact(stringResource(R.string.sky_distance), "", distance(night.distanceKm))
                Fact(stringResource(R.string.sky_moon_nearest), date(night.nearest.first), distance(night.nearest.second))
                Fact(stringResource(R.string.sky_moon_farthest), date(night.farthest.first), distance(night.farthest.second))
                Fact(stringResource(R.string.sky_brightness), "", stringResource(R.string.sky_mag, oneDecimal(night.magnitude)))
                Fact(stringResource(R.string.sky_constellation), "", night.constellation)
            }
        } else {
            // Rise and set on their own line, so long phase names never break.
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.moon_rise, time(night.rise)), style = AppType.numeric.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1)
                Text(stringResource(R.string.moon_set, time(night.set)), style = AppType.numeric.copy(fontSize = 16.sp), color = appColors.text, maxLines = 1)
            }
        }
    }
}

/** The next solstice or equinox after [from], with the days to go and how its day length compares with [today]'s; opens the year. */
@Composable
private fun SeasonCard(place: SunPlace, from: ZonedDateTime, today: LocalDate, onOpen: () -> Unit) {
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val locale = LocalConfiguration.current.locales[0]
    val clock = rememberClockFormat()
    val season = remember(from.toLocalDate(), place) { SunCalc.nextSeason(from) }
    val names = stringArrayResource(if (place.lat < 0) R.array.sun_seasons_south else R.array.sun_seasons_north)
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val days = java.time.temporal.ChronoUnit.DAYS.between(from.toLocalDate(), season.at.toLocalDate()).toInt()
    val whenText = season.at.format(dateFormat) + " · " + clock(season.at.toInstant(), place.zone)
    val sub = if (days == 0) stringResource(R.string.sun_season_today, whenText)
    else androidx.compose.ui.res.pluralStringResource(R.plurals.sun_season_in, days, whenText, days)
    val seasonDate = season.at.toLocalDate()
    val diff = remember(seasonDate, today, place) {
        SunCalc.day(seasonDate, place.zone, place.lat, place.lon).dayLength.toMinutes() - SunCalc.day(today, place.zone, place.lat, place.lon).dayLength.toMinutes()
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)
            .pressable(label = stringResource(R.string.sun_the_year), onClick = onOpen).padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(palette.tint(dark)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Seasons, null, Modifier.size(22.dp), tint = palette.ink(dark))
        }
        Column(Modifier.weight(1f)) {
            Text(names[season.quarter], style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
            Text(sub, style = AppType.small, color = appColors.muted)
            // Nothing to compare when the solstice or equinox is today itself.
            if (seasonDate != today) {
                val change = untilText(Duration.ofMinutes(kotlin.math.abs(diff)))
                Text(
                    when {
                        diff > 0 -> stringResource(R.string.sun_season_longer, change)
                        diff < 0 -> stringResource(R.string.sun_season_shorter, change)
                        else -> stringResource(R.string.sun_season_same)
                    },
                    style = AppType.small,
                    color = appColors.muted,
                )
            }
        }
        // Just the chevron, so long names ("Wintersonnenwende") keep the line; "The year" is its label.
        Icon(AppIcons.Forward, null, Modifier.size(20.dp), tint = palette.ink(dark))
    }
}

/** The moon as seen: lit on the right while waxing in the north (on the left in the south). */
@Composable
internal fun MoonDisc(moon: Moon, south: Boolean, modifier: Modifier) {
    val darkPart = if (appColors.isDark) Color(0xFF2E3036) else Color(0xFFD9D5CC)
    val litPart = if (appColors.isDark) Color(0xFFE9E4D6) else Color(0xFFFFF4D6)
    val outline = if (appColors.isDark) Color.Transparent else Color(0xFFC9C3B6)
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(darkPart, r, c)
        val litRight = moon.waxing != south
        // The lit half, then the terminator: an ellipse that either darkens (crescent) or lights (gibbous) the middle.
        drawArc(litPart, if (litRight) -90f else 90f, 180f, true, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r))
        val w = kotlin.math.abs(1 - 2 * moon.fraction).toFloat() * r
        drawOval(if (moon.fraction < 0.5) darkPart else litPart, Offset(c.x - w, c.y - r), Size(2 * w, 2 * r))
        drawCircle(outline, r, c, style = Stroke(1.dp.toPx()))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceSheet(onPick: (String) -> Unit, onMap: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var query by rememberSaveable { mutableStateOf("") }
    val collator = remember(locale) { Collator.getInstance(locale) }
    val cities = remember(locale) { Cities.filter { it.id in CityCoordinates }.sortedWith(compareBy(collator) { it.name(locale) }) }
    val q = fold(query.trim())
    // typing: the world clock's cities by name or country, then every town over 15,000 (read off the main thread)
    val shown = if (q.isEmpty()) cities else cities.filter { fold(it.name(locale)).contains(q) || fold(it.name).contains(q) || fold(it.country(locale)).contains(q) }
    val towns by produceState(emptyList<Town>(), q) {
        value = if (q.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            val known = shown.map { fold(it.name(locale)) to it.country }.toSet()
            TownIndex.get(context).search(q).filterNot { (fold(it.name(locale)) to it.country) in known }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Text(stringResource(R.string.sun_choose_place), style = AppType.screenTitle, color = appColors.text, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        TextField(
            value = query,
            onValueChange = { query = it.take(40) },
            placeholder = { Text(stringResource(R.string.sun_search), style = AppType.body) },
            leadingIcon = { Icon(AppIcons.Magnifier, null, Modifier.size(20.dp), tint = appColors.muted) },
            singleLine = true,
            textStyle = AppType.body.copy(color = appColors.text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = appColors.background,
                unfocusedContainerColor = appColors.background,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = ToolPalettes.Sun.accent,
                focusedPlaceholderColor = appColors.muted,
                unfocusedPlaceholderColor = appColors.muted,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (q.isEmpty()) item { PlaceRow(stringResource(R.string.sun_here), null, AppIcons.Pin) { onPick(SunStore.HERE) } }
            item { PlaceRow(stringResource(R.string.sun_choose_on_map), null, AppIcons.WorldClock, onMap) }
            items(shown, key = { it.id }) { c -> PlaceRow(c.name(locale), c.country(locale), null) { onPick(c.id) } }
            items(towns, key = { "gn" + it.id }) { t -> PlaceRow(t.name(locale), t.sub(locale), null) { onPick(SunPlaces.townId(t)) } }
            item {
                Text(
                    stringResource(R.string.sun_places_credit),
                    style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaceRow(name: String, sub: String?, icon: androidx.compose.ui.graphics.vector.ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).pressable(label = name, onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = ToolPalettes.Sun.ink(appColors.isDark))
        Column(Modifier.weight(1f)) {
            Text(name, style = AppType.tileTitle.copy(fontSize = 16.sp), color = appColors.text)
            if (sub != null) Text(sub, style = AppType.small, color = appColors.muted)
        }
    }
}

/** The day's times at a place as text: place and date, dawn to dusk, day length, moonrise and moonset. */
private fun sunShareText(place: SunPlace, date: LocalDate, placeName: String, res: Resources, locale: Locale, clock: (Instant, ZoneId) -> String): String {
    val day = SunCalc.day(date, place.zone, place.lat, place.lon)
    fun t(at: ZonedDateTime?) = at?.let { clock(it.toInstant(), place.zone) } ?: "—"
    val dateText = date.format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale))
    val length = when {
        day.alwaysUp -> res.getString(R.string.sun_all_day)
        day.alwaysDown -> res.getString(R.string.sun_no_sunrise)
        else -> res.getString(R.string.sun_day_length, day.dayLength.toHours().toInt(), (day.dayLength.toMinutes() % 60).toInt())
    }
    return listOf(
        "$placeName, $dateText",
        res.getString(R.string.sun_astronomical_dawn) + ": " + t(day.astronomical.up),
        res.getString(R.string.sun_nautical_dawn) + ": " + t(day.nautical.up),
        res.getString(R.string.sun_civil_dawn) + ": " + t(day.civil.up),
        res.getString(R.string.sun_rise) + ": " + t(day.sun.up),
        res.getString(R.string.sun_noon, day.noonAltitude.roundToInt()) + ": " + t(day.noon),
        res.getString(R.string.sun_set) + ": " + t(day.sun.down),
        res.getString(R.string.sun_civil_dusk) + ": " + t(day.civil.down),
        res.getString(R.string.sun_nautical_dusk) + ": " + t(day.nautical.down),
        res.getString(R.string.sun_astronomical_dusk) + ": " + t(day.astronomical.down),
        length,
        res.getString(R.string.moon_rise, t(day.moonRise)) + " · " + res.getString(R.string.moon_set, t(day.moonSet)),
    ).joinToString("\n")
}

/**
 * The next main moon phases from [from]: folded, the next new and full moon; open, the next eight.
 * Full moons with their distance, supermoons named as commons-suncalc counts them.
 */
@Composable
private fun MoonPhasesCard(from: ZonedDateTime, south: Boolean) {
    val names = stringArrayResource(R.array.moon_phases)
    val clock = rememberClockFormat()
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val km = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
    var open by rememberSaveable { mutableStateOf(false) }
    val events = remember(from) { SunCalc.nextMoonPhases(from, 8) }
    val shown = if (open) events else events.filter { it.phase == MoonPhase.Phase.NEW_MOON || it.phase == MoonPhase.Phase.FULL_MOON }.take(2)
    val title = stringResource(R.string.moon_phases_next)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).pressable(label = title) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text, modifier = Modifier.weight(1f))
            Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, Modifier.size(20.dp), tint = appColors.muted)
        }
        shown.forEach { e ->
            HorizontalDivider(color = appColors.background)
            val fraction = when (e.phase) {
                MoonPhase.Phase.NEW_MOON -> 0.0
                MoonPhase.Phase.FULL_MOON -> 1.0
                else -> 0.5
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MoonDisc(Moon(fraction, e.phase, e.phase == MoonPhase.Phase.FIRST_QUARTER), south, Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(names[e.phase.ordinal], style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
                    if (e.phase == MoonPhase.Phase.FULL_MOON) {
                        val distance = stringResource(R.string.sky_km, km.format(Math.round(e.distanceKm)))
                        Text(
                            if (e.superMoon) stringResource(R.string.moon_supermoon, distance) else distance,
                            style = AppType.small,
                            color = if (e.superMoon) appColors.text else appColors.muted,
                            fontWeight = if (e.superMoon) FontWeight.Bold else null,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(e.at.format(dateFormat), style = AppType.numeric.copy(fontSize = 15.sp), color = appColors.text, maxLines = 1)
                    Text(clock(e.at.toInstant(), e.at.zone), style = AppType.small, color = appColors.muted, maxLines = 1)
                }
            }
        }
    }
}
