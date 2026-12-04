package de.akzepabel.armyknife.tools.sun

import android.hardware.GeomagneticField
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.compass.headingReadings
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.map.LandShapes
import de.akzepabel.armyknife.ui.map.OsmTiles
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Which body the page follows. */
internal enum class SkyBody { SUN, MOON }

/** A path for the legend and the map: the solstices, faint, one of them dashed. */
private class RefLine(val path: SkyCalc.SunDayPath, val dashed: Boolean, val title: String, val day: SunDay)

/** Everything worked out for the page: the path through the window, where it rises, sets and is highest. */
private class BodyPath(
    /** The slider's span: the sun's day, or the moon's lunar day around its pass. */
    val start: ZonedDateTime,
    val minutes: Int,
    val shown: SkyCalc.SunDayPath,
    /** The whole round, above and below the horizon: the sun's day, the moon's 24 h 50 min around its pass. */
    val full: SkyCalc.SunDayPath,
    val rise: SkyMoment?,
    val set: SkyMoment?,
    val highest: SkyMoment?,
    /** Sun only: the shown day's own numbers, for midnight sun and polar night. */
    val day: SunDay?,
    val refs: List<RefLine>,
)

/** Offline, the ring starts this many km from the place: wide enough for a few towns around it. */
private const val REGION_KM = 20.0
/** On the street map, the ring starts this many km out: a few streets around the place. */
private const val STREET_KM = 0.15
/** Towns are read once out to this far, so zooming out needs no new search. */
private const val TOWNS_KM = 600.0

/** The moon's centre on the horizon, refraction and its radius counted (as the moon times use). */
internal const val MOONSET_ALTITUDE = 0.125

private val SunRise = Color(0xFFF28A00)
private val SunYellow = Color(0xFFF2B705)
private val SunSet = Color(0xFFD9480F)
private val MoonRise = Color(0xFF9FB2EC)
private val MoonSet = Color(0xFF5E6CB8)
private val MoonPath = Color(0xFF7F8FD8)
private val MoonDisc = Color(0xFFE9ECF7)
/** The path and the body below the horizon. */
private val Hidden = Color(0xFF9A9A9A)

/**
 * The sun or the moon over the place, as sonnenverlauf.de draws it: from the middle, lines to where
 * it rises and sets and to where it stands at the chosen time, and its path around them (the rim is
 * the horizon, the middle straight up). Underneath, offline, the towns, coasts and borders around;
 * on request OpenStreetMap's street map. Both zoom with two fingers; a double tap goes back.
 *
 * [place] gives the times (Here rounded to about 1 km); [centreLat]/[centreLon] put the map where the
 * phone is. The sun's page covers [date] from midnight, the moon's the night from noon of [date].
 */
