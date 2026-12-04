package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

/**
 * The orange plates: the hazard number on top, the UN number below. The picked plate on top with
 * the substance, the hazard number's meaning and what each digit says; a field that finds a hazard
 * number, a UN number, both ("33 1203") or a substance by name; below, what it found, or all
 * hazard numbers by main hazard.
 */
@Composable
fun HazardScreen(onBack: () -> Unit, initial: String) {
    // a label's codes ("H319") open the GHS tab, anything else the plates
    var tab by rememberSaveable { mutableStateOf(if (GhsIndex.looksLikeCodes(initial)) HazardTab.GHS else HazardTab.PLATES) }
    // what the plates tab starts with: the search's text, or a label's class ("3": the hazard numbers of class 3)
    var platesQuery by rememberSaveable { mutableStateOf(if (GhsIndex.looksLikeCodes(initial)) "" else initial) }
    val title = stringResource(R.string.lookup_hazard)
    // what the open tab shows, as text, reported by the tab itself (the labels tab has none)
    var shareable by remember { mutableStateOf<String?>(null) }
    ToolScaffold(title, onBack, header = {
        Segmented(HazardTab.entries, tab, { tab = it }, { stringResource(it.label) }, Modifier.weight(1f))
    }) {
        // what the open tab shows; the header has no room beside the three tabs
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { ShareGlyph(enabled = shareable != null) { shareable } }
        when (tab) {
            HazardTab.PLATES -> PlatesTab(platesQuery) { shareable = it }
            HazardTab.LABELS -> { LabelsTab { cls -> platesQuery = cls; tab = HazardTab.PLATES }; SideEffect { shareable = null } }
            HazardTab.GHS -> GhsTab(if (GhsIndex.looksLikeCodes(initial)) initial else "") { shareable = it }
        }
    }
}

private enum class HazardTab(@param:StringRes val label: Int) {
    PLATES(R.string.hazard_tab_plates), LABELS(R.string.hazard_tab_labels), GHS(R.string.hazard_tab_ghs)
}

