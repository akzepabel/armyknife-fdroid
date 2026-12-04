package de.akzepabel.armyknife.tools.lookup

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.Feedback
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A result card above a list, as on a plate country's page, that folds up as the list scrolls up:
 * it shrinks to its head (the part marked with [cardHead]: the picture and name, say) and stays
 * that small, and opens again only once the list is back at its top, so a short scroll down shows
 * the rows above. Every list behaves the same: picking a row (any change of the key given to
 * [rememberCollapsingCard]) or a search shows it in the card and opens the card whole, and the
 * list stays where it is ([open]). A tap on the folded card opens it too, with the list back at
 * its top, so what the list shows about the card's entry (an airport's runways) sits right under
 * it again ([reveal]). The field
 * and other controls below the card stay put. Put [connection] on the column holding the card
 * ([CollapsingCardBox]) and the list. A card without a head doesn't fold.
 */
@Stable
internal class CollapsingCard(val list: LazyListState, private val scope: CoroutineScope) {
    var shows: Any? = null
    var height by mutableIntStateOf(0)
    var offset by mutableFloatStateOf(0f)

    /** Where the head ends, from the card's top, in pixels; -1 while there is none. */
    var head by mutableIntStateOf(-1)

    /** Room left under the head when folded, so the card still ends in its own padding. */
    var below = 0

    internal var box: LayoutCoordinates? = null

    /** Folded all the way: stays cut at its head when what it shows grows or shrinks. */
    internal var folded = false

    /** How much of the card can fold away. */
    private val foldable: Int get() = if (head < 0) 0 else (height - head - below).coerceAtLeast(0)

    private fun move(dy: Float): Offset {
        val next = (offset + dy).coerceIn(-foldable.toFloat(), 0f)
        val used = next - offset
        offset = next
        folded = foldable > 0 && next <= -foldable
        return Offset(0f, used)
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0) move(available.y) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0) move(available.y) else Offset.Zero
    }

    /** Opens the card whole, as a pick or a search does; the list stays where it is. */
    fun open() {
        folded = false
        if (offset < 0f) scope.launch { animate(offset, 0f) { v, _ -> offset = v } }
    }

    /** Opens the card and brings the list back to its top, as a tap on the folded card does. */
    fun reveal() {
        open()
        if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) scope.launch { list.animateScrollToItem(0) }
    }
}

/**
 * [shows] is what the card shows (the picked row's key): when it changes, the card opens whole. A
 * list at its top stays there, so rows about the entry that appear above the others (an airport's
 * runways) show under the card rather than above the screen.
 */
@Composable
internal fun rememberCollapsingCard(list: LazyListState, shows: Any?): CollapsingCard {
    val scope = rememberCoroutineScope()
    val card = remember(list) { CollapsingCard(list, scope) }
    card.shows = shows
    // read while composing, before the list has laid out the new rows
    val atTop = remember(shows) { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 }
    val started = remember { booleanArrayOf(false) }
    LaunchedEffect(shows) {
        if (!started[0]) {
            started[0] = true
            return@LaunchedEffect
        }
        card.open()
        if (atTop) list.scrollToItem(0)
    }
    return card
}

/** The part of the card that stays when it folds: its end is where the card is cut. */
internal fun Modifier.cardHead(state: CollapsingCard): Modifier = onGloballyPositioned { c ->
    val box = state.box ?: return@onGloballyPositioned
    if (box.isAttached) state.head = (box.localPositionOf(c, Offset.Zero).y + c.size.height).roundToInt()
}

internal val LocalReportSection = compositionLocalOf<String?> { null }

/** One quiet menu used by lookup cards and school topics. */
@Composable
internal fun ReportErrorMenu(section: String, entry: String) {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val label = stringResource(R.string.report_error)
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(48.dp).pressable(label = label) { open = true }, contentAlignment = Alignment.Center) {
            Icon(AppIcons.MoreVertical, null, Modifier.size(20.dp), tint = appColors.muted)
        }
        DropdownMenu(open, { open = false }, containerColor = appColors.surface) {
            DropdownMenuItem(text = { Text(label, style = AppType.body, color = appColors.text) }, onClick = {
                open = false
                Feedback.mail(context, label, Feedback.errorBody(context, section, entry, language))
            })
        }
    }
}

/**
 * Holds the card: as tall as its part still open, cut at the bottom with the card's rounded
 * corners. [corner] is the card's corner radius, [below] the room kept under its head.
 */
@Composable
internal fun CollapsingCardBox(state: CollapsingCard, modifier: Modifier = Modifier, corner: Dp = 28.dp, below: Dp = 12.dp,
                                reportEntry: String = state.shows?.toString().orEmpty(), content: @Composable () -> Unit) {
    val density = LocalDensity.current
    state.below = with(density) { below.roundToPx() }
    Box(
        modifier
            .clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
            .layout { measurable, constraints ->
                val card = measurable.measure(constraints)
                state.height = card.height
                // a card grown shorter than it was folded: no more folded than it can be
                val most = if (state.head < 0) 0f else (card.height - state.head - state.below).coerceAtLeast(0).toFloat()
                if (state.offset < -most || state.folded) state.offset = -most
                layout(card.width, (card.height + state.offset).roundToInt().coerceAtLeast(0)) { card.place(0, 0) }
            }
            .onPlaced { state.box = it }
            .semantics { if (state.offset < 0f) onClick { state.reveal(); true } }
            // a tap on the folded card opens it; the tap still reaches what is under it
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                    if (state.offset < 0f && (up.position - down.position).getDistance() < viewConfiguration.touchSlop) state.reveal()
                }
            },
    ) {
        Column {
            content()
            val section = LocalReportSection.current
            if (section != null && reportEntry.isNotBlank()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End) {
                    ReportErrorMenu(section, reportEntry)
                }
            }
        }
    }
}
