package de.akzepabel.armyknife.tools.flashlight

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import kotlin.math.roundToInt
import de.akzepabel.armyknife.tools.timer.formatCountdown
import kotlinx.coroutines.delay
import android.os.SystemClock
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.pluralStringResource
import de.akzepabel.armyknife.ui.components.ChoiceChip
import androidx.activity.compose.LocalActivity
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import de.akzepabel.armyknife.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.tools.Immersive
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.rememberSharedFit
import androidx.compose.foundation.layout.BoxWithConstraints
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import de.akzepabel.armyknife.ui.components.Vibration

private val Amber get() = ToolPalettes.Flashlight.accent

@Composable
fun FlashlightScreen(onBack: () -> Unit, onScreenLight: () -> Unit, onSign: () -> Unit) {
    val s by TorchController.state.collectAsStateWithLifecycle()
    val dark = appColors.isDark
    val palette = ToolPalettes.Flashlight

    ToolScaffold(
        stringResource(R.string.tool_flashlight),
        onBack,
        header = {
            if (s.available) {
                Segmented(
                    TorchMode.entries, s.mode, TorchController::setMode,
                    label = { stringResource(when (it) { TorchMode.Steady -> R.string.torch_steady; TorchMode.Strobe -> R.string.torch_strobe; TorchMode.Sos -> R.string.torch_sos }) },
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                )
            } else {
                HeaderTitle(stringResource(R.string.tool_flashlight))
            }
        },
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        ) {
            if (s.available) {
                val torchName = stringResource(R.string.tool_flashlight)
                val onOff = stringResource(if (s.on) R.string.status_on else R.string.status_off)
                val glow by animateFloatAsState(if (s.on) 1f else 0f, spring(stiffness = 300f), label = "glow")
                Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(300.dp).graphicsLayer { alpha = glow; scaleX = 0.8f + 0.2f * glow; scaleY = scaleX }.clip(CircleShape).background(Amber.copy(alpha = if (dark) 0.10f else 0.14f)))
                    Box(Modifier.size(236.dp).clip(CircleShape).background(lerp(if (dark) appColors.surface else appColors.surface2, Amber.copy(alpha = if (dark) 0.2f else 0.26f), glow)))
                    val bg by animateColorAsState(if (s.on) Amber else if (dark) appColors.surface2 else appColors.surface, label = "btn")
                    Box(
                        Modifier
                            .size(176.dp)
                            .shadow(if (s.on) 24.dp else 8.dp, CircleShape, ambientColor = Amber, spotColor = if (s.on) Amber else Color.Black)
                            .clip(CircleShape)
                            .background(bg)
                            .pressable(role = Role.Switch, label = stringResource(if (s.on) R.string.torch_switch_off else R.string.torch_switch_on)) {
                                Vibration.click()
                                TorchController.toggle()
                            }
                            .semantics {
                                contentDescription = torchName
                                stateDescription = onOff
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.Power, null, Modifier.size(60.dp), tint = if (s.on) palette.onAccent else appColors.text)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(onOff, style = AppType.headline.copy(fontSize = 40.sp), color = appColors.text)
                    // While on with auto-off, say when it will switch itself off.
                    val left by produceState<Long?>(null, s.offAt) {
                        while (true) {
                            value = s.offAt?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0) }
                            if (s.offAt == null) break
                            delay(1000)
                        }
                    }
                    val leftMs = left
                    Text(
                        if (s.on && leftMs != null) stringResource(R.string.torch_off_in, formatCountdown(leftMs))
                        else stringResource(if (s.on) R.string.torch_tap_off else R.string.torch_tap_on),
                        style = AppType.label, color = appColors.muted,
                    )
                }
            } else {
                // No LED: the big button lights up the screen instead.
                Box(
                    Modifier
                        .size(176.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Amber)
                        .pressable(label = stringResource(R.string.torch_screen_light), onClick = onScreenLight),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Phone, null, Modifier.size(56.dp), tint = palette.onAccent)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.torch_screen_light), style = AppType.headline, color = appColors.text)
                }
            }
        }

        if (s.available) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (s.dimmable) {
                    Row {
                        Text(stringResource(R.string.torch_brightness), style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.torch_percent, (s.step + 1) * 100 / BRIGHTNESS_STEPS), style = AppType.label, color = appColors.muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(BRIGHTNESS_STEPS) { i ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (i <= s.step) Amber else appColors.surface2)
                                    .pressable(label = stringResource(R.string.torch_brightness_value, (i + 1) * 100 / BRIGHTNESS_STEPS)) {
                                        Vibration.tick()
                                        TorchController.setStep(i)
                                    },
                            )
                        }
                    }
                }
                if (s.mode == TorchMode.Strobe) {
                    val speedLabel = stringResource(R.string.torch_strobe_speed)
                    Row {
                        Text(speedLabel, style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f))
                        Text(pluralStringResource(R.plurals.torch_flashes, s.strobeHz, s.strobeHz), style = AppType.label, color = appColors.muted)
                    }
                    Slider(
                        s.strobeHz.toFloat(), { TorchController.setStrobeHz(it.roundToInt()) },
                        valueRange = STROBE_HZ.first.toFloat()..STROBE_HZ.last.toFloat(),
                        steps = STROBE_HZ.last - STROBE_HZ.first - 1,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = appColors.surface2, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                        modifier = Modifier.semantics { contentDescription = speedLabel },
                    )
                }
                Text(stringResource(R.string.torch_auto_off), style = AppType.button, color = appColors.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AUTO_OFF_CHOICES.forEach { m ->
                        ChoiceChip(
                            if (m == 0) stringResource(R.string.torch_never) else stringResource(R.string.torch_minutes, m),
                            s.autoOffMinutes == m, { TorchController.setAutoOff(m) }, Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        // Bildschirmlicht | Schild; without an LED the big button is the screen light, so Schild alone.
        val lightLabel = stringResource(R.string.torch_screen_light)
        val signLabel = stringResource(R.string.sign)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        // Both labels at one size: the space beside the icon (20) and its gap (8), less the side padding.
        val pillStyle = rememberSharedFit(listOf(lightLabel, signLabel), (maxWidth - 12.dp) / 2 - 12.dp * 2 - 28.dp, AppType.button)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.available) PillButton(
                lightLabel,
                onClick = onScreenLight,
                container = palette.tint(dark),
                content = palette.ink(dark),
                icon = AppIcons.Phone,
                sidePadding = 12.dp,
                style = pillStyle,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                signLabel,
                onClick = onSign,
                container = palette.tint(dark),
                content = palette.ink(dark),
                icon = AppIcons.Sign,
                sidePadding = 12.dp,
                style = pillStyle,
                modifier = Modifier.weight(1f),
            )
        }
        }
    }
}

