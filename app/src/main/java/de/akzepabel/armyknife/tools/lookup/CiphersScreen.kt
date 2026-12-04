package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.ListPicker
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.Stepper
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors

enum class CipherMode { DECODE, ENCODE, GUESS }

@get:StringRes
internal val Cipher.label: Int
    get() = when (this) {
        Cipher.CAESAR -> R.string.cipher_caesar
        Cipher.ROT13 -> R.string.cipher_rot13
        Cipher.ATBASH -> R.string.cipher_atbash
        Cipher.VIGENERE -> R.string.cipher_vigenere
        Cipher.A1Z26 -> R.string.cipher_a1z26
        Cipher.KEYPAD -> R.string.cipher_keypad
        Cipher.POLYBIUS -> R.string.cipher_polybius
        Cipher.TAP -> R.string.cipher_tap
        Cipher.BACON -> R.string.cipher_bacon
        Cipher.PIGPEN -> R.string.cipher_pigpen
        Cipher.RUNES -> R.string.cipher_runes
        Cipher.OGHAM -> R.string.cipher_ogham
        Cipher.HIEROGLYPHS -> R.string.cipher_hieroglyphs
        Cipher.RAIL_FENCE -> R.string.cipher_railfence
        Cipher.REVERSE -> R.string.cipher_reverse
        Cipher.ROT47 -> R.string.cipher_rot47
        Cipher.BASE64 -> R.string.cipher_base64
        Cipher.BINARY -> R.string.cipher_binary
        Cipher.HEX -> R.string.cipher_hex
        Cipher.DECIMAL -> R.string.cipher_decimal
    }


