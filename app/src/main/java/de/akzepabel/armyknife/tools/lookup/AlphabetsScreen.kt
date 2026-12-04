package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.ListPickerSheet
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.util.Locale

/** The page's three jobs, one direction each. */
private enum class AlphaTab { READ, WRITE, CHART }

/** Letters in other scripts: the system's font has them, the app's own fonts don't. */
private val ScriptText = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium)

/**
 * Alphabets by language, as three tabs. Lesen: the letters are a keyboard at the bottom (one
 * letter and its Latin letters per key, its name while held), and what is typed or pasted reads
 * in Latin letters underneath. Schreiben: Latin typed on the phone's keyboard, in the language's
 * own letters underneath. Tabelle: the whole alphabet to read. Pasted text goes to the tab it
 * belongs to. Where a language has several ways of writing it in Latin letters (Russian), a chip
 * on the Latin line picks one, remembered per language.
 */
@Composable
fun AlphabetsScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val locale = LocalConfiguration.current.locales[0]
    val german = locale.language == "de"
    val start = remember { Alphabets.detect(initial, german) }
    val startLatin = start == null && initial.any { it.isLetter() }
    var lang by rememberSaveable {
        val stored = prefs.getString("alphabet_lang", null)?.let { runCatching { Alphabet.valueOf(it) }.getOrNull() }
        // pasted braille keeps the braille last used
        mutableStateOf(start?.let { if (it.braille && stored?.braille == true) stored else it } ?: stored ?: Alphabet.GREEK)
    }
    var tab by rememberSaveable {
        val stored = prefs.getString("alphabet_tab", null)?.let { runCatching { AlphaTab.valueOf(it) }.getOrNull() }
        mutableStateOf(if (start != null) AlphaTab.READ else if (startLatin) AlphaTab.WRITE else stored ?: AlphaTab.READ)
    }
    var read by rememberSaveable { mutableStateOf(if (start != null) initial else "") }
    var write by rememberSaveable { mutableStateOf(if (startLatin) initial else "") }
    var shift by rememberSaveable { mutableStateOf(false) }
    var systemName by rememberSaveable(lang) { mutableStateOf(prefs.getString("alphabet_system_${lang.name}", null)) }
    val system = lang.systems.firstOrNull { it.name == systemName } ?: lang.defaultSystem(german)

    fun choose(a: Alphabet) {
        // text in another script means nothing in the new one
        if (a.script != lang.script) read = ""
        lang = a
        prefs.edit { putString("alphabet_lang", a.name) }
    }
    fun chooseTab(t: AlphaTab) {
        tab = t
        prefs.edit { putString("alphabet_tab", t.name) }
    }
    fun pickSystem(r: Romanization) {
        systemName = r.name
        prefs.edit { putString("alphabet_system_${lang.name}", r.name) }
    }
    /** Pasted or typed text goes to its tab: another script to Lesen (picking its language), Latin to Schreiben. */
    fun take(t: String) {
        val found = Alphabets.detect(t, german)
        if (found != null) {
            if (!(found.braille && lang.braille) && (found.script != lang.script || t.length > 3)) choose(found)
            read = t
            if (tab != AlphaTab.READ) chooseTab(AlphaTab.READ)
        } else if (t.any { it.isLetter() }) {
            write = t
            if (tab != AlphaTab.WRITE) chooseTab(AlphaTab.WRITE)
        }
    }
    // capitals at the start and after a full stop, or once after Shift; read when typing, as the keys' lambdas are kept
    fun capsNow() = lang.cased && (shift || read.isEmpty() || read.trimEnd().endsWith('.'))
    val caps = capsNow()
    fun type(letter: String) {
        val caps = capsNow()
        read = when {
            lang == Alphabet.HANGUL -> MoreScripts.appendJamo(read, letter)
            lang.braille -> read + (Braille.cellOf(letter, lang == Alphabet.BRAILLE_DE) ?: return)
            else -> lang.continueWord(read) + if (caps) lang.upper(letter) else letter
        }
        shift = false
    }

    val latinOfRead = lang.toLatin(read, german, system)
    val scriptOfWrite = lang.fromLatin(write, german, system)
    val shareText: () -> String? = {
        when (tab) {
            AlphaTab.READ -> read.trim() + "\n" + latinOfRead.trim()
            else -> write.trim() + "\n" + scriptOfWrite.trim()
        }
    }
    val shareOn = if (tab == AlphaTab.READ) read.isNotBlank() else write.isNotBlank()
    val direction = if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val title = stringResource(R.string.lookup_alphabets)
    ToolScaffold(title, onBack, header = {
        Segmented(
            AlphaTab.entries, tab, ::chooseTab,
            label = { stringResource(when (it) { AlphaTab.READ -> R.string.alpha_tab_read; AlphaTab.WRITE -> R.string.alpha_tab_write; AlphaTab.CHART -> R.string.alpha_tab_chart }) },
            modifier = Modifier.weight(1f), height = 48.dp,
        )
    }) {
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ListPicker(
                stringResource(R.string.language), PickerOrder, lang, ::choose, LookupPalette, Modifier.weight(1f, fill = false), showTitle = false,
                trailing = { sampleOf(it) }, group = { stringResource(groupOf(it)) },
            ) { languageName(it, locale) }
            if (tab != AlphaTab.CHART) ShareGlyph(enabled = shareOn) { shareText() }
        }
        when (tab) {
            AlphaTab.READ -> {
                Column(Modifier.weight(1f).padding(top = 12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputBox(stringResource(scriptName(lang.script)), read.isNotEmpty(), { read = "" }) {
                        if (read.isEmpty()) PasteButton { clipboardText(context)?.let(::take) }
                        else CompositionLocalProvider(LocalLayoutDirection provides direction) {
                            Text(read, style = scriptStyle(lang.braille), color = appColors.text, modifier = Modifier.fillMaxWidth().padding(end = 12.dp))
                        }
                    }
                    ResultCard(
                        stringResource(R.string.alpha_latin_short), latinOfRead, AppType.title.copy(fontSize = 28.sp, lineHeight = 36.sp), shareText,
                        chip = system?.let { s -> { SystemChip(lang, s, ::pickSystem) { r -> lang.toLatin(read, german, r) } } },
                    )
                }
                LetterKeyboard(
                    lang, german, system, caps, ::type,
                    onSpace = { read = lang.endWord(read) + " " }, onDelete = { read = read.dropLast(1) },
                    shift = shift, onShift = { shift = !shift },
                    onNumber = { read += Braille.cell(Braille.NUMBER) }, onRough = { if (read.isNotEmpty()) read += "̔" },
                )
            }
            AlphaTab.WRITE -> {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Column(Modifier.weight(1f).padding(top = 12.dp, bottom = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InputBox(
                        stringResource(R.string.alpha_latin_short), write.isNotEmpty(), { write = "" }, focused = true,
                        chip = system?.let { s -> { SystemChip(lang, s, ::pickSystem) { r -> lang.fromLatin(write, german, r) } } },
                    ) {
                        BasicTextField(
                            write, { t -> if (Alphabets.detect(t, german) != null) take(t) else write = t },
                            textStyle = AppType.title.copy(fontSize = 24.sp, lineHeight = 32.sp, color = appColors.text),
                            cursorBrush = SolidColor(LookupPalette.accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth().padding(end = 12.dp).focusRequester(focus),
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        ResultCard(stringResource(scriptName(lang.script)), scriptOfWrite, scriptStyle(lang.braille, big = true), shareText)
                    }
                }
            }
            AlphaTab.CHART -> ChartList(lang, german, system)
        }
    }
}

/** The picker's order: Greek, Cyrillic, the other scripts, braille. */
private val PickerOrder = Alphabet.entries.sortedBy { groupIndex(it) }

private fun groupIndex(a: Alphabet) = when (a.script) {
    Script.GREEK -> 0
    Script.CYRILLIC -> 1
    Script.BRAILLE -> 3
    else -> 2
}

private fun groupOf(a: Alphabet) = when (groupIndex(a)) {
    0 -> R.string.alpha_group_greek
    1 -> R.string.alpha_group_cyrillic
    3 -> R.string.alpha_group_braille
    else -> R.string.alpha_group_more
}

/** A letter on each row of the picker, to match against what is in front of you. */
private fun sampleOf(a: Alphabet) = when (a) {
    Alphabet.GREEK -> "Α α"
    Alphabet.ANCIENT_GREEK -> "Ω ω"
    Alphabet.RUSSIAN -> "Ж ж"
    Alphabet.UKRAINIAN -> "Ї ї"
    Alphabet.BELARUSIAN -> "Ў ў"
    Alphabet.BULGARIAN -> "Ъ ъ"
    Alphabet.SERBIAN -> "Ђ ђ"
    Alphabet.MACEDONIAN -> "Ѓ ѓ"
    Alphabet.HEBREW -> "א"
    Alphabet.ARABIC -> "ع"
    Alphabet.GEORGIAN -> "ა"
    Alphabet.ARMENIAN -> "Ա ա"
    Alphabet.HIRAGANA -> "あ"
    Alphabet.KATAKANA -> "ア"
    Alphabet.HANGUL -> "한"
    Alphabet.BRAILLE_DE, Alphabet.BRAILLE_EN -> "⠁⠃⠉"
}

private fun scriptStyle(braille: Boolean, big: Boolean = false) =
    // braille cells are small in any font: drawn larger
    if (braille) ScriptText.copy(fontSize = if (big) 40.sp else 34.sp, lineHeight = if (big) 50.sp else 42.sp, letterSpacing = 2.sp)
    else ScriptText.copy(fontSize = if (big) 28.sp else 24.sp, lineHeight = if (big) 38.sp else 32.sp)

/** What you have: a plain box labelled with its script, ✕ to clear, and the text (or a paste button). */
@Composable
private fun InputBox(
    label: String,
    clearable: Boolean,
    onClear: () -> Unit,
    focused: Boolean = false,
    chip: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 104.dp).clip(shape).background(appColors.surface)
            .then(if (focused) Modifier.border(2.dp, LookupPalette.accent, shape) else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Overline(label, Modifier.weight(1f))
            chip?.invoke()
            if (clearable) {
                val clear = stringResource(R.string.lookup_clear)
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).pressable(label = clear, onClick = onClear), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Close, clear, Modifier.size(20.dp), tint = appColors.muted)
                }
            }
        }
        Column(Modifier.padding(start = 4.dp), content = content)
    }
}

