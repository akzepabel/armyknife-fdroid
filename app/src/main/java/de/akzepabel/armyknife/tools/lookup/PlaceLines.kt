package de.akzepabel.armyknife.tools.lookup

import android.location.Location
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.sun.TownIndex
import de.akzepabel.armyknife.tools.sun.point8
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Under the coordinates: how far and which way from the nearest town (offline), and the street address from
 * OpenStreetMap, looked up on a tap or, with the Settings switch on, by itself; again after each ~100 m.
 */
@Composable
internal fun PlaceLines(fix: Location, palette: ToolPalette = LookupPalette) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val towns by produceState<TownIndex?>(null) { value = withContext(Dispatchers.IO) { TownIndex.get(context) } }
    // The town list loads after the fix comes: hold its line, so nothing below jumps.
    if (towns == null) Text("", style = AppType.body)
    towns?.let { index ->
        val (town, km) = remember(index, fix.latitude, fix.longitude) { index.nearest(fix.latitude, fix.longitude) }
        val bearing = remember(town, fix.latitude, fix.longitude) {
            FloatArray(2).also { Location.distanceBetween(town.lat, town.lon, fix.latitude, fix.longitude, it) }[1].toDouble()
        }
        val name = town.name(locale) + (town.state(locale).takeIf { it.isNotEmpty() && it != town.name(locale) }?.let { ", $it" } ?: "")
        Text(
            if (km < 1) stringResource(R.string.emergency_near_at, name) else stringResource(R.string.emergency_near, km.roundToInt(), point8(bearing), name),
            style = AppType.body, color = appColors.text,
        )
    }

    val auto by LocationSettings.address.collectAsState()
    var asked by rememberSaveable { mutableStateOf(false) }
    val want = auto || asked
    val precise = !fix.hasAccuracy() || fix.accuracy <= 100f
    val cell = (fix.latitude * 1000).roundToInt() to (fix.longitude * 1000).roundToInt()
    var address by remember { mutableStateOf<StreetAddress?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(want, precise, cell) {
        if (!want || !precise) return@LaunchedEffect
        searching = true
        val found = ReverseGeocoder.lookup(context, fix.latitude, fix.longitude, locale.language)
        address = found
        failed = found == null
        searching = false
    }
    val small = AppType.small.copy(fontSize = 12.sp)
    val dark = appColors.isDark
    when {
        !want -> Text(
            stringResource(R.string.emergency_address_lookup), style = AppType.label, color = palette.ink(dark),
            modifier = Modifier.heightIn(min = 40.dp).pressable(label = stringResource(R.string.emergency_address_lookup)) { asked = true }.padding(vertical = 12.dp),
        )
        !precise && address == null -> Text(stringResource(R.string.emergency_address_inaccurate), style = small, color = appColors.muted)
        address != null -> address?.let { a ->
            Column {
                if (a.street.isNotEmpty()) Text(a.street, style = AppType.label.copy(fontSize = 16.sp), color = appColors.text)
                Text(a.place, style = AppType.label.copy(fontSize = 16.sp), color = appColors.text)
                Text(stringResource(R.string.emergency_address_source), style = small, color = appColors.muted)
            }
        }
        searching -> Text(stringResource(R.string.emergency_address_searching), style = small, color = appColors.muted)
        failed -> Text(stringResource(R.string.emergency_address_failed), style = small, color = appColors.muted)
    }
}