/**
 * Ciphers from riddles: a text decoded or encoded in the cipher picked (with its shift, keyword or
 * rails beside it), or every keyless reading guessed and ranked. Caesar lists all its shifts, so the
 * readable one shows; Pigpen is typed on a keypad of its symbols and written in them, and the old
 * scripts (runes, Ogham, hieroglyphs) have a keypad of their signs below the text field.
 * [initial] is a text, or "cipher|shift|text" from the home search.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CiphersScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val freq = remember { LetterFrequencies.get(context) }
    val given = initial.split('|').takeIf { it.size == 3 && Cipher.of(it[0]) != null }
    var mode by rememberSaveable {
        mutableStateOf(if (given != null) CipherMode.DECODE else runCatching { CipherMode.valueOf(prefs.getString("cipher_mode", "")!!) }.getOrDefault(CipherMode.DECODE))
    }
    var cipher by rememberSaveable { mutableStateOf(given?.let { Cipher.of(it[0]) } ?: Cipher.of(prefs.getString("cipher", null)) ?: Cipher.CAESAR) }
    var shift by rememberSaveable { mutableIntStateOf(given?.get(1)?.toIntOrNull()?.coerceIn(1, 25) ?: prefs.getInt("cipher_shift", 3)) }
    var keyword by rememberSaveable { mutableStateOf(prefs.getString("cipher_keyword", "") ?: "") }
    var rails by rememberSaveable { mutableIntStateOf(prefs.getInt("cipher_rails", 3)) }
    var text by rememberSaveable { mutableStateOf(given?.get(2) ?: initial) }
    val keyboard = LocalSoftwareKeyboardController.current
    val card = rememberCollapsingCard(rememberListTopOnChange(mode.name + cipher.id), listOf(cipher, shift, keyword, rails))
    val dark = appColors.isDark
    fun pick(c: Cipher) {
        cipher = c
        prefs.edit { putString("cipher", c.id) }
    }

    val pigpenKeys = cipher == Cipher.PIGPEN && mode == CipherMode.DECODE
    val scriptKeys = cipher.script?.keys?.takeIf { mode == CipherMode.DECODE }
    val readings = remember(text, mode) { if (mode == CipherMode.GUESS) Ciphers.guess(text, freq).take(30) else emptyList() }
    val result: String? = when (mode) {
        CipherMode.DECODE -> Ciphers.decode(cipher, text, shift, keyword, rails)
        CipherMode.ENCODE -> Ciphers.encode(cipher, text, shift, keyword, rails)
        CipherMode.GUESS -> readings.firstOrNull()?.text
    }
    val best = readings.firstOrNull()
    val title = stringResource(R.string.lookup_ciphers)
    val shareText: () -> String? = { result?.takeIf { it.isNotBlank() }?.let { text.trim() + "\n" + it } }

    ToolScaffold(title, onBack, header = {
        Segmented(
            CipherMode.entries,
            mode,
            { keyboard?.hide(); mode = it; prefs.edit { putString("cipher_mode", it.name) } },
            label = { stringResource(when (it) { CipherMode.DECODE -> R.string.cipher_decode; CipherMode.ENCODE -> R.string.cipher_encode; CipherMode.GUESS -> R.string.cipher_guess }) },
            modifier = Modifier.weight(1f),
            height = 48.dp,
        )
    }) {
        Column(Modifier.weight(1f).nestedScroll(card.connection)) {
            if (mode != CipherMode.GUESS) Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ListPicker(stringResource(R.string.cipher_label), Cipher.entries, cipher, ::pick, LookupPalette, Modifier.weight(1f, fill = false)) { stringResource(it.label) }
                ShareGlyph(enabled = !result.isNullOrBlank()) { shareText() }
            }
            if (pigpenKeys) {
                // what was tapped, in its symbols
                FlowRow(
                    Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (text.isEmpty()) Text(stringResource(R.string.cipher_type_symbols), style = AppType.body, color = appColors.muted)
                    text.forEach { c -> if (c == ' ') Spacer(Modifier.width(16.dp)) else PigpenGlyph(c, 26.dp, appColors.text) }
                }
            } else {
                LookupSearchField(
                    text,
                    { text = it; card.reveal() },
                    stringResource(if (mode == CipherMode.ENCODE) R.string.cipher_hint_encode else R.string.cipher_hint_decode),
                    Modifier.padding(top = if (mode == CipherMode.GUESS) 16.dp else 12.dp),
                    caps = KeyboardCapitalization.None,
                    icon = null,
                    maxLength = 4000,
                )
            }
            if (mode != CipherMode.GUESS) when (cipher.key) {
                CipherKey.SHIFT -> Stepper(
                    stringResource(R.string.cipher_shift), shift.toString(), LookupPalette,
                    onDec = { shift = (shift + 23) % 25 + 1; prefs.edit { putInt("cipher_shift", shift) } },
                    onInc = { shift = shift % 25 + 1; prefs.edit { putInt("cipher_shift", shift) } },
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                )
                CipherKey.RAILS -> Stepper(
                    stringResource(R.string.cipher_rails), rails.toString(), LookupPalette,
                    onDec = { rails = (rails - 1).coerceAtLeast(2); prefs.edit { putInt("cipher_rails", rails) } },
                    onInc = { rails = (rails + 1).coerceAtMost(10); prefs.edit { putInt("cipher_rails", rails) } },
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                )
                CipherKey.KEYWORD -> LookupSearchField(
                    keyword,
                    { keyword = it; prefs.edit { putString("cipher_keyword", it) } },
                    stringResource(R.string.cipher_keyword),
                    Modifier.padding(top = 12.dp),
                    caps = KeyboardCapitalization.Characters,
                    icon = null,
                    maxLength = 60,
                )
                CipherKey.NONE -> {}
            }

            CollapsingCardBox(card) {
                Box(Modifier.padding(top = 12.dp)) {
                    Column(
                        Modifier.holdToCopy { shareText() }.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Overline(stringResource(if (mode == CipherMode.ENCODE) R.string.cipher_encoded else R.string.cipher_plain), Modifier.padding(start = 0.dp))
                        when {
                            mode == CipherMode.ENCODE && cipher == Cipher.PIGPEN -> FlowRow(
                                Modifier.cardHead(card).padding(top = 4.dp, end = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                (result ?: "").forEach { c -> if (c == ' ') Spacer(Modifier.width(16.dp)) else PigpenGlyph(c, 28.dp, appColors.text) }
                            }
                            else -> Text(
                                when {
                                    text.isBlank() -> "…"
                                    mode == CipherMode.GUESS && best == null -> stringResource(R.string.cipher_guess_none)
                                    result == null -> stringResource(R.string.cipher_invalid)
                                    else -> result
                                },
                                style = AppType.title.copy(fontSize = 24.sp, lineHeight = 30.sp),
                                color = if (result == null && text.isNotBlank()) appColors.muted else appColors.text,
                                modifier = Modifier.cardHead(card).padding(end = 28.dp),
                            )
                        }
                        val sub = when (mode) {
                            CipherMode.GUESS -> best?.let { readingName(it) + " · " + stringResource(if (it.german) R.string.cipher_like_de else R.string.cipher_like_en) }
                            else -> null
                        }
                        if (sub != null) Text(sub, style = AppType.small, color = LookupPalette.ink(dark))
                    }
                    ShareGlyph(enabled = !result.isNullOrBlank(), tint = LookupPalette.ink(dark), size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { shareText() }
                }
            }

            LazyColumn(Modifier.weight(1f), card.list, contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    mode == CipherMode.GUESS -> {
                        if (readings.size > 1) item(key = "head") { Overline(stringResource(R.string.cipher_other_readings), Modifier.padding(top = 4.dp)) }
                        items(readings.drop(1), key = { it.cipher.id + it.key + it.text.hashCode() }) { r ->
                            ResultRow(readingName(r), r.text, null, on = false) {
                                // opens it as a decoding, with its key
                                if (r.cipher == Cipher.CAESAR) shift = r.key
                                if (r.cipher == Cipher.RAIL_FENCE) rails = r.key
                                pick(r.cipher)
                                mode = CipherMode.DECODE
                            }
                        }
                        item(key = "note") { Note(stringResource(R.string.cipher_guess_source)) }
                    }
                    cipher == Cipher.CAESAR && mode == CipherMode.DECODE && text.isNotBlank() -> {
                        item(key = "head") { Overline(stringResource(R.string.cipher_all_shifts), Modifier.padding(top = 4.dp)) }
                        items((1..25).toList(), key = { it }) { k ->
                            ResultRow(if (k == 13) "13 · ROT13" else k.toString(), Ciphers.shift(text, -k), "A → " + ('A' + (26 - k) % 26), on = k == shift) {
                                shift = k
                                prefs.edit { putInt("cipher_shift", k) }
                            }
                        }
                    }
                    scriptKeys != null -> {
                        scriptKeys.chunked(6).forEach { row ->
                            item(key = "k" + row.first().sign) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { s -> ScriptKey(s, Modifier.weight(1f)) { text += s.sign; card.reveal() } }
                                    repeat(6 - row.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }
                        item(key = "keys") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WideKey(stringResource(R.string.cipher_space), Modifier.weight(2f)) { if (text.isNotEmpty() && !text.endsWith(' ')) text += ' ' }
                                WideKey("⌫", Modifier.weight(1f), stringResource(R.string.key_delete)) {
                                    if (text.isNotEmpty()) text = text.substring(0, text.offsetByCodePoints(text.length, -1))
                                }
                            }
                        }
                    }
                    pigpenKeys -> {
                        ('A'..'Z').chunked(6).forEach { row ->
                            item(key = "k" + row.first()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { c -> PigpenKey(c, Modifier.weight(1f)) { text += c } }
                                    repeat(6 - row.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }
                        item(key = "keys") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WideKey(stringResource(R.string.cipher_space), Modifier.weight(2f)) { if (text.isNotEmpty() && !text.endsWith(' ')) text += ' ' }
                                WideKey("⌫", Modifier.weight(1f), stringResource(R.string.key_delete)) { text = text.dropLast(1) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun readingName(r: Ciphers.Reading): String = when (r.cipher) {
    Cipher.CAESAR -> stringResource(R.string.cipher_reading_caesar, r.key)
    Cipher.RAIL_FENCE -> stringResource(R.string.cipher_reading_rails, r.key)
    else -> stringResource(r.cipher.label)
}

@Composable
private fun ResultRow(key: String, value: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val dark = appColors.isDark
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).background(if (on) LookupPalette.tint(dark) else appColors.surface)
            .pressable(role = Role.RadioButton, label = "$key, $value", onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(key, style = AppType.title.copy(fontSize = 15.sp), color = LookupPalette.ink(dark), modifier = Modifier.width(88.dp))
        Column(Modifier.weight(1f)) {
            Text(value, style = AppType.button, color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = AppType.small, color = appColors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}

@Composable
private fun PigpenKey(c: Char, modifier: Modifier, onClick: () -> Unit) {
    val dark = appColors.isDark
    Column(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).pressable(label = c.toString(), onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        PigpenGlyph(c, 26.dp, appColors.text)
        Text(c.toString(), style = AppType.small.copy(fontSize = 11.sp), color = LookupPalette.ink(dark))
    }
}

@Composable
private fun ScriptKey(s: ScriptSign, modifier: Modifier, onClick: () -> Unit) {
    val dark = appColors.isDark
    Column(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).pressable(label = s.label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(s.sign, style = AppType.title.copy(fontSize = 24.sp, lineHeight = 28.sp), color = appColors.text)
        Text(s.label, style = AppType.small.copy(fontSize = 11.sp), color = LookupPalette.ink(dark), maxLines = 1)
    }
}

@Composable
private fun WideKey(label: String, modifier: Modifier, description: String = label, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface2).pressable(onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppType.button, color = appColors.text) }
}

/**
 * A letter in Pigpen: A–I the cells of a noughts-and-crosses grid, J–R the same with a dot, S–V the
 * quarters of a cross, W–Z the same with a dot. Only the cell's own sides are drawn.
 */
