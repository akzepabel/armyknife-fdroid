package de.akzepabel.armyknife.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import de.akzepabel.armyknife.tools.lookup.LookupSearchField
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.components.FitText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.HalfTile
import de.akzepabel.armyknife.ui.components.ToolBadge
import de.akzepabel.armyknife.ui.components.UniformHeight
import de.akzepabel.armyknife.ui.components.rememberUniformHeight
import de.akzepabel.armyknife.ui.components.uniformHeight
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import de.akzepabel.armyknife.ui.components.Vibration

/** Live state that home tiles glance at. */
data class HomeGlance(
    val status: (Tool) -> String,
    val flashlightOn: Boolean = false,
    /** False on phones without an LED: the tile then has no switch and opens the screen light. */
    val flashlightAvailable: Boolean = true,
    /** Fraction left on the main timer, or null when no timer is running. */
    val timerProgress: Float? = null,
)

@Composable
fun HomeScreen(
    tools: List<Tool>,
    glance: HomeGlance,
    onOpen: (Tool) -> Unit,
    onFlashlightToggle: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onPin: (Tool) -> Unit,
    onSearch: (SearchTarget) -> Unit,
) {
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val dir = LocalLayoutDirection.current
    val start = insets.calculateStartPadding(dir) + 16.dp
    val end = insets.calculateEndPadding(dir) + 16.dp
    // every half tile as tall as the tallest, so the grid lines up
    val tileHeight = rememberUniformHeight()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    BackHandler(query.isNotEmpty()) { query = ""; focus.clearFocus() }
    val below = PaddingValues(start = start, end = end, top = 12.dp, bottom = insets.calculateBottomPadding() + 24.dp)

    // The search field stays put above the tiles; typing swaps the tiles for what it finds.
    Column(Modifier.fillMaxSize().background(appColors.background)) {
        HomeSearchField(query, { query = it }, Modifier.padding(start = start, end = end, top = insets.calculateTopPadding() + 12.dp)) { focus.clearFocus() }
        if (query.isNotBlank()) {
            HomeSearchResults(query, tools, glance, { focus.clearFocus(); onSearch(it) }, below, Modifier.weight(1f))
            return@Column
        }
        HomeGrid(tools, glance, onOpen, onFlashlightToggle, onSettings, onPin, tileHeight, below, Modifier.weight(1f))
    }
}

/** The same one-line field is used when text arrives from another app. */
@Composable
fun HomeSearchField(
    query: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = 60,
    onSearch: () -> Unit = {},
) {
    LookupSearchField(
        query, onChange, stringResource(R.string.home_search_hint), modifier,
        caps = KeyboardCapitalization.None,
        cursor = appColors.text,
        onSearch = onSearch,
        maxLength = maxLength,
    )
}

@Composable
private fun HomeGrid(
    tools: List<Tool>,
    glance: HomeGlance,
    onOpen: (Tool) -> Unit,
    onFlashlightToggle: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onPin: (Tool) -> Unit,
    tileHeight: UniformHeight,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(homeRows(tools, settings = true), key = { row ->
            when (row) {
                is HomeRow.Pair -> row.first.id + "+" + (row.second?.id ?: if (row.settings) "settings" else "")
                HomeRow.Settings -> "settings"
            }
        }) { row ->
            when (row) {
                is HomeRow.Pair -> Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GridTile(row.first, glance, onOpen, onFlashlightToggle, onPin, Modifier.weight(1f).uniformHeight(tileHeight), tileHeight)
                    if (row.second != null) GridTile(row.second, glance, onOpen, onFlashlightToggle, onPin, Modifier.weight(1f).uniformHeight(tileHeight), tileHeight)
                    else if (row.settings) SettingsTile(onSettings, Modifier.weight(1f).uniformHeight(tileHeight), tileHeight)
                    else Box(Modifier.weight(1f))
                }
                HomeRow.Settings -> Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsTile(onSettings, Modifier.weight(1f).uniformHeight(tileHeight), tileHeight)
                    Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GridTile(
    tool: Tool,
    glance: HomeGlance,
    onOpen: (Tool) -> Unit,
    onFlashlightToggle: (Boolean) -> Unit,
    onPin: (Tool) -> Unit,
    modifier: Modifier = Modifier,
    heights: UniformHeight? = null,
) {
    val dark = appColors.isDark
    HalfTile(
        tool.icon, tool.palette.accent, tool.palette.onAccent, tool.palette.tint(dark), tool.palette.ink(dark),
        stringResource(tool.title), glance.status(tool),
        Modifier.tileClick({ onOpen(tool) }, { onPin(tool) }), modifier, picture = tool.picture, heights = heights,
    ) {
        // beside the badge: the torch switch, and how much of the running timer is left
        when (tool) {
            Tool.FLASHLIGHT -> if (glance.flashlightAvailable) AppSwitch(
                checked = glance.flashlightOn,
                onCheckedChange = onFlashlightToggle,
                label = stringResource(R.string.tool_flashlight),
                onColor = tool.palette.accent,
                width = 60.dp,
            )
            Tool.TIMER -> glance.timerProgress?.let { MiniRing(it, tool.palette.accent) }
            else -> Unit
        }
    }
}

/** Settings sit among the tools as a neutral tile, always last; it cannot be pinned, hidden or moved. */
@Composable
private fun SettingsTile(onClick: () -> Unit, modifier: Modifier = Modifier, heights: UniformHeight? = null) {
    val c = appColors
    HalfTile(
        AppIcons.Tune, c.text, c.background, c.surface, c.text,
        stringResource(R.string.settings), stringResource(R.string.settings_status),
        Modifier.tileClick(onClick, onLongClick = null), modifier, picture = R.drawable.tool_settings, heights = heights,
    )
}

/** Tap opens; long-press (tools only) offers to pin the tool to the launcher's home screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.tileClick(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = 600f), label = "press")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = interaction,
            indication = ripple(),
            onClickLabel = stringResource(R.string.home_open),
            onLongClickLabel = if (onLongClick != null) stringResource(R.string.home_pin) else null,
            onLongClick = onLongClick?.let {
                {
                    Vibration.click()
                    it()
                }
            },
            onClick = onClick,
        )
}

@Composable
private fun MiniRing(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val track = if (appColors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f)
    Canvas(modifier.size(44.dp)) {
        val stroke = 5.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}
