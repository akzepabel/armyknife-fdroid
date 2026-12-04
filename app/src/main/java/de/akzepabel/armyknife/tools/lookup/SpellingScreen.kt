package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

internal fun lookupPrefs(context: Context) = context.getSharedPreferences("lookup", Context.MODE_PRIVATE)

/** Type a word, read it off letter by letter: DIN cities, the classic names or NATO. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpellingScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val german = LocalConfiguration.current.locales[0].language == "de"
    var alphabet by rememberSaveable {
        mutableStateOf(prefs.getString("alphabet", null)?.let { runCatching { SpellingAlphabet.valueOf(it) }.getOrNull() }
            ?: if (german) SpellingAlphabet.DIN_CITIES else SpellingAlphabet.NATO)
    }
    var word by rememberSaveable { mutableStateOf(initial) }
    val dark = appColors.isDark
    val space = stringResource(R.string.lookup_space)
    val spelled = alphabet.spell(word.trim())

    val title = stringResource(R.string.lookup_spelling)
    // "Meier: M wie Mannheim, E wie Essen …", one letter a line, a gap between words
    // the glyph in the main card and holding the card share this
    val shareOn = spelled.isNotEmpty()
    val shareText: () -> String? = shareText@{
        (listOf(word.trim()) + spelled.map { if (it.letter == " ") "" else "${it.letter} – ${it.word}" }).joinToString("\n")
    }
    val card = rememberCollapsingCard(rememberLazyListState(), alphabet to word)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        // the alphabet and the field stay put; the spelled word slides away as the table scrolls up
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            Segmented(
                SpellingAlphabet.entries,
                alphabet,
                { alphabet = it; prefs.edit { putString("alphabet", it.name) } },
                label = {
                    stringResource(
                        when (it) {
                            SpellingAlphabet.DIN_CITIES -> R.string.spell_din_cities
                            SpellingAlphabet.DIN_CLASSIC -> R.string.spell_din_classic
                            SpellingAlphabet.NATO -> R.string.spell_nato
                        },
                    )
                },
                modifier = Modifier.padding(top = 16.dp),
                height = 48.dp,
            )
            LookupSearchField(word, { word = it; card.reveal() }, stringResource(R.string.spell_hint), Modifier.padding(top = 12.dp))
            CollapsingCardBox(card) {
                if (spelled.isNotEmpty()) {
                    Box(Modifier.padding(top = 12.dp)) {
                        Column(
                            Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FlowRow(Modifier.cardHead(card), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                spelled.forEach { s ->
                                    Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            Modifier.heightIn(min = 40.dp).widthIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(LookupPalette.accent).padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            FitText(if (s.letter == " ") "␣" else s.letter, style = AppType.title, color = LookupPalette.onAccent)
                                        }
                                        Text(if (s.letter == " ") space else s.word.ifEmpty { s.letter }, style = AppType.button.copy(fontSize = 16.sp), color = appColors.text)
                                    }
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(LookupPalette.ink(dark).copy(alpha = 0.14f)))
                            // The line to read out on the phone
                            Text(
                                spelled.joinToString(" – ") { if (it.letter == " ") "/" else it.word.ifEmpty { it.letter } },
                                style = AppType.label.copy(lineHeight = 20.sp),
                                color = LookupPalette.ink(dark),
                            )
                        }
                        ShareGlyph(enabled = shareOn, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Overline(
                        stringResource(
                            when (alphabet) {
                                SpellingAlphabet.DIN_CITIES -> R.string.spell_title_din_cities
                                SpellingAlphabet.DIN_CLASSIC -> R.string.spell_title_din_classic
                                SpellingAlphabet.NATO -> R.string.spell_title_nato
                            },
                        ),
                        Modifier.padding(top = 4.dp),
                    )
                }
                // The full table, two to a row
                alphabet.table.chunked(2).forEach { row ->
                    item {
                        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { s ->
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(s.letter, style = AppType.title.copy(fontSize = 15.sp), color = LookupPalette.ink(dark), modifier = Modifier.width(30.dp))
                                    FitText(s.word, style = AppType.label.copy(fontSize = 13.sp), color = appColors.text)
                                }
                            }
                            repeat(2 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
