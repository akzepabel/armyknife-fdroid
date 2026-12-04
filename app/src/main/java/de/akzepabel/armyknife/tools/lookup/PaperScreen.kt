package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.NumberFormat
import java.util.Locale

private val palette get() = LookupPalette

/**
 * Paper, envelope, photo and card sizes: a chip per group, the picked size in millimetres and
 * inches, and the group's sizes below, each drawn to scale, where tapping one picks it. A search
 * ("A4", "DL") opens on that size; printers' units are converted under Length in the converter.
 */
@Composable
fun PaperScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    var state by remember {
        val stored = PaperState(
            group = prefs.getInt("paper_group", 0).takeIf { it in PaperGroups.indices } ?: 0,
            picks = PaperState.decode(prefs.getString("paper_picks", null)),
        )
        mutableStateOf(paperSearch(initial).firstOrNull()?.let { stored.showing(it) } ?: stored)
    }
    val update: ((PaperState) -> PaperState) -> Unit = { f ->
        state = f(state)
        prefs.edit { putInt("paper_group", state.group); putString("paper_picks", PaperState.encode(state.picks)) }
    }
    val group = PaperGroups[state.group]
    val size = state.size
    val dark = appColors.isDark
    val locale = LocalConfiguration.current.locales[0]
    val title = stringResource(R.string.lookup_paper)
    // the glyph in the main card and holding the card share this
    val shareOn = true
    val shareText: () -> String? = shareText@{
        size.label(locale) + ": " + dimensions(size, 1.0, 1, "mm", locale) + " (" + dimensions(size, 1 / 25.4, 2, "in", locale) + ")"
    }
    // the card slides away as the sizes scroll up; picking brings it back
    val card = rememberCollapsingCard(rememberLazyListState(), state.group to state.size)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp).nestedScroll(card.connection), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GroupChips(state.group, update)
            CollapsingCardBox(card) {
                Box {
                    Column(
                        Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
                            .semantics(mergeDescendants = true) {},
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(size.label(locale) + " · " + stringResource(group.title), style = AppType.label, color = palette.ink(dark))
                        BasicText(
                            dimensions(size, 1.0, 1, "mm", locale),
                            style = AppType.title.copy(color = appColors.text),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 28.sp),
                            modifier = Modifier.cardHead(card),
                        )
                        Text(dimensions(size, 1 / 25.4, 2, "in", locale), style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp), color = appColors.text)
                        size.fits?.let { Text(stringResource(it), style = AppType.small, color = palette.ink(dark)) }
                    }
                    ShareGlyph(enabled = shareOn, tint = palette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
                }
            }
            Sizes(group, state.picked(state.group), update, card, Modifier.weight(1f).padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun GroupChips(current: Int, update: ((PaperState) -> PaperState) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { listState.scrollToItem(current) }
    LazyRow(state = listState, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(PaperGroups) { i, group ->
            val on = i == current
            val name = stringResource(group.title)
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) palette.accent else appColors.surface)
                    .then(if (on) Modifier else Modifier.border(1.dp, appColors.outline, RoundedCornerShape(50)))
                    .pressable(role = Role.RadioButton, label = name) { update { it.copy(group = i) } }
                    .semantics { selected = on }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(name, style = AppType.label, color = if (on) palette.onAccent else appColors.text)
            }
        }
    }
}

/** The group's sizes, each drawn to scale against the group's biggest, so the others show how much smaller they are. */
@Composable
private fun Sizes(group: PaperGroup, picked: Int, update: ((PaperState) -> PaperState) -> Unit, card: CollapsingCard, modifier: Modifier) {
    val dark = appColors.isDark
    val locale = LocalConfiguration.current.locales[0]
    val biggest = group.sizes.maxOf { maxOf(it.width, it.height) }
    val listState = card.list
    // Opens with the picked size in view.
    LaunchedEffect(group) { listState.scrollToItem((picked - 2).coerceAtLeast(0)) }
    LazyColumn(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface),
        listState,
        contentPadding = PaddingValues(8.dp),
    ) {
        itemsIndexed(group.sizes, key = { i, _ -> "${group.title}.$i" }) { i, paper ->
            val on = i == picked
            val ink = if (on) palette.ink(dark) else appColors.text
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) palette.tint(dark) else Color.Transparent)
                    .pressable(role = Role.RadioButton) { update { it.pick(i) } }
                    .semantics(mergeDescendants = true) { selected = on }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val outline = if (on) palette.ink(dark) else appColors.muted
                Canvas(Modifier.size(36.dp)) {
                    val k = this.size.height / biggest.toFloat()
                    val w = (paper.width * k).toFloat().coerceAtLeast(3f)
                    val h = (paper.height * k).toFloat().coerceAtLeast(4f)
                    val tl = Offset((this.size.width - w) / 2, (this.size.height - h) / 2)
                    drawRoundRect(outline.copy(alpha = 0.12f), tl, Size(w, h), CornerRadius(3f))
                    drawRoundRect(outline, tl, Size(w, h), CornerRadius(3f), style = Stroke(2f))
                }
                FitText(paper.label(locale), style = AppType.title.copy(fontSize = 16.sp), color = ink, modifier = Modifier.width(72.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        dimensions(paper, 1.0, 1, "mm", locale),
                        style = AppType.numeric.copy(fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, letterSpacing = 0.sp),
                        color = ink,
                    )
                    paper.fits?.let { Text(stringResource(it), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = appColors.muted) }
                }
            }
        }
        group.source?.let { src ->
            item(key = "${group.title}.source") {
                Text(stringResource(src), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = appColors.muted, modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
            }
        }
    }
}

/** "210 × 297 mm", "8.27 × 11.69 in": the size's sides times [perMm], to [digits] decimals. */
private fun dimensions(s: PaperSize, perMm: Double, digits: Int, symbol: String, locale: Locale): String {
    val f = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = digits }
    return "${f.format(s.width * perMm)} × ${f.format(s.height * perMm)} $symbol"
}
