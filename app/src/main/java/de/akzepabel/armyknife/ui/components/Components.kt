package de.akzepabel.armyknife.ui.components

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** Clickable with a gentle press-shrink, the app's standard touch feedback. */
@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = 600f), label = "press")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interaction, ripple(), enabled = enabled, role = role, onClickLabel = label,
            onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick,
        )
}

/**
 * Screen frame for a tool. The top row holds the back button, the tool's own [header] and
 * [actions]: the tool's switcher (tabs or a picker) if it has one, else its name as a
 * [HeaderTitle]. [title] is announced to TalkBack as the screen's name either way.
 */
@Composable
fun ToolScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = appColors.background,
    header: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(background)
            .semantics { paneTitle = title }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack)
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = header)
            actions()
        }
        content()
    }
}

/** A heading for form-like screens (Add timer) that do want one, placed in [ToolScaffold]'s header. */
@Composable
fun HeaderTitle(text: String) {
    Text(text, style = AppType.screenTitle, color = appColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    container: Color = appColors.surface2,
    content: Color = appColors.text,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .pressable(label = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = content)
    }
}

/** Large pill button (primary actions such as Start / Pause). */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = appColors.text,
    content: Color = appColors.background,
    height: Dp = 56.dp,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    sidePadding: Dp = 20.dp,
    style: TextStyle = AppType.button,
) {
    Row(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(50))
            .background(container)
            .pressable(enabled = enabled, onClick = onClick)
            .padding(horizontal = sidePadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = content)
        FitText(text, style = style, color = content)
    }
}

/**
 * One line of text that shrinks (down to [minSize]) rather than clip or wrap when the space is
 * tight, as with longer German labels in buttons and tabs.
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minSize: TextUnit = 10.sp,
    textAlign: TextAlign? = null,
) {
    Text(
        text,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        modifier = modifier,
    )
}

/** The tool's coloured icon square. */
@Composable
fun ToolBadge(icon: ImageVector, accent: Color, onAccent: Color, size: Dp, corner: Dp, iconSize: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(accent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = onAccent)
    }
}

/** A tool's picture ([de.akzepabel.armyknife.home.Tool.picture]), [size] square; its rounded corners are in the image. */
@Composable
fun ToolPicture(@DrawableRes picture: Int, size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(picture), null, modifier.size(size))
}

/** The design's switch: a pill track with a sliding white knob. */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    onColor: Color = appColors.text,
    width: Dp = 64.dp,
    height: Dp = 40.dp,
    enabled: Boolean = true,
) {
    val knob = height - 8.dp
    val track by animateColorAsState(
        if (checked) onColor else if (appColors.isDark) Color(0xFF3A3C41) else Color(0xFF8E897E),
        label = "track",
    )
    val offset by animateDpAsState(if (checked) width - knob - 8.dp else 0.dp, spring(dampingRatio = 0.7f), label = "knob")
    Box(
        modifier
            .size(width, height)
            .clip(RoundedCornerShape(50))
            .background(track)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .toggleable(checked, enabled = enabled, role = Role.Switch) {
                Vibration.click()
                onCheckedChange(it)
            }
            .semantics { contentDescription = label }
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset(offset.roundToPx(), 0) }
                .size(knob)
                .clip(CircleShape)
                .background(if (checked || !appColors.isDark) Color.White else Color(0xFF8C8E93)),
        )
    }
}

private val SegmentLabelPadding = 8.dp

/**
 * One text size for a set of labels that each get [width]: [base], made smaller (in half-sp steps,
 * down to 10 sp) until the longest fits on one line, so siblings in one control never differ.
 */
@Composable
fun rememberSharedFit(labels: List<String>, width: Dp, base: TextStyle): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val px = with(density) { width.roundToPx() }
    return remember(labels, px, base, density) {
        var size = base.fontSize.value
        while (size > 10f && labels.any { measurer.measure(it, base.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width > px }) size -= 0.5f
        base.copy(fontSize = size.sp)
    }
}

/** The largest size, from [base] down to 10 sp, at which all [labels] side by side fit in [width]. */
@Composable
fun rememberJointFit(labels: List<String>, width: Dp, base: TextStyle): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val px = with(density) { width.roundToPx() }
    return remember(labels, px, base, density) {
        var size = base.fontSize.value
        while (size > 10f && labels.sumOf { measurer.measure(it, base.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width } > px) size -= 0.5f
        base.copy(fontSize = size.sp)
    }
}

/**
 * Segmented control: options on a pill track, the selected one raised. They share the width
 * equally, or with [byLabel] in proportion to their labels, so one long label ("Between") still
 * fits beside short ones without shrinking them all.
 */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    byLabel: Boolean = false,
) {
    val labels = options.map { label(it) }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(
        modifier
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(appColors.surface2)
            .padding(4.dp),
    ) {
        // One size for every label: if one has to shrink to fit, the others shrink with it.
        val free = maxWidth - 4.dp * (options.size - 1)
        val style = if (byLabel) rememberJointFit(labels, free - SegmentLabelPadding * 2 * options.size, AppType.button)
        else rememberSharedFit(labels, free / options.size - SegmentLabelPadding * 2, AppType.button)
        val weights = if (byLabel) remember(labels, style) {
            labels.map { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width.toFloat() + 1f }
        } else null
        // Each option gets its label plus its padding; what is left over is shared out equally.
        val padPx = with(LocalDensity.current) { (SegmentLabelPadding * 2).toPx() }
        val spare = weights?.let { w -> (with(LocalDensity.current) { free.toPx() } - w.sum() - padPx * w.size).coerceAtLeast(0f) / w.size }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, option ->
                val isSelected = option == selected
                val bg by animateColorAsState(if (isSelected) appColors.surface else Color.Transparent, label = "seg")
                Box(
                    Modifier
                        .weight(weights?.let { it[i] + padPx + spare!! } ?: 1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .selectable(isSelected, role = Role.Tab) { onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(labels[i], style = style, color = if (isSelected) appColors.text else appColors.muted, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = SegmentLabelPadding))
                }
            }
        }
    }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = AppType.overline, color = appColors.muted, modifier = modifier.padding(horizontal = 4.dp))
}
