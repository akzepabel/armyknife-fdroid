package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/** Tap a label symbol to read what it means. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CareScreen(onBack: () -> Unit) {
    var group by rememberSaveable { mutableIntStateOf(0) }
    var index by rememberSaveable { mutableIntStateOf(7) }
    val dark = appColors.isDark
    val selected = CareGroups[group].symbols[index]

    val title = stringResource(R.string.lookup_care)
    val cardText = CareGroups.flatMap { careGroup ->
        val heading = stringResource(careGroup.name).uppercase()
        careGroup.symbols.map { heading to stringResource(it.meaning) }
    }
    val cardMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val meaningStyle = AppType.button.copy(fontSize = 16.sp, lineHeight = 22.sp)
    val headingMeasureStyle = LocalTextStyle.current.merge(AppType.overline)
    val meaningMeasureStyle = LocalTextStyle.current.merge(meaningStyle)
    // the card slides away as the symbols scroll up; picking brings it back
    val card = rememberCollapsingCard(rememberLazyListState(), group to index)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            CollapsingCardBox(card) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val cardHeight = remember(maxWidth, density, cardMeasurer, cardText, headingMeasureStyle, meaningMeasureStyle) {
                        val textWidth = with(density) {
                            (maxWidth.roundToPx() - 2 * 16.dp.roundToPx() - 72.dp.roundToPx() - 16.dp.roundToPx()).coerceAtLeast(1)
                        }
                        val headingWidth = (textWidth - with(density) { 2 * 4.dp.roundToPx() }).coerceAtLeast(1)
                        val tallest = cardText.maxOf { (heading, meaning) ->
                            cardMeasurer.measure(heading, headingMeasureStyle, constraints = Constraints(maxWidth = headingWidth)).size.height +
                                cardMeasurer.measure(meaning, meaningMeasureStyle, constraints = Constraints(maxWidth = textWidth)).size.height
                        }
                        maxOf(104.dp, with(density) { (tallest + 2 * 12.dp.roundToPx()).toDp() })
                    }
                    Row(
                        Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = cardHeight).clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CareIcon(selected, LookupPalette.ink(dark), 72.dp, 2.4f)
                        Column(Modifier.weight(1f)) {
                            Overline(stringResource(CareGroups[group].name), Modifier.padding(start = 0.dp))
                            Text(stringResource(selected.meaning), style = meaningStyle, color = appColors.text)
                        }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CareGroups.forEachIndexed { gi, g ->
                    item(key = gi) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Overline(stringResource(g.name))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                g.symbols.forEachIndexed { si, s ->
                                    val on = gi == group && si == index
                                    Box(
                                        Modifier.size(56.dp, 52.dp).clip(RoundedCornerShape(20.dp))
                                            .background(if (on) LookupPalette.accent else appColors.surface)
                                            .then(if (on) Modifier else Modifier.border(1.dp, appColors.outline, RoundedCornerShape(20.dp)))
                                            .pressable(role = Role.RadioButton, label = stringResource(s.meaning)) { group = gi; index = si }
                                            .semantics { this.selected = on },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CareIcon(s, if (on) LookupPalette.onAccent else appColors.text, 42.dp, 2.6f)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "source") {
                    Text(stringResource(R.string.care_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}

/** Draws [symbol] from its 48 × 44 paths at [width]. */
@Composable
private fun CareIcon(symbol: CareSymbol, color: Color, width: Dp, strokeWidth: Float) {
    val paths = remember(symbol) { symbol.paths.map { PathParser().parsePathString(it).toPath() } }
    val fill = remember(symbol) { symbol.fill.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() } }
    val measurer = rememberTextMeasurer()
    val style = AppType.title.copy(fontSize = 1.sp)
    Canvas(Modifier.size(width, width * 44f / 48f)) {
        val k = size.width / 48f
        scale(k, k, pivot = Offset.Zero) {
            paths.forEach { drawPath(it, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            fill?.let { drawPath(it, color) }
        }
        if (symbol.label.isNotEmpty()) {
            val text = measurer.measure(symbol.label, TextStyle(fontFamily = style.fontFamily, fontWeight = style.fontWeight, fontSize = (symbol.labelSize * k).toSp(), color = color))
            drawText(text, topLeft = Offset(24f * k - text.size.width / 2f, symbol.labelY * k - text.size.height * 0.78f))
        }
    }
}
