package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Food additives by E number: the picked one on top with its classes, ADI and the article's note,
 * a field that finds one by number, name or class, and the list below.
 */
@Composable
fun ENumbersScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val res = LocalResources.current
    val index by produceState<ENumberIndex?>(null) { value = withContext(Dispatchers.IO) { ENumberIndex.get(context) } }
    val german = LocalConfiguration.current.locales[0].language == "de"
    var query by rememberSaveable { mutableStateOf(initial) }
    var pickedCode by rememberSaveable { mutableStateOf("") }
    val classNames: (AdditiveClass) -> String = { res.getString(it.label) }
    val found = remember(query, index, german) { index?.search(query, classNames).orEmpty() }
    val picked = found.firstOrNull { it.code == pickedCode } ?: index?.all?.firstOrNull { it.code == pickedCode } ?: found.firstOrNull()
    val palette = LookupSection.ENUMBERS.palette
    val dark = appColors.isDark
    val list = rememberLazyListState()
    val card = rememberCollapsingCard(list, picked?.code)
    val title = stringResource(R.string.lookup_enumbers)
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            if (picked != null) CollapsingCardBox(card) {
                Box(Modifier.padding(top = 16.dp)) { AdditiveCard(picked, german, Modifier.cardHead(card)) }
            }
            LookupSearchField(
                query,
                { query = it; pickedCode = ""; card.reveal() },
                stringResource(R.string.enumbers_hint),
                Modifier.padding(top = 12.dp),
                cursor = palette.accent,
            )
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(found, key = { it.code + it.nameDe }) { e ->
                    val on = e == picked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (on) palette.tint(dark) else appColors.surface)
                            .pressable(role = Role.RadioButton, label = e.code + ", " + e.name(german)) { pickedCode = e.code }
                            .semantics(mergeDescendants = true) { selected = on }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FitText(
                            e.code,
                            style = AppType.title.copy(fontSize = 18.sp, textDecoration = if (e.struck) TextDecoration.LineThrough else null),
                            color = palette.ink(dark),
                            modifier = Modifier.widthIn(min = 72.dp, max = 72.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(e.name(german), style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (e.classes.isNotEmpty()) Text(
                                e.classes.joinToString(" · ") { res.getString(it.label) },
                                style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                color = appColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (index != null && found.isEmpty()) item(key = "none") {
                    Text(stringResource(R.string.hazard_none), style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                }
                item(key = "source") {
                    Text(stringResource(R.string.enumbers_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
}

/** "E 160e" never breaks between the E and its number. */
private fun keepCodes(text: String) = text.replace(E_CODE, "E\u00A0$1")

private val E_CODE = Regex("""\bE (\d)""")

@Composable
private fun AdditiveCard(e: ENumber, german: Boolean, head: Modifier) {
    val dark = appColors.isDark
    val palette = LookupSection.ENUMBERS.palette
    val ink = palette.ink(dark)
    val res = LocalResources.current
    val classes = e.classes.joinToString(" · ") { res.getString(it.label) }
    val adi = when (e.adi) {
        "nicht festgelegt" -> stringResource(R.string.enumbers_adi_none)
        "" -> null
        else -> e.adi
    }
    val adiLabel = stringResource(R.string.enumbers_adi)
    val copy = listOfNotNull(e.code + " · " + e.name(german), classes.ifEmpty { null }, adi?.let { "$adiLabel: $it" }, e.note.ifEmpty { null }).joinToString("\n")
    Box {
        Column(
            Modifier.holdToCopy { copy }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(head, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.widthIn(min = 96.dp).heightIn(min = 72.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(e.code, style = AppType.title.copy(fontSize = 24.sp, textDecoration = if (e.struck) TextDecoration.LineThrough else null), color = ink, softWrap = false)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(e.name(german), style = AppType.title.copy(fontSize = 18.sp, lineHeight = 24.sp), color = appColors.text, modifier = Modifier.padding(end = 28.dp))
                    if (classes.isNotEmpty()) Text(classes, style = AppType.small, color = ink)
                }
            }
            if (e.struck) Text(keepCodes(e.footnote(german).ifEmpty { stringResource(R.string.enumbers_struck) }), style = AppType.button.copy(fontSize = 14.sp), color = ink)
            // The value under its label: beside the long label it was squeezed into a narrow column.
            if (adi != null) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(adiLabel, style = AppType.small, color = ink)
                Text(keepCodes(adi), style = AppType.button.copy(fontSize = 14.sp, lineHeight = 20.sp), color = appColors.text)
            }
            // The article's lines as paragraphs, so a break reads as meant.
            if (e.note.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                e.note.split('\n').filter { it.isNotBlank() }.forEach { line ->
                    Text(keepCodes(line.trim()), style = AppType.body.copy(fontSize = 14.sp, lineHeight = 20.sp), color = appColors.text)
                }
            }
        }
        ShareGlyph(enabled = true, tint = ink, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { copy }
    }
}
