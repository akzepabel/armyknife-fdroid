package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.home.SearchMatch
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HalfTile
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.components.UniformHeight
import de.akzepabel.armyknife.ui.components.rememberUniformHeight
import de.akzepabel.armyknife.ui.components.uniformHeight
import de.akzepabel.armyknife.tools.calculator.math.MathColors
import de.akzepabel.armyknife.tools.calculator.math.MathNode
import de.akzepabel.armyknife.tools.calculator.math.MathText
import de.akzepabel.armyknife.tools.calculator.rememberLocalize
import de.akzepabel.armyknife.tools.calculator.math.TexLayout
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val LookupPalette get() = ToolPalettes.Lookup

enum class LookupSection(val id: String, @param:StringRes val title: Int, @param:StringRes val teaser: Int) {
    EMERGENCY("emergency", R.string.lookup_emergency, R.string.lookup_emergency_teaser),
    PLATES("plates", R.string.lookup_plates, R.string.lookup_plates_teaser),
    COUNTRIES("countries", R.string.lookup_countries, R.string.lookup_countries_teaser),
    AIRPORTS("airports", R.string.lookup_airports, R.string.lookup_airports_teaser),
    SHIPPING("shipping", R.string.lookup_shipping, R.string.lookup_shipping_teaser),
    OUTDOORS("outdoors", R.string.lookup_outdoors, R.string.lookup_outdoors_teaser),
    HAZARD("hazard", R.string.lookup_hazard, R.string.lookup_hazard_teaser),
    SPELL("spell", R.string.lookup_spelling, R.string.lookup_spelling_teaser),
    ALPHABETS("alphabets", R.string.lookup_alphabets, R.string.lookup_alphabets_teaser),
    IPA("ipa", R.string.lookup_ipa, R.string.lookup_ipa_teaser),
    MORSE("morse", R.string.lookup_morse, R.string.lookup_morse_teaser),
    FINGERS("fingers", R.string.lookup_fingers, R.string.lookup_fingers_teaser),
    CIPHERS("ciphers", R.string.lookup_ciphers, R.string.lookup_ciphers_teaser),
    UNICODE("unicode", R.string.lookup_unicode, R.string.lookup_unicode_teaser),
    CARE("care", R.string.lookup_care, R.string.lookup_care_teaser),
    SIZES("sizes", R.string.lookup_sizes, R.string.lookup_sizes_teaser),
    PAPER("paper", R.string.lookup_paper, R.string.lookup_paper_teaser),
    BATTERIES("batteries", R.string.lookup_batteries, R.string.lookup_batteries_teaser),
    POSTCODES("postcodes", R.string.lookup_postcodes, R.string.lookup_postcodes_teaser),
    BANKS("banks", R.string.lookup_banks, R.string.lookup_banks_teaser),
    ISBN("isbn", R.string.lookup_isbn, R.string.lookup_isbn_teaser),
    ENUMBERS("enumbers", R.string.lookup_enumbers, R.string.lookup_enumbers_teaser),
    ELEMENTS("elements", R.string.lookup_elements, R.string.lookup_elements_teaser);

    /** The tool it sits in; the enum's order is the tile order there. */
    val tool: Tool
        get() = when (this) {
            EMERGENCY -> Tool.EMERGENCY
            PLATES, COUNTRIES, AIRPORTS, SHIPPING, OUTDOORS, HAZARD -> Tool.TRAVEL
            SPELL, ALPHABETS, IPA, MORSE, FINGERS, CIPHERS, UNICODE -> Tool.LANGUAGE
            CARE, SIZES, PAPER, BATTERIES, POSTCODES, BANKS, ISBN, ENUMBERS -> Tool.HOUSEHOLD
            ELEMENTS -> Tool.FORMULAS
        }

    val icon: ImageVector
        get() = when (this) {
            SPELL -> AppIcons.Spell
            ALPHABETS -> AppIcons.Omega
            CARE -> AppIcons.WashTub
            EMERGENCY -> AppIcons.Handset
            PLATES -> AppIcons.Plate
            HAZARD -> AppIcons.HazardPlate
            UNICODE -> AppIcons.UnicodeSign
            MORSE -> AppIcons.MorseDots
            SHIPPING -> AppIcons.SignalFlags
            FINGERS -> AppIcons.Hand
            CIPHERS -> AppIcons.Key
            IPA -> AppIcons.Ipa
            OUTDOORS -> AppIcons.Wind
            SIZES -> AppIcons.Shirt
            PAPER -> AppIcons.Paper
            BATTERIES -> AppIcons.Battery
            ELEMENTS -> AppIcons.Elements
            AIRPORTS -> AppIcons.Plane
            COUNTRIES -> AppIcons.Flag
            BANKS -> AppIcons.Bank
            POSTCODES -> AppIcons.Envelope
            ISBN -> AppIcons.Book
            ENUMBERS -> AppIcons.Kitchen
        }