/**
 * The whole screen as a light: white at full brightness with adjustable warmth, or red, dimmable,
 * which keeps eyes used to the dark (stargazing, night walks). Tap to show or hide the controls.
 */
@Composable
fun ScreenLightScreen(onBack: () -> Unit) {
    Immersive()
    var warmth by rememberSaveable { mutableFloatStateOf(0.3f) }
    var red by rememberSaveable { mutableStateOf(false) }
    var dim by rememberSaveable { mutableFloatStateOf(0.5f) }
    var controls by rememberSaveable { mutableStateOf(true) }
    val activity = LocalActivity.current
    DisposableEffect(activity, red, dim) {
        val window = activity?.window
        val before = window?.attributes?.screenBrightness
        window?.let {
            it.attributes = it.attributes.apply { screenBrightness = if (red) dim.coerceIn(0.02f, 1f) else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
            it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.let {
                it.attributes = it.attributes.apply { screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    val light = if (red) Color(0xFFFF1A00) else lerp(Color(0xFFF2F6FF), Color(0xFFFFE2B8), warmth)

    Box(
        Modifier
            .fillMaxSize()
            .background(light)
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls },
    ) {
        if (controls) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xD9111214))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF26282C)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to R.string.torch_white, true to R.string.torch_red).forEach { (isRed, label) ->
                        val on = red == isRed
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (!on) Color.Transparent else if (isRed) Color(0xFFE5383B) else Amber)
                                .selectable(on, role = Role.RadioButton) { red = isRed },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(label), style = AppType.button, color = if (!on) Color(0xFFF1EFEA) else if (isRed) Color.White else Color(0xFF2A1D00))
                        }
                    }
                }
                val sliderLabel = stringResource(if (red) R.string.torch_brightness else R.string.torch_warmth)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(if (red) R.string.torch_dim else R.string.torch_cool), style = AppType.small, color = Color(0xFFA2A3A7))
                    val accent = if (red) Color(0xFFE5383B) else Amber
                    Slider(
                        if (red) dim else warmth, { if (red) dim = it else warmth = it },
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = sliderLabel },
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color(0xFF3A3C41)),
                    )
                    Text(stringResource(if (red) R.string.torch_bright else R.string.torch_warm), style = AppType.small, color = Color(0xFFA2A3A7))
                }
                PillButton(stringResource(R.string.action_done), onBack, container = Color(0xFF26282C), content = Color(0xFFF1EFEA), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
