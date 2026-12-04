package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
/**
 * Signs to spell with. [maritime]: Schifffahrt's signal flags, semaphore and code book; otherwise the
 * Fingeralphabet section's DGS and ASL fingerspelling.
 */
fun FlagsScreen(onBack: () -> Unit, initial: String, maritime: Boolean) {
    val context = LocalContext.current
    val entries = remember { SignalFlags.load(context) }
    val german = LocalConfiguration.current.locales[0].language == "de"
    val tabs = if (maritime) listOf(0, 1, 2, 5, 6, 7, 8, 9, 10, 11) else listOf(3, 4)
    val title = stringResource(if (maritime) R.string.lookup_shipping else R.string.lookup_fingers)
    // 0 signal flags, 1 semaphore, 2 code book, 3 DGS, 4 ASL fingerspelling, 5 ship identities, 6 inland waterway signs; an MMSI/IMO/ENI searched elsewhere opens on 5
    var tab by rememberSaveable(maritime) {
        mutableStateOf(if (maritime && ShipIds.looksLikeId(initial)) 5 else if (maritime && BinschSigns.looksLikeCode(initial)) 6 else tabs.first())
    }
    var signQuery by rememberSaveable { mutableStateOf(if (BinschSigns.looksLikeCode(initial)) initial.trim() else "") }
    var markQuery by rememberSaveable { mutableStateOf("") }
    var seeQuery by rememberSaveable { mutableStateOf("") }
    var kvrQuery by rememberSaveable { mutableStateOf("") }
    var vhfQuery by rememberSaveable { mutableStateOf("") }
    var shipQuery by rememberSaveable { mutableStateOf(if (ShipIds.looksLikeId(initial)) initial.trim() else "") }
    val semaphore = tab == 1
    val hands = tab >= 3
    val dgs = tab == 3
    var query by rememberSaveable { mutableStateOf("") }
    val book = remember { SignalCodeBook.load(context) }
    var input by rememberSaveable { mutableStateOf(initial) }
    var selected by rememberSaveable { mutableStateOf("") }
    // Text: type and see the signals; Tabelle: every sign in rows, meanings written out
    var chart by rememberSaveable { mutableStateOf(false) }
    val dark = appColors.isDark
    val selectedEntry = entries.firstOrNull { it.key == selected }
    ToolScaffold(title, onBack, header = {
        ListPicker(
            title, tabs, tab, { tab = it }, LookupPalette, Modifier.weight(1f, fill = false), showTitle = false,
        ) {
            stringResource(when (it) { 1 -> R.string.flags_semaphore; 2 -> R.string.flags_code; 3 -> R.string.flags_hands_dgs; 4 -> R.string.flags_hands_asl; 5 -> R.string.ship_ids; 6 -> R.string.binsch_signs; 7 -> R.string.binsch_marks; 8 -> R.string.binsch_sounds; 9 -> R.string.see_signs; 10 -> R.string.kvr; 11 -> R.string.vhf; else -> R.string.flags_signal })
        }
    }) {
        if (tab == 6) {
            BinschSignsPane(signQuery) { signQuery = it }
            return@ToolScaffold
        }
        if (tab == 7) {
            VesselMarksPane(markQuery) { markQuery = it }
            return@ToolScaffold
        }
        if (tab == 8) {
            SoundSignalsPane()
            return@ToolScaffold
        }
        if (tab == 9) {
            SeeSignsPane(seeQuery) { seeQuery = it }
            return@ToolScaffold
        }
        if (tab == 10) {
            KvrPane(kvrQuery) { kvrQuery = it }
            return@ToolScaffold
        }
        if (tab == 11) {
            VhfPane(vhfQuery) { vhfQuery = it }
            return@ToolScaffold
        }
        if (tab == 5) {
            ShipIdsPane(shipQuery) { shipQuery = it }
            return@ToolScaffold
        }
        if (tab == 2) {
            Segmented(
                listOf(false, true), chart, { chart = it },
                label = { stringResource(if (it) R.string.alpha_tab_chart else R.string.flags_mode_decode) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp), height = 48.dp,
            )
            if (chart) {
                CodeBookChart(book, entries, german, dark) { query = it; chart = false }
                return@ToolScaffold
            }
            LookupSearchField(query, { query = it }, stringResource(R.string.flags_code_hint), Modifier.padding(top = 12.dp), caps = KeyboardCapitalization.Characters)
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val code = SignalCodeBook.normalise(query)
                codeBookResults(query, book, entries.firstOrNull { it.key == code && code.length == 1 }, german, dark) { query = it }
                item { FlagKeypad(onKey = { query = appendFlag(query, it) }, onBack = { query = query.dropLast(1) }) }
                item { Text(stringResource(R.string.flags_code_sources), style = AppType.small, color = appColors.muted) }
            }
            return@ToolScaffold
        }
        Segmented(
            listOf(false, true), chart, { chart = it },
            label = { stringResource(if (it) R.string.alpha_tab_chart else R.string.flags_mode_text) },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp), height = 48.dp,
        )
        if (chart) {
            FlagsChart(tab, entries, german, dark)
            return@ToolScaffold
        }
        LookupSearchField(input, { input = it }, stringResource(R.string.flags_hint), Modifier.padding(top = 12.dp), caps = if (hands) KeyboardCapitalization.Sentences else KeyboardCapitalization.Characters)
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Overline(stringResource(R.string.flags_output))
                    if (input.isBlank()) Text("…", style = AppType.title, color = appColors.text)
                    else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hands) Hands.tokens(input, dgs).forEach { token ->
                            if (Hands.drawableName(token, dgs) != null) HandPicture(token, dgs, Modifier.size(56.dp))
                            else Box(Modifier.size(24.dp, 56.dp))
                        } else if (semaphore) Semaphore.encode(input).forEach { sign ->
                            if (sign == Semaphore.REST) Box(Modifier.size(24.dp, 72.dp))
                            else SemaphorePicture(sign, Modifier.size(64.dp, 72.dp), appColors.text)
                        } else Substitutes.apply(SignalFlags.encode(input)).forEach { key ->
                            if (key == " ") Box(Modifier.size(24.dp, 48.dp))
                            else SignalFlagPicture(key, Modifier.size(56.dp, 48.dp))
                        }
                    }
                }
            }
            if (hands) {
                val letters = if (dgs) Hands.dgsLetters else Hands.aslLetters
                items((letters.size + 3) / 4) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        letters.drop(row * 4).take(4).forEach { letter ->
                            Column(
                                Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface2)
                                    .pressable(label = letter) { input += if (letter == "SCH") "sch" else letter.lowercase() }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                HandPicture(letter, dgs, Modifier.size(56.dp))
                                Text(letter, style = AppType.button, color = appColors.text, maxLines = 1)
                            }
                        }
                        repeat(4 - letters.drop(row * 4).take(4).size) { Box(Modifier.weight(1f)) }
                    }
                }
                item { Text(stringResource(if (dgs) R.string.flags_source_hands_dgs else R.string.flags_source_hands_asl), style = AppType.small, color = appColors.muted) }
            } else if (!semaphore) {
                item { Overline(stringResource(R.string.flags_signal), Modifier.padding(top = 4.dp)) }
                items(entries.size / 3 + 1) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        entries.drop(row * 3).take(3).forEach { entry ->
                            Column(
                                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(20.dp))
                                    .background(appColors.surface2)
                                    .pressable(label = "${entry.key} ${entry.word}") { selected = entry.key }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SignalFlagPicture(entry.key, Modifier.size(56.dp, 48.dp))
                                Text(entry.key, style = AppType.button, color = appColors.text, maxLines = 1)
                                FitText(entry.word, style = AppType.small, color = appColors.muted)
                            }
                        }
                        repeat(3 - entries.drop(row * 3).take(3).size) { Box(Modifier.weight(1f)) }
                    }
                }
                item { Text(stringResource(R.string.flags_sources), style = AppType.small, color = appColors.muted) }
            } else {
                item { Overline(stringResource(R.string.flags_semaphore), Modifier.padding(top = 4.dp)) }
                val signs = Semaphore.positions.keys.map(Char::toString) + listOf("NUMERALS", "LETTERS", "REST", "CANCEL", "ERROR")
                items((signs.size + 2) / 3) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        signs.drop(row * 3).take(3).forEach { sign ->
                            Column(
                                Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface2).padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                SemaphorePicture(when (sign) {
                                    "NUMERALS" -> '#'; "LETTERS" -> 'J'; "REST" -> ' '; "CANCEL" -> '×'; "ERROR" -> Semaphore.ERROR
                                    else -> sign.single()
                                }, Modifier.size(64.dp, 72.dp), appColors.text)
                                Text(when (sign) {
                                    "NUMERALS" -> stringResource(R.string.flags_numerals)
                                    "LETTERS" -> stringResource(R.string.flags_letters)
                                    "REST" -> stringResource(R.string.flags_rest)
                                    "CANCEL" -> stringResource(R.string.flags_cancel)
                                    "ERROR" -> stringResource(R.string.flags_error)
                                    else -> sign
                                }, style = AppType.small, color = appColors.text, textAlign = TextAlign.Center, maxLines = 1)
                            }
                        }
                        repeat(3 - signs.drop(row * 3).take(3).size) { Box(Modifier.weight(1f)) }
                    }
                }
                item { Text(stringResource(R.string.flags_facing), style = AppType.small, color = appColors.muted) }
                item { Text(stringResource(R.string.flags_semaphore_sources), style = AppType.small, color = appColors.muted) }
            }
        }
    }
    if (!selectedEntry?.meaning(german).isNullOrBlank()) AlertDialog(
        onDismissRequest = { selected = "" },
        title = { Text("${selectedEntry.key} · ${selectedEntry.word}") },
        text = {
            val meaning = selectedEntry.meaning(german)
            Text(meaning, modifier = if (meaning.length > 220) Modifier.height(240.dp).verticalScroll(rememberScrollState()) else Modifier)
        },
        confirmButton = { TextButton(onClick = { selected = "" }) { Text(stringResource(R.string.action_done)) } },
    )
}