    /** Its picture, drawn like the tools' (data/icons/lookup_icons.py). */
    @get:DrawableRes
    val picture: Int
        get() = when (this) {
            SPELL -> R.drawable.lookup_spell
            ALPHABETS -> R.drawable.lookup_alphabets
            CARE -> R.drawable.lookup_care
            EMERGENCY -> R.drawable.lookup_emergency
            PLATES -> R.drawable.lookup_plates
            HAZARD -> R.drawable.lookup_hazard
            UNICODE -> R.drawable.lookup_unicode
            MORSE -> R.drawable.lookup_morse
            SHIPPING -> R.drawable.lookup_shipping
            FINGERS -> R.drawable.lookup_fingers
            CIPHERS -> R.drawable.lookup_ciphers
            IPA -> R.drawable.lookup_ipa
            OUTDOORS -> R.drawable.lookup_outdoors
            SIZES -> R.drawable.lookup_sizes
            PAPER -> R.drawable.lookup_paper
            BATTERIES -> R.drawable.lookup_batteries
            ELEMENTS -> R.drawable.lookup_elements
            COUNTRIES -> R.drawable.lookup_countries
            AIRPORTS -> R.drawable.lookup_airports
            BANKS -> R.drawable.lookup_banks
            POSTCODES -> R.drawable.lookup_postcodes
            ISBN -> R.drawable.lookup_isbn
            ENUMBERS -> R.drawable.lookup_enumbers
        }

    /** Its tile's colours, from its picture's, as home's tiles take theirs from the tools'. */
    val palette: ToolPalette
        get() = when (this) {
            SPELL -> ToolPalette(Color(0xFF2F5CB4), Color.White, Color(0xFFDEE8FA), Color(0xFF1A3363), Color(0xFF182237), Color(0xFFADC6F1))
            ALPHABETS -> ToolPalette(Color(0xFF227256), Color.White, Color(0xFFD7EEE4), Color(0xFF133F2F), Color(0xFF152723), Color(0xFF9AD4BB))
            CARE -> ToolPalette(Color(0xFF167C8C), Color.White, Color(0xFFD4EEF2), Color(0xFF0C444D), Color(0xFF12292E), Color(0xFF93D5DD))
            EMERGENCY -> ToolPalette(Color(0xFFB21F1F), Color.White, Color(0xFFFBD9D7), Color(0xFF621111), Color(0xFF341516), Color(0xFFF5A09A))
            PLATES -> ToolPalette(Color(0xFF3B4552), Color.White, Color(0xFFDFE2E6), Color(0xFF20262D), Color(0xFF1A1D22), Color(0xFFAFB7C0))
            HAZARD -> ToolPalette(Color(0xFF2A2D32), Color.White, Color(0xFFDBDCDE), Color(0xFF17191C), Color(0xFF16181B), Color(0xFFA4A8AC))
            UNICODE -> ToolPalette(Color(0xFF4136A8), Color.White, Color(0xFFE2E0F9), Color(0xFF241E5C), Color(0xFF1C1A35), Color(0xFFB6B1EF))
            MORSE -> ToolPalette(Color(0xFF7E4B22), Color.White, Color(0xFFF1E4D8), Color(0xFF452913), Color(0xFF291F17), Color(0xFFDCBC9F))
            SHIPPING -> ToolPalette(Color(0xFF235397), Color.White, Color(0xFFDCE8F8), Color(0xFF18345B), Color(0xFF172A43), Color(0xFFA7C6EE))
            FINGERS -> ToolPalette(Color(0xFF7A3A78), Color.White, Color(0xFFF3DFF2), Color(0xFF45203F), Color(0xFF2B1A2A), Color(0xFFE2B3DF))
            CIPHERS -> ToolPalette(Color(0xFF9F6A18), Color.White, Color(0xFFFBEED7), Color(0xFF5C3E0E), Color(0xFF322715), Color(0xFFF5D59B))
            IPA -> ToolPalette(Color(0xFFBF561B), Color.White, Color(0xFFFCE4D6), Color(0xFF6B2E0E), Color(0xFF33201A), Color(0xFFF5B896))
            OUTDOORS -> ToolPalette(Color(0xFF386B35), Color.White, Color(0xFFE0EEDD), Color(0xFF214A20), Color(0xFF1B2B1B), Color(0xFFA9D49E))
            SIZES -> ToolPalette(Color(0xFFB43C6E), Color.White, Color(0xFFFBE2EB), Color(0xFF63213C), Color(0xFF351B28), Color(0xFFF5B6CE))
            PAPER -> ToolPalette(Color(0xFF55698A), Color.White, Color(0xFFE6EBF1), Color(0xFF2F3A4C), Color(0xFF20252E), Color(0xFFC1CCDC))
            BATTERIES -> ToolPalette(Color(0xFF448320), Color.White, Color(0xFFE4F4D9), Color(0xFF2A5014), Color(0xFF1E2E18), Color(0xFFBCE2A0))
            ELEMENTS -> ToolPalette(Color(0xFF6B3592), Color.White, Color(0xFFECDEF4), Color(0xFF3B1D50), Color(0xFF251A30), Color(0xFFCFAEE2))
            COUNTRIES -> ToolPalette(Color(0xFF1F5FA6), Color.White, Color(0xFFD8EAF9), Color(0xFF11345B), Color(0xFF142334), Color(0xFF9ECBF0))
            AIRPORTS -> ToolPalette(Color(0xFF2F6FC4), Color.White, Color(0xFFDDEEFC), Color(0xFF1A3D6C), Color(0xFF18263B), Color(0xFFAAD4F8))
            POSTCODES -> ToolPalette(Color(0xFF22735F), Color.White, Color(0xFFD9EFE9), Color(0xFF0F4A3E), Color(0xFF12302A), Color(0xFF9AD9C6))
            BANKS -> ToolPalette(Color(0xFF2B63A8), Color.White, Color(0xFFDCE9F7), Color(0xFF123A63), Color(0xFF12263B), Color(0xFFA9CCF2))
            ISBN -> ToolPalette(Color(0xFF956F0F), Color.White, Color(0xFFF6EAC8), Color(0xFF4F3A06), Color(0xFF2E2610), Color(0xFFE6CD86))
            ENUMBERS -> ToolPalette(Color(0xFFC35229), Color.White, Color(0xFFFBE3D6), Color(0xFF5E230A), Color(0xFF33190E), Color(0xFFF2B798))
        }

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: COUNTRIES.takeIf { id == "codes" } // calling codes joined the countries
            ?: OUTDOORS.takeIf { id == "beaufort" } // the Beaufort scale is a tab of Draußen
            ?: SHIPPING.takeIf { id == "flags" } // signal flags, semaphore and the code book moved to Schifffahrt
    }
}

