package de.akzepabel.armyknife.tools.compass

import de.akzepabel.armyknife.ui.components.ShareGlyph
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextOverflow
import android.location.Location
import de.akzepabel.armyknife.tools.LocationSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.rememberFixAge
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** "52.52003, 13.40495": what map apps accept pasted, always with decimal points. */
fun coordinatesText(lat: Double, lon: Double) = String.format(Locale.ROOT, "%.5f, %.5f", lat, lon)

/** The coordinates plus a map link the receiver can tap; making the link needs no network. */
fun positionShareText(lat: Double, lon: Double): String {
    val c = String.format(Locale.ROOT, "%.5f,%.5f", lat, lon)
    return coordinatesText(lat, lon) + "\nhttps://maps.google.com/?q=" + c
}

/** "52,52003° N" in German, "13.40495° E" in English: one coordinate as shown, with its hemisphere. */
fun coordinateLine(value: Double, positive: String, negative: String, locale: Locale) =
    String.format(locale, "%.5f° %s", abs(value), if (value >= 0) positive else negative)

/**
 * Where the phone is, for reading out or sending in an emergency. Asks for location access only when "Show my position" is tapped;
 * once allowed, it shows on every visit.
 */
@Composable
fun PositionCard(
    access: de.akzepabel.armyknife.tools.LocationAccess,
    fix: Location?,
    modifier: Modifier = Modifier,
    palette: ToolPalette = ToolPalettes.Compass,
    /** Folds to the header and one line of coordinates; a tap shows the rest. */
    collapsible: Boolean = false,
    below: @Composable (Location) -> Unit = {},
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val age = rememberFixAge(fix)
    val network by LocationSettings.network.collectAsState()

    val ink = palette.ink(dark)
    var open by rememberSaveable { mutableStateOf(false) }
    // Folding only once there's a place to show: asking for access stays in full view.
    val folds = collapsible && access.allowed && access.gpsOn
    val shut = folds && !open
    val toggleLabel = stringResource(if (shut) R.string.compass_position_more else R.string.compass_position_less)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .then(if (folds) Modifier.clickable(onClickLabel = toggleLabel) { open = !open } else Modifier)
            .background(appColors.surface).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val current = fix
        val status = when {
            !access.allowed -> null
            !access.gpsOn -> null
            current == null -> stringResource(R.string.compass_position_searching)
            else -> {
                val ageText = when {
                    age < 10 -> stringResource(R.string.compass_position_just_now)
                    age < 60 -> stringResource(R.string.compass_position_seconds_ago, age.toInt())
                    else -> stringResource(R.string.compass_position_minutes_ago, (age / 60).toInt())
                }
                if (current.hasAccuracy()) stringResource(R.string.compass_position_accuracy, current.accuracy.roundToInt(), ageText) else ageText
            }
        }
        // Always the glyph's height, so the card doesn't jump when the fix comes.
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(AppIcons.Pin, null, Modifier.size(18.dp), tint = ink)
            Text(
                stringResource(R.string.compass_position).uppercase(locale),
                style = AppType.overline,
                color = ink,
                maxLines = 1,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // Copy and Share… behind the one glyph, as on every other result
            if (access.allowed && access.gpsOn && current != null) {
                ShareGlyph(Modifier.padding(start = 4.dp).offset(x = if (folds) 0.dp else 8.dp), size = 40.dp, tint = ink) { positionShareText(current.latitude, current.longitude) }
            }
            if (folds) Icon(if (shut) AppIcons.ChevronDown else AppIcons.ChevronUp, null, Modifier.size(20.dp), tint = ink)
        }

        when {
            !access.allowed -> Ask(
                if (access.denied) stringResource(R.string.compass_position_denied)
                else if (network) stringResource(R.string.compass_position_network) else null,
                stringResource(if (access.denied) R.string.camera_open_settings else R.string.compass_position_show),
                palette.accent,
                access.request,
            )
            !access.gpsOn -> Ask(stringResource(R.string.compass_position_gps_off), stringResource(R.string.compass_position_turn_on), palette.accent, access.openLocationSettings)
            shut -> {
                val short = stringArrayResource(R.array.compass_cardinals_short)
                FitText(
                    if (current == null) status.orEmpty()
                    else coordinateLine(current.latitude, short[0], short[4], locale) + "  " + coordinateLine(current.longitude, short[2], short[6], locale),
                    style = if (current == null) AppType.small else AppType.numeric.copy(fontSize = 18.sp, lineHeight = 24.sp),
                    color = if (current == null) appColors.muted else appColors.text,
                    minSize = 12.sp,
                )
            }
            current == null -> Coordinates("––.–––––° –", "––.–––––° –", appColors.muted.copy(alpha = 0.5f), status)
            else -> {
                val short = stringArrayResource(R.array.compass_cardinals_short)
                Coordinates(
                    coordinateLine(current.latitude, short[0], short[4], locale),
                    coordinateLine(current.longitude, short[2], short[6], locale),
                    appColors.text,
                    status,
                )
                below(current)
            }
        }
    }
}

@Composable
private fun Coordinates(lat: String, lon: String, color: Color, status: String?) {
    Column {
        val style = AppType.numeric.copy(fontSize = 28.sp, lineHeight = 36.sp)
        FitText(lat, style = style, color = color, minSize = 18.sp)
        FitText(lon, style = style, color = color, minSize = 18.sp)
        // How exact and how fresh, under the numbers it is about.
        if (status != null) Text(status, style = AppType.small, color = appColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Ask(text: String?, button: String, accent: Color, onClick: () -> Unit) {
    if (text != null) Text(text, style = AppType.small, color = appColors.muted)
    PillButton(
        button,
        onClick = onClick,
        icon = AppIcons.Pin,
        container = accent,
        content = Color.White,
        height = 52.dp,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}
