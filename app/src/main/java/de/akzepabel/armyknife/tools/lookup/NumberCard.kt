package de.akzepabel.armyknife.tools.lookup

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors

/** One piece of a number with what it is; [wrong] marks it in red. */
internal data class NumberPart(val value: String, val label: String, val wrong: Boolean = false)

internal enum class NumberCheck { OK, BAD, PLAIN }

/**
 * A number taken apart (Banks, ISBN): its kind, an optional name, its pieces underlined with what
 * each is, and what its check said. Holding it copies [copy]; the glyph shares it. [headModifier]
 * marks the part that stays when the card folds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NumberCard(
    palette: ToolPalette,
    kind: String,
    name: String?,
    parts: List<NumberPart>,
    status: String?,
    check: NumberCheck,
    copy: String,
    headModifier: Modifier = Modifier,
) {
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val red = if (dark) Color(0xFFFF9B8F) else Color(0xFFB3261E)
    Box {
        Column(
            Modifier.holdToCopy { copy }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(headModifier.padding(end = 28.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(kind, style = AppType.small.copy(fontSize = 12.sp, letterSpacing = 1.sp), color = ink)
                if (name != null) Text(name, style = AppType.title.copy(fontSize = 18.sp, lineHeight = 24.sp), color = appColors.text)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEach { p ->
                    val color = if (p.wrong) red else appColors.text
                    Column(Modifier.width(IntrinsicSize.Max)) {
                        Text(p.value, style = AppType.title.copy(fontSize = 21.sp, lineHeight = 28.sp, fontFeatureSettings = "tnum"), color = color, softWrap = false)
                        Box(Modifier.fillMaxWidth().height(2.dp).background(color))
                        if (p.label.isNotEmpty()) Text(p.label, style = AppType.small.copy(fontSize = 11.sp, lineHeight = 16.sp), color = ink, softWrap = false)
                    }
                }
            }
            if (status != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (check) {
                        NumberCheck.OK -> Icon(AppIcons.Check, null, Modifier.size(20.dp), tint = ink)
                        NumberCheck.BAD -> Icon(AppIcons.Close, null, Modifier.size(20.dp), tint = red)
                        NumberCheck.PLAIN -> Unit
                    }
                    Text(status, style = AppType.button.copy(fontSize = 14.sp, lineHeight = 20.sp), color = if (check == NumberCheck.BAD) red else ink)
                }
            }
        }
        ShareGlyph(enabled = true, tint = ink, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { copy }
    }
}

/**
 * Label and value, line under line; holding a line copies its value. [lastWhole] gives the last line
 * its own width, so a long number stays on one line.
 */
@Composable
internal fun FactsCard(facts: List<Pair<String, String>>, modifier: Modifier = Modifier, lastWhole: Boolean = false) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
        facts.forEachIndexed { i, (label, value) ->
            if (i > 0) HorizontalDivider(color = appColors.background)
            if (lastWhole && i == facts.lastIndex) {
                Column(Modifier.fillMaxWidth().holdToCopy { value }.heightIn(min = 48.dp).padding(vertical = 8.dp)) {
                    Text(label, style = AppType.small, color = appColors.muted)
                    FitText(value, style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                }
                return@forEachIndexed
            }
            Row(
                Modifier.fillMaxWidth().holdToCopy { value }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = AppType.small, color = appColors.muted)
                Text(value, style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** What the clipboard holds, read only when the paste button is tapped. */
internal fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    return manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}
