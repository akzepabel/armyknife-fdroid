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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * Schifffahrt's inland waterway signs (BinSchStrO Anlage 7): every sign in its group, three to a row, found by
 * code or a word of its wording; a tap shows its pictures, the regulation's wording and its paragraphs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.BinschSignsPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val signs = remember { BinschSigns.get(context) }
    val found = remember(query) { signs.search(query) }
    var openId by rememberSaveable { mutableStateOf("") }
    val groups = listOf(
        'A' to R.string.binsch_group_a, 'B' to R.string.binsch_group_b, 'C' to R.string.binsch_group_c,
        'D' to R.string.binsch_group_d, 'E' to R.string.binsch_group_e,
    )
    LookupSearchField(query, onQuery, stringResource(R.string.binsch_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Sentences)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        groups.forEach { (letter, title) ->
            val inGroup = found.filter { it.group == letter }
            if (inGroup.isEmpty()) return@forEach
            item(key = "group$letter") { Overline(stringResource(title), Modifier.padding(top = 4.dp)) }
            items(inGroup.chunked(3), key = { row -> row.first().id }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { sign ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 120.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                                .pressable(label = sign.label) { openId = sign.id }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SignPicture(signs.pictures, sign.pictures.firstOrNull()?.asset, 72.dp)
                            Text(sign.label, style = AppType.button, color = appColors.text, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        if (found.isEmpty()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.binsch_sources), style = AppType.small, color = appColors.muted) }
    }
    val open = signs.all.firstOrNull { it.id == openId }
    if (open != null) AlertDialog(
        onDismissRequest = { openId = "" },
        title = { Text(open.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // a named picture and the variants after it ("rote Lichter": three ways to show them) stay together
                open.pictureGroups().forEach { group ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                            group.forEach { SignPicture(signs.pictures, it.asset, if (open.pictures.size > 1) 72.dp else 120.dp) }
                        }
                        val caption = group.first().caption
                        if (caption.isNotEmpty()) Text(caption, style = AppType.small, color = appColors.muted)
                    }
                }
                Text(open.meaning, style = AppType.body, color = appColors.text)
                if (open.references.isNotEmpty()) Text(open.references, style = AppType.small, color = appColors.muted)
            }
        },
        confirmButton = { TextButton(onClick = { openId = "" }) { Text(stringResource(R.string.action_done)) } },
    )
}

/** A sign's picture from lookup/binsch (the regulation's, on white), on a white card fitted into a [size] square. */
@Composable
private fun SignPicture(dir: String, asset: String?, size: Dp) {
    val context = LocalContext.current
    val bitmap = remember(asset) {
        asset?.let { runCatching { context.assets.open("lookup/$dir/$it.webp").use { s -> BitmapFactory.decodeStream(s)?.asImageBitmap() } }.getOrNull() }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(
            bitmap, null,
            Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).padding(4.dp),
            contentScale = ContentScale.Fit,
        )
    }
}
