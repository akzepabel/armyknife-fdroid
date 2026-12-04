package de.akzepabel.armyknife.ui.components

import androidx.compose.ui.res.stringResource
import de.akzepabel.armyknife.R
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val LOOPS = 2_000

/**
 * A looping number wheel (0 until [count]) that snaps to the centre row. [visibleRows] is odd;
 * rows shrink and fade with distance from the centre. Ticks haptically as values pass.
 */
@Composable
fun WheelPicker(
    value: Int,
    count: Int,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    visibleRows: Int = 5,
    rowHeight: Dp = 60.dp,
    textStyle: TextStyle,
    centerColor: Color,
    sideColor: Color,
    centerSize: TextUnit,
    sideSize: TextUnit,
) {
    val increase = stringResource(R.string.wheel_increase)
    val decrease = stringResource(R.string.wheel_decrease)
    val half = visibleRows / 2
    val start = remember { count * (LOOPS / 2) + value }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val scope = rememberCoroutineScope()
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val onChange by rememberUpdatedState(onValueChange)

    // With content padding of `half` rows, the centred item is the first visible one, rounded.
    val centered by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex + if (listState.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centered }.distinctUntilChanged().drop(1).collect {
            Vibration.tick()
            onChange(it.mod(count))
        }
    }

    // External changes (presets) move the wheel.
    LaunchedEffect(value) {
        if (centered.mod(count) != value && !listState.isScrollInProgress) {
            val delta = (value - centered.mod(count))
            listState.scrollToItem(centered + delta)
        }
    }

    fun step(by: Int) = scope.launch { listState.animateScrollToItem(centered + by) }

    Box(
        modifier
            .height(rowHeight * visibleRows)
            .semantics {
                contentDescription = label
                stateDescription = value.toString()
                customActions = listOf(
                    CustomAccessibilityAction(increase) { step(1); true },
                    CustomAccessibilityAction(decrease) { step(-1); true },
                )
            },
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState),
            contentPadding = PaddingValues(vertical = rowHeight * half),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(count * LOOPS) { index ->
                val distance = abs(index - centered)
                val n = index.mod(count)
                Box(
                    Modifier
                        .height(rowHeight)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = if (distance > half) 0f else 1f - distance * 0.18f }
                        .pressable(label = n.toString()) { step(index - centered) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "%02d".format(n),
                        style = textStyle.copy(fontSize = if (distance == 0) centerSize else sideSize),
                        color = if (distance == 0) centerColor else sideColor,
                    )
                }
            }
        }
    }
}
