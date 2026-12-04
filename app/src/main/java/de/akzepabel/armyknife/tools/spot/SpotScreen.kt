package de.akzepabel.armyknife.tools.spot

import de.akzepabel.armyknife.ui.components.shareText
import de.akzepabel.armyknife.tools.compass.positionShareText
import android.content.ActivityNotFoundException
import android.content.Intent
import android.hardware.GeomagneticField
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.KeepScreenOn
import de.akzepabel.armyknife.tools.angleDelta
import de.akzepabel.armyknife.tools.LocationAccess
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.compass.headingReadings
import de.akzepabel.armyknife.tools.lookup.ReverseGeocoder
import de.akzepabel.armyknife.tools.lookup.StreetAddress
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Saved spots, newest first; one spot opens with an arrow back to it and "Navigate with…".
 * From the widget: [openId] opens that spot; [saveNow] saves here as soon as it has a fix.
 */
@Composable
fun SpotScreen(onBack: () -> Unit, openId: Long? = null, saveNow: Boolean = false) {
    KeepScreenOn()
    val context = LocalContext.current
    val spots by SpotStore.spots.collectAsState()
    var open by rememberSaveable(openId) { mutableStateOf(openId) }
    val access = rememberLocationAccess()
    val fix = rememberGpsFix(access)
    var pendingSave by rememberSaveable(saveNow) { mutableStateOf(saveNow) }
    val savedText = stringResource(R.string.spot_saved)
    LaunchedEffect(pendingSave, access.allowed) { if (pendingSave && !access.allowed && !access.denied) access.request() }
    LaunchedEffect(pendingSave, fix) {
        // Not from a coarse cached Wi-Fi or cell fix: it waits for one good to SAVE_ACCURACY.
        if (pendingSave && fix != null && goodToSave(fix)) {
            pendingSave = false
            Vibration.heavy()
            SpotStore.add(fix.latitude, fix.longitude, fix.accuracy)
            Toast.makeText(context, savedText, Toast.LENGTH_SHORT).show()
        }
    }
    val heading = rememberTrueHeading(fix)
    val steady = rememberSteadyPosition(fix)
    val current = open?.let { id -> spots.firstOrNull { it.savedAt == id } }
    BackHandler(current != null) { open = null }
    if (current != null) {
        SpotDetail(current, fix, steady, heading, onBack = { open = null }, onDeleted = { open = null })
    } else {
        SpotList(spots, access, fix, steady, heading, pendingSave, onBack, onOpen = { open = it.savedAt }, onSaveLater = { pendingSave = true })
    }
}

/**
 * Where the top of the phone points, in degrees from true north, or null without a compass. The
 * magnetometer gives magnetic north; the declination for here (from the fix) makes it true north,
 * as bearings between coordinates are.
 */
@Composable
private fun rememberTrueHeading(fix: Location?): Float? {
    val context = LocalContext.current
    val view = LocalView.current
    var magnetic by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        // Eased more than the Compass: the arrow should hold still in a hand, not track every tremor.
        headingReadings(context, smoothing = 0.05f) { view.display?.rotation ?: 0 }.collect { magnetic = it.degrees }
    }
    val declination = remember(fix?.latitude?.roundToInt(), fix?.longitude?.roundToInt()) {
        fix?.let { GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), it.altitude.toFloat(), System.currentTimeMillis()).declination } ?: 0f
    }
    return magnetic?.let { (it + declination + 360f) % 360f }
}

/** The fix eased over the last few, so the bearing doesn't swing with GPS scatter while standing. */
@Composable
private fun rememberSteadyPosition(fix: Location?): SteadyPosition? {
    var steady by remember { mutableStateOf<SteadyPosition?>(null) }
    LaunchedEffect(fix) {
        steady = fix?.let { steadyPosition(steady, it.latitude, it.longitude, it.accuracy) }
    }
    return steady ?: fix?.let { SteadyPosition(it.latitude, it.longitude) }
}

/** Distance in metres and initial bearing (degrees from true north) from [from] to [spot]. */
private fun way(from: SteadyPosition, spot: Spot): Pair<Float, Float> {
    val r = FloatArray(2)
    Location.distanceBetween(from.lat, from.lon, spot.lat, spot.lon, r)
    return r[0] to r[1]
}

