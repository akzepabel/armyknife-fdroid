package de.akzepabel.armyknife.tools.sun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.tools.worldclock.zoneShort
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.map.MapColors
import de.akzepabel.armyknife.ui.map.WorldMap
import de.akzepabel.armyknife.ui.map.rememberMapState
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Map colours in the Sun tool's warm tones. */
@Composable
internal fun sunMapColors(): MapColors {
    val dark = appColors.isDark
    return if (dark) {
        MapColors(Color(0xFF162230), Color(0xFF3A3326), Color(0xFF3A3326), Color(0xFF6B5D40), ToolPalettes.Sun.ink(true), ToolPalettes.Sun.accent)
    } else {
        MapColors(Color(0xFFD6E6EE), Color(0xFFF3E7C9), Color(0xFFF3E7C9), Color(0xFFB9A57A), ToolPalettes.Sun.ink(false), ToolPalettes.Sun.accent)
    }
}

/** A tapped spot: where, its nearest town and how far that is, and the zone there. */
data class Spot(val lat: Double, val lon: Double, val town: Town, val km: Double, val zone: ZoneId)

/**
 * Any spot on Earth: tap the map, see the nearest town (within 50 km) or the coordinates, plus
 * what [details] says about the spot, then [onUse] it. Starts at [startLat], [startLon]; the zone
 * comes from the nearest town (at sea, from the longitude).
 */
@Composable
fun SpotPicker(
    title: String,
    colors: MapColors,
    tint: Color,
    ink: Color,
    accent: Color,
    useLabel: String,
    startLat: Double,
    startLon: Double,
    onUse: (Spot) -> Unit,
    onBack: () -> Unit,
    details: @Composable (Spot) -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    // latitude stretched as at 40°, so mid-latitude countries keep their shape
    val map = rememberMapState(startLon, startLat, scale = 9f, refLat = 40.0)
    var spot by rememberSaveable { mutableStateOf(listOf(startLat, startLon)) }
    var viewSize by remember { mutableStateOf(Size.Zero) }
    val nearFormat = stringResource(R.string.sun_near)
    // the nearest town and its zone, off the main thread (the town list is big)
    val info by produceState<Spot?>(null, spot) {
        value = withContext(Dispatchers.Default) {
            val index = TownIndex.get(context)
            val (town, km) = index.nearest(spot[0], spot[1])
            Spot(spot[0], spot[1], town, km, ZoneId.of(index.zoneAt(spot[0], spot[1])))
        }
    }

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(28.dp)).onSizeChanged { viewSize = Size(it.width.toFloat(), it.height.toFloat()) }) {
            WorldMap(
                map, colors, Modifier.fillMaxSize(),
                pin = spot[0] to spot[1],
                onTap = { la, lo -> spot = listOf(la, lo) },
            )
            Text(
                stringResource(R.string.sun_map_hint),
                style = AppType.small,
                color = Color.White,
                // clear of the zoom buttons on the right
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 68.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x8C111214)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CircleIconButton(AppIcons.Plus, stringResource(R.string.sun_zoom_in), { map.zoom(2f, Offset(viewSize.width / 2, viewSize.height / 2), viewSize, viewSize.width / 360f) }, size = 44.dp, container = appColors.surface)
                CircleIconButton(AppIcons.Minus, stringResource(R.string.sun_zoom_out), { map.zoom(0.5f, Offset(viewSize.width / 2, viewSize.height / 2), viewSize, viewSize.width / 360f) }, size = 44.dp, container = appColors.surface)
            }
            Text(
                stringResource(R.string.sun_map_credit),
                style = AppType.small.copy(fontSize = 10.sp),
                color = if (appColors.isDark) Color(0x80FFFFFF) else Color(0x73000000),
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        val coords = SunPlaces.coordinates(spot[0], spot[1])
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tint).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val i = info
            val near = i != null && i.km <= 50
            Text(if (near) nearFormat.format(i!!.town.name(locale)) else coords, style = AppType.title.copy(fontSize = 18.sp), color = appColors.text)
            Text(
                when {
                    i == null -> coords
                    near -> i.town.countryName(locale) + " · " + coords
                    else -> stringResource(R.string.sun_nearest_town, i.town.name(locale), i.km.roundToInt())
                },
                style = AppType.small, color = ink,
            )
            if (i != null) details(i)
        }
        PillButton(
            useLabel,
            onClick = { info?.let(onUse) },
            container = accent,
            content = Color.White,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
        )
    }
}

/** Any spot on Earth for the Sun tool, with that day's sunrise and sunset there. */
@Composable
fun SunMapPicker(startLat: Double, startLon: Double, onUse: (String) -> Unit, onBack: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val clock = rememberClockFormat()
    SpotPicker(
        stringResource(R.string.sun_choose_on_map), sunMapColors(), ToolPalettes.Sun.tint(dark), ToolPalettes.Sun.ink(dark), ToolPalettes.Sun.accent,
        stringResource(R.string.sun_use_place), startLat, startLon,
        onUse = { onUse(SunPlaces.pointId(it.lat, it.lon, it.zone.id)) },
        onBack = onBack,
    ) { spot ->
        val day = remember(spot) { SunCalc.day(LocalDate.now(spot.zone), spot.zone, spot.lat, spot.lon) }
        val zone = zoneShort(spot.zone, Instant.now(), locale)
        val times = when {
            day.alwaysUp -> stringResource(R.string.sun_midnight_sun) + "   " + zone
            day.alwaysDown -> stringResource(R.string.sun_polar_night) + "   " + zone
            else -> "↑ " + (day.sun.up?.let { clock(it.toInstant(), spot.zone) } ?: "—") + "   ↓ " + (day.sun.down?.let { clock(it.toInstant(), spot.zone) } ?: "—") + "   " + zone
        }
        Text(times, style = AppType.numeric.copy(fontSize = 18.sp), color = appColors.text)
    }
}