@Composable
private fun PasteButton(onPaste: () -> Unit) {
    val dark = appColors.isDark
    val paste = stringResource(R.string.lookup_paste)
    Row(
        Modifier.padding(top = 4.dp).height(40.dp).clip(RoundedCornerShape(50)).background(LookupPalette.tint(dark))
            .pressable(label = paste, onClick = onPaste).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(AppIcons.Paste, null, Modifier.size(18.dp), tint = LookupPalette.ink(dark))
        Text(paste, style = AppType.label.copy(fontWeight = FontWeight.ExtraBold), color = LookupPalette.ink(dark))
    }
}

/** What it says: tinted, held to copy, with the system chip on its label line when there is a choice. */
@Composable
private fun ResultCard(label: String, text: String, style: TextStyle, copy: () -> String?, chip: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 104.dp).holdToCopy { copy() }.clip(RoundedCornerShape(28.dp))
            .background(LookupPalette.tint(appColors.isDark)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Overline(label, Modifier.weight(1f))
            chip?.invoke()
        }
        Text(text.ifBlank { "…" }, style = style, color = if (text.isBlank()) appColors.muted else appColors.text, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp))
    }
}

/** The transliteration system on a small chip; its sheet lists every system with what it makes of the text. */
@Composable
private fun SystemChip(lang: Alphabet, system: Romanization, onPick: (Romanization) -> Unit, reading: (Romanization) -> String) {
    var open by rememberSaveable { mutableStateOf(false) }
    val dark = appColors.isDark
    val title = stringResource(R.string.alpha_system)
    val name = systemName(system)
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(if (dark) appColors.surface2 else appColors.surface)
            .pressable(label = "$title: $name") { open = true }.padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(name, style = AppType.small.copy(fontWeight = FontWeight.ExtraBold), color = LookupPalette.ink(dark), maxLines = 1)
        Icon(AppIcons.ChevronDown, null, Modifier.size(16.dp), tint = LookupPalette.ink(dark))
    }
    if (open) ListPickerSheet(
        title, lang.systems, system, { onPick(it); open = false }, { open = false }, LookupPalette,
        trailingHeader = null, trailing = { reading(it).trim() }, label = { systemName(it) },
    )
}