/** "240 m", "1,2 km", "18 km"; feet and miles where people count in them. */
fun formatDistance(metres: Float, locale: Locale): String {
    if (locale.country in setOf("US", "LR", "MM")) {
        val feet = metres * 3.28084f
        return if (feet < 1000) String.format(locale, "%d ft", (feet / 10).roundToInt() * 10)
        else String.format(locale, if (feet < 52800) "%.1f mi" else "%.0f mi", feet / 5280)
    }
    return when {
        metres < 100 -> String.format(locale, "%d m", metres.roundToInt())
        metres < 1000 -> String.format(locale, "%d m", (metres / 10).roundToInt() * 10)
        metres < 10_000 -> String.format(locale, "%.1f km", metres / 1000)
        else -> String.format(locale, "%d km", (metres / 1000).roundToInt())
    }
}

@Composable
private fun spotName(spot: Spot) = spot.note.ifBlank { stringResource(R.string.spot_name, spot.number) }

/** "Today 14:05", "Yesterday 09:30", "Mon 12 Oct 09:30". */
@Composable
private fun savedWhen(spot: Spot): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val time = remember(locale) { android.text.format.DateFormat.getTimeFormat(context) }.format(Date(spot.savedAt))
    val day = Instant.ofEpochMilli(spot.savedAt).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> stringResource(R.string.spot_today, time)
        today.minusDays(1) -> stringResource(R.string.spot_yesterday, time)
        else -> {
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
            day.format(DateTimeFormatter.ofPattern(pattern, locale)) + " " + time
        }
    }
}

@Composable
private fun SpotList(spots: List<Spot>, access: LocationAccess, fix: Location?, steady: SteadyPosition?, heading: Float?, saving: Boolean, onBack: () -> Unit, onOpen: (Spot) -> Unit, onSaveLater: () -> Unit) {
    val palette = ToolPalettes.Spot
    val network by LocationSettings.network.collectAsState()
    ToolScaffold(stringResource(R.string.tool_spot), onBack, header = { HeaderTitle(stringResource(R.string.tool_spot)) }) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val canSave = access.allowed && access.gpsOn && fix != null
            if (spots.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.size(112.dp).clip(CircleShape).background(palette.tint(appColors.isDark)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Pin, null, Modifier.size(52.dp), tint = palette.ink(appColors.isDark))
                    }
                    Text(stringResource(R.string.spot_empty), style = AppType.title, color = appColors.text)
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(spots, key = { it.savedAt }) { spot ->
                        SpotCard(spot, steady, heading, onOpen = { onOpen(spot) }, modifier = Modifier.animateItem())
                    }
                    item {
                        Text(
                            stringResource(R.string.spot_hint),
                            style = AppType.small,
                            color = appColors.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                    }
                }
            }
            val status = when {
                !access.allowed -> if (access.denied) stringResource(R.string.compass_position_denied) else if (network) stringResource(R.string.compass_position_network) else ""
                !access.gpsOn -> stringResource(R.string.compass_position_gps_off)
                saving -> stringResource(R.string.spot_saving)
                fix == null -> stringResource(R.string.spot_searching)
                fix.provider == LocationManager.GPS_PROVIDER -> stringResource(R.string.spot_gps, fix.accuracy.roundToInt())
                else -> stringResource(R.string.compass_position_accuracy_short, fix.accuracy.roundToInt())
            }
            // The location status is about saving, so it sits right above the button.
            Text(status, style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            PillButton(
                stringResource(R.string.spot_save),
                onClick = {
                    when {
                        !access.allowed -> access.request()
                        !access.gpsOn -> access.openLocationSettings()
                        fix != null && goodToSave(fix) -> {
                            Vibration.heavy()
                            SpotStore.add(fix.latitude, fix.longitude, fix.accuracy)
                        }
                        // A coarse fix (cached, Wi-Fi, early GPS) would be off by hundreds of metres: wait.
                        else -> onSaveLater()
                    }
                },
                enabled = (canSave && !saving) || !access.allowed || !access.gpsOn,
                icon = AppIcons.Pin,
                container = palette.accent,
                content = palette.onAccent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpotCard(spot: Spot, steady: SteadyPosition?, heading: Float?, onOpen: () -> Unit, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val palette = ToolPalettes.Spot
    val dark = appColors.isDark
    val shape = RoundedCornerShape(28.dp)
    val name = spotName(spot)
    val removeLabel = stringResource(R.string.spot_remove, name)
    val w = steady?.let { way(it, spot) }
    SwipeToDismissBox(
        rememberSwipeToDismissBoxState(),
        modifier = modifier.semantics { customActions = listOf(CustomAccessibilityAction(removeLabel) { SpotStore.remove(spot.savedAt); true }) },
        enableDismissFromStartToEnd = false,
        onDismiss = { SpotStore.remove(spot.savedAt) },
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().clip(shape).background(appColors.surface2).padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Close, removeLabel, Modifier.size(24.dp), tint = appColors.muted)
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .clip(shape)
                .background(appColors.surface)
                .pressable(label = name, onClick = onOpen)
                .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(palette.tint(dark)), contentAlignment = Alignment.Center) {
                if (w != null) Arrow(w.second - (heading ?: 0f), palette.accent, Modifier.size(30.dp))
                else Icon(AppIcons.Pin, null, Modifier.size(26.dp), tint = palette.ink(dark))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = AppType.tileTitle, color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(savedWhen(spot), style = AppType.small, color = appColors.muted)
            }
            if (w != null) Text(formatDistance(w.first, locale), style = AppType.numeric.copy(fontSize = 21.sp), color = appColors.text, maxLines = 1, softWrap = false)
        }
    }
}