@Composable
internal fun ColumnScope.SkyPathContent(
    body: SkyBody, date: LocalDate, place: SunPlace, centreLat: Double, centreLon: Double, here: Boolean, now: Long, label: String,
    dayStepper: @Composable () -> Unit,
) {
    val moon = body == SkyBody.MOON
    val palette = ToolPalettes.Sun
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val accent = if (moon) MoonPath else palette.accent
    // the path, the ray and the disc while up: the sun in plain yellow
    val bodyColor = if (moon) MoonPath else SunYellow
    val riseColor = if (moon) MoonRise else SunRise
    val setColor = if (moon) MoonSet else SunSet
    val tint = palette.tint(dark)
    val surface = appColors.surface
    val muted = appColors.muted
    val context = LocalContext.current
    val view = LocalView.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = place.zone
    val dateLabel = rememberDateFormat("dMMM")
    val solsticeFormat = stringResource(R.string.sky_path_solstice)

    val data by produceState<BodyPath?>(null, body, date, place) {
        value = withContext(Dispatchers.Default) {
            if (moon) moonPath(date, place) else sunPath(date, place) { solsticeFormat.format(it.format(dateLabel)) }
        }
    }

    // Turning with the phone, so the picture lines up with the street.
    var compass by rememberSaveable { mutableStateOf(false) }
    val followCompass = compass && here
    var heading by remember { mutableFloatStateOf(0f) }
    if (followCompass) {
        LaunchedEffect(place) {
            val declination = GeomagneticField(place.lat.toFloat(), place.lon.toFloat(), 0f, System.currentTimeMillis()).declination
            headingReadings(context) { view.display?.rotation ?: 0 }.collect { heading = ((it.degrees + declination) % 360 + 360) % 360 }
        }
    }
    val turn = if (followCompass) heading else 0f

    // The time: now while it's in the span and the slider hasn't moved, else noon (sun) or the moon's highest.
    val windowStart = data?.start ?: date.atStartOfDay(zone)
    val windowMinutes = (data?.minutes ?: 24 * 60).coerceAtLeast(1)
    val nowOffset = ((now - windowStart.toInstant().toEpochMilli()) / 60_000).toInt()
    val nowInWindow = nowOffset in 0..windowMinutes
    var pinned by rememberSaveable(body, date) { mutableStateOf<Int?>(null) }
    val fallback = if (moon) data?.highest?.let { ((it.at.toEpochMilli() - windowStart.toInstant().toEpochMilli()) / 60_000).toInt() } ?: 0 else 12 * 60
    val minute = (pinned ?: if (nowInWindow) nowOffset else fallback).coerceIn(0, windowMinutes)
    val at = windowStart.plusMinutes(minute.toLong())
    val position = remember(at, place, body) {
        if (moon) SunCalc.moonPosition(at, place.lat, place.lon) else SunCalc.sunPosition(at, place.lat, place.lon)
    }
    val up = position.altitude > if (moon) MOONSET_ALTITUDE else SkyCalc.SUNSET_ALTITUDE

    // Offline: coasts and borders, and the towns around.
    val land by produceState<LandShapes?>(null) { value = withContext(Dispatchers.IO) { LandShapes.get(context) } }
    val towns by produceState(emptyList<Pair<Town, Offset>>(), centreLat, centreLon) {
        value = withContext(Dispatchers.Default) {
            TownIndex.get(context).towns
                .filter { distanceKm(centreLat, centreLon, it.lat, it.lon) in 0.3..TOWNS_KM }
                .sortedByDescending { it.population }
                .map { it to kmFrom(centreLat, centreLon, it.lat, it.lon) }
        }
    }

    // Online, on a tap or with the Settings switch: OpenStreetMap's tiles around the place.
    var street by rememberSaveable { mutableStateOf(LocationSettings.sunMap.value) }
    // How far out the rim is, in km: two fingers zoom, a double tap goes back.
    var rimKm by rememberSaveable(street) { mutableDoubleStateOf(if (street) STREET_KM else REGION_KM) }
    val kmRange = if (street) 0.02..8.0 else 0.5..400.0
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val rimPx = with(density) { minOf(canvasSize.width, canvasSize.height) / 2f - 30.dp.toPx() }.coerceAtLeast(1f)
    val metresPerPx = rimKm * 1000 / rimPx
    // The tile zoom whose pixels come closest to half the screen density, so the map's text stays readable.
    val worldMetres = OsmTiles.metresPerPixel(centreLat, 0)
    val tileZoom = (ln(worldMetres / (density.density / 2 * metresPerPx)) / ln(2.0)).roundToInt().coerceIn(2, 19)
    val tiles = remember(centreLat, centreLon) { mutableStateMapOf<Triple<Int, Int, Int>, ImageBitmap>() }
    var tilesFailed by remember { mutableStateOf(false) }
    LaunchedEffect(street, centreLat, centreLon, canvasSize, tileZoom) {
        if (!street || canvasSize == IntSize.Zero) return@LaunchedEffect
        tilesFailed = false
        tiles.keys.filter { it.first < tileZoom - 3 || it.first > tileZoom + 1 }.forEach { tiles.remove(it) }
        val (cx, cy) = OsmTiles.worldPixel(centreLat, centreLon, tileZoom)
        val scale = worldMetres / (1 shl tileZoom) / metresPerPx
        // half the diagonal, so turning with the compass never shows a gap
        val reach = hypot(canvasSize.width.toDouble(), canvasSize.height.toDouble()) / 2 / scale
        val xs = floor((cx - reach) / OsmTiles.SIZE).toInt()..floor((cx + reach) / OsmTiles.SIZE).toInt()
        val ys = floor((cy - reach) / OsmTiles.SIZE).toInt()..floor((cy + reach) / OsmTiles.SIZE).toInt()
        for (x in xs) for (y in ys) {
            val key = Triple(tileZoom, x, y)
            if (key in tiles) continue
            launch { OsmTiles.tile(context, tileZoom, x, y)?.let { tiles[key] = it } ?: run { tilesFailed = true } }
        }
    }

    val measurer = rememberTextMeasurer()
    val mapColors = sunMapColors()
    val clock = rememberClockFormat()
    val points = stringArrayResource(R.array.compass_points_16)
    val description = stringResource(if (moon) R.string.moon_path_map_desc else R.string.sky_path_map_desc)
    val attribution = stringResource(R.string.sky_path_attribution)

    // The map alone on the screen, with the time and the day under it.
    var full by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun MapBox(modifier: Modifier, fullscreen: Boolean) = Box(modifier.clip(RoundedCornerShape(28.dp)).background(tint)) {
            Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .semantics { contentDescription = description }
                    // Two fingers zoom; one finger is left to the page, so it still scrolls.
                    .pointerInput(street) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2) {
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f) rimKm = (rimKm / zoom).coerceIn(kmRange.start, kmRange.endInclusive)
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(street) { detectTapGestures(onDoubleTap = { rimKm = if (street) STREET_KM else REGION_KM }) },
            ) {
                val c = Offset(size.width / 2, size.height / 2)
                val rim = size.minDimension / 2 - 30.dp.toPx()
                val theta = Math.toRadians(-turn.toDouble())
                val cosT = cos(theta).toFloat()
                val sinT = sin(theta).toFloat()
                // east and north in px from the place, turned with the phone
                fun screen(east: Float, north: Float) = Offset(c.x + east * cosT + north * sinT, c.y + east * sinT - north * cosT)
                fun toward(azimuth: Double, r: Float) = Math.toRadians(azimuth).let { screen(r * sin(it).toFloat(), r * cos(it).toFloat()) }
                // Looking down on the sky's dome: its circles show as ellipses, the part below the horizon folds inside.
                fun polar(alt: Double, az: Double) = toward(az, (cos(Math.toRadians(alt)) * rim).toFloat())
                val pxPerKm = (rim / rimKm).toFloat()

                // The ground: the street map, or offline the land and the towns.
                if (street) {
                    drawRect(mapColors.land)
                    rotate(-turn, c) {
                        // the coarser tiles first, so they fill in while the sharper ones load
                        tiles.entries.sortedBy { it.key.first }.forEach { (k, img) ->
                            val (cx, cy) = OsmTiles.worldPixel(centreLat, centreLon, k.first)
                            val scale = (worldMetres / (1 shl k.first) / (1000.0 / pxPerKm)).toFloat()
                            val dx = ((k.second * OsmTiles.SIZE - cx) * scale).toFloat()
                            val dy = ((k.third * OsmTiles.SIZE - cy) * scale).toFloat()
                            val side = (OsmTiles.SIZE * scale).roundToInt() + 1
                            drawImage(img, dstOffset = IntOffset((c.x + dx).roundToInt(), (c.y + dy).roundToInt()), dstSize = IntSize(side, side), filterQuality = FilterQuality.Medium)
                        }
                    }
                    // a light veil, so the lines read over the map
                    drawRect(tint.copy(alpha = 0.25f))
                } else {
                    drawLand(land, centreLat, centreLon, mapColors.sea, mapColors.land, mapColors.border, pxPerKm, ::screen)
                    // keep names off the compass letters
                    val letters = listOf(0.0, 90.0, 180.0, 270.0).map { a ->
                        val p = toward(a, rim + 16.dp.toPx())
                        val r = 14.dp.toPx()
                        Rect(p.x - r, p.y - r, p.x + r, p.y + r)
                    }
                    val middle = 10.dp.toPx().let { r -> Rect(c.x - r, c.y - r, c.x + r, c.y + r) }
                    drawTowns(towns, locale, measurer, ink, surface, pxPerKm, letters + middle, ::screen)
                }

                // The sky over it: the horizon at the rim, 30° and 60° high inside.
                drawCircle(ink.copy(alpha = 0.55f), rim, c, style = Stroke(1.5.dp.toPx()))
                listOf(30, 60).forEach { a -> drawCircle(ink.copy(alpha = 0.25f), cos(Math.toRadians(a.toDouble())).toFloat() * rim, c, style = Stroke(1.dp.toPx())) }
                listOf(0, 4, 8, 12).forEach { i ->
                    val m = measurer.measure(points[i], AppType.numeric.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink, shadow = Shadow(surface, blurRadius = 6f)))
                    val p = toward(i * 22.5, rim + 16.dp.toPx())
                    drawText(m, topLeft = Offset(p.x - m.size.width / 2f, p.y - m.size.height / 2f))
                }

                val d = data
                val threshold = if (moon) MOONSET_ALTITUDE else SkyCalc.SUNSET_ALTITUDE
                if (d != null) {
                    // the hidden half first and light, so the visible half lies on top
                    drawPathLine(d.full, threshold, Hidden, 1.5.dp.toPx(), dashed = false, halo = surface, polar = ::polar, below = true)
                    d.refs.forEach { drawPathLine(it.path, threshold, ink.copy(alpha = 0.7f), 2.dp.toPx(), it.dashed, surface, ::polar) }
                    drawPathLine(d.shown, threshold, bodyColor, 3.5.dp.toPx(), dashed = false, halo = surface, polar = ::polar)
                    // A dot for each hour on the path, a number every third.
                    val hourStyle = AppType.numeric.copy(fontSize = 11.sp, color = ink, shadow = Shadow(surface, blurRadius = 6f))
                    for (i in d.shown.times.indices) {
                        val t = Instant.ofEpochMilli(d.shown.times[i]).atZone(zone)
                        if (t.minute != 0 || d.shown.altitude[i] < 0) continue
                        val o = polar(d.shown.altitude[i], d.shown.azimuth[i])
                        drawCircle(surface, 4.dp.toPx(), o)
                        drawCircle(bodyColor, 2.5.dp.toPx(), o)
                        if (t.hour % 3 == 0) {
                            val m = measurer.measure(t.hour.toString(), hourStyle)
                            drawText(m, topLeft = Offset(o.x - m.size.width / 2f, o.y - m.size.height - 4.dp.toPx()))
                        }
                    }
                    // Rays from the place to where it rises and sets, out past the rim.
                    val far = size.maxDimension
                    d.rise?.let { drawRay(c, toward(it.azimuth, far), riseColor, surface) }
                    d.set?.let { drawRay(c, toward(it.azimuth, far), setColor, surface) }
                }
                val o = polar(position.altitude, position.azimuth)
                if (up) {
                    drawRay(c, toward(position.azimuth, size.maxDimension), bodyColor, surface)
                    drawCircle(surface, 12.dp.toPx(), o)
                    drawCircle(if (moon) MoonDisc else bodyColor, 9.dp.toPx(), o)
                    if (moon) drawCircle(bodyColor, 9.dp.toPx(), o, style = Stroke(2.dp.toPx()))
                } else {
                    // below the horizon: where it is on the hidden half, grey and without a ray
                    drawCircle(surface.copy(alpha = 0.7f), 9.dp.toPx(), o)
                    drawCircle(Hidden, 7.dp.toPx(), o)
                }
                drawCircle(surface, 7.dp.toPx(), c)
                drawCircle(ink, 4.5.dp.toPx(), c)

                drawScaleBar(1000.0 / pxPerKm, measurer, ink, surface)
                if (street) {
                    val m = measurer.measure(attribution, AppType.small.copy(fontSize = 10.sp, color = ink))
                    val pad = 6.dp.toPx()
                    val tl = Offset(size.width - m.size.width - 2 * pad - 12.dp.toPx(), size.height - m.size.height - 2 * pad - 10.dp.toPx())
                    drawRoundRect(surface.copy(alpha = 0.85f), tl, Size(m.size.width + 2 * pad, m.size.height + 2 * pad), CornerRadius(pad))
                    drawText(m, topLeft = tl + Offset(pad, pad))
                }
            }
            CircleIconButton(
                if (fullscreen) AppIcons.Close else AppIcons.Expand,
                stringResource(if (fullscreen) R.string.sky_path_fullscreen_close else R.string.sky_path_fullscreen),
                { full = !fullscreen },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                size = 40.dp,
                iconSize = 18.dp,
                container = surface.copy(alpha = 0.85f),
                content = ink,
            )
    }

    @Composable
    fun TimeControls() {
        // The time of day.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(clock(at.toInstant(), zone), style = AppType.numeric.copy(fontSize = 21.sp), color = appColors.text, maxLines = 1, modifier = Modifier.widthIn(min = 56.dp))
            val sliderLabel = stringResource(R.string.sky_path_time)
            Slider(
                minute.toFloat(), { pinned = ((it / 5).roundToInt() * 5).coerceIn(0, windowMinutes) },
                valueRange = 0f..windowMinutes.toFloat(),
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = surface),
                modifier = Modifier.weight(1f).semantics { contentDescription = sliderLabel },
            )
            if (nowInWindow && pinned != null) ChoiceChip(stringResource(R.string.sky_path_now), false, { pinned = null })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (up) bodyColor else Hidden))
            val where = when {
                up && moon -> stringResource(R.string.moon_path_moon, position.altitude.roundToInt(), bearingText(position.azimuth))
                up -> stringResource(R.string.sky_path_sun, position.altitude.roundToInt(), bearingText(position.azimuth))
                moon -> stringResource(R.string.moon_path_moon_down)
                else -> stringResource(R.string.sky_path_sun_down)
            }
            Text(where, style = AppType.body, color = appColors.text)
        }
    }

    if (full) {
        Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Column(
                Modifier.fillMaxSize().background(appColors.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MapBox(Modifier.weight(1f).fillMaxWidth(), fullscreen = true)
                TimeControls()
                dayStepper()
            }
        }
    }

    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        dayStepper()
        // under the full-screen map only a space, so the two never draw at once
        if (full) Box(Modifier.fillMaxWidth().aspectRatio(1f)) else MapBox(Modifier.fillMaxWidth().aspectRatio(1f), fullscreen = false)
        TimeControls()

        // The map, and turning with the phone.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(
                stringResource(if (street) R.string.sky_path_map_off else R.string.sky_path_map_on),
                { street = !street },
                icon = AppIcons.Pin,
                container = surface,
                content = ink,
                height = 48.dp,
                modifier = Modifier.weight(1f),
            )
            CircleIconButton(
                AppIcons.Compass,
                stringResource(R.string.sky_follow_compass),
                { if (here) compass = !compass },
                size = 48.dp,
                iconSize = 24.dp,
                container = if (followCompass) accent else surface,
                content = when {
                    followCompass -> palette.onAccent
                    here -> ink
                    else -> muted
                },
            )
        }
        val note = when {
            street && tilesFailed && tiles.isEmpty() -> stringResource(R.string.sky_path_map_failed)
            !here && compass -> stringResource(R.string.sky_compass_here_only)
            followCompass -> stringResource(R.string.sky_compass_on)
            else -> null
        }
        note?.let { Text(it, style = AppType.small, color = muted, modifier = Modifier.padding(horizontal = 4.dp)) }

        // What the lines are.
        val d = data
        if (d != null) {
            @Composable
            fun timeAndWay(m: SkyMoment?) = m?.let { clock(it.at, zone) + " · " + bearingText(it.azimuth) } ?: stringResource(if (moon) R.string.moon_path_none else R.string.sky_path_none)
            @Composable
            fun riseSet(day: SunDay) = when {
                day.alwaysUp -> stringResource(R.string.sky_path_no_set)
                day.alwaysDown -> stringResource(R.string.sky_path_no_rise)
                else -> stringResource(
                    R.string.sky_path_rise_set,
                    day.sun.up?.let { clock(it.toInstant(), zone) } ?: "—", day.riseAzimuth?.let { point8(it) } ?: "",
                    day.sun.down?.let { clock(it.toInstant(), zone) } ?: "—", day.setAzimuth?.let { point8(it) } ?: "",
                )
            }
            val pathValue = d.highest?.let { stringResource(R.string.sky_path_highest, it.altitude.roundToInt(), clock(it.at, zone)) }
                ?: d.day?.let { riseSet(it) }
                ?: stringResource(R.string.moon_path_not_up)
            val rows = buildList {
                add(Triple(LineKind.Rise, stringResource(if (moon) R.string.moon_path_rise else R.string.sky_path_rise), timeAndWay(d.rise)))
                add(Triple(LineKind.Set, stringResource(if (moon) R.string.moon_path_set else R.string.sky_path_set), timeAndWay(d.set)))
                add(Triple(LineKind.Shown, stringResource(if (moon) R.string.moon_path_day else R.string.sky_path_day, label), pathValue))
                d.refs.forEach { add(Triple(if (it.dashed) LineKind.Dashed else LineKind.Faint, it.title, riseSet(it.day))) }
                if (moon) add(Triple(LineKind.Disc, stringResource(R.string.moon_path_lit_title), stringResource(R.string.moon_path_lit, (SunCalc.moon(at).fraction * 100).roundToInt())))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
                rows.forEachIndexed { i, (kind, title, value) ->
                    if (i > 0) HorizontalDivider(color = appColors.background)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LineSample(kind, ink, bodyColor, riseColor, setColor)
                        Column(Modifier.weight(1f)) {
                            Text(title, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
                            Text(value, style = AppType.small, color = muted)
                        }
                    }
                }
            }
        }
        Text(
            stringResource(if (street) R.string.sky_path_source_street else R.string.sky_path_source_region),
            style = AppType.small, color = muted, modifier = Modifier.padding(horizontal = 4.dp),
        )

    }
}

