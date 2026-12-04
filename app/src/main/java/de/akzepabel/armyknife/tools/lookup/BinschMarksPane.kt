package de.akzepabel.armyknife.tools.lookup

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Schifffahrt's inland vessel marks (BinSchStrO Anlage 3): the legend and the Anlage's notes, then every Bild with its
 * night and day pictures and its paragraphs, found by number, paragraph or a word.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.VesselMarksPane(query: String, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val marks = remember { BinschMarks.get(context) }
    val found = remember(query) { marks.search(query) }
    LookupSearchField(query, onQuery, stringResource(R.string.binsch_marks_hint), Modifier.padding(top = 16.dp), caps = KeyboardCapitalization.Sentences)
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (query.isBlank()) item(key = "legend") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // the key's symbols side by side as printed
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    marks.legend.forEach { MarkPicture(marks.pictures, it, Modifier, printed = true) }
                }
                marks.notes.forEach { Text(it, style = AppType.small, color = appColors.muted) }
            }
        }
        items(found, key = { it.number }) { m ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.binsch_bild, m.number), style = AppType.button, color = appColors.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.binsch_night to m.night, R.string.binsch_day to m.day).forEach { (label, pics) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(label), style = AppType.small, color = appColors.muted)
                            // no day picture: the regulation prescribes none (§ 3.08 …: only "bei Nacht"); a missing night
                            // picture is a variant whose night marking the Bild before shows (27b), so its box stays empty
                            if (pics.isEmpty()) Box(
                                Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(8.dp)).border(1.dp, appColors.muted.copy(alpha = 0.3f), RoundedCornerShape(8.dp)).padding(8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (label == R.string.binsch_day) Text(stringResource(R.string.binsch_no_day), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center)
                            }
                            pics.forEach { MarkPicture(marks.pictures, it, Modifier.fillMaxWidth()) }
                        }
                    }
                }
                m.caption.split(" / ").forEach { Text(it, style = AppType.small, color = appColors.text) }
            }
        }
        if (found.isEmpty()) item {
            Text(stringResource(R.string.lookup_nothing, query.trim()), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        item { Text(stringResource(R.string.binsch_marks_sources), style = AppType.small, color = appColors.muted) }
    }
}

/**
 * A picture of Anlage 3 as printed (its own black or white ground), as wide as [modifier] lets it be, or [printed]:
 * at one scale for all, so the legend's symbols keep their sizes to each other.
 */
@Composable
private fun MarkPicture(dir: String, asset: String, modifier: Modifier, printed: Boolean = false) {
    val context = LocalContext.current
    val bitmap = remember(asset) {
        runCatching { context.assets.open("lookup/$dir/$asset.webp").use { s -> BitmapFactory.decodeStream(s)?.asImageBitmap() } }.getOrNull()
    } ?: return
    val size = if (printed) Modifier.width((bitmap.width * 0.4f).dp).height((bitmap.height * 0.4f).dp)
    else Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)
    // the legend's symbols are cut close to their words: a white margin keeps them clear of the corners
    val margin = if (printed) Modifier.background(androidx.compose.ui.graphics.Color.White).padding(8.dp) else Modifier
    Image(bitmap, null, modifier.clip(RoundedCornerShape(8.dp)).then(margin).then(size), contentScale = ContentScale.Fit)
}

/**
 * Schifffahrt's inland sound signals (BinSchStrO Anlage 6): the Vorbemerkung, then each section's signals with their
 * tones drawn (short, long, very short, bells) and played on a tap, timed as the Vorbemerkung says.
 */
@Composable
internal fun ColumnScope.SoundSignalsPane() {
    val context = LocalContext.current
    val sounds = remember { BinschSounds.get(context) }
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(-1) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    fun toggle(i: Int) {
        job?.cancel()
        if (playing == i) { playing = -1; return }
        playing = i
        job = scope.launch {
            try { playTones(sounds.all[i].steps(), HORN_HZ) } finally { if (playing == i) playing = -1 }
        }
    }
    LazyColumn(
        Modifier.weight(1f), contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text(sounds.note, style = AppType.small, color = appColors.muted) }
        var section = ' '
        var heading = ""
        sounds.all.forEachIndexed { i, s ->
            if (s.section != section) {
                section = s.section
                heading = ""
                item(key = "section$i") { Overline("${s.section}. ${s.sectionTitle}", Modifier.padding(top = 12.dp)) }
            }
            if (s.heading.isNotEmpty() && s.heading != heading) {
                heading = s.heading
                item(key = "heading$i") { Text(s.heading, style = AppType.label, color = appColors.text, modifier = Modifier.padding(top = 4.dp)) }
            }
            item(key = "signal$i") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                        .then(if (s.playable) Modifier.pressable(label = s.meaning.ifEmpty { s.wording }) { toggle(i) } else Modifier)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.case.isNotEmpty()) Text(s.case, style = AppType.small, color = appColors.muted)
                        Tones(s.tones)
                        if (s.meaning.isNotEmpty()) Text(stringResource(R.string.binsch_quote, s.meaning), style = AppType.body.copy(fontWeight = FontWeight.SemiBold), color = appColors.text)
                        Text(listOf(s.wording, s.who).filter { it.isNotEmpty() }.joinToString(" · "), style = AppType.small, color = appColors.text)
                        if (s.references.isNotEmpty()) Text(s.references, style = AppType.small, color = appColors.muted)
                    }
                    if (s.playable) Icon(
                        if (playing == i) AppIcons.Stop else AppIcons.Play,
                        stringResource(if (playing == i) R.string.binsch_stop else R.string.guide_play),
                        Modifier.size(24.dp), tint = LookupPalette.accent,
                    )
                }
            }
        }
        item { Text(stringResource(R.string.binsch_sounds_sources), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** A ship's horn, lower than the Morse beep. */
internal const val HORN_HZ = 440.0

/** The tones as bars: a short tone short, a long one four times as long, very short ones as ticks, bells as rings. */
@Composable
internal fun Tones(tones: String) {
    if (tones.isEmpty()) return
    val ink = appColors.text
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        tones.forEach { t ->
            when (t) {
                'S' -> Bar(12.dp, ink)
                'L' -> Bar(48.dp, ink)
                'V' -> repeat(6) { Bar(4.dp, ink) }
                'B' -> repeat(3) { Box(Modifier.size(12.dp).border(2.dp, ink, CircleShape)) }
                '*' -> Text("…", style = AppType.label, color = ink)
            }
        }
    }
}

@Composable
private fun Bar(width: Dp, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.width(width).height(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
}