/** The orange plates: the plate, its numbers explained, the field, the lists. */
@Composable
private fun ColumnScope.PlatesTab(initial: String, onShare: (String?) -> Unit) {
    val context = LocalContext.current
    val index = remember { HazardIndex.get(context) }
    val uns = remember { UnIndex.get(context) }
    val german = LocalConfiguration.current.locales[0].language == "de"
    // what the plate shows: a hazard number and a UN entry ("1203#0", the first entry under 1203), either may be missing
    var hazard by rememberSaveable { mutableStateOf<String?>("33") }
    var un by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    fun take(q: String) {
        val pair = UnIndex.plate(q)
        val found = uns.find(q)
        when {
            pair != null && uns.find(pair.second).isNotEmpty() -> { hazard = index.find(pair.first)?.code; un = pair.second + "#0" }
            found.isNotEmpty() -> { un = found.first().un + "#0"; hazard = found.first().hazards.firstOrNull() }
            index.find(q) != null -> { hazard = index.find(q)!!.code; un = null }
        }
    }
    LaunchedEffect(initial) { if (initial.isNotBlank()) { query = initial; take(initial) } }
    val entry = un?.let { k -> uns.find(k.substringBefore('#')).getOrNull(k.substringAfter('#').toIntOrNull() ?: 0) }
    val number = hazard?.let { index.find(it) }
    // the plate as text for the header's share icon: "33: …" and "UN 1203: …"
    SideEffect {
        onShare(listOfNotNull(number?.let { it.code + ": " + it.meaning(german) }, entry?.let { "UN " + it.un + ": " + it.name(german) }).joinToString("\n").ifEmpty { null })
    }
    val groups = stringArrayResource(R.array.hazard_groups)
    val exact = index.find(query)
    val shownHazards = remember(query, german) { if (UnIndex.plate(query) != null || UnIndex.number(query) != null) emptyList() else index.search(query, german) }
    val shownUn = remember(query, german) {
        when {
            query.isBlank() -> emptyList()
            exact != null -> uns.all.filter { exact.code in it.hazards }  // the substances carried under it
            UnIndex.plate(query) != null -> uns.find(UnIndex.plate(query)!!.second)
            // up to three digits are a hazard number being typed ("3": class 3's), four a UN number
            query.trim().removePrefix("X").removePrefix("x").let { it.length < 4 && it.all(Char::isDigit) } -> emptyList()
            else -> uns.search(query, german)
        }
    }
    val list = rememberLazyListState()
    val card = rememberCollapsingCard(list, hazard to un)
    val dark = appColors.isDark

    // the field stays put; the plate slides away as the list scrolls up, and comes back when one is picked
    Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card) {
            Column(
                Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.cardHead(card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OrangePlate(number?.code.orEmpty(), 96.dp, un = entry?.un ?: stringResource(R.string.hazard_un), unPlaceholder = entry == null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (entry != null) {
                            Text(entry.name(german), style = AppType.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = appColors.text)
                            Text(stringResource(R.string.hazard_class, entry.cls), style = AppType.small, color = LookupPalette.ink(dark))
                        } else if (number != null) {
                            Text(number.meaning(german).replaceFirstChar { it.uppercase() }, style = AppType.body.copy(lineHeight = 21.sp), color = appColors.text)
                        }
                    }
                }
                if (entry != null) {
                    when {
                        // a typed hazard number this substance isn't carried under
                        number != null && number.code !in entry.hazards && entry.hazards.isNotEmpty() ->
                            Text(stringResource(R.string.hazard_mismatch, number.code, entry.un), style = AppType.small, color = if (dark) Color(0xFFFF9B8F) else Color(0xFFB3261E))
                        entry.hazards.isEmpty() ->
                            Text(stringResource(if (entry.cls.startsWith("1")) R.string.hazard_class1 else R.string.hazard_unlisted), style = AppType.small, color = LookupPalette.ink(dark))
                    }
                    if (entry.hazards.size > 1) {
                        // 30 or 33, by the mixture: each one to look at
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.hazard_either), style = AppType.small, color = LookupPalette.ink(dark))
                            entry.hazards.forEach { h ->
                                val on = h == number?.code
                                Box(
                                    Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(50)).background(if (on) PlateOrange else appColors.surface)
                                        .pressable(role = Role.RadioButton, label = h) { hazard = h }
                                        .semantics { selected = on }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text(h, style = AppType.button.copy(fontSize = 14.sp), color = if (on) Color(0xFF17181A) else appColors.text) }
                            }
                        }
                    }
                    if (number != null) Text(number.meaning(german).replaceFirstChar { it.uppercase() }, style = AppType.body.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                }
                if (number != null) Digits(number.code)
            }
        }
        LookupSearchField(query, { query = it; take(it); card.reveal() }, stringResource(R.string.hazard_hint), Modifier.padding(top = 12.dp), caps = KeyboardCapitalization.Characters)
        run {
            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shownUn.isNotEmpty()) {
                    item(key = "un") {
                        Overline(if (exact != null) stringResource(R.string.hazard_carried, exact.code) else stringResource(R.string.hazard_un_numbers), Modifier.padding(top = 8.dp))
                    }
                    items(shownUn, key = { e -> "u" + e.un + e.hashCode() }) { e ->
                        val k = e.un + "#" + uns.find(e.un).indexOf(e)
                        val on = k == un
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp))
                                .background(if (on) LookupPalette.tint(dark) else appColors.surface)
                                .pressable(role = Role.RadioButton, label = "UN ${e.un}, ${e.name(german)}") {
                                    un = k
                                    hazard = exact?.code?.takeIf { it in e.hazards } ?: e.hazards.firstOrNull()
                                }
                                .semantics { selected = on }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            OrangePlate(e.hazards.firstOrNull().orEmpty(), 56.dp, un = e.un)
                            Column(Modifier.weight(1f)) {
                                Text(e.name(german), style = AppType.small.copy(fontSize = 14.sp, lineHeight = 18.sp), color = appColors.text, maxLines = 3)
                                Text(
                                    stringResource(R.string.hazard_class, e.cls) + if (e.hazards.size > 1) " · " + e.hazards.joinToString(" / ") else "",
                                    style = AppType.small.copy(fontSize = 12.sp),
                                    color = appColors.muted,
                                )
                            }
                        }
                    }
                }
                if (exact == null) {
                    shownHazards.groupBy { it.group }.forEach { (group, numbers) ->
                        item(key = "g$group") { Overline("$group · " + groups[group], Modifier.padding(top = 8.dp)) }
                        items(numbers, key = { it.code }) { n ->
                            val on = n.code == hazard && entry == null
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp))
                                    .background(if (on) LookupPalette.tint(dark) else appColors.surface)
                                    .pressable(role = Role.RadioButton, label = "${n.code}, ${n.meaning(german)}") { hazard = n.code; un = null }
                                    .semantics { selected = on }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                OrangePlate(n.code, 56.dp)
                                Text(n.meaning(german), style = AppType.small.copy(fontSize = 14.sp, lineHeight = 18.sp), color = appColors.text, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (shownHazards.isEmpty() && shownUn.isEmpty()) {
                    item { Text(stringResource(R.string.hazard_none), style = AppType.body, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) }
                }
                item {
                    Text(
                        stringResource(R.string.hazard_note),
                        style = AppType.small,
                        color = appColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** What each digit of [code] says; for the combinations with a meaning of their own, that they have one. */
@Composable
private fun Digits(code: String) {
    val dark = appColors.isDark
    val n = code.removePrefix("X")
    val parts = HazardIndex.parts(
        code,
        stringArrayResource(R.array.hazard_digits).toList(),
        stringResource(R.string.hazard_doubled),
        stringResource(R.string.hazard_zero),
        stringResource(R.string.hazard_water),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (n in HazardIndex.SPECIAL) {
            if (code.startsWith("X")) Part("X", stringResource(R.string.hazard_water), water = true)
            Text(stringResource(R.string.hazard_special), style = AppType.small, color = LookupPalette.ink(dark))
            return@Column
        }
        parts.forEach { p ->
            when (p) {
                is HazardPart.Water -> Part("X", p.text, water = true)
                is HazardPart.Digit -> Part(p.digit.toString(), p.text)
                is HazardPart.Doubled -> Part(p.digit.toString(), p.text)
                is HazardPart.Zero -> Part("0", p.text)
            }
        }
    }
}

@Composable
private fun Part(mark: String, text: String, water: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(if (water) Color(0xFF1D5FA6) else PlateOrange),
            contentAlignment = Alignment.Center,
        ) {
            Text(mark, style = AppType.button.copy(fontSize = 14.sp), color = if (water) Color.White else Color(0xFF17181A))
        }
        Text(text, style = AppType.small.copy(lineHeight = 17.sp), color = appColors.text, modifier = Modifier.weight(1f))
    }
}

private val PlateOrange = Color(0xFFF28C00)

/** The orange plate as trucks carry it: the hazard number on top, a line, the UN number below ([unPlaceholder]: just a label there). */
@Composable
private fun OrangePlate(code: String, width: Dp, un: String? = null, unPlaceholder: Boolean = false) {
    val height = width * 0.75f
    val ink = Color(0xFF17181A)
    Column(
        Modifier.width(width).height(height).clip(RoundedCornerShape(width * 0.06f)).background(PlateOrange)
            .border(width * 0.035f, ink, RoundedCornerShape(width * 0.06f)),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(code, style = AppType.title.copy(fontSize = (width.value * if (code.length > 3) 0.24f else 0.3f).sp), color = ink, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(width * 0.035f).background(ink))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (un != null) {
                if (unPlaceholder) Text(un, style = AppType.small.copy(fontSize = (width.value * 0.12f).sp), color = ink.copy(alpha = 0.55f), maxLines = 1)
                else Text(un, style = AppType.title.copy(fontSize = (width.value * 0.24f).sp), color = ink, maxLines = 1)
            }
        }
    }
}

/** The danger labels, four to a row; the picked one on top with what it stands for and its class's hazard numbers a tap away. */
@Composable
private fun ColumnScope.LabelsTab(onClass: (String) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(DangerLabel.C3) }
    val dark = appColors.isDark
    // the picked label slides away as the labels scroll up, and comes back when one is picked
    val card = rememberCollapsingCard(rememberLazyListState(), picked)
    Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card) {
            Row(
                Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(painterResource(picked.image), null, Modifier.size(104.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(picked.title), style = AppType.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = appColors.text)
                    // explosives' plates have no numbers: say so rather than lead to an empty list
                    if (picked.mark.startsWith("1")) {
                        Text(stringResource(R.string.hazard_class1), style = AppType.small, color = LookupPalette.ink(dark))
                    } else if (picked.mark.isNotEmpty()) {
                        val cls = picked.mark.take(1)
                        val label = stringResource(R.string.labels_hazards, cls)
                        Text(
                            label + " ›",
                            style = AppType.small,
                            color = LookupPalette.ink(dark),
                            modifier = Modifier.pressable(role = Role.Button, label = label) { onClass(cls) }.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DangerLabel.entries.chunked(4).forEach { row ->
                item(key = row.first().name) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { l ->
                            val on = l == picked
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) LookupPalette.tint(dark) else appColors.surface)
                                    .pressable(role = Role.RadioButton, label = stringResource(l.title)) { picked = l }
                                    .semantics { selected = on }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Image(painterResource(l.image), null, Modifier.size(64.dp))
                                Text(l.mark.ifEmpty { stringResource(R.string.ghs09) }, style = AppType.button.copy(fontSize = 13.sp), color = appColors.text)
                            }
                        }
                        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
            item { Text(stringResource(R.string.labels_note), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
        }
    }
}

/**
 * The GHS pictograms and the H and P statements: tap a pictogram for what it means and the statements
 * that come with it; type a label's codes ("H319", "P305+P351+P338", "H315 H319") or a word.
 */
@Composable
private fun ColumnScope.GhsTab(initial: String, onShare: (String?) -> Unit) {
    val context = LocalContext.current
    val index = remember { GhsIndex.get(context) }
    val german = LocalConfiguration.current.locales[0].language == "de"
    var query by rememberSaveable { mutableStateOf(initial) }
    var picked by rememberSaveable { mutableStateOf<GhsPictogram?>(null) }
    val shown = remember(query, picked, german) {
        if (query.isBlank() && picked != null) index.withPictogram(picked!!.id) else index.search(query, german)
    }
    val dark = appColors.isDark
    // the statements found or shown, code and text, for the header's share icon
    SideEffect { onShare(shown.joinToString("\n") { it.code + ": " + it.text(german) }.ifEmpty { null }) }
    // the field stays put; the picked pictogram's meaning slides away as the list scrolls up
    val card = rememberCollapsingCard(rememberLazyListState(), picked)
    Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card, corner = 24.dp) {
            picked?.let { g ->
                Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("${g.id} · " + stringResource(g.title), style = AppType.button, color = appColors.text, modifier = Modifier.cardHead(card))
                    Text(stringResource(g.meaning), style = AppType.body.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                }
            }
        }
        LookupSearchField(query, { query = it; if (it.isNotBlank()) picked = null }, stringResource(R.string.ghs_hint), Modifier.padding(top = if (picked == null) 16.dp else 12.dp), caps = KeyboardCapitalization.Characters)
        LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // the pictograms while nothing is typed; a search gets the screen
            if (query.isBlank()) GhsPictogram.entries.chunked(3).forEach { row ->
                item(key = row.first().id) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { g ->
                            val on = g == picked
                            Column(
                                Modifier.weight(1f).heightIn(min = 112.dp).clip(RoundedCornerShape(20.dp)).background(if (on) LookupPalette.tint(dark) else appColors.surface)
                                    .pressable(role = Role.RadioButton, label = stringResource(g.title)) { picked = if (on) null else g; query = "" }
                                    .semantics { selected = on }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Image(painterResource(g.image), null, Modifier.size(60.dp))
                                // "Ausrufe-zeichen", not "Ausrufezeich-en": hyphenated where a long word has to break
                                Text(stringResource(g.title), style = AppType.small.copy(fontSize = 12.sp, lineHeight = 15.sp, hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph), color = appColors.text, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            if (query.isBlank() && picked != null) {
                item(key = "with") { Overline(stringResource(R.string.ghs_with), Modifier.padding(top = 8.dp)) }
                items(shown, key = { "s" + it.code }) { StatementRow(it, german) }
            } else {
                shown.groupBy { it.kind }.forEach { (kind, statements) ->
                    item(key = "k$kind") {
                        Overline(stringResource(when (kind) { GhsStatement.Kind.H -> R.string.ghs_h; GhsStatement.Kind.EUH -> R.string.ghs_euh; GhsStatement.Kind.P -> R.string.ghs_p }), Modifier.padding(top = 8.dp))
                    }
                    items(statements, key = { "s" + it.code }) { StatementRow(it, german) }
                }
            }
            if (shown.isEmpty()) {
                item { Text(stringResource(R.string.hazard_none), style = AppType.body, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) }
            }
            item { Text(stringResource(R.string.ghs_note), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
        }
    }
}

@Composable
private fun StatementRow(s: GhsStatement, german: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.code, style = AppType.button.copy(fontSize = 14.sp), color = LookupPalette.ink(appColors.isDark))
            Text(s.text(german), style = AppType.small.copy(fontSize = 14.sp, lineHeight = 18.sp), color = appColors.text)
        }
        s.pictograms.forEach { id -> GhsPictogram.entries.firstOrNull { it.id == id }?.let { Image(painterResource(it.image), null, Modifier.size(28.dp)) } }
    }
}