/** The sun on [date] from midnight, with both coming solstices. */
private fun sunPath(date: LocalDate, place: SunPlace, solsticeTitle: (LocalDate) -> String): BodyPath {
    val zone = place.zone
    fun next(quarter: Int): LocalDate {
        val thisYear = SunCalc.season(date.year, quarter, zone).at.toLocalDate()
        return if (!thisYear.isBefore(date)) thisYear else SunCalc.season(date.year + 1, quarter, zone).at.toLocalDate()
    }
    fun day(d: LocalDate) = SunCalc.day(d, zone, place.lat, place.lon)
    val june = next(1)
    val december = next(3)
    val shownDay = day(date)
    val rise = shownDay.sun.up?.let { t -> shownDay.riseAzimuth?.let { SkyMoment(t.toInstant(), 0.0, it) } }
    val set = shownDay.sun.down?.let { t -> shownDay.setAzimuth?.let { SkyMoment(t.toInstant(), 0.0, it) } }
    val highest = shownDay.noon?.takeIf { shownDay.noonAltitude > 0 }?.let { SkyMoment(it.toInstant(), shownDay.noonAltitude, 180.0) }
    val shown = SkyCalc.sunDayPath(date, place)
    return BodyPath(
        date.atStartOfDay(zone), 24 * 60 - 1, shown, shown, rise, set, highest, shownDay,
        listOf(
            RefLine(SkyCalc.sunDayPath(june, place), false, solsticeTitle(june), day(june)),
            RefLine(SkyCalc.sunDayPath(december, place), true, solsticeTitle(december), day(december)),
        ),
    )
}