@Composable
private fun systemName(r: Romanization) = stringResource(
    when (r) {
        Romanization.DUDEN -> R.string.rom_duden
        Romanization.BGN -> R.string.rom_bgn
        Romanization.ISO9 -> R.string.rom_iso9
        Romanization.ICAO -> R.string.rom_icao
    },
)

/** The letters as keys: Hebrew's final forms come by themselves at a word's end, kana add their extras. */
private fun keysOf(a: Alphabet, all: Boolean = false): List<String> = when (a) {
    Alphabet.HIRAGANA -> a.letters + MoreScripts.hiraganaExtras
    Alphabet.KATAKANA -> a.letters + MoreScripts.katakanaExtras
    Alphabet.HEBREW -> if (all) a.letters else a.letters.filter { it.single() !in Alphabets.HebrewInner }
    else -> a.letters
}

private fun columnsOf(a: Alphabet) = if (a.braille || a.script == Script.KANA) 6 else 8

/** The keyboard: rows of letter keys (at most five rows in view, more scroll) and the space row under them. */
@Composable
private fun LetterKeyboard(
    lang: Alphabet,
    german: Boolean,
    system: Romanization?,
    caps: Boolean,
    onType: (String) -> Unit,
    onSpace: () -> Unit,
    onDelete: () -> Unit,
    shift: Boolean,
    onShift: () -> Unit,
    onNumber: () -> Unit,
    onRough: () -> Unit,
) {
    val cols = columnsOf(lang)
    val keyHeight = if (lang.braille) 64.dp else 52.dp
    // braille's taller keys show four rows, the others five; the rest scroll
    val shownRows = if (lang.braille) 4 else 5
    val rows = keysOf(lang).chunked(cols)
    Column(Modifier.padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.heightIn(max = keyHeight * shownRows + 6.dp * (shownRows - 1)).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { l ->
                            if (lang.braille) BrailleKey(Braille.cellOf(l, lang == Alphabet.BRAILLE_DE)!!, l, Modifier.weight(1f).height(keyHeight)) { onType(l) }
                            else LetterKey(lang, l, german, system, caps, Modifier.weight(1f).height(keyHeight)) { onType(l) }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (lang.cased) FunctionKey(Modifier.weight(1f), stringResource(R.string.alpha_shift), selected = shift, onClick = onShift) {
                Text("⇧", style = AppType.button.copy(fontSize = 21.sp), color = if (shift) LookupPalette.onAccent else appColors.text)
            }
            // braille's numbers: the number sign, then a–j
            if (lang.braille) FunctionKey(Modifier.weight(1f), stringResource(R.string.alpha_number_sign), onClick = onNumber) {
                Text("${Braille.cell(Braille.NUMBER)} 123", style = AppType.button, color = appColors.text, maxLines = 1)
            }
            // the rough breathing: an h before the vowel it sits on
            if (lang == Alphabet.ANCIENT_GREEK) FunctionKey(Modifier.weight(1f), stringResource(R.string.alpha_rough), onClick = onRough) {
                Text("῾ h", style = AppType.button, color = appColors.text, maxLines = 1)
            }
            val space = stringResource(R.string.alpha_space)
            FunctionKey(Modifier.weight(3f), space, background = appColors.surface, onClick = onSpace) {
                Text(space, style = AppType.small, color = appColors.muted, maxLines = 1)
            }
            FunctionKey(Modifier.weight(1f), stringResource(R.string.key_delete), onClick = onDelete) {
                Text("⌫", style = AppType.button.copy(fontSize = 21.sp), color = appColors.text)
            }
        }
    }
}

