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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import android.location.Location
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import de.akzepabel.armyknife.tools.compass.PositionCard
import de.akzepabel.armyknife.tools.rememberGpsFix
import de.akzepabel.armyknife.tools.rememberLocationAccess
import de.akzepabel.armyknife.tools.sun.TownIndex
import de.akzepabel.armyknife.tools.sun.point8
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale

/** 112 and 110 large, the poison helpline for your state, other help lines; and numbers abroad. Tapping only opens the dialer. */
@Composable
fun EmergencyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val prefs = remember { lookupPrefs(context) }
    var state by rememberSaveable { mutableStateOf(prefs.getString("poison_state", null)) }
    var picking by remember { mutableStateOf(false) }
    val dark = appColors.isDark
    val all = remember { CountryEmergency.all(context) }
    val guides = remember { CallGuides.load(context) }
    val access = rememberLocationAccess()
    val fix = rememberGpsFix(access)
    // where you are, for reading out: coordinates, the nearest town, and the address when looked up
    val position: @Composable () -> Unit = {
        PositionCard(
            access, fix, palette = LookupPalette,
        ) { PlaceLines(it) }
    }
    val detected = remember { currentCountry(context) ?: locale.country.ifEmpty { "DE" } }
    // Abroad, the local numbers come first
    var abroad by rememberSaveable { mutableStateOf(detected != "DE") }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var other by rememberSaveable { mutableStateOf("") }
    val shownIso = picked ?: detected
    fun countryLabel(iso: String) = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifEmpty { iso }
    val countries = remember(locale) { all.keys.sortedBy { fold(countryLabel(it)) } }

    // what the glyph shares: the shown country's numbers (the Germany tab shows Germany, wherever the phone is)
    val res = LocalResources.current
    val shareIso = if (abroad) shownIso else "DE"
    val shareText: () -> String? = shareText@{
        val e = all[shareIso] ?: return@shareText null
        val services = listOf(Service.POLICE to e.police, Service.AMBULANCE to e.ambulance, Service.FIRE to e.fire).filter { it.second.isNotEmpty() }
        (listOf(countryLabel(shareIso)) + services.map { (s, n) -> res.getString(s.label) + ": " + n.joinToString(", ") } +
            e.extras.map { (k, n) -> res.getString(k.label) + ": " + n }).joinToString("\n")
    }

    val title = stringResource(R.string.lookup_emergency)
    val card = rememberCollapsingCard(rememberLazyListState(), picked)
    ToolScaffold(
        title, onBack,
        header = {
            Segmented(listOf(false, true), abroad, { abroad = it }, label = { stringResource(if (it) R.string.emergency_abroad else R.string.emergency_germany) }, Modifier.weight(1f), height = 48.dp)
        },
    ) {
        // the header has no room beside the two tabs
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { ShareGlyph(enabled = all[shareIso] != null) { shareText() } }
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            if (abroad) {
                // Where you are leads, big, and slides away as the list scrolls up; the field stays put; any other country can be looked up below.
                val here = all[shownIso]
                CollapsingCardBox(card) {
                    Column(
                        Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                stringResource(if (picked != null) R.string.emergency_chosen else R.string.emergency_here),
                                style = AppType.small.copy(fontSize = 12.sp), color = LookupPalette.ink(dark),
                            )
                            Text(countryLabel(shownIso), style = AppType.title, color = appColors.text)
                        }
                        if (here == null) {
                            Text(stringResource(R.string.emergency_unknown), style = AppType.label, color = LookupPalette.ink(dark), modifier = Modifier.cardHead(card).padding(horizontal = 4.dp))
                        } else {
                            here.buttons.chunked(2).forEachIndexed { i, pair ->
                                // folded, the card keeps the country and its first numbers
                                Row(if (i == 0) Modifier.cardHead(card) else Modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { (number, services) ->
                                        val what = services.map { stringResource(it.label) }.joinToString(", ").replaceFirstChar { it.uppercase() }
                                        ServiceButton(number, what, serviceColor(services), Modifier.weight(1f))
                                    }
                                    if (pair.size == 1 && here.buttons.size > 1) Box(Modifier.weight(1f))
                                }
                            }
                            val extras = buildList {
                                here.alsoGeneral?.let { add(stringResource(R.string.emergency_also, it)) }
                                here.extras.forEach { (kind, n) -> add(stringResource(kind.label) + " " + n) }
                            }
                            if (extras.isNotEmpty()) Text(extras.joinToString(" · "), style = AppType.small, color = LookupPalette.ink(dark), modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
                LookupSearchField(other, { other = it }, stringResource(R.string.emergency_other_country), Modifier.padding(top = 12.dp))
            }
            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = if (abroad) 12.dp else 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!abroad) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigNumber("112", stringResource(R.string.emergency_112), Color(0xFFC62828), Modifier.weight(1f))
                            BigNumber("110", stringResource(R.string.emergency_110), Color(0xFF1F4E9C), Modifier.weight(1f))
                        }
                    }
                    guides.emergency?.let { g -> item { GuideCard(g, stringResource(R.string.emergency_call_source)) } }
                    item { position() }
                    item {
                        val centre = state?.let(::poisonCentreFor)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.emergency_poison_for), style = AppType.small, color = appColors.muted)
                                Column {
                                    FitText(
                                        state ?: stringResource(R.string.emergency_pick_state),
                                        style = AppType.button.copy(fontSize = 14.sp),
                                        color = LookupPalette.ink(dark),
                                        modifier = Modifier.clip(RoundedCornerShape(50)).background(LookupPalette.tint(dark))
                                            .pressable(label = stringResource(R.string.emergency_pick_state)) { picking = true }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                    DropdownMenu(picking, { picking = false }) {
                                        GermanStates.forEach { s ->
                                            DropdownMenuItem({ Text(s, style = AppType.body) }, { state = s; picking = false; prefs.edit { putString("poison_state", s) } })
                                        }
                                    }
                                }
                            }
                            if (centre != null) {
                                NumberRow(centre.number, stringResource(R.string.emergency_poison_at, centre.city), call = true, inCard = true)
                                // Mainz is the official centre for Saarland and Hessen too; its own name says so
                                if (centre.city == "Mainz") guides.mainzName?.let {
                                    Text(it, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, modifier = Modifier.padding(end = 8.dp))
                                }
                                guides.poison?.let { GuideCard(it, stringResource(R.string.emergency_poison_source), inCard = true) }
                            } else Text(stringResource(R.string.emergency_poison_hint), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(end = 8.dp))
                        }
                    }
                    GermanHelpGroups.forEach { group ->
                        item { Overline(stringResource(group.title), Modifier.padding(top = 8.dp)) }
                        items(group.lines) { NumberRow(it.number, stringResource(it.what), call = true, note = it.note?.let { n -> stringResource(n) }) }
                    }
                } else {
                    if (other.isBlank()) item(key = "position") { position() }
                    items(countries.filter { other.isBlank() || fold(countryLabel(it)).contains(fold(other.trim())) }, key = { it }) { iso ->
                        val c = all.getValue(iso)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(if (iso == shownIso) LookupPalette.tint(dark) else appColors.surface)
                                .pressable(label = countryLabel(iso)) { picked = iso; other = "" }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(countryLabel(iso), style = AppType.button, color = appColors.text, modifier = Modifier.weight(1f))
                            Text(c.buttons.joinToString(" · ") { it.first }, style = AppType.title.copy(fontSize = 15.sp), color = LookupPalette.ink(dark))
                        }
                    }
                    item { NumberRow(BreakdownFromAbroad, stringResource(R.string.emergency_breakdown_abroad), call = true) }
                    item { Footnote(stringResource(R.string.emergency_abroad_note)) }
                }
            }
        }
    }
}

