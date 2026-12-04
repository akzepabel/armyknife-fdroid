package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.NumberFormat
import java.util.Locale

/**
 * The Beaufort scale (a tab of Draußen): the picked force on top (speeds, sea, land, waves), a field that finds the
 * force for a speed ("30 km/h", "15 kn"), and all thirteen below to pick from.
 */
@Composable
fun ColumnScope.BeaufortBody(initial: String) {
    var force by rememberSaveable { mutableIntStateOf(Beaufort.parse(initial) ?: 4) }
    var query by rememberSaveable { mutableStateOf(initial.takeIf { Beaufort.parse(it) != null }.orEmpty()) }
    val names = stringArrayResource(R.array.beaufort_names)
    val sea = stringArrayResource(R.array.beaufort_sea)
    val land = stringArrayResource(R.array.beaufort_land)
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val list = rememberLazyListState()
    // a force found by the field: its row in view
    LaunchedEffect(query) { Beaufort.parse(query)?.let { list.animateScrollToItem((it - 2).coerceAtLeast(0)) } }
    // the card slides away as the list scrolls up; picking brings it back
    val card = rememberCollapsingCard(list, force)

    // the glyph in the main card and holding the card share this
    val shareOn = true
    val shareText: () -> String? = shareText@{
        "Beaufort " + force + ": " + names[force] + "\n" + speeds(force, locale)
    }
    Column(Modifier.weight(1f).nestedScroll(card.connection)) {
        CollapsingCardBox(card) {
            Box {
                Column(
                    Modifier.holdToCopy { shareText() }.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark)).padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.cardHead(card), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ForceBadge(force, 60.dp)
                        Column(Modifier.weight(1f)) {
                            Text(names[force], style = AppType.title.copy(lineHeight = 24.sp), color = appColors.text)
                            Text(speeds(force, locale), style = AppType.small, color = LookupPalette.ink(dark))
                        }
                    }
                    Column {
                        Overline(stringResource(R.string.beaufort_sea), Modifier.padding(start = 0.dp))
                        Text(sea[force], style = AppType.body.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                    }
                    Column {
                        Overline(stringResource(R.string.beaufort_land), Modifier.padding(start = 0.dp))
                        Text(land[force], style = AppType.body.copy(fontSize = 15.sp, lineHeight = 20.sp), color = appColors.text)
                    }
                    val (probable, highest) = Beaufort.waves(force)
                    Text(
                        if (highest == 0.0) stringResource(R.string.beaufort_no_waves) else stringResource(R.string.beaufort_waves, number(probable, locale), number(highest, locale)),
                        style = AppType.small,
                        color = LookupPalette.ink(dark),
                    )
                }
                ShareGlyph(enabled = shareOn, tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
            }
        }
        LookupSearchField(
            query,
            { query = it; Beaufort.parse(it)?.let { f -> force = f; card.reveal() } },
            stringResource(R.string.beaufort_hint),
            Modifier.padding(top = 12.dp),
            caps = KeyboardCapitalization.Characters,
        )
        LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items((0..Beaufort.MAX).toList(), key = { it }) { f ->
                val on = f == force
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (on) LookupPalette.tint(dark) else appColors.surface)
                        .pressable(role = Role.RadioButton, label = "$f, ${names[f]}") { force = f; query = "" }
                        .semantics { selected = on }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ForceBadge(f, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(names[f], style = AppType.button, color = appColors.text)
                        Text(kmh(f), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                    }
                }
            }
        }
    }
}

/** The force's number on its colour, from calm blue through green and yellow to storm red. */
@Composable
private fun ForceBadge(force: Int, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(forceColor(force)), contentAlignment = Alignment.Center) {
        Text("$force", style = AppType.title.copy(fontSize = (size.value * 0.46f).sp), color = if (force >= 9) Color.White else Color(0xFF17181A))
    }
}

private val Stops = listOf(0 to Color(0xFF9CC9E8), 3 to Color(0xFF7CCB9E), 6 to Color(0xFFF2C94C), 9 to Color(0xFFE5704B), 12 to Color(0xFF8E2C48))

private fun forceColor(force: Int): Color {
    val (a, ca) = Stops.last { it.first <= force }
    val (b, cb) = Stops.firstOrNull { it.first > force } ?: return ca
    return lerp(ca, cb, (force - a).toFloat() / (b - a))
}

private fun number(v: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(v)

private fun range(from: String, to: String?, unit: String) = when (to) {
    null -> "≥ $from $unit"
    from -> "$from $unit"
    else -> "$from–$to $unit"
}

private fun kmh(force: Int) = Beaufort.kmh(force).let { (a, b) -> range("$a", b?.toString(), "km/h") }

/** "39–49 km/h · 22–27 kn · 10,8–13,8 m/s" */
private fun speeds(force: Int, locale: Locale): String {
    val (k0, k1) = Beaufort.knots(force)
    val (m0, m1) = Beaufort.ms(force)
    return listOf(kmh(force), range("$k0", k1?.toString(), "kn"), range(number(m0, locale), m1?.let { number(it, locale) }, "m/s")).joinToString(" · ")
}
