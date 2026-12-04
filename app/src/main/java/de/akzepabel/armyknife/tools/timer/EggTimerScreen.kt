package de.akzepabel.armyknife.tools.timer

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.hasLocationPermission
import de.akzepabel.armyknife.tools.hasSensor
import de.akzepabel.armyknife.tools.sensorReadings
import de.akzepabel.armyknife.tools.timer.EggMath.Doneness
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.text.localized
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale
import kotlin.math.roundToInt

private val YolkFirm = Color(0xFFF6D36B)
private val YolkRunny = Color(0xFFF7A823)
private val EggWhite = Color(0xFFFBF8F2)

/** Where the air pressure, and so the boiling point, comes from. Nothing goes online. */
private sealed interface Air {
    val hPa: Double
    data class Barometer(override val hPa: Double) : Air
    data class Altitude(val metres: Int) : Air { override val hPa get() = EggMath.pressureAt(metres.toDouble()) }
    data object SeaLevel : Air { override val hPa get() = EggMath.SEA_LEVEL_HPA }
}

/** The phone's barometer while shown; without one, the last GPS altitude (if location is allowed); else sea level. */
@SuppressLint("MissingPermission") // Checked by hasLocationPermission.
@Composable
private fun rememberAir(): Air {
    val context = LocalContext.current
    val barometer = remember { hasSensor(context, Sensor.TYPE_PRESSURE) }
    var air by remember {
        mutableStateOf<Air>(
            if (barometer || !hasLocationPermission(context)) Air.SeaLevel
            else context.getSystemService(LocationManager::class.java)
                ?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?.takeIf { it.hasAltitude() }
                ?.let { Air.Altitude(it.altitude.roundToInt()) } ?: Air.SeaLevel,
        )
    }
    if (barometer) LaunchedEffect(Unit) {
        sensorReadings(context, Sensor.TYPE_PRESSURE, SensorManager.SENSOR_DELAY_NORMAL).collect { air = Air.Barometer(it.values[0].toDouble()) }
    }
    return air
}

/** The last egg set up, so the next one starts the same. */
private class EggPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("timer_ui", Context.MODE_PRIVATE)
    var yolk by mutableIntStateOf(prefs.getInt("egg_yolk", Doneness.SOFT.yolkC))
    var grams by mutableIntStateOf(prefs.getInt("egg_grams", EggMath.Size.M.grams))
    var fromC by mutableIntStateOf(prefs.getInt("egg_from", EggMath.FRIDGE_C))
    fun save() = prefs.edit { putInt("egg_yolk", yolk); putInt("egg_grams", grams); putInt("egg_from", fromC) }
}

@Composable
private fun donenessName(d: Doneness) = stringResource(
    when (d) {
        Doneness.RUNNY -> R.string.egg_runny
        Doneness.SOFT -> R.string.egg_soft
        Doneness.JAMMY -> R.string.egg_jammy
        Doneness.HARD -> R.string.egg_hard
    },
)

@Composable
private fun eggName(d: Doneness) = stringResource(
    when (d) {
        Doneness.RUNNY -> R.string.egg_name_runny
        Doneness.SOFT -> R.string.egg_name_soft
        Doneness.JAMMY -> R.string.egg_name_jammy
        Doneness.HARD -> R.string.egg_name_hard
    },
)

