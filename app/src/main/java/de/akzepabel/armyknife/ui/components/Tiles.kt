package de.akzepabel.armyknife.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.theme.AppType

/**
 * One height for a whole grid of tiles: the tallest any of them has needed so far. It only grows,
 * so larger text or a long German status lifts every tile at once instead of just its row.
 */
@Stable
class UniformHeight {
    internal var px by mutableIntStateOf(0)

    /** The tiles' status lines share a height too, so the titles above them sit on one line. */
    internal val status: UniformHeight by lazy { UniformHeight() }
}

@Composable
fun rememberUniformHeight() = remember { UniformHeight() }

/** Makes this tile at least as tall as the others sharing [height], and them as tall as this one. */
fun Modifier.uniformHeight(height: UniformHeight) = layout { measurable, constraints ->
    val min = height.px.coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(constraints.copy(minHeight = min))
    if (placeable.height > height.px) height.px = placeable.height
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** A half-width tile, on home and in Look up: badge top left, title and status at the bottom. [click] goes inside the clip. */
@Composable
fun HalfTile(
    icon: ImageVector,
    accent: Color,
    onAccent: Color,
    tint: Color,
    ink: Color,
    title: String,
    status: String,
    click: Modifier,
    modifier: Modifier = Modifier,
    /** A picture in place of the flat badge: a tool's, or a Look up section's. */
    @DrawableRes picture: Int? = null,
    /** The grid's shared height: pass it so this tile's title lines up with its neighbours'. */
    heights: UniformHeight? = null,
    /** Top right, beside the badge: a switch or a progress ring. */
    corner: @Composable () -> Unit = {},
) {
    Column(
        modifier
            .heightIn(min = 118.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(tint)
            .then(click)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (picture != null) ToolPicture(picture, 46.dp) else ToolBadge(icon, accent, onAccent, 46.dp, 12.dp, 24.dp)
            Spacer(Modifier.weight(1f))
            corner()
        }
        Spacer(Modifier.weight(1f))
        Column {
            FitText(title, style = AppType.tileTitle, color = ink, minSize = 12.sp)
            // Three lines, so larger text and longer German statuses still fit; the other tiles grow with it.
            if (status.isNotEmpty()) {
                Text(status, style = AppType.small, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = if (heights != null) Modifier.uniformHeight(heights.status) else Modifier)
            }
        }
    }
}
