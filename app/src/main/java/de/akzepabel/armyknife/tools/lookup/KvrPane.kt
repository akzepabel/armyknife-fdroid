package de.akzepabel.armyknife.tools.lookup

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import de.akzepabel.armyknife.ui.components.AppIcons
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * Schifffahrt's lights, shapes and sound signals at sea: the KVR's Rules 20-37 in their two parts, each rule with the
 * licence catalogues' pictures that show it; a tap shows each picture with the catalogue's answer, then the rule's wording.
 */
@Composable
internal fun ColumnScope.KvrPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val kvr = remember { Kvr.get(context) }
    val found = remember(query) { kvr.search(query) }
    var open by rememberSaveable { mutableIntStateOf(0) }
    LookupSearchField(query, onQuery, stringResource(R.string.kvr_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Sentences)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(R.string.kvr_part_c to 20..31, R.string.kvr_part_d to 32..37).forEach { (title, range) ->
            val inPart = found.filter { it.number in range }
            if (inPart.isEmpty()) return@forEach
            item(key = "part${range.first}") { Overline(stringResource(title), Modifier.padding(top = 4.dp)) }
            items(inPart, key = { it.number }) { rule ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                        .pressable(label = rule.title) { open = rule.number }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.kvr_rule, rule.number, rule.title), style = AppType.button, color = appColors.text)
                    if (rule.pictures.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rule.pictures.forEach { KvrPicture(kvr.picturePath(it.asset), 72.dp) }
                    }
                }
            }
        }
        if (found.isEmpty()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.kvr_sources), style = AppType.small, color = appColors.muted) }
    }
    val rule = kvr.rules.firstOrNull { it.number == open }
    // the line whose signal is playing; leaving it (or the dialog) stops it
    var playing by remember(open) { mutableStateOf("") }
    LaunchedEffect(playing) {
        if (playing.isNotEmpty()) {
            playTones(toneSteps(Kvr.tones(playing)), HORN_HZ)
            playing = ""
        }
    }
    if (rule != null) AlertDialog(
        onDismissRequest = { open = 0 },
        title = { Text(stringResource(R.string.kvr_rule, rule.number, rule.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // the pictures first: a long rule (27) would push them out of sight
                rule.pictures.forEach { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        KvrPicture(kvr.picturePath(p.asset), 140.dp)
                        Text(p.answer, style = AppType.small, color = appColors.text)
                        Text(p.source, style = AppType.small, color = appColors.muted)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rule.lines.forEach { line ->
                        val tones = if (rule.number in Kvr.SOUND_RULES) Kvr.tones(line) else ""
                        if (tones.isEmpty()) Text(line, style = AppType.small, color = appColors.text)
                        else Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(appColors.surface2)
                                .pressable(label = line) { playing = if (playing == line) "" else line }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Tones(tones)
                                Text(line, style = AppType.small, color = appColors.text)
                            }
                            Icon(
                                if (playing == line) AppIcons.Stop else AppIcons.Play,
                                stringResource(if (playing == line) R.string.binsch_stop else R.string.guide_play),
                                Modifier.size(24.dp), tint = LookupPalette.accent,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = 0 }) { Text(stringResource(R.string.action_done)) } },
    )
}

/** A picture as printed (the catalogues' night pictures on black, day pictures on white), from lookup/[dir], [height] high. */
@Composable
private fun KvrPicture(path: String, height: Dp) {
    val context = LocalContext.current
    val bitmap = remember(path) {
        runCatching { context.assets.open(path).use { s -> BitmapFactory.decodeStream(s)?.asImageBitmap() } }.getOrNull()
    } ?: return
    Image(
        bitmap, null,
        Modifier.height(height).size(height * bitmap.width / bitmap.height, height).clip(RoundedCornerShape(8.dp)),
        contentScale = ContentScale.Fit,
    )
}