/**
 * The moon's pass across the sky in the night after [date]: of its times above the horizon, the one
 * most inside the dark (sunset to sunrise); with none in the dark (near new moon, when it is up by day),
 * the one nearest the night. Passes are searched from noon the day before to noon two days on, so the
 * chosen one has its own rise and set. Null-free: with no pass, an empty path over the night.
 */
private fun moonPath(date: LocalDate, place: SunPlace): BodyPath {
    val zone = place.zone
    val start = date.minusDays(1).atTime(12, 0).atZone(zone)
    val minutes = 72 * 60
    val t0 = start.toInstant().toEpochMilli()
    val altitude = DoubleArray(minutes + 1)
    val azimuth = DoubleArray(minutes + 1)
    for (i in 0..minutes) {
        val p = SunCalc.moonPosition(start.plusMinutes(i.toLong()), place.lat, place.lon)
        altitude[i] = p.altitude
        azimuth[i] = p.azimuth
    }
    val dusk = SunCalc.day(date, zone, place.lat, place.lon).sun.down ?: date.atTime(18, 0).atZone(zone)
    val dawn = SunCalc.day(date.plusDays(1), zone, place.lat, place.lon).sun.up ?: date.plusDays(1).atTime(6, 0).atZone(zone)
    val night = ((dusk.toInstant().toEpochMilli() - t0) / 60_000).toInt()..((dawn.toInstant().toEpochMilli() - t0) / 60_000).toInt()
    val pass = moonPass(altitude, night)
    val range = pass ?: night
    val n = range.last - range.first
    val times = LongArray(n + 1) { t0 + (range.first + it) * 60_000L }
    val alt = DoubleArray(n + 1) { altitude[range.first + it] }
    val az = DoubleArray(n + 1) { azimuth[range.first + it] }
    fun moment(i: Int) = SkyMoment(Instant.ofEpochMilli(t0 + i * 60_000L), altitude[i], azimuth[i])
    // a pass cut off by the edges of the 72 hours has no rise or set there
    val rise = pass?.first?.takeIf { it > 0 }?.let(::moment)
    val set = pass?.last?.takeIf { it < minutes }?.let(::moment)
    val highest = pass?.maxByOrNull { altitude[it] }?.let(::moment)
    // the whole round for the map: a lunar day (24 h 50 min) centred on the pass, or the pass if it is longer
    val round = maxOf(n, 24 * 60 + 50)
    val fullStart = start.plusMinutes((range.first + range.last) / 2L - round / 2)
    val fullPos = (0..round).map { SunCalc.moonPosition(fullStart.plusMinutes(it.toLong()), place.lat, place.lon) }
    val full = SkyCalc.SunDayPath(
        LongArray(round + 1) { fullStart.toInstant().toEpochMilli() + it * 60_000L },
        DoubleArray(round + 1) { fullPos[it].altitude },
        DoubleArray(round + 1) { fullPos[it].azimuth },
    )
    // the slider runs over the whole round too, so the moon can be followed below the horizon
    return BodyPath(fullStart, round, SkyCalc.SunDayPath(times, alt, az), full, rise, set, highest, null, emptyList())
}

