package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * An ISBN taken apart: check digit, country or language, publisher, both forms; its start says as much as
 * it can already. A name instead lists the publishers and groups that have it, with their prefixes. A right
 * ISBN links to its country's or language's national library, or WorldCat, in the browser. Nothing goes online until that link is tapped.
 */
@Composable
fun IsbnScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val index by produceState<IsbnIndex?>(null, locale) { value = withContext(Dispatchers.Default) { IsbnIndex.get(context).also { it.prepare(locale) } } }
    var query by rememberSaveable { mutableStateOf(initial) }
    val german = locale.language == "de"
    val title = stringResource(R.string.lookup_isbn)
    val palette = LookupSection.ISBN.palette
    val typed = remember(query, index) { index?.takeIf { query.isNotBlank() && !Isbns.isName(query) }?.let { Isbns.read(query, it, locale) } }
    // names wait for a pause in the typing, and are searched off the main thread
    val named by produceState<IsbnQuery.Named?>(null, query, index, locale) {
        val i = index
        if (i == null || !Isbns.isName(query)) value = null
        else {
            delay(SEARCH_PAUSE_MS)
            value = withContext(Dispatchers.Default) { i.search(query, locale, MAX_ROWS) }
        }
    }
    val read: IsbnQuery? = typed ?: named

    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "reading") { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (read) {
                is IsbnQuery.Read -> Unit
                is IsbnQuery.Partial -> {
                    val p = read.partial
                    val parts = buildList {
                        if (p.lead.isNotEmpty()) add(NumberPart(p.lead, stringResource(R.string.isbn_part_book)))
                        if (p.group != null) add(NumberPart(p.group.prefix.drop(3), stringResource(R.string.isbn_part_group)))
                        if (p.publisher != null) add(NumberPart(p.publisher, stringResource(R.string.isbn_part_publisher)))
                        if (p.rest.isNotEmpty()) add(
                            when {
                                p.publisher != null -> NumberPart(p.rest + "…", stringResource(R.string.isbn_part_title))
                                p.publisherOpen -> NumberPart(p.rest + "…", stringResource(R.string.isbn_part_publisher))
                                else -> NumberPart(p.rest + "…", stringResource(R.string.isbn_part_rest))
                            },
                        )
                    }
                    NumberCard(palette, "ISBN", null, parts, stringResource(R.string.isbn_typing, p.digits.length), NumberCheck.PLAIN, p.hyphenated)
                }
                IsbnQuery.NotBook -> NumberCard(palette, "ISBN", null, listOf(NumberPart(Isbns.normal(query), "")), stringResource(R.string.isbn_not_book), NumberCheck.BAD, Isbns.normal(query))
                is IsbnQuery.Named -> Unit
                is IsbnQuery.Typing -> NumberCard(palette, "ISBN", null, listOf(NumberPart(read.digits.ifEmpty { query.trim() }, "")), stringResource(R.string.isbn_typing, read.digits.length), NumberCheck.PLAIN, read.digits)
                null -> Unit
            }
            if (read is IsbnQuery.Read) {
                IsbnReadingCards(read.reading) {
                    LookupSearchField(
                        query,
                        { query = it },
                        stringResource(R.string.isbn_hint),
                        cursor = palette.accent,
                        onPaste = { clipboardText(context) },
                    )
                }
            } else {
                LookupSearchField(
                    query,
                    { query = it },
                    stringResource(R.string.isbn_hint),
                    cursor = palette.accent,
                    onPaste = { clipboardText(context) },
                )
            }
            if (read is IsbnQuery.Partial) {
                val p = read.partial
                val facts = buildList {
                    p.group?.let { add(stringResource(R.string.isbn_fact_group) to Isbns.groupName(it.agency, locale)) }
                    p.publisherName?.let { add(stringResource(R.string.isbn_part_publisher) to it.name(german)) }
                }
                if (facts.isNotEmpty()) FactsCard(facts)
            } else if (read == null) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                        .pressable(label = EXAMPLE) { query = EXAMPLE }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(EXAMPLE, style = AppType.button.copy(fontSize = 14.sp), color = appColors.text)
                    Text(stringResource(R.string.isbn_example), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                }
            }
            } }
            if (read is IsbnQuery.Named) {
                items(read.hits, key = { it.prefix }) { hit ->
                    val group = hit.group?.let { Isbns.groupName(it.agency, locale) }
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                            .pressable(label = hit.publisherName?.name(german) ?: group.orEmpty()) { query = hit.hyphenated }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(hit.publisherName?.name(german) ?: group.orEmpty(), style = AppType.button.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                        Text(
                            listOfNotNull(hit.hyphenated, group.takeIf { hit.publisherName != null }).joinToString(" · "),
                            style = AppType.small.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = appColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (read.total == 0 || read.total > read.hits.size) item(key = "count") {
                    Text(
                        if (read.total == 0) stringResource(R.string.isbn_none) else stringResource(R.string.isbn_first_of, read.hits.size, read.total),
                        style = AppType.label, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
            item(key = "source") {
                Text(stringResource(R.string.isbn_source), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp))
            }
        }
    }
}

private const val EXAMPLE = "978-3-16-148410-0"
private const val MAX_ROWS = 200
private const val SEARCH_PAUSE_MS = 120L