@Composable
internal fun PigpenGlyph(c: Char, size: Dp, color: Color) {
    val i = c.uppercaseChar() - 'A'
    if (i !in 0..25) return
    Canvas(Modifier.size(size).semantics { contentDescription = c.uppercase() }) {
        val u = this.size.width / 24f
        val w = 2.2f * u
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w, StrokeCap.Round)
        var dot = false
        var dx = 12f
        var dy = 12f
        if (i < 18) {
            dot = i >= 9
            val j = i % 9
            val r = j / 3
            val k = j % 3
            if (r > 0) line(4f, 4f, 20f, 4f)
            if (r < 2) line(4f, 20f, 20f, 20f)
            if (k > 0) line(4f, 4f, 4f, 20f)
            if (k < 2) line(20f, 4f, 20f, 20f)
        } else {
            val q = (i - 18) % 4
            dot = i >= 22
            when (q) {
                0 -> { line(4f, 4f, 12f, 14f); line(12f, 14f, 20f, 4f); dy = 7f }
                1 -> { line(20f, 4f, 10f, 12f); line(10f, 12f, 20f, 20f); dx = 15f }
                2 -> { line(4f, 4f, 14f, 12f); line(14f, 12f, 4f, 20f); dx = 9f }
                else -> { line(4f, 20f, 12f, 10f); line(12f, 10f, 20f, 20f); dy = 17f }
            }
        }
        if (dot) drawCircle(color, 1.9f * u, Offset(dx * u, dy * u))
    }
}