/**
 * Of the moon's times above the horizon in [altitude] (one value a minute), the one most inside [night];
 * with none in it, the nearest to it. Null when the moon never rises.
 */
internal fun moonPass(altitude: DoubleArray, night: IntRange): IntRange? {
    val passes = mutableListOf<IntRange>()
    var from = -1
    for (i in altitude.indices) {
        val isUp = altitude[i] > MOONSET_ALTITUDE
        if (isUp && from < 0) from = i
        if ((!isUp || i == altitude.lastIndex) && from >= 0) { passes += from..(if (isUp) i else i - 1); from = -1 }
    }
    fun overlap(r: IntRange) = (minOf(r.last, night.last) - maxOf(r.first, night.first)).coerceAtLeast(0)
    fun gap(r: IntRange) = maxOf(night.first - r.last, r.first - night.last, 0)
    return passes.filter { overlap(it) > 0 }.maxByOrNull(::overlap) ?: passes.minByOrNull(::gap)
}

private enum class LineKind { Rise, Set, Shown, Faint, Dashed, Disc }

/** The line's look in the legend, as on the map. */
@Composable
private fun LineSample(kind: LineKind, ink: Color, accent: Color, rise: Color, set: Color) {
    Canvas(Modifier.size(28.dp, 14.dp)) {
        val y = size.height / 2
        if (kind == LineKind.Disc) {
            drawCircle(MoonDisc, 6.dp.toPx(), Offset(size.width / 2, y))
            drawCircle(accent, 6.dp.toPx(), Offset(size.width / 2, y), style = Stroke(2.dp.toPx()))
            return@Canvas
        }
        val (color, width) = when (kind) {
            LineKind.Rise -> rise to 3.dp.toPx()
            LineKind.Set -> set to 3.dp.toPx()
            LineKind.Shown -> accent to 3.5.dp.toPx()
            else -> ink.copy(alpha = 0.7f) to 2.dp.toPx()
        }
        val dash = if (kind == LineKind.Dashed) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())) else null
        drawLine(color, Offset(2.dp.toPx(), y), Offset(size.width - 2.dp.toPx(), y), width, cap = StrokeCap.Round, pathEffect = dash)
    }
}

