package de.akzepabel.armyknife.tools.lookup

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val outdoorTabs = listOf("knots", "clouds", "beaufort", "shelter", "water", "fire")

@Composable
fun OutdoorsScreen(onBack: () -> Unit, q: String) {
    val context = LocalContext.current
    val de = LocalConfiguration.current.locales[0].language == "de"
    val book by produceState<OutdoorsBook?>(null) {
        value = withContext(Dispatchers.IO) { OutdoorsIndex.get(context) }
    }
    // q: "<tab>:<page>[:<row>]" for the manual's pages, "beaufort[:<speed or force>]" for the Beaufort tab
    val beaufortQuery = q.takeIf { it == "beaufort" || it.startsWith("beaufort:") }?.substringAfter(':', "")
    val initialPage = q.takeIf { ':' in it && beaufortQuery == null }
    var tab by rememberSaveable { mutableStateOf(if (beaufortQuery != null) "beaufort" else initialPage?.substringBefore(':')?.takeIf { it in outdoorTabs } ?: "knots") }
    var opened by rememberSaveable { mutableStateOf(initialPage) }
    val listStates = outdoorTabs.map { rememberLazyListState() }
    val pageState = rememberLazyListState()
    val page = book?.page(opened.orEmpty().split(':').take(2).joinToString(":"))
    LaunchedEffect(opened, page) {
        if (page != null) pageState.scrollToItem(
            opened?.split(':')?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, page.rows.lastIndex.coerceAtLeast(0)) ?: 0,
        )
    }
    val back = { if (page != null) opened = null else onBack() }
    BackHandler(page != null) { opened = null }
    val title = stringResource(R.string.lookup_outdoors)
    ToolScaffold(page?.title?.text(de) ?: title, back, header = { HeaderTitle(page?.title?.text(de) ?: title) }) {
        if (page == null) {
            ListPicker(title, outdoorTabs, tab, { tab = it }, LookupPalette, Modifier.fillMaxWidth().padding(top = 16.dp), showTitle = false) { key ->
                stringResource(when (key) {
                    "knots" -> R.string.lookup_outdoors_knots
                    "clouds" -> R.string.lookup_outdoors_clouds
                    "shelter" -> R.string.lookup_outdoors_shelter
                    "water" -> R.string.lookup_outdoors_water
                    "beaufort" -> R.string.lookup_beaufort
                    else -> R.string.lookup_outdoors_fire
                })
            }
            val chapter = book?.chapters?.firstOrNull { it.tool == tab }
            if (tab == "beaufort") BeaufortBody(beaufortQuery.orEmpty())
            else if (chapter != null) LazyColumn(
                Modifier.weight(1f), listStates[outdoorTabs.indexOf(tab)],
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Text(chapter.title.text(de), style = AppType.title, color = appColors.text) }
                items(chapter.intro) { row -> OutdoorsText(row, de) }
                items(chapter.pages, key = { it.id }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                            .pressable(role = Role.Button, label = entry.title.text(de)) { opened = entry.id }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Text(entry.title.text(de), style = AppType.button, color = appColors.text) }
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f), pageState,
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(page.rows.size) { i ->
                    val row = page.rows[i]
                    if (row.kind == "fig") {
                        val caption = page.rows.getOrNull(i + 1)?.takeIf { it.kind == "cap" }?.text(de) ?: page.title.text(de)
                        OutdoorsFigure(row.figure, caption)
                    } else OutdoorsText(row, de)
                }
                item {
                    Text(
                        stringResource(if (de) R.string.lookup_outdoors_source_de else R.string.lookup_outdoors_source_en) +
                            if (page.tool == "clouds") " · " + stringResource(R.string.lookup_outdoors_photos) else "",
                        style = AppType.small, color = appColors.muted, modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OutdoorsText(row: OutdoorsRow, de: Boolean) {
    val text = row.text(de)
    when (row.kind) {
        "h1", "h2" -> Text(text, style = AppType.title, color = appColors.text, modifier = Modifier.padding(top = 12.dp))
        "h3", "th" -> Text(text, style = AppType.button, color = appColors.text, modifier = Modifier.padding(top = 8.dp))
        "p" -> Text(text, style = AppType.body, color = appColors.text)
        "li", "li2" -> Row(Modifier.fillMaxWidth().padding(start = if (row.kind == "li2") 24.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("•", style = AppType.body, color = appColors.text)
            Text(text, style = AppType.body, color = appColors.text)
        }
        "note" -> Text(
            text, style = AppType.body, color = appColors.text,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(ToolPalettes.Warning.tint(appColors.isDark)).padding(16.dp),
        )
        "cap" -> Text(text, style = AppType.small, color = appColors.muted, modifier = Modifier.padding(bottom = 8.dp))
        "rowh", "row" -> {
            val cells = text.split(" | ", limit = 2)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(appColors.surface).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(cells[0], Modifier.weight(1f), style = AppType.body.copy(fontWeight = if (row.kind == "rowh") FontWeight.Bold else FontWeight.Normal), color = appColors.text)
                Text(cells.getOrElse(1) { "" }, Modifier.weight(1f), style = AppType.body.copy(fontWeight = if (row.kind == "rowh") FontWeight.Bold else FontWeight.Normal), color = appColors.text)
            }
        }
    }
}

@Composable
private fun OutdoorsFigure(stem: String, caption: String) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, stem) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("lookup/outdoors/$stem.webp").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    var zoom by remember { mutableStateOf(false) }
    bitmap?.let { image ->
        Image(image, caption, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(appColors.surface)
            .pressable(role = Role.Button, label = caption) { zoom = true }
            .aspectRatio(image.width.toFloat() / image.height))
        if (zoom) PageViewer(image, caption) { zoom = false }
    }
}