/** The country the phone is set to, as a plate sign (D for Germany), to rank its codes first. */
@Composable
internal fun rememberHomeSign(): String? {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { plateSign(locale.country) ?: "D" }
}

internal fun dial(context: Context, number: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:${dialable(number)}".toUri())) }
}

/** A start page of [sections] under [title]: their tiles, or one search over every section. */
@Composable
fun LookupScreen(
    onBack: () -> Unit,
    @StringRes title: Int,
    sections: List<LookupSection>,
    @StringRes hint: Int,
    onOpen: (LookupSection, String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    // the indexes take a moment to read: from the first tap into the search, ready before the first search
    // needs them; a page only browsed by its tiles reads none
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(searching || query.isNotBlank()) { if (searching || query.isNotBlank()) withContext(Dispatchers.IO) { AirportIndex.get(context); AirlineIndex.get(context); AircraftIndex.get(context); MarkIndex.get(context); UnicodeIndex.get(context).warm(); BankIndex.get(context); ENumberIndex.get(context); OutdoorsIndex.get(context) } }
    ToolScaffold(stringResource(title), onBack, header = { LookupSearchField(query, { query = it }, stringResource(hint), Modifier.onFocusChanged { if (it.isFocused) searching = true }) }) {
        if (query.isBlank()) {
            val tileHeight = rememberUniformHeight()
            LazyVerticalGrid(
                GridCells.Fixed(2),
                Modifier.weight(1f),
                contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(sections) { SectionCard(it, Modifier.fillMaxWidth().uniformHeight(tileHeight), tileHeight) { onOpen(it, "") } }
            }
        } else {
            val hits = rememberHits(query)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(hits.orEmpty()) { hit -> HitRow(hit) { onOpen(hit.section, hit.query) } }
                if (hits?.isEmpty() == true) item {
                    Text(
                        stringResource(R.string.lookup_nothing, query.trim()),
                        style = AppType.label,
                        color = appColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    )
                }
            }
        }
    }
}