/** A spot's distance from the centre in km: east and north. */
private fun kmFrom(lat0: Double, lon0: Double, lat: Double, lon: Double) =
    Offset(((lon - lon0) * 111.32 * cos(Math.toRadians(lat0))).toFloat(), ((lat - lat0) * 110.57).toFloat())

/** Natural Earth's land around the centre, sea where there is none; borders as thin lines. */
private fun DrawScope.drawLand(
    land: LandShapes?, lat0: Double, lon0: Double, sea: Color, ground: Color, border: Color, pxPerKm: Float, screen: (Float, Float) -> Offset,
) {
    if (land == null) { drawRect(ground); return }
    drawRect(sea)
    val reachKm = size.maxDimension / pxPerKm
    val dLat = reachKm / 110.57
    val dLon = reachKm / (111.32 * cos(Math.toRadians(lat0)))
    for (ring in land.rings) {
        var s = 90f; var n = -90f; var w = 180f; var e = -180f
        for (i in ring.lat.indices) {
            val la = ring.lat[i]; val lo = ring.lon[i]
            if (la < s) s = la; if (la > n) n = la; if (lo < w) w = lo; if (lo > e) e = lo
        }
        if (n < lat0 - dLat || s > lat0 + dLat || e < lon0 - dLon || w > lon0 + dLon) continue
        val path = Path()
        for (i in ring.lat.indices) {
            val k = kmFrom(lat0, lon0, ring.lat[i].toDouble(), ring.lon[i].toDouble())
            val p = screen(k.x * pxPerKm, k.y * pxPerKm)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        drawPath(path, ground)
        drawPath(path, border, style = Stroke(1.dp.toPx()))
    }
}

/**
 * The towns in view as dots with their names, the bigger first; a town whose name would cover another
 * (or a compass letter) is left out, and at most 40 are drawn.
 */
private fun DrawScope.drawTowns(
    towns: List<Pair<Town, Offset>>, locale: java.util.Locale, measurer: TextMeasurer, ink: Color, halo: Color, pxPerKm: Float,
    keepClear: List<Rect>, screen: (Float, Float) -> Offset,
) {
    // quieter than the lines: the towns are only there to find one's way
    val style = AppType.small.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = ink.copy(alpha = 0.7f), shadow = Shadow(halo, blurRadius = 6f))
    val taken = keepClear.toMutableList()
    val reachKm = size.maxDimension / pxPerKm
    var drawn = 0
    for ((town, km) in towns) {
        if (drawn >= 40) break
        if (kotlin.math.abs(km.x) > reachKm || kotlin.math.abs(km.y) > reachKm) continue
        val p = screen(km.x * pxPerKm, km.y * pxPerKm)
        if (p.x < 0 || p.y < 0 || p.x > size.width || p.y > size.height) continue
        val m = measurer.measure(town.name(locale), style)
        val box = Rect(Offset(p.x - m.size.width / 2f, p.y + 4.dp.toPx()), Size(m.size.width.toFloat(), m.size.height.toFloat()))
        val dot = Rect(p.x - 4.dp.toPx(), p.y - 4.dp.toPx(), p.x + 4.dp.toPx(), p.y + 4.dp.toPx())
        if (taken.any { it.overlaps(box) || it.overlaps(dot) } || box.left < 0 || box.right > size.width || box.bottom > size.height) continue
        taken += box
        taken += dot
        drawn++
        drawCircle(halo, 3.5.dp.toPx(), p)
        drawCircle(ink.copy(alpha = 0.6f), 2.dp.toPx(), p)
        drawText(m, topLeft = box.topLeft)
    }
}

