package de.akzepabel.armyknife.home

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.edition.Edition
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Software, fonts and recordings shipped in the app, with the licence each comes under (assets/licenses). */
class LicenceComponent(
    val name: String, val holder: String, @param:StringRes val licence: Int, val file: String,
    @param:StringRes val nameRes: Int? = null, @param:StringRes val holderRes: Int? = null,
)

private val Components = listOf<LicenceComponent>(
    LicenceComponent("Army Knife", "© 2026 akzepabel", R.string.licence_gpl3, "gpl-3.0.txt"),
    LicenceComponent("AndroidX, Jetpack Compose, CameraX", "© The Android Open Source Project", R.string.licence_apache, "apache-2.0.txt"),
    LicenceComponent("Kotlin, kotlinx.coroutines", "© JetBrains s.r.o. and contributors", R.string.licence_apache, "apache-2.0.txt"),
    LicenceComponent("ZXing", "© ZXing authors", R.string.licence_apache, "apache-2.0.txt"),
    LicenceComponent("LaTeX (latex-renderer)", "© huarangmeng", R.string.licence_mit, "mit-latex.txt"),
    LicenceComponent("KaTeX fonts", "© Khan Academy", R.string.licence_mit, "mit-katex-fonts.txt"),
    LicenceComponent("Okio, Dagger", "© Square, Inc., The Dagger Authors", R.string.licence_apache, "apache-2.0.txt"),
    LicenceComponent("commons-suncalc", "© Richard Körber", R.string.licence_apache, "apache-2.0.txt"),
    LicenceComponent("Astronomy Engine", "© Don Cross", R.string.licence_mit, "mit-astronomy.txt"),
    LicenceComponent("crcalc, ExactCalculator", "© The Android Open Source Project, Silicon Graphics, Hewlett-Packard", R.string.licence_apache, "crcalc.txt"),
    LicenceComponent("Barlow Semi Condensed", "© The Barlow Project Authors", R.string.licence_ofl, "ofl-barlowsemicondensed.txt"),
    LicenceComponent("Manrope", "© The Manrope Project Authors", R.string.licence_ofl, "ofl-manrope.txt"),
    LicenceComponent("Noto Sans Mayan Numerals", "© The Noto Project Authors", R.string.licence_ofl, "ofl-notomayannumerals.txt"),
    LicenceComponent("Space Grotesk", "© The Space Grotesk Project Authors", R.string.licence_ofl, "ofl-spacegrotesk.txt"),
    LicenceComponent("Unicode Character Database, CLDR", "© Unicode, Inc.", R.string.licence_unicode, "unicode.txt"),
    LicenceComponent("IPA sound recordings", "Peter Isotalo, Denelson83 and others, Wikimedia Commons", R.string.licence_ipa_audio, "ipa-audio.txt"),
    LicenceComponent("Country flags", "Wikimedia Commons contributors", R.string.licence_country_flags, "country-flags.txt"),
    LicenceComponent("Fingerspelling pictures", "Paul Sherman and wpclipart.com, Wikimedia Commons", R.string.licence_public_domain, "hands.txt"),
    LicenceComponent("PLZ, streets and Vorwahlen", "© OpenStreetMap contributors, Bundesnetzagentur", R.string.licence_plz, "plz.txt"),
    LicenceComponent("Outdoors · FM 3-05.70 Survival", "US government and NOAA", R.string.licence_public_domain, "outdoors.txt"),
    LicenceComponent("script_tables", "", R.string.licence_cc_by_sa, "scripts.txt", R.string.licence_scripts_name, R.string.licence_scripts_holder),
    LicenceComponent("unicode_de", "", R.string.licence_cc_by_sa, "unicode-de.txt", R.string.licence_unicode_de_name, R.string.licence_scripts_holder),
) + Edition.licences

/** The open-source licences; tapping one shows its full text. */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val title = stringResource(R.string.licences_title)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    ToolScaffold(title, onBack, header = { HeaderTitle(title) }) {
        LazyColumn(
            contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(stringResource(R.string.licences_hint), style = AppType.small, color = appColors.muted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            }
            items(Components, key = { it.name }) { c ->
                val key = c.name
                val expanded = open == key
                val name = c.nameRes?.let { stringResource(it) } ?: c.name
                val holder = c.holderRes?.let { stringResource(it) } ?: c.holder
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(appColors.surface)
                        .pressable(role = Role.Button, label = name) { open = if (expanded) null else key }
                        .animateContentSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(name, style = AppType.tileTitle.copy(fontSize = AppType.tileTitle.fontSize * 0.95f), color = appColors.text)
                            Text(holder, style = AppType.small, color = appColors.muted)
                            Text(stringResource(c.licence), style = AppType.small, color = appColors.text)
                        }
                        Icon(AppIcons.ChevronDown, null, Modifier.size(20.dp).rotate(if (expanded) 180f else 0f), tint = appColors.muted)
                    }
                    if (expanded) LicenceText(c.file)
                }
            }
            item {
                SourcesCard(
                    stringResource(R.string.colour_sources_title),
                    listOf(R.string.colour_sources_ral, R.string.colour_sources_w3c, R.string.colour_sources_xkcd),
                )
            }
            Edition.sourceCards.forEach { (title, lines) -> item { SourcesCard(stringResource(title), lines) } }
        }
    }
}

/** Data sources that carry no licence file: a card like the components', without the tap to open. */
@Composable
private fun SourcesCard(title: String, lines: List<Int>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = AppType.tileTitle.copy(fontSize = AppType.tileTitle.fontSize * 0.95f), color = appColors.text)
        lines.forEach { Text(stringResource(it), style = AppType.small, color = appColors.muted) }
    }
}

@Composable
private fun LicenceText(file: String) {
    val context = LocalContext.current
    val text by produceState("", file) {
        value = withContext(Dispatchers.IO) {
            runCatching { reflow(context.assets.open("licenses/$file").bufferedReader().use { it.readText() }) }.getOrDefault("")
        }
    }
    Text(
        text,
        style = AppType.small.copy(lineHeight = 18.sp),
        color = appColors.text,
        modifier = Modifier.padding(top = 12.dp),
    )
}

/** The licence files are wrapped at 80 columns; on a phone each paragraph reads better as one line. */
private fun reflow(text: String): String =
    text.replace("\r", "").split(Regex("\n\\s*\n")).joinToString("\n\n") { p -> p.lines().joinToString(" ") { it.trim() }.trim() }.trim()