/** A section as a home tile: its picture, the tile tinted to it. */
@Composable
private fun SectionCard(section: LookupSection, modifier: Modifier, heights: UniformHeight, onClick: () -> Unit) {
    val dark = appColors.isDark
    val p = section.palette
    HalfTile(
        section.icon, p.accent, p.onAccent, p.tint(dark), p.ink(dark),
        stringResource(section.title), stringResource(section.teaser),
        Modifier.pressable(label = stringResource(section.title), onClick = onClick), modifier,
        picture = section.picture, heights = heights,
    )
}

/** One search hit: a big key (HSK, +43, 112), what it is, and which section has it. */
/** [tex]: a formula to draw in the key's place (the key is then the formula's name). */
internal data class Hit(val key: String, val value: String, val section: LookupSection, val query: String, val tex: String? = null)

private val CAPITAL_OF = Regex("^(hauptstadt( von)?|capital( of)?)\\s+(.+)$", RegexOption.IGNORE_CASE)

/** Hits across every section; home's search shows them too. Null until the first search is done, off the main thread: it reads many lists. */
/** A US civil registration: N, a digit 1–9, then up to four more (N12345, N1AB). */
private val US_REGISTRATION = Regex("N[1-9][0-9A-Z]{0,4}")

@Composable
internal fun rememberHits(query: String): List<Hit>? {
    val context = LocalContext.current
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val home = rememberHomeSign()
    val q = query.trim()
    val found by produceState<List<Hit>?>(null, q, locale) {
        // while letters keep coming, no search for each one: the next letter cancels this wait
        delay(150)
        value = withContext(Dispatchers.Default) {
        val hits = mutableListOf<Hit>()
        val f = fold(q)
        // Emergency numbers by number or by name ("Gift", "Polizei")
        val lines = listOf("112" to res.getString(R.string.emergency_112), "110" to res.getString(R.string.emergency_110)) +
            GermanHelpLines.map { it.number to res.getString(it.what) } +
            PoisonCentres.map { it.number to res.getString(R.string.emergency_poison_at, it.city) + " · " + it.states.joinToString(", ") }
        lines.filter { (n, label) -> (q.any(Char::isDigit) && dialable(n).startsWith(dialable(q))) || (f.length > 2 && fold(label).contains(f)) }
            .take(4).forEach { (n, label) -> hits += Hit(n, label, LookupSection.EMERGENCY, "") }
        CallingCodeIndex.get(context).search(q, locale).take(if (q.startsWith("+") || q.startsWith("00")) 5 else 3)
            .filter { q.startsWith("+") || q.startsWith("00") || q.length > 2 }
            .forEach { hits += Hit("+" + it.code, it.name(locale), LookupSection.COUNTRIES, "+" + it.code) }
        // a country code of any kind ("GER", ".at", "DEU"): its country
        val code = q.trim().removePrefix(".").uppercase()
        if (code.length in 1..3 && code.all(Char::isLetter)) {
            CountryCodeIndex.get(context).search(q, locale).filter { code in it.codes }.take(3)
                .forEach { hits += Hit(q.trim().uppercase(), it.name(locale), LookupSection.COUNTRIES, q.trim()) }
        }
        // a capital ("Tokio"), or a country's capital asked for ("Hauptstadt Japan", "capital of Japan")
        val almanac = Almanac.get(context)
        val asked = CAPITAL_OF.find(q)?.groupValues?.get(4)
        val capitals = if (asked != null) {
            CountryCodeIndex.get(context).search(asked, locale).take(1).mapNotNull { almanac[it.iso] }
        } else almanac.byCapital(q, ::fold)
        capitals.filter { it.capital(locale).isNotEmpty() }.take(2).forEach { c ->
            val country = Locale.Builder().setRegion(c.iso).build().getDisplayCountry(locale)
            hits += Hit(c.capital(locale), res.getString(R.string.almanac_capital) + " · " + country, LookupSection.COUNTRIES, country)
        }
        PlateIndex.get(context).search(q, null, home).take(6).forEach { p ->
            val country = plateIso(p.sign)?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(locale) }.orEmpty()
            hits += Hit(p.code, p.placeIn(locale) + " · " + country, LookupSection.PLATES, p.sign + ":" + p.code)
        }
        // an orange plate's numbers ("33", "X423", "1203", "33 1203"), a substance on it ("Diesel"), or the plates by name
        val german = locale.language == "de"
        // a chemical label's codes ("H319", "P305+P351+P338")
        if (GhsIndex.looksLikeCodes(q)) {
            GhsIndex.get(context).find(q).take(3).forEach { hits += Hit(it.code, it.text(german), LookupSection.HAZARD, q) }
        }
        val plate = UnIndex.plate(q)
        if (plate != null) {
            UnIndex.get(context).find(plate.second).firstOrNull()?.let { hits += Hit(plate.first + " / " + it.un, it.name(german), LookupSection.HAZARD, q) }
        } else if (UnIndex.number(q) != null) {
            UnIndex.get(context).find(q).take(2).forEach { hits += Hit("UN " + it.un, it.name(german), LookupSection.HAZARD, it.un) }
        } else if (q.any(Char::isDigit)) {
            HazardIndex.get(context).find(q)?.let { hits += Hit(it.code, it.meaning(german), LookupSection.HAZARD, it.code) }
        } else if (f.length > 3) {
            // a substance by name ("Diesel", "Chlor")
            UnIndex.get(context).search(q, german, limit = 2).forEach { hits += Hit("UN " + it.un, it.name(german), LookupSection.HAZARD, it.un) }
        }
        if (f.length > 3 && listOf("gefahrnummer", "gefahrennummer", "warntafel", "kemler", "hazard", "orange plate", "adr").any { it.startsWith(f) || f.startsWith(it) }) {
            hits += Hit("33 · X423", res.getString(R.string.lookup_hazard_teaser), LookupSection.HAZARD, "")
        }
        // a character, or one by code or name ("€", "U+20AC", "&euro;", "Pfeil nach rechts"), once the characters are read
        if (UnicodeIndex.loaded) {
            val uni = UnicodeIndex.get(context)
            val c = uni.search(q, 2)
            c.forEach { hits += Hit(if (it.invisible || it.combining) it.code else it.text, (it.shortName(german)?.let { n -> "$n · " } ?: "") + it.name.ifEmpty { it.code }, LookupSection.UNICODE, it.code) }
        }
        // A single letter: its words in the three alphabets; short text: its Morse
        if (q.length == 1 && q[0].isLetter()) {
            hits += Hit(q.uppercase(), SpellingAlphabet.entries.joinToString(" · ") { it.spell(q).first().word }, LookupSection.SPELL, q)
        }
        if (q.length in 1..4 && q.all { it.isLetterOrDigit() } && Morse.encode(q).all { it.second != null }) {
            hits += Hit(q.uppercase(), Morse.encode(q).joinToString("   ") { it.second.orEmpty() }, LookupSection.MORSE, q)
        }
        if (f.length > 2 && listOf("flaggen", "flags", "signalflaggen", "signal flags", "winker", "winkeralphabet", "semaphore", "signalbuch", "code book", "code of signals", "schifffahrt", "seefahrt", "shipping").any { it.startsWith(f) || f.startsWith(it) }) {
            hits += Hit(res.getString(R.string.lookup_shipping), res.getString(R.string.lookup_shipping_teaser), LookupSection.SHIPPING, "")
        }
        if (f.length > 2 && listOf("fingeralphabet", "fingerspelling", "finger alphabet", "gebardensprache", "sign language", "dgs", "asl").any { it.startsWith(f) || (f.length > 3 && f.startsWith(it)) }) {
            hits += Hit(res.getString(R.string.lookup_fingers), res.getString(R.string.lookup_fingers_teaser), LookupSection.FINGERS, "")
        }
        // Greek or Cyrillic text: in Latin letters; a Greek letter's name ("Omega")
        val written = Alphabets.detect(q, german)
        if (written != null) {
            hits += Hit(q, written.toLatin(q, german), LookupSection.ALPHABETS, q)
        } else if (f.length > 1) {
            Alphabets.greekNames.entries.firstOrNull { (_, n) -> fold(n) == f || fold(Alphabets.greekNamesDe[n] ?: "") == f }?.let { (letter, n) ->
                hits += Hit(Alphabet.GREEK.upper(letter) + " " + letter, n + " · " + Alphabet.ANCIENT_GREEK.latinOf(letter, false), LookupSection.ALPHABETS, "")
            }
        }
        // an IPA symbol ("ʃ") or a sound by name ("postalveolar fricative", "Schwa"), or the section by name
        if (q.any { it.code > 0x7F } || f.length > 3) {
            Ipa.search(q, german).filter { q.any { c -> c.code > 0x7F } || it.symbol.any { c -> c.code > 0x7F } }.take(2)
                .forEach { hits += Hit(it.shown, it.name(german), LookupSection.IPA, it.symbol) }
        }
        if (f.length > 2 && listOf("ipa", "lautschrift", "phonetic", "phonetik", "lautzeichen").any { it.startsWith(f) || f.startsWith(it) }) {
            hits += Hit("ə ʃ ŋ", res.getString(R.string.lookup_ipa), LookupSection.IPA, "")
        }
        // a paper size by name ("A4", "Letter", "DL")
        paperSearch(q).firstOrNull()?.let { p ->
            hits += Hit(p.label(res.configuration.locales[0]), "${p.width.toBigDecimal().stripTrailingZeros().toPlainString()} × ${p.height.toBigDecimal().stripTrailingZeros().toPlainString()} mm", LookupSection.PAPER, q)
        }
        // a battery by any of its names ("Mignon", "CR2032", "LR44"); bare numbers (watch cells' "357") only in the section
        if (!q.all(Char::isDigit)) {
            batterySearch(q).filter { (_, b) -> b.names.any { fold(it).replace(" ", "") == f.replace(" ", "") } }.take(2).forEach { (g, b) ->
                hits += Hit(b.name, (b.other.take(2) + res.getString(g.title)).joinToString(" · "), LookupSection.BATTERIES, b.name)
            }
        }
        // an airport by its code ("FRA", "EDDF"), or by its town or name ("Heathrow", "Frankfurt")
        val airports = AirportIndex.get(context)
        val airportCode = airports.find(q)?.takeIf { AirportIndex.looksLikeCode(q) }
        if (airportCode != null) {
            hits += Hit(airportCode.key, airportCode.name + " · " + airportCode.town, LookupSection.AIRPORTS, airportCode.key)
        } else if (f.length > 3) {
            airports.search(q, locale, limit = 10).filter { fold(it.town).startsWith(f) || fold(it.name).startsWith(f) }.take(2).forEach {
                hits += Hit(it.key, it.name + " · " + it.town, LookupSection.AIRPORTS, it.key)
            }
        }
        // an airline by its code as written in capitals ("LH", "DLH"), an aircraft type by its designator ("A20N", "B38M")
        if (q.length in 2..4 && q.all { it.isUpperCase() || it.isDigit() } && q.any { it.isLetter() }) {
            AirlineIndex.get(context).find(q).take(1).forEach { a -> hits += Hit(q, a.name(german) + " · " + res.getString(R.string.av_airline), LookupSection.AIRPORTS, q) }
            AircraftIndex.get(context).find(q).take(1).forEach { t -> hits += Hit(q, t.model + " · " + res.getString(R.string.av_aircraft), LookupSection.AIRPORTS, q) }
        }
        // a ship's MMSI, IMO number or ENI, written with its name ("IMO 9074729")
        if (ShipIds.looksLikeId(q)) {
            ShipIds.get(context).read(q, locale).take(1).forEach { id ->
                val what = when (id) {
                    is ShipId.Mmsi -> res.getString(R.string.ship_mmsi) + id.countries.firstOrNull()?.let { " · " + it.name(locale) }.orEmpty()
                    is ShipId.Imo -> res.getString(R.string.ship_imo) + " · " + if (id.valid) res.getString(R.string.ship_check_ok) else res.getString(R.string.ship_check_wrong, id.check)
                    is ShipId.Eni -> res.getString(R.string.ship_eni) + id.countries.firstOrNull()?.let { " · " + it.name(locale) }.orEmpty()
                    else -> ""
                }
                hits += Hit(q.trim().uppercase(), what, LookupSection.SHIPPING, q)
            }
        }
        // an inland waterway sign by its code ("A.1", "E.5.3")
        if (BinschSigns.looksLikeCode(q)) {
            BinschSigns.get(context).search(q).take(2).forEach { s ->
                hits += Hit(s.label, s.meaning.let { m -> if (m.length <= 80) m else m.take(80).substringBeforeLast(' ') + "…" }, LookupSection.SHIPPING, q)
            }
        }
        // a registration with its hyphen ("D-EABC", "HB-JNA"), or a US one ("N12345"): the country its nationality mark stands for
        if (('-' in q && q.length >= 3) || US_REGISTRATION.matches(q.uppercase())) {
            MarkIndex.get(context).find(q).take(1).forEach { m -> hits += Hit(NationalityMark.normalRegistration(q), m.country(locale) + " · " + res.getString(R.string.av_mark), LookupSection.AIRPORTS, q) }
        }
        // an element by its symbol as written ("Fe", "K") or its name ("Eisen", "Iron"); bare numbers are other sections'
        val elements = ElementIndex.get(context)
        elements.all.filter { e -> e.symbol == q || ((fold(e.nameEn) == f || fold(e.nameDe) == f) || (f.length > 3 && (fold(e.nameEn).startsWith(f) || fold(e.nameDe).startsWith(f)))) }
            .take(2).forEach { e -> hits += Hit(e.symbol, "${e.z} · ${e.name(german)}", LookupSection.ELEMENTS, e.symbol) }
        // School topics, with their rule-box formula.
        if (f.length > 3) {
            de.akzepabel.armyknife.tools.lookup.school.SchoolIndex.get(context).search(q).take(2).forEach { t ->
                hits += Hit(t.title.of(german), "${t.subject(german)} · ${t.area.of(german)}", LookupSection.ELEMENTS, SCHOOL_PREFIX + t.id, t.formula(german))
            }
        }
        // an additive by number ("E 330") or name ("Aspartam"), or the list by what it is
        val additives = ENumberIndex.get(context)
        additives.find(q)?.let { hits += Hit(it.code, it.name(german), LookupSection.ENUMBERS, it.code) }
        if (f.length > 3 && !ENumberIndex.looksLikeCode(q)) {
            additives.all.filter { fold(it.nameDe).startsWith(f) || fold(it.nameEn).startsWith(f) }.take(2)
                .forEach { hits += Hit(it.code, it.name(german), LookupSection.ENUMBERS, it.code) }
        }
        if (f.length > 4 && listOf("zusatzstoff", "lebensmittelzusatz", "additive", "food additive").any { it.startsWith(f) || f.startsWith(it) }) {
            hits += Hit("E 330", res.getString(R.string.lookup_enumbers_teaser), LookupSection.ENUMBERS, "")
        }
        // a number of the Banks or ISBN sections, or a bank by a name it starts with
        numberAnswer(q, context, res, locale)?.takeIf { it.section != LookupSection.ENUMBERS }?.let { hits += Hit(it.kind, it.big + " · " + it.small, it.section, q) }
        // a German PLZ or Vorwahl ("85435", "08122", "089 1234567")
        if (q.all { it.isDigit() || it == ' ' || it == '/' } && q.count(Char::isDigit) in 3..14 && (q.startsWith("0") || q.count(Char::isDigit) == 5)) {
            val places = PlzPlaces.get(context)
            when (val c = searchPlz(q, places, null, null).card) {
                is PlzHit.Code -> hits += Hit(places.plz(c.plz), listOfNotNull(places.plzPlace(c.plz), places.plzGem[c.plz].firstOrNull()?.let { places.land(it) }).joinToString(" · "), LookupSection.POSTCODES, places.plz(c.plz))
                is PlzHit.Vorwahl -> hits += Hit(places.vorwahl(c.onb), places.onbName[c.onb], LookupSection.POSTCODES, places.vorwahl(c.onb))
                else -> Unit
            }
        }
        val banks = BankIndex.get(context)
        if (q.length == 8 && q.all(Char::isDigit)) banks.find("DE", q)?.let { hits += Hit(q, it.name + " · " + it.town, LookupSection.BANKS, q) }
        if (f.length > 3 && q.none(Char::isDigit)) {
            val name = f.replace(" ", "")
            banks.all.filter { it.foldedName.startsWith(name) }.take(2).forEach { hits += Hit(it.bic ?: it.code, it.name + " · " + it.town, LookupSection.BANKS, it.code) }
        }
        if (f.length > 2 && listOf("bankleitzahl", "blz", "iban", "swift", "bic").any { it.startsWith(f) || f.startsWith(it) }) {
            hits += Hit("IBAN · BIC", res.getString(R.string.lookup_banks), LookupSection.BANKS, "")
        }
        // a size chart by name ("Schuhe", "rings"), or the charts themselves ("Kleidergröße")
        if (f.length > 2) {
            val charts = SizeChart.entries.filter { fold(res.getString(it.label)).startsWith(f) }
                .ifEmpty { listOfNotNull(SizeChart.Shoes.takeIf { fold(res.getString(R.string.lookup_sizes)).contains(f) }) }
            charts.take(3).forEach { c ->
                hits += Hit(res.getString(c.label), c.tables.flatMap { it.head }.joinToString(" · ") { res.getString(it) }, LookupSection.SIZES, c.name)
            }
        }
        // a wind speed or force ("30 km/h", "6 Bft"), or the scale by name
        Beaufort.parse(q)?.takeIf { q.any(Char::isLetter) }?.let { f ->
            hits += Hit("$f Bft", res.getStringArray(R.array.beaufort_names)[f], LookupSection.OUTDOORS, "beaufort:$q")
        } ?: run {
            if (f.length > 3 && listOf("beaufort", "windstarke", "wind force").any { it.startsWith(f) || f.startsWith(it) }) {
                hits += Hit("0–12", res.getString(R.string.lookup_beaufort_teaser), LookupSection.OUTDOORS, "beaufort")
            }
        }
        if (f.length > 2) {
            OutdoorsIndex.get(context).search(q, german).forEach { match ->
                hits += Hit(match.label, match.page.title.text(german), LookupSection.OUTDOORS, match.route)
            }
        }
        // Section names use the same matcher as home names and indexed entries.
        LookupSection.entries.filter { s -> SearchMatch.rank(res.getString(s.title), q) < SearchMatch.MISS &&
            hits.none { it.section == s && it.query.isEmpty() } }.forEach { s ->
            hits += Hit(res.getString(s.title), res.getString(s.teaser), s, "")
        }
        // Exact codes first, followed by the same name ranking as home search.
        hits.sortedWith(compareBy<Hit> {
            if (fold(it.key).removePrefix("+").removePrefix("un ") == f.removePrefix("+").removePrefix("un ")) 0
            else 1 + minOf(SearchMatch.rank(it.key, q), SearchMatch.rank(res.getString(it.section.title), q), SearchMatch.rank(it.value, q))
        })
        }
    }
    return found
}