@Composable
private fun FunctionKey(
    modifier: Modifier,
    description: String,
    selected: Boolean = false,
    background: Color = appColors.surface2,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (selected) LookupPalette.accent else background)
            .pressable(role = Role.Button, label = description, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * A letter key: the letter (capital when typing one) and its Latin letters. Held, it shows the
 * letter's capital and small form, Latin letters and name above the key; letting go types it.
 */
@Composable
private fun LetterKey(lang: Alphabet, letter: String, german: Boolean, system: Romanization?, caps: Boolean, modifier: Modifier, onType: () -> Unit) {
    val dark = appColors.isDark
    val type by rememberUpdatedState(onType)
    var held by remember { mutableStateOf(false) }
    val latin = lang.latinOf(letter, german, system).ifEmpty { "–" }
    val name = Alphabets.letterName(lang, letter, german)
    val shown = if (caps) lang.upper(letter) else letter
    val lift = with(LocalDensity.current) { (56 + 8).dp.roundToPx() }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (held) LookupPalette.tint(dark) else appColors.surface)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = listOfNotNull(shown, latin, name).joinToString(", ")
                onClick { type(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val released = tryAwaitRelease()
                        if (held) {
                            held = false
                            if (released) type()
                        }
                    },
                    onLongPress = { held = true },
                    onTap = { type() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shown, style = ScriptText.copy(fontSize = if (lang.rtl) 21.sp else 20.sp, lineHeight = 24.sp), color = appColors.text, maxLines = 1)
            FitText(latin, style = AppType.small.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold), color = LookupPalette.ink(dark), minSize = 8.sp)
        }
        if (held) Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, -lift)) {
            Row(
                Modifier.shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                    .border(1.dp, appColors.outline, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (lang.cased) lang.upper(letter) + " " + letter else letter, style = ScriptText.copy(fontSize = 34.sp, lineHeight = 40.sp), color = appColors.text)
                Column {
                    Text(latin, style = AppType.title.copy(fontSize = 18.sp), color = LookupPalette.ink(dark))
                    if (name != null) Text(name, style = AppType.small, color = appColors.muted)
                }
            }
        }
    }
}

