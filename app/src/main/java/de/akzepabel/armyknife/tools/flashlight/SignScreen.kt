package de.akzepabel.armyknife.tools.flashlight

import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.Immersive
import de.akzepabel.armyknife.tools.LockOrientation
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.SpaceGrotesk
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.max
import kotlin.math.min

private val SignStyle = TextStyle(
    fontFamily = SpaceGrotesk,
    fontWeight = FontWeight.Bold,
    textAlign = TextAlign.Center,
    lineHeight = 1.05.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    lineBreak = LineBreak.Heading,
)

/** Share of the sign's width left free at each side, so letters never touch the edge. */
private const val SIDE = 0.03f

private val SignColors.label get() = when (this) {
    SignColors.BlackOnWhite -> R.string.sign_bw
    SignColors.WhiteOnBlack -> R.string.sign_wb
    SignColors.YellowOnBlack -> R.string.sign_yb
    SignColors.WhiteOnRed -> R.string.sign_wr
}

/**
 * The sign's text as big as the box allows. Still: lines break only between words, and the size
 * is the largest at which every word fits the width and all lines fit the height. Laufschrift:
 * one line as tall as the box, running across at [speed].
 */
@Composable
private fun SignText(text: String, color: Color, scroll: Boolean, speed: SignSpeed, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        if (w <= 0 || h <= 0 || text.isBlank()) return@BoxWithConstraints
        if (scroll) {
            val line = remember(text) { text.trim().replace(Regex("\\s+"), " ") }
            val sizePx = remember(w, h, density) {
                val probe = measurer.measure("Hg", SignStyle.copy(fontSize = with(density) { 100f.toSp() }), maxLines = 1)
                100f * h / probe.size.height
            }
            val sizeDp = with(density) { sizePx.toDp() }
            Text(
                line,
                style = SignStyle.copy(fontSize = with(density) { sizePx.toSp() }, color = color),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 0,
                        initialDelayMillis = 600,
                        spacing = MarqueeSpacing.fractionOfContainer(1f / 3f),
                        velocity = sizeDp * 0.6f * speed.charsPerSecond,
                    ),
            )
        } else {
            val sizePx = remember(text, w, h, density) {
                val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
                fun fits(px: Float): Boolean {
                    val style = SignStyle.copy(fontSize = with(density) { px.toSp() })
                    if (words.any { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width > w }) return false
                    return measurer.measure(text.trim(), style, constraints = Constraints(maxWidth = w)).size.height <= h
                }
                var lo = 4f
                var hi = max(lo, h.toFloat())
                repeat(18) {
                    val mid = (lo + hi) / 2
                    if (fits(mid)) lo = mid else hi = mid
                }
                lo
            }
            Text(text.trim(), style = SignStyle.copy(fontSize = with(density) { sizePx.toSp() }, color = color))
        }
    }
}