/** A fingerspelling sign, drawn in the text colour. */
@Composable
internal fun HandPicture(letter: String, dgs: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val name = Hands.drawableName(letter, dgs) ?: return
    val resource = remember(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
    if (resource != 0) Image(painterResource(resource), letter, modifier, colorFilter = ColorFilter.tint(appColors.text))
}

/** Tabelle: every sign of the chosen kind in one card, its picture, letter and (for flags) word and meaning. */
@Composable
private fun ColumnScope.FlagsChart(kind: Int, flags: List<SignalFlag>, german: Boolean, dark: Boolean) {
    val dgs = kind == 3
    data class Row(val key: String, val title: String, val meaning: String?)
    val rows = when (kind) {
        0 -> flags.map { Row(it.key, "${it.key} · ${it.word}", it.meaning(german).takeIf { m -> m.isNotBlank() }) }
        1 -> Semaphore.positions.keys.map { Row(it.toString(), it.toString(), null) } + listOf(
            Row("#", stringResource(R.string.flags_numerals), null), Row("J", stringResource(R.string.flags_letters), null),
            Row(" ", stringResource(R.string.flags_rest), null), Row("×", stringResource(R.string.flags_cancel), null),
            Row(Semaphore.ERROR.toString(), stringResource(R.string.flags_error), null),
        )
        else -> (if (dgs) Hands.dgsLetters else Hands.aslLetters).map { Row(it, it, null) }
    }
    val source = stringResource(
        when (kind) { 0 -> R.string.flags_sources; 1 -> R.string.flags_semaphore_sources; 3 -> R.string.flags_source_hands_dgs; else -> R.string.flags_source_hands_asl },
    )
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)) {
        items(rows.size) { i ->
            val r = rows[i]
            val first = i == 0
            val last = i == rows.lastIndex
            val shape = RoundedCornerShape(
                topStart = if (first) 28.dp else 0.dp, topEnd = if (first) 28.dp else 0.dp,
                bottomStart = if (last) 28.dp else 0.dp, bottomEnd = if (last) 28.dp else 0.dp,
            )
            Column(Modifier.fillMaxWidth().clip(shape).background(appColors.surface).padding(horizontal = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 12.dp),
                    verticalAlignment = if (r.meaning != null) Alignment.Top else Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                        when (kind) {
                            0 -> SignalFlagPicture(r.key, Modifier.size(56.dp, 48.dp))
                            1 -> SemaphorePicture(r.key.single(), Modifier.size(56.dp, 64.dp), appColors.text)
                            else -> HandPicture(r.key, dgs, Modifier.size(56.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(r.title, style = AppType.body.copy(fontWeight = FontWeight.ExtraBold), color = if (kind == 0) appColors.text else LookupPalette.ink(dark))
                        r.meaning?.let { Text(it, style = AppType.small.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), color = appColors.muted) }
                    }
                }
                if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(appColors.outline))
            }
        }
        item { Text(source, style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) }
    }
}
