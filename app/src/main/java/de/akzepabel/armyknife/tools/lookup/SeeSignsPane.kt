package de.akzepabel.armyknife.tools.lookup

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Schifffahrt's sea signs (SeeSchStrO Anlage I, from ELWIS): every sign in its group, three to a row, found by code or
 * a word; a tap shows its wording and pictures in the page's order (the buoys' colours, shapes, topmarks and lights).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.SeeSignsPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val signs = remember { SeeSigns.get(context) }
    val found = remember(query) { signs.search(query) }
    var openCode by rememberSaveable { mutableStateOf("") }
    LookupSearchField(query, onQuery, stringResource(R.string.see_signs_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Sentences)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        signs.groups.forEach { (letter, title) ->
            val inGroup = found.filter { it.group == letter }
            if (inGroup.isEmpty()) return@forEach
            item(key = "group$letter") { Overline("$letter. $title", Modifier.padding(top = 4.dp)) }
            items(inGroup.chunked(3), key = { row -> row.first().code }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { sign ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 150.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                                .pressable(label = "${sign.code} ${sign.title}") { openCode = sign.code }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { SeePicture(sign.firstPicture, 72.dp) }
                            Text(sign.code, style = AppType.button, color = appColors.text, maxLines = 1)
                            Text(sign.title, style = AppType.small.copy(hyphens = Hyphens.Auto), color = appColors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        if (found.isEmpty()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.see_signs_sources), style = AppType.small, color = appColors.muted) }
    }
    val open = signs.all.firstOrNull { it.code == openCode }
    if (open != null) AlertDialog(
        onDismissRequest = { openCode = "" },
        title = { Text("${open.code} ${open.title}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                open.blocks.forEach { block ->
                    when (block) {
                        is SeeBlock.Lines -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            block.lines.forEach { Text(it, style = AppType.small, color = appColors.text) }
                        }
                        is SeeBlock.Pictures -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            block.assets.forEach { SeePicture(it, 240.dp, printed = true) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { openCode = "" }) { Text(stringResource(R.string.action_done)) } },
    )
}

/**
 * A picture of Anlage I as ELWIS prints it, on a white card: fitted into [size], or [printed] at one scale for all
 * (0.8 dp a pixel, at most [size] wide) so a sign's buoys keep their sizes to each other.
 */
@Composable
private fun SeePicture(asset: String?, size: Dp, printed: Boolean = false) {
    val context = LocalContext.current
    val bitmap = remember(asset) {
        asset?.let { runCatching { context.assets.open("lookup/see_signs/$it.webp").use { s -> BitmapFactory.decodeStream(s)?.asImageBitmap() } }.getOrNull() }
    } ?: return
    val box = if (printed) {
        val scale = minOf(0.8f, size.value / bitmap.width)
        Modifier.size((bitmap.width * scale).dp, (bitmap.height * scale).dp)
    } else if (bitmap.width >= bitmap.height) Modifier.size(size, size * bitmap.height / bitmap.width)
    else Modifier.size(size * bitmap.width / bitmap.height, size)
    Image(
        bitmap, null,
        Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).padding(4.dp).then(box),
        contentScale = ContentScale.Fit,
    )
}