/** Full brightness and the screen kept on while shown. */
@Composable
private fun FullBrightness() {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        val before = window?.attributes?.screenBrightness
        window?.let {
            it.attributes = it.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
            it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.let {
                it.attributes = it.attributes.apply { screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
}

/** The landscape shape of this phone's screen, for the preview. */
@Composable
private fun landscapeRatio(): Float {
    val c = LocalConfiguration.current
    val long = max(c.screenWidthDp, c.screenHeightDp).toFloat()
    val short = min(c.screenWidthDp, c.screenHeightDp).toFloat()
    return if (short > 0) long / short else 2.1f
}

@Composable
fun SignEditScreen(onBack: () -> Unit, onShow: () -> Unit) {
    val s by SignStore.state.collectAsStateWithLifecycle()
    val palette = ToolPalettes.Flashlight
    val dark = appColors.isDark
    val title = stringResource(R.string.sign)
    val textLabel = stringResource(R.string.sign_text)

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val fieldStyle = AppType.screenTitle.copy(color = appColors.text)
            BasicTextField(
                s.text, SignStore::setText,
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(appColors.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { contentDescription = textLabel },
                textStyle = fieldStyle,
                cursorBrush = SolidColor(appColors.text),
                minLines = 2,
                maxLines = 4,
                decorationBox = { inner ->
                    Box {
                        if (s.text.isEmpty()) Text(textLabel, style = fieldStyle, color = appColors.muted)
                        inner()
                    }
                },
            )

            val ratio = landscapeRatio()
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(20.dp))
                    .background(s.colors.background)
                    .border(1.dp, appColors.outline, RoundedCornerShape(20.dp))
                    .clearAndSetSemantics {},
            ) {
                SignText(s.text, s.colors.text, s.scroll, s.speed, Modifier.fillMaxSize().padding(horizontal = if (s.scroll) 0.dp else maxWidth * SIDE))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SignColors.entries.forEach { c ->
                    val on = c == s.colors
                    val name = stringResource(c.label)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.background)
                            .border(if (on) 3.dp else 1.dp, if (on) palette.ink(dark) else appColors.outline, RoundedCornerShape(12.dp))
                            .selectable(on, role = Role.RadioButton) { Vibration.tick(); SignStore.setColors(c) }
                            .semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Aa", style = AppType.screenTitle.copy(fontWeight = FontWeight.Bold), color = c.text, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }

            val scrollLabel = stringResource(R.string.sign_scroll)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(scrollLabel, style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f))
                    AppSwitch(s.scroll, SignStore::setScroll, scrollLabel)
                }
                if (s.scroll) {
                    Segmented(
                        SignSpeed.entries, s.speed, SignStore::setSpeed,
                        label = { stringResource(when (it) { SignSpeed.Slow -> R.string.sign_speed_slow; SignSpeed.Medium -> R.string.sign_speed_medium; SignSpeed.Fast -> R.string.sign_speed_fast }) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        height = 48.dp,
                    )
                }
            }

            if (s.recent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Overline(stringResource(R.string.sign_recent), Modifier.padding(top = 4.dp, bottom = 4.dp))
                    s.recent.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(appColors.surface),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.weight(1f).heightIn(min = 48.dp).pressable { SignStore.setText(t) }.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(t, style = AppType.body, color = appColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            CircleIconButton(
                                AppIcons.Close, stringResource(R.string.sign_remove, t), { SignStore.remove(t) },
                                container = Color.Transparent, content = appColors.muted, iconSize = 18.dp,
                            )
                        }
                    }
                }
            }
        }
        val canShow = s.text.isNotBlank()
        PillButton(
            stringResource(R.string.sign_show),
            onClick = { SignStore.shown(); onShow() },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).alpha(if (canShow) 1f else 0.45f),
            container = palette.accent,
            content = palette.onAccent,
            icon = AppIcons.FullScreen,
            enabled = canShow,
        )
    }
}

@Composable
private fun ControlPill(icon: ImageVector, label: String, on: Boolean, onToggle: () -> Unit) {
    val amber = ToolPalettes.Flashlight.accent
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) amber else Color(0xFF26282C))
            .toggleable(on, role = Role.Switch) { Vibration.click(); onToggle() }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (on) ToolPalettes.Flashlight.onAccent else Color(0xFFF1EFEA)
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        FitText(label, style = AppType.button, color = ink)
    }
}

/** The sign itself: full screen, landscape, full brightness. Tap for the controls. */
@Composable
fun SignShowScreen(onBack: () -> Unit) {
    LockOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    Immersive()
    FullBrightness()
    val s by SignStore.state.collectAsStateWithLifecycle()
    var controls by rememberSaveable { mutableStateOf(false) }
    var flipped by rememberSaveable { mutableStateOf(false) }
    val tapLabel = stringResource(if (controls) R.string.sign_controls_hide else R.string.sign_controls_show)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(s.colors.background)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = tapLabel) { controls = !controls }
            .semantics { onClick(tapLabel) { controls = !controls; true } },
    ) {
        SignText(
            s.text, s.colors.text, s.scroll, s.speed,
            Modifier
                .fillMaxSize()
                .padding(horizontal = if (s.scroll) 0.dp else maxWidth * SIDE, vertical = 8.dp)
                .graphicsLayer { rotationZ = if (flipped) 180f else 0f },
        )
        if (controls) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xD9111214))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlPill(AppIcons.Rotate, stringResource(R.string.sign_turn), flipped) { flipped = !flipped }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SignColors.entries.forEach { c ->
                        val on = c == s.colors
                        val name = stringResource(c.label)
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(c.background)
                                .border(if (on) 3.dp else 1.dp, if (on) ToolPalettes.Flashlight.accent else Color(0xFF3A3C41), CircleShape)
                                .selectable(on, role = Role.RadioButton) { Vibration.tick(); SignStore.setColors(c) }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Aa", style = AppType.label.copy(fontFamily = SpaceGrotesk), color = c.text, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
                ControlPill(AppIcons.Marquee, stringResource(R.string.sign_scroll), s.scroll) { SignStore.setScroll(!s.scroll) }
                Spacer(Modifier.weight(1f))
                PillButton(stringResource(R.string.action_done), onBack, container = Color(0xFF26282C), content = Color(0xFFF1EFEA), height = 48.dp)
            }
        }
    }
}