/** Red for a number reaching everyone, else the service's own colour. */
internal fun serviceColor(services: List<Service>) = when {
    services.size > 1 -> Color(0xFFC62828)
    services.single() == Service.POLICE -> Color(0xFF1F4E9C)
    services.single() == Service.FIRE -> Color(0xFFB5401A)
    else -> Color(0xFFA31F4D)
}

@Composable
internal fun ServiceButton(number: String, what: String, color: Color, modifier: Modifier, onDial: (() -> Unit)? = null) {
    val context = LocalContext.current
    Column(
        modifier.heightIn(min = 84.dp).clip(RoundedCornerShape(20.dp)).background(color)
            .pressable(label = stringResource(R.string.emergency_call, "$number, $what")) { onDial?.invoke(); dial(context, number) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        FitText(number, style = AppType.numeric.copy(fontSize = 34.sp), color = Color.White)
        Text(what, style = AppType.button.copy(fontSize = 13.sp), color = Color.White)
    }
}

@Composable
internal fun BigNumber(number: String, what: String, color: Color, modifier: Modifier, onDial: (() -> Unit)? = null) {
    val context = LocalContext.current
    Column(
        modifier.heightIn(min = 124.dp).clip(RoundedCornerShape(28.dp)).background(color)
            .pressable(label = stringResource(R.string.emergency_call, "$number, $what")) { onDial?.invoke(); dial(context, number) }
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(number, style = AppType.numeric.copy(fontSize = 48.sp), color = Color.White)
        Text(what, style = AppType.button.copy(fontSize = 14.sp), color = Color.White)
    }
}

@Composable
private fun NumberRow(number: String, what: String, call: Boolean, inCard: Boolean = false, note: String? = null) {
    val context = LocalContext.current
    val dark = appColors.isDark
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (inCard) Modifier else Modifier.clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(what, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
            Text(number, style = AppType.title.copy(fontSize = 18.sp), color = appColors.text)
            if (note != null) Text(note, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
        }
        if (call) CircleIconButton(
            AppIcons.Handset, stringResource(R.string.emergency_call, number), { dial(context, number) },
            size = 44.dp, iconSize = 20.dp, container = LookupPalette.tint(dark), content = LookupPalette.ink(dark),
        )
    }
}

/** A source's list of what to say on the call, folded under its own heading; opens on tap. */
@Composable
internal fun GuideCard(guide: CallGuide, source: String, inCard: Boolean = false, palette: de.akzepabel.armyknife.ui.theme.ToolPalette = LookupPalette) {
    var open by rememberSaveable(guide.title) { mutableStateOf(false) }
    val dark = appColors.isDark
    Column(
        Modifier.fillMaxWidth()
            .then(if (inCard) Modifier.padding(end = 8.dp) else Modifier.clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 4.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).pressable(label = guide.title) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(guide.title, style = AppType.label.copy(fontSize = 15.sp), color = palette.ink(dark), modifier = Modifier.weight(1f))
            Icon(if (open) AppIcons.ChevronUp else AppIcons.ChevronDown, null, Modifier.size(20.dp), tint = appColors.muted)
        }
        if (open) {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                guide.items.forEach { (text, detail) ->
                    Column {
                        Text(text, style = AppType.body, color = appColors.text)
                        if (detail.isNotEmpty()) Text(detail, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                    }
                }
                Text(source, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Footnote(text: String) {
    Text(text, style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}