/** A path across the sky, above the horizon (or with [below], under it), on a halo so it reads over the map. */
private fun DrawScope.drawPathLine(
    p: SkyCalc.SunDayPath, threshold: Double, color: Color, width: Float, dashed: Boolean, halo: Color, polar: (Double, Double) -> Offset,
    below: Boolean = false,
) {
    val path = Path()
    var on = false
    for (i in p.times.indices step 5) {
        // the hidden part reaches one step over the horizon, so it meets the visible part without a gap
        val keep = if (below) p.altitude[i] < threshold || (i >= 5 && p.altitude[i - 5] < threshold) || (i + 5 < p.times.size && p.altitude[i + 5] < threshold)
            else p.altitude[i] >= threshold
        if (!keep) { on = false; continue }
        val o = polar(p.altitude[i], p.azimuth[i])
        if (on) path.lineTo(o.x, o.y) else path.moveTo(o.x, o.y)
        on = true
    }
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())) else null
    drawPath(path, halo.copy(alpha = 0.7f), style = Stroke(width + 3.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, pathEffect = dash))
}

private fun DrawScope.drawRay(from: Offset, to: Offset, color: Color, halo: Color) {
    drawLine(halo.copy(alpha = 0.7f), from, to, 6.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, from, to, 3.dp.toPx(), cap = StrokeCap.Round)
}

/** A bar of a round length (1, 2 or 5 times a power of ten) about a fifth of the width, bottom left. */
private fun DrawScope.drawScaleBar(metresPerPx: Double, measurer: TextMeasurer, ink: Color, halo: Color) {
    val target = size.width / 5 * metresPerPx
    val power = 10.0.pow(floor(log10(target)))
    val metres = listOf(1.0, 2.0, 5.0, 10.0).map { it * power }.last { it <= target }
    val px = (metres / metresPerPx).toFloat()
    val left = 16.dp.toPx()
    val y = size.height - 16.dp.toPx()
    drawLine(halo, Offset(left, y), Offset(left + px, y), 5.dp.toPx(), cap = StrokeCap.Round)
    drawLine(ink, Offset(left, y), Offset(left + px, y), 2.dp.toPx(), cap = StrokeCap.Round)
    val label = if (metres >= 1000) "${(metres / 1000).roundToInt()} km" else "${metres.roundToInt()} m"
    val m = measurer.measure(label, AppType.small.copy(fontSize = 11.sp, color = ink, shadow = Shadow(halo, blurRadius = 6f)))
    drawText(m, topLeft = Offset(left, y - m.size.height - 4.dp.toPx()))
}