/** Size, doneness and start temperature give the cooking time; Start makes it a named timer on page 2. */
@Composable
fun EggTimerScreen(onClose: () -> Unit, onStarted: () -> Unit) {
    val context = LocalContext.current
    val egg = remember { EggPrefs(context) }
    val air = rememberAir()
    val startWithPermission = rememberStartWithPermission()
    val palette = ToolPalettes.Timer
    val dark = appColors.isDark

    val waterC = EggMath.boilingC(air.hPa)
    val ms = EggMath.cookMs(egg.grams, egg.fromC.toDouble(), egg.yolk.toDouble(), waterC)
    // Whole seconds, so the timer and the label agree.
    val roundedMs = (ms + 500) / 1000 * 1000
    val doneness = EggMath.nearestDoneness(egg.yolk)
    val size = EggMath.nearestSize(egg.grams)
    val name = eggName(doneness)

    val title = stringResource(R.string.egg_title)
    ToolScaffold(title, onClose, header = { HeaderTitle(title) }) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The egg, halved: the runny core shrinks as the target temperature rises.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HalvedEgg(egg.yolk, appColors.outline, Modifier.size(84.dp, 104.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FitText(formatCountdown(roundedMs), style = AppType.numeric.copy(fontSize = 56.sp), color = appColors.text)
                    FitText("${donenessName(doneness)} · ${egg.yolk} °C", style = AppType.button, color = palette.ink(dark))
                    val boils = localized(String.format(Locale.ROOT, "%.1f", waterC))
                    Text(
                        when (air) {
                            is Air.Barometer -> stringResource(R.string.egg_water_barometer, boils, air.hPa.roundToInt())
                            is Air.Altitude -> stringResource(R.string.egg_water_altitude, boils, air.metres)
                            Air.SeaLevel -> stringResource(R.string.egg_water_sea_level, boils)
                        },
                        style = AppType.small.copy(fontSize = 12.sp),
                        color = appColors.muted,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Overline(stringResource(R.string.egg_how_done))
                val yolkLabel = stringResource(R.string.egg_yolk_temperature)
                Slider(
                    egg.yolk.toFloat(),
                    { v -> egg.yolk = v.roundToInt(); egg.save() },
                    valueRange = EggMath.MIN_YOLK.toFloat()..EggMath.MAX_YOLK.toFloat(),
                    steps = EggMath.MAX_YOLK - EggMath.MIN_YOLK - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = YolkRunny,
                        inactiveTrackColor = appColors.surface2,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier.semantics { contentDescription = yolkLabel },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Doneness.entries.forEach { d ->
                        ChoiceChip(donenessName(d), d == doneness, { egg.yolk = d.yolkC; egg.save() }, Modifier.weight(1f), sidePadding = 4.dp)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Overline(stringResource(R.string.egg_size))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EggMath.Size.entries.forEach { z ->
                        ChoiceChip(z.name, z == size, { egg.grams = z.grams; egg.save() }, Modifier.weight(1f))
                    }
                    Box(Modifier.width(2.dp))
                    CircleIconButton(
                        AppIcons.Minus, stringResource(R.string.egg_lighter),
                        { egg.grams = (egg.grams - 1).coerceAtLeast(EggMath.MIN_GRAMS); egg.save() },
                        size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark),
                    )
                    FitText("${egg.grams} g", style = AppType.title.copy(fontSize = 16.sp), color = appColors.text, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
                    CircleIconButton(
                        AppIcons.Plus, stringResource(R.string.egg_heavier),
                        { egg.grams = (egg.grams + 1).coerceAtMost(EggMath.MAX_GRAMS); egg.save() },
                        size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Presets for where the egg comes from; −/+ set any other start temperature.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Overline(stringResource(R.string.egg_straight_from), Modifier.weight(1f))
                    CircleIconButton(
                        AppIcons.Minus, stringResource(R.string.egg_colder),
                        { egg.fromC = (egg.fromC - 1).coerceAtLeast(EggMath.MIN_FROM_C); egg.save() },
                        size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark),
                    )
                    FitText("${egg.fromC} °C", style = AppType.title.copy(fontSize = 16.sp), color = appColors.text, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                    CircleIconButton(
                        AppIcons.Plus, stringResource(R.string.egg_warmer),
                        { egg.fromC = (egg.fromC + 1).coerceAtMost(EggMath.MAX_FROM_C); egg.save() },
                        size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(EggMath.FRIDGE_C to R.string.egg_fridge, EggMath.CELLAR_C to R.string.egg_cellar, EggMath.ROOM_C to R.string.egg_room).forEach { (c, label) ->
                        ChoiceChip(stringResource(label), egg.fromC == c, { egg.fromC = c; egg.save() }, Modifier.weight(1f), sidePadding = 6.dp)
                    }
                }
            }
        }

        Text(
            stringResource(R.string.egg_hint),
            style = AppType.small,
            color = appColors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
        val valid = roundedMs > 0
        PillButton(
            stringResource(R.string.timer_start_value, "${formatCountdown(roundedMs)} · $name"),
            onClick = {
                if (valid) {
                    Vibration.heavy()
                    startWithPermission {
                        TimerRepository.addExtra(roundedMs, name)
                        onStarted()
                    }
                }
            },
            container = if (valid) palette.accent else appColors.surface2,
            content = if (valid) Color.White else appColors.muted,
            height = 64.dp,
            icon = AppIcons.Play,
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Half an egg, drawn in the 104 × 128 box of the design; the runny core is gone by 80 °C. */
@Composable
private fun HalvedEgg(yolkC: Int, outline: Color, modifier: Modifier) {
    Canvas(modifier) {
        val s = minOf(size.width / 104f, size.height / 128f)
        val dx = (size.width - 104f * s) / 2
        fun p(x: Float, y: Float) = Offset(dx + x * s, y * s)
        val shell = Path().apply {
            moveTo(p(52f, 4f).x, p(52f, 4f).y)
            p(80f, 4f).let { a -> p(100f, 46f).let { b -> p(100f, 78f).let { c -> cubicTo(a.x, a.y, b.x, b.y, c.x, c.y) } } }
            p(100f, 106f).let { a -> p(79f, 124f).let { b -> p(52f, 124f).let { c -> cubicTo(a.x, a.y, b.x, b.y, c.x, c.y) } } }
            p(25f, 124f).let { a -> p(4f, 106f).let { b -> p(4f, 78f).let { c -> cubicTo(a.x, a.y, b.x, b.y, c.x, c.y) } } }
            p(4f, 46f).let { a -> p(24f, 4f).let { b -> p(52f, 4f).let { c -> cubicTo(a.x, a.y, b.x, b.y, c.x, c.y) } } }
            close()
        }
        drawPath(shell, EggWhite)
        drawPath(shell, outline, style = Stroke(3f * s))
        val centre = p(52f, 80f)
        drawCircle(YolkFirm, 30f * s, centre)
        val runny = (30f * (1 - (yolkC - 58) / 22f)).coerceAtLeast(0f)
        if (runny > 0) drawCircle(YolkRunny, runny * s, centre)
    }
}