/** A braille cell to type: its six dots drawn large, raised ones filled, and its Latin letters below. */
@Composable
private fun BrailleKey(cell: Char, latin: String, modifier: Modifier, onClick: () -> Unit) {
    val dots = Braille.dots(cell)
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(appColors.surface)
            .pressable(label = latin + ", " + stringResource(R.string.alpha_dots, dots.toList().joinToString(" "))) { onClick() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        BrailleCell(dots, 4.dp, 10.dp)
        Text(latin, style = AppType.small.copy(fontWeight = FontWeight.ExtraBold), color = LookupPalette.ink(appColors.isDark), maxLines = 1)
    }
}

/** Dots 1 2 3 down the left, 4 5 6 down the right; raised ones filled. */
@Composable
private fun BrailleCell(dots: String, radius: Dp, gap: Dp) {
    val raised = appColors.text
    val flat = appColors.muted.copy(alpha = 0.45f)
    Canvas(Modifier.size(width = radius * 2 + gap, height = radius * 2 + gap * 2)) {
        val r = radius.toPx()
        val g = gap.toPx()
        for (d in 1..6) {
            val c = Offset(r + ((d - 1) / 3) * g, r + ((d - 1) % 3) * g)
            if (d.digitToChar() in dots) drawCircle(raised, r, c) else drawCircle(flat, r - 0.75.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
        }
    }
}

/**
 * Tabelle: every letter in one card, the Latin letters with the letter's name in small under them, and
 * its sounds in IPA in a column of their own (none for braille); the sources underneath.
 */
@Composable
private fun ColumnScope.ChartList(lang: Alphabet, german: Boolean, system: Romanization?) {
    val dark = appColors.isDark
    val context = LocalContext.current
    val letters = keysOf(lang, all = true)
    val ipa = remember(lang) { AlphabetIpa.load(context)[lang].orEmpty() }
    val withIpa = AlphabetIpa.page(lang) != null
    val notes = noteFor(lang, system).map { stringResource(it) } +
        listOfNotNull(AlphabetIpa.page(lang)?.let { stringResource(R.string.alpha_source_ipa, it) })
    val glyphWidth = if (lang.cased) 72.dp else 48.dp
    val ipaWidth = 104.dp
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)) {
        // the column heads: what the two columns of sounds are
        item(key = "heads") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(appColors.surface)
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.width(glyphWidth))
                Text(stringResource(R.string.alpha_col_latin).uppercase(), style = AppType.overline.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.weight(1f))
                if (withIpa) Text(stringResource(R.string.alpha_col_ipa).uppercase(), style = AppType.overline.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.width(ipaWidth))
            }
        }
        itemsIndexed(letters, key = { _, l -> l }) { i, l ->
            val last = i == letters.lastIndex
            val shape = RoundedCornerShape(bottomStart = if (last) 28.dp else 0.dp, bottomEnd = if (last) 28.dp else 0.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(appColors.surface).padding(horizontal = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.width(glyphWidth)) {
                        if (lang.braille) BrailleCell(Braille.dots(Braille.cellOf(l, lang == Alphabet.BRAILLE_DE)!!), 3.5.dp, 10.dp)
                        else Text(if (lang.cased) lang.upper(l) + " " + l else l, style = ScriptText.copy(fontSize = 24.sp, lineHeight = 30.sp), color = appColors.text, maxLines = 1)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(lang.latinOf(l, german, system).ifEmpty { "–" }, style = AppType.body.copy(fontWeight = FontWeight.ExtraBold), color = LookupPalette.ink(dark))
                        Alphabets.letterName(lang, l, german)?.let { Text(it, style = AppType.small.copy(fontWeight = FontWeight.SemiBold), color = appColors.muted) }
                    }
                    if (withIpa) Text(
                        ipa[l]?.let(AlphabetIpa::shown) ?: "–",
                        style = ScriptText.copy(fontSize = 16.sp, lineHeight = 22.sp), color = appColors.text, modifier = Modifier.width(ipaWidth),
                    )
                }
                if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(appColors.outline))
            }
        }
        item {
            Text(
                notes.joinToString("\n"), style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun languageName(a: Alphabet, locale: Locale): String =
    if (a == Alphabet.ANCIENT_GREEK) stringResource(R.string.alpha_ancient_greek)
    else if (a == Alphabet.BRAILLE_DE) stringResource(R.string.alpha_braille_de)
    else if (a == Alphabet.BRAILLE_EN) stringResource(R.string.alpha_braille_en)
    else if (a == Alphabet.HIRAGANA) stringResource(R.string.alpha_hiragana)
    else if (a == Alphabet.KATAKANA) stringResource(R.string.alpha_katakana)
    else if (a == Alphabet.HANGUL) stringResource(R.string.alpha_hangul)
    else if (a == Alphabet.GEORGIAN) stringResource(R.string.alpha_georgian)
    else if (a == Alphabet.ARMENIAN) stringResource(R.string.alpha_armenian)
    else Locale.forLanguageTag(a.code).getDisplayLanguage(locale).replaceFirstChar { it.uppercase(locale) }

private fun noteFor(a: Alphabet, system: Romanization?): List<Int> = when (a) {
    Alphabet.GREEK -> listOf(R.string.alpha_note_el)
    Alphabet.ANCIENT_GREEK -> listOf(R.string.alpha_note_grc)
    Alphabet.RUSSIAN -> listOf(
        when (system) {
            Romanization.ISO9 -> R.string.alpha_note_ru_iso9
            Romanization.ICAO -> R.string.alpha_note_ru_icao
            Romanization.BGN -> R.string.alpha_note_ru_bgn
            else -> R.string.alpha_note_ru_duden
        },
        R.string.alpha_source_ru,
    )
    Alphabet.UKRAINIAN -> listOf(R.string.alpha_note_uk)
    Alphabet.BELARUSIAN -> listOf(R.string.alpha_note_be)
    Alphabet.BULGARIAN -> listOf(R.string.alpha_note_bg)
    Alphabet.SERBIAN -> listOf(R.string.alpha_note_sr)
    Alphabet.MACEDONIAN -> listOf(R.string.alpha_note_mk)
    Alphabet.HEBREW -> listOf(R.string.alpha_note_he)
    Alphabet.ARABIC -> listOf(R.string.alpha_note_ar)
    Alphabet.BRAILLE_DE -> listOf(R.string.alpha_note_braille_de)
    Alphabet.BRAILLE_EN -> listOf(R.string.alpha_note_braille_en)
    Alphabet.HIRAGANA, Alphabet.KATAKANA -> listOf(R.string.alpha_source_hepburn)
    Alphabet.HANGUL -> listOf(R.string.alpha_source_rr)
    Alphabet.GEORGIAN -> listOf(R.string.alpha_source_georgian)
    Alphabet.ARMENIAN -> listOf(R.string.alpha_source_armenian)
}

/** The script's short name, for the boxes' label lines. */
private fun scriptName(s: Script) = when (s) {
    Script.GREEK -> R.string.alpha_group_greek
    Script.CYRILLIC -> R.string.alpha_group_cyrillic
    Script.HEBREW -> R.string.alpha_script_hebrew
    Script.ARABIC -> R.string.alpha_script_arabic
    Script.BRAILLE -> R.string.alpha_group_braille
    Script.KANA -> R.string.alpha_script_kana
    Script.HANGUL -> R.string.alpha_script_hangul
    Script.GEORGIAN -> R.string.alpha_script_georgian
    Script.ARMENIAN -> R.string.alpha_script_armenian
}