@Composable
private fun HitRow(hit: Hit, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(appColors.surface)
            .pressable(label = hit.key + ", " + hit.value, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // the quantity the formula gives, left of its "=": F_G, E; the whole formula is on the card
        val math = hit.tex?.let {
            remember(it) {
                runCatching { TexLayout.of(it) }.getOrNull()?.let { row ->
                    val lhs = row.items.takeWhile { n -> !(n is MathNode.Text && n.role == MathNode.Role.Operator && n.text == "=") }
                    MathNode.Row(lhs).takeIf { lhs.isNotEmpty() && lhs.size < row.items.size }
                }
            }
        }
        if (math != null) {
            val ink = LookupPalette.ink(appColors.isDark)
            MathText(math, AppType.numeric, MathColors(ink, ink, LookupPalette.accent), 21.sp, 12.sp, Modifier.widthIn(min = 64.dp, max = 112.dp), alignEnd = false, localize = rememberLocalize(), italicX = false)
        } else FitText(hit.key, style = AppType.title, color = LookupPalette.ink(appColors.isDark), modifier = Modifier.widthIn(min = 64.dp, max = 112.dp))
        Column(Modifier.weight(1f)) {
            Text(if (math != null) hit.key else hit.value, style = AppType.button, color = appColors.text)
            if (math != null) Text(hit.value, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
            if (hit.section != LookupSection.OUTDOORS) Text(stringResource(hit.section.title), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
        }
    }
}

/** The pill search field the sections share. */
@Composable
internal fun LookupSearchField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    caps: KeyboardCapitalization = KeyboardCapitalization.Words,
    cursor: Color = LookupPalette.accent,
    onSearch: (() -> Unit)? = null,
    icon: ImageVector? = AppIcons.Search,
    maxLength: Int = 60,
    textStyle: TextStyle = AppType.body,
    radius: androidx.compose.ui.unit.Dp = 28.dp,
    // given, an empty field offers to paste; it reads the clipboard only when tapped
    onPaste: (() -> String?)? = null,
) {
    TextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        placeholder = { FitText(hint, style = AppType.body, color = appColors.muted) },
        leadingIcon = icon?.let { { Icon(it, null, Modifier.size(20.dp), tint = appColors.muted) } },
        trailingIcon = if (value.isNotEmpty()) {
            { Icon(AppIcons.Close, stringResource(R.string.lookup_clear), Modifier.size(18.dp).clip(RoundedCornerShape(50)).pressable(label = stringResource(R.string.lookup_clear)) { onChange("") }, tint = appColors.muted) }
        } else if (onPaste != null) {
            { Icon(AppIcons.Paste, stringResource(R.string.lookup_paste), Modifier.size(48.dp).clip(RoundedCornerShape(50)).pressable(label = stringResource(R.string.lookup_paste)) { onPaste()?.let(onChange) }.padding(16.dp), tint = appColors.muted) }
        } else null,
        singleLine = true,
        textStyle = textStyle.copy(color = appColors.text),
        keyboardOptions = KeyboardOptions(capitalization = caps, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = onSearch?.let { { it() } }),
        shape = RoundedCornerShape(radius),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = appColors.surface,
            unfocusedContainerColor = appColors.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = cursor,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