/** An arrow pointing [degrees] clockwise from the top, turning to it smoothly the short way round. */
@Composable
private fun Arrow(degrees: Float, color: Color, modifier: Modifier) {
    val turn = remember { floatArrayOf(degrees) }
    turn[0] += angleDelta(degrees, turn[0])
    val shown by animateFloatAsState(turn[0], spring(stiffness = Spring.StiffnessVeryLow), label = "arrow")
    Canvas(modifier.rotate(shown)) {
        val s = size.minDimension / 24f
        val path = Path().apply {
            moveTo(12f * s, 2.5f * s)
            lineTo(19f * s, 20f * s)
            lineTo(12f * s, 16f * s)
            lineTo(5f * s, 20f * s)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
private fun SpotDetail(spot: Spot, fix: Location?, steady: SteadyPosition?, heading: Float?, onBack: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val palette = ToolPalettes.Spot
    val dark = appColors.isDark
    val name = spotName(spot)
    val w = steady?.let { way(it, spot) }
    // Within the fix's own accuracy (at least 15 m) the arrow would only wander: you're there.
    val arrived = w != null && fix != null && w.first <= maxOf(15f, fix.accuracy)
    val navigateTitle = stringResource(R.string.spot_navigate)
    val noApp = stringResource(R.string.spot_no_app)
    val shareTitle = stringResource(R.string.compass_position_share)
    val directionLabel = stringResource(R.string.spot_direction)

    ToolScaffold(name, onBack, header = { HeaderTitle(name) }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val landscape = maxWidth > maxHeight
            val pointer = @Composable { m: Modifier ->
                Box(m.clip(CircleShape).background(appColors.surface), contentAlignment = Alignment.Center) {
                    when {
                        arrived -> Box(Modifier.fillMaxSize(0.6f).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Check, null, Modifier.fillMaxSize(0.5f), tint = palette.onAccent)
                        }
                        w != null -> Arrow(w.second - (heading ?: 0f), palette.accent, Modifier.fillMaxSize(0.66f).semantics { contentDescription = directionLabel })
                        else -> Icon(AppIcons.Pin, null, Modifier.fillMaxSize(0.4f), tint = palette.ink(dark))
                    }
                }
            }
            val info = @Composable {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    FitText(
                        when {
                            arrived -> stringResource(R.string.spot_there)
                            w != null -> formatDistance(w.first, locale)
                            else -> "—"
                        },
                        style = AppType.numeric.copy(fontSize = 56.sp, lineHeight = 66.sp),
                        color = appColors.text,
                        minSize = 32.sp,
                    )
                    Text(
                        listOfNotNull(savedWhen(spot), stringResource(R.string.compass_position_accuracy_short, spot.accuracy.roundToInt()), if (fix == null) stringResource(R.string.spot_searching) else null).joinToString(" · "),
                        style = AppType.label,
                        color = appColors.muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val controls = @Composable {
                var note by rememberSaveable(spot.savedAt) { mutableStateOf(spot.note) }
                TextField(
                    value = note,
                    onValueChange = { note = it.replace('\n', ' ').take(NOTE_MAX); SpotStore.setNote(spot.savedAt, note.trim()) },
                    label = { Text(stringResource(R.string.spot_note)) },
                    placeholder = { Text(stringResource(R.string.spot_note_hint)) },
                    maxLines = 4,
                    textStyle = AppType.body.copy(color = appColors.text),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(20.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = appColors.surface,
                        unfocusedContainerColor = appColors.surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = palette.accent,
                        focusedLabelColor = palette.ink(dark),
                        unfocusedLabelColor = appColors.muted,
                        focusedPlaceholderColor = appColors.muted,
                        unfocusedPlaceholderColor = appColors.muted,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                // The address at the saved spot as its note, only on a tap: it asks OpenStreetMap.
                if (spot.accuracy <= SAVE_ACCURACY) {
                    val scope = rememberCoroutineScope()
                    var lookup by remember(spot.savedAt) { mutableStateOf(AddressLookup.Idle) }
                    val addressLabel = stringResource(R.string.spot_note_address)
                    when (lookup) {
                        AddressLookup.Searching -> Text(stringResource(R.string.emergency_address_searching), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
                        else -> Text(
                            if (lookup == AddressLookup.Failed) stringResource(R.string.emergency_address_failed) + " · " + addressLabel else addressLabel,
                            style = AppType.label, color = palette.ink(dark),
                            modifier = Modifier.heightIn(min = 40.dp).pressable(label = addressLabel) {
                                lookup = AddressLookup.Searching
                                scope.launch {
                                    val found = ReverseGeocoder.lookup(context, spot.lat, spot.lon, locale.language)
                                    if (found == null) lookup = AddressLookup.Failed
                                    else {
                                        note = addressNote(note.trim(), found)
                                        SpotStore.setNote(spot.savedAt, note)
                                        lookup = AddressLookup.Idle
                                    }
                                }
                            }.padding(horizontal = 4.dp, vertical = 12.dp),
                        )
                    }
                }
                PillButton(
                    navigateTitle,
                    onClick = {
                        // geo: is understood by every navigation app; the chooser lists those installed.
                        val label = Uri.encode(name)
                        val uri = Uri.parse(String.format(Locale.ROOT, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)", spot.lat, spot.lon, spot.lat, spot.lon, label))
                        try {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), navigateTitle))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, noApp, Toast.LENGTH_SHORT).show()
                        }
                    },
                    icon = AppIcons.Navigate,
                    container = palette.accent,
                    content = palette.onAccent,
                    height = 60.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        shareTitle,
                        onClick = {
                            shareText(context, listOf(name, positionShareText(spot.lat, spot.lon)).joinToString("\n"), shareTitle)
                        },
                        icon = AppIcons.Share,
                        container = palette.tint(dark),
                        content = palette.ink(dark),
                        height = 52.dp,
                        sidePadding = 12.dp,
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        stringResource(R.string.spot_delete),
                        onClick = { SpotStore.remove(spot.savedAt); onDeleted() },
                        icon = AppIcons.Trash,
                        container = appColors.surface2,
                        content = appColors.text,
                        height = 52.dp,
                        sidePadding = 12.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pointer(Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true))
                        info()
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { controls() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                        pointer(Modifier.weight(1f, fill = false).widthIn(max = 260.dp).aspectRatio(1f, matchHeightConstraintsFirst = true))
                        info()
                    }
                    controls()
                }
            }
        }
    }
}

private enum class AddressLookup { Idle, Searching, Failed }

/** Metres a fix may be off and still be saved as a spot; the address lookup trusts spots this good. */
private const val SAVE_ACCURACY = 100f

private fun goodToSave(fix: Location) = fix.hasAccuracy() && fix.accuracy <= SAVE_ACCURACY

/** A note's length: one SMS. */
private const val NOTE_MAX = 160

/** The note with the address after it, in the note's [NOTE_MAX] characters: without the postcode if that helps. */
internal fun addressNote(note: String, address: StreetAddress): String {
    fun join(place: String) = listOf(note, address.street, place).filter { it.isNotBlank() }.joinToString(", ")
    val full = join(address.place)
    if (full.length <= NOTE_MAX) return full
    return join(address.place.replace(Regex("^\\d{4,5}\\s+"), "")).take(NOTE_MAX).trim()
}
