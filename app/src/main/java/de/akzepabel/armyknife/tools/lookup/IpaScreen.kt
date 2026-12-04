package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** The app's fonts lack most IPA letters: these are drawn in the phone's own font, which has them all. */
private val IpaGlyph = TextStyle(fontFamily = FontFamily.Default, fontSize = 21.sp, lineHeight = 26.sp)

private enum class IpaTab { KEYBOARD, CHART }

/**
 * The IPA: type a transcription on a keyboard (the chart's letters on long-press of the Latin key
 * they're nearest, a layer of marks) or by tapping the chart, at the cursor; the last symbol typed
 * is named.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IpaScreen(onBack: () -> Unit, initial: String) {
    val context = LocalContext.current
    val prefs = remember { lookupPrefs(context) }
    val german = LocalConfiguration.current.locales[0].language == "de"
    var tab by rememberSaveable { mutableStateOf(runCatching { IpaTab.valueOf(prefs.getString("ipa_tab", "")!!) }.getOrDefault(IpaTab.KEYBOARD)) }
    val field = rememberTextFieldState(initial, TextRange(initial.length))
    val text = field.text.toString()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // the symbol named in the row under the transcription: the last typed, or the one under the finger in a popup
    var named by rememberSaveable { mutableStateOf(Ipa.sign(initial.trim())?.symbol ?: "") }
    var preview by remember { mutableStateOf<String?>(null) }
    val sound = remember { IpaSound(context) }
    DisposableEffect(sound) { onDispose { sound.stop() } }
    fun type(s: String) {
        Ipa.type(field, s)
        if (Ipa.sign(s) != null) named = s
    }
    fun listen(s: String) {
        named = s
        Vibration.tick()
        sound.play(s)
    }
    val dark = appColors.isDark
    val title = stringResource(R.string.lookup_ipa)
    val transcription = stringResource(R.string.ipa_transcription)

    ToolScaffold(title, onBack, header = {
        Segmented(
            IpaTab.entries,
            tab,
            { tab = it; prefs.edit { putString("ipa_tab", it.name) } },
            label = { stringResource(if (it == IpaTab.KEYBOARD) R.string.ipa_keyboard else R.string.ipa_chart) },
            modifier = Modifier.weight(1f),
            height = 48.dp,
        )
    }) {
        // the transcription: the keys type at its cursor, the glyph shares, holding the card around it copies it all
        Box(
            Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 92.dp).clip(RoundedCornerShape(28.dp)).background(LookupPalette.tint(dark))
                .holdToCopy(onClick = { focus.requestFocus() }) { text.takeIf { it.isNotBlank() } },
        ) {
            Column(Modifier.padding(start = 16.dp, end = 48.dp, top = 12.dp, bottom = 12.dp)) {
                Overline(transcription, Modifier.padding(start = 0.dp))
                // this screen's keys are the only ones: the phone's stay down. Long ones scroll inside, the cursor in view
                InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
                    BasicTextField(
                        field,
                        textStyle = IpaGlyph.copy(fontSize = 30.sp, lineHeight = 40.sp, color = appColors.text),
                        cursorBrush = SolidColor(LookupPalette.accent),
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                            .semantics { contentDescription = transcription },
                        decorator = TextFieldDecorator { inner ->
                            if (text.isEmpty()) Text("…", style = IpaGlyph.copy(fontSize = 30.sp, lineHeight = 40.sp), color = appColors.muted)
                            inner()
                        },
                    )
                }
            }
            ShareGlyph(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp), enabled = text.isNotBlank(), tint = LookupPalette.ink(dark)) { text }
        }
        SymbolRow(Ipa.sign(preview ?: named), german, sound::play, Modifier.padding(top = 12.dp))
        when (tab) {
            IpaTab.KEYBOARD -> {
                Spacer(Modifier.weight(1f))
                IpaKeyboard(
                    german,
                    onType = ::type,
                    onDelete = { Ipa.delete(field) },
                    onPreview = { preview = it },
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            IpaTab.CHART -> IpaChart(german, named, ::type, ::listen, Modifier.weight(1f))
        }
    }
}

/** The symbol named: its glyph, its name, its code, its sound if it has one; before any, how to get one. */
@Composable
private fun SymbolRow(sign: Ipa.Sign?, german: Boolean, onListen: (String) -> Unit, modifier: Modifier) {
    val dark = appColors.isDark
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (sign == null) {
            Text(stringResource(R.string.ipa_pick), style = AppType.label, color = appColors.muted, modifier = Modifier.padding(start = 8.dp))
            return@Row
        }
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(LookupPalette.tint(dark)), contentAlignment = Alignment.Center) {
            Text(sign.shown, style = IpaGlyph.copy(fontSize = 28.sp, lineHeight = 34.sp), color = appColors.text)
        }
        Column(Modifier.weight(1f)) {
            // the longest German vowel names take two lines
            Text(sign.name(german), style = AppType.button.copy(lineHeight = 18.sp), color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sign.code, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted, maxLines = 1)
        }
        if (sign.symbol in Ipa.sounded) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(LookupPalette.tint(dark))
                    .pressable(role = Role.Button, label = stringResource(R.string.ipa_listen)) { onListen(sign.symbol) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Play, null, Modifier.size(20.dp), tint = LookupPalette.ink(dark))
            }
        }
    }
}

/** A key's popup: the variants over [anchor] (the key, in the keyboard's coordinates), [index] the one under the finger. */
private class Popup(val options: List<String>, val anchor: Rect, val index: Int)

/**
 * The keyboard: QWERTZ or QWERTY with schwa under p, the chart's letters on long-press (slide to one,
 * let go to type it), stress and length beside the space bar; a second layer holds the marks.
 */
@Composable
private fun IpaKeyboard(german: Boolean, onType: (String) -> Unit, onDelete: () -> Unit, onPreview: (String?) -> Unit, modifier: Modifier) {
    var marks by rememberSaveable { mutableStateOf(false) }
    var popup by remember { mutableStateOf<Popup?>(null) }
    var popupKey by remember { mutableStateOf<String?>(null) }
    var board by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val density = LocalDensity.current
    val cellW = with(density) { 40.dp.toPx() }
    val pad = with(density) { 4.dp.toPx() }
    fun popLeft(p: Popup, width: Float): Float {
        val w = p.options.size * cellW + 2 * pad
        return (p.anchor.center.x - w / 2).coerceIn(0f, (width - w).coerceAtLeast(0f))
    }
    val rows = if (marks) Ipa.markRows else Ipa.letterRows(german)

    @Composable
    fun key(s: String, mod: Modifier) {
        val variants = if (marks) emptyList() else Ipa.variants[s].orEmpty()
        IpaKey(
            s, variants, german, mod, open = popupKey == s,
            onTap = { onType(s) },
            onVariant = onType,
            onOpen = { coords ->
                val b = board ?: return@IpaKey
                val r = b.localBoundingBoxOf(coords, clipBounds = false)
                popupKey = s
                popup = Popup(variants, r, 0)
                onPreview(variants.first())
                Vibration.tick()
            },
            onSlide = { key, finger ->
                val p = popup ?: return@IpaKey
                val b = board ?: return@IpaKey
                val x = b.localPositionOf(key, finger).x
                val width = b.size.width.toFloat()
                val i = ((x - popLeft(p, width) - pad) / cellW).toInt().coerceIn(0, p.options.lastIndex)
                if (i != p.index) { popup = Popup(p.options, p.anchor, i); onPreview(p.options[i]); Vibration.tick() }
            },
            onRelease = {
                popup?.let { onType(it.options[it.index]) }
                popup = null
                popupKey = null
                onPreview(null)
            },
        )
    }

    Box(modifier.fillMaxWidth().onGloballyPositioned { board = it }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { rows[0].forEach { key(it, Modifier.weight(1f)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { rows[1].forEach { key(it, Modifier.weight(1f)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                WideKey(if (marks) "abc" else "◌̃ˈ", stringResource(if (marks) R.string.ipa_letters else R.string.ipa_marks), Modifier.width(50.dp)) { marks = !marks }
                rows[2].forEach { key(it, Modifier.weight(1f)) }
                WideKey("⌫", stringResource(R.string.key_delete), Modifier.width(50.dp), onClick = onDelete)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (marks) Ipa.markRows[3].forEach { key(it, Modifier.weight(1f)) }
                else {
                    // the same key width as the rows above
                    val (left, right) = Ipa.letterBottom
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val keyW = (maxWidth - 4.dp * 9) / 10
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            left.forEach { key(it, Modifier.width(keyW)) }
                            WideKey(stringResource(R.string.ipa_space), stringResource(R.string.ipa_space), Modifier.weight(1f), muted = true) { onType(" ") }
                            right.forEach { key(it, Modifier.width(keyW)) }
                        }
                    }
                }
            }
        }
        popup?.let { p ->
            val width = board?.size?.width?.toFloat() ?: 0f
            val h = with(density) { 56.dp.toPx() }
            Row(
                Modifier
                    .zIndex(1f)
                    .offset { IntOffset(popLeft(p, width).roundToInt(), (p.anchor.top - h - pad).roundToInt()) }
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(appColors.surface)
                    .padding(4.dp),
            ) {
                p.options.forEachIndexed { i, o ->
                    val on = i == p.index
                    Box(
                        Modifier.size(40.dp, 48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) LookupPalette.accent else appColors.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(o, style = IpaGlyph.copy(fontSize = 24.sp, lineHeight = 30.sp), color = if (on) LookupPalette.onAccent else appColors.text)
                    }
                }
            }
        }
    }
}

/**
 * One key: a tap types it; held, a key with [variants] opens its popup ([onOpen] with the key's
 * place), the finger slides along it ([onSlide] with the key and the finger in it) and letting go
 * types the one under it ([onRelease]). A key without variants types itself when let go.
 */
@Composable
private fun IpaKey(
    symbol: String,
    variants: List<String>,
    german: Boolean,
    modifier: Modifier,
    open: Boolean,
    onTap: () -> Unit,
    onVariant: (String) -> Unit,
    onOpen: (LayoutCoordinates) -> Unit,
    onSlide: (LayoutCoordinates, Offset) -> Unit,
    onRelease: () -> Unit,
) {
    val dark = appColors.isDark
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val shown = Ipa.sign(symbol)?.shown ?: symbol
    Box(
        modifier
            .height(48.dp)
            .onGloballyPositioned { coords = it }
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed || open) LookupPalette.tint(dark) else appColors.surface)
            .semantics {
                role = Role.Button
                contentDescription = Ipa.sign(symbol)?.let { "$shown, " + it.name(german) } ?: shown
                onClick { onTap(); true }
                // TalkBack can't slide along a popup: each variant is an action of its own
                if (variants.isNotEmpty()) customActions = variants.map { v ->
                    CustomAccessibilityAction(Ipa.sign(v)?.let { "$v, " + it.name(german) } ?: v) { onVariant(v); true }
                }
            }
            .pointerInput(symbol, variants) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    // let go before the long-press time: a tap; null: still held
                    val tapped = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (awaitPointerEvent().changes.first().pressed) Unit
                        true
                    }
                    if (tapped == null && variants.isNotEmpty()) {
                        coords?.let(onOpen)
                        do {
                            val change = awaitPointerEvent().changes.first()
                            change.consume()
                            coords?.let { onSlide(it, change.position) }
                        } while (change.pressed)
                        pressed = false
                        onRelease()
                    } else {
                        // held without variants: it types when let go
                        if (tapped == null) while (awaitPointerEvent().changes.first().pressed) Unit
                        pressed = false
                        onTap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(shown, style = IpaGlyph, color = appColors.text, maxLines = 1)
        // a dot: more under this key
        if (variants.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(4.dp).clip(RoundedCornerShape(50)).background(LookupPalette.ink(dark)))
    }
}

/** A key of its own kind: layer switch, delete, space. */
@Composable
private fun WideKey(label: String, description: String, modifier: Modifier, muted: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (muted) appColors.surface else appColors.surface2)
            .pressable(label = description, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (muted) AppType.small.copy(fontSize = 13.sp) else IpaGlyph.copy(fontSize = 17.sp), color = if (muted) appColors.muted else appColors.text, maxLines = 1)
    }
}

/** The chart: the vowel trapezoid, then the consonants row by row with each one's place, then the other symbols. Tap to type one, hold to hear it. */
@Composable
private fun IpaChart(german: Boolean, named: String, onType: (String) -> Unit, onListen: (String) -> Unit, modifier: Modifier) {
    // the gap under the symbol row stays when scrolling: the cells are as white as the row and would run into it
    LazyColumn(modifier.padding(top = 12.dp), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Overline(stringResource(R.string.ipa_vowels)) }
        item { VowelChart(named, onType, onListen) }
        Ipa.consonants.forEach { (group, signs) ->
            item(key = group.name) { Overline(stringResource(group.title), Modifier.padding(top = 8.dp)) }
            signs.chunked(5).forEachIndexed { i, row ->
                item(key = group.name + i) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { s -> ChartCell(s, german, s.symbol == named, Modifier.weight(1f), { onListen(s.symbol) }) { onType(s.symbol) } }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.ipa_source),
                style = AppType.small,
                color = appColors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ChartCell(sign: Ipa.Sign, german: Boolean, picked: Boolean, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val dark = appColors.isDark
    Column(
        modifier.height(64.dp).clip(RoundedCornerShape(16.dp)).background(if (picked) LookupPalette.tint(dark) else appColors.surface)
            .pressable(label = sign.symbol + ", " + sign.name(german), onLongClick = onLongClick, longClickLabel = stringResource(R.string.ipa_listen), onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(sign.symbol, style = IpaGlyph.copy(fontSize = 22.sp, lineHeight = 28.sp), color = appColors.text)
        Text(sign.tag(german), style = AppType.small.copy(fontSize = 10.sp), color = LookupPalette.ink(dark), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The vowel trapezoid as the chart draws it: front to back across, close to open down; where vowels pair, the rounded one on the right. */
@Composable
private fun VowelChart(named: String, onType: (String) -> Unit, onListen: (String) -> Unit) {
    val dark = appColors.isDark
    val line = appColors.muted.copy(alpha = 0.35f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)) {
        val w = maxWidth
        // the column labels on top, the close vowels below them
        fun y(h: Int) = (48 + h * 30).dp
        Canvas(Modifier.matchParentSize()) {
            val px = size.width
            fun pt(xf: Float, h: Int) = Offset(xf * px, y(h).toPx())
            val stroke = Stroke(1.5.dp.toPx())
            drawPath(Path().apply { listOf(pt(0.13f, 0), pt(0.87f, 0), pt(0.87f, 6), pt(0.46f, 6)).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }, line, style = stroke)
            drawLine(line, pt(0.18f, 2), pt(0.87f, 2), stroke.width)
            drawLine(line, pt(0.30f, 4), pt(0.87f, 4), stroke.width)
            drawLine(line, pt(0.52f, 0), pt(0.69f, 6), stroke.width)
        }
        Text(stringResource(R.string.ipa_front), style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.offset(x = w * 0.13f - 14.dp, y = 6.dp))
        Text(stringResource(R.string.ipa_central), style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.offset(x = w * 0.52f - 14.dp, y = 6.dp))
        Text(stringResource(R.string.ipa_back), style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.offset(x = w * 0.87f - 14.dp, y = 6.dp))
        Ipa.vowels.forEach { v ->
            val dx = when (v.rounded) { false -> (-15).dp; true -> 15.dp; null -> 0.dp }
            Box(
                Modifier.offset(x = w * v.x + dx - 15.dp, y = y(v.height) - 16.dp).size(30.dp, 32.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (v.sign.symbol == named) LookupPalette.tint(dark) else appColors.surface)
                    .pressable(label = v.sign.symbol, onLongClick = { onListen(v.sign.symbol) }, longClickLabel = stringResource(R.string.ipa_listen)) { onType(v.sign.symbol) },
                contentAlignment = Alignment.Center,
            ) {
                Text(v.sign.symbol, style = IpaGlyph.copy(fontSize = 20.sp, lineHeight = 24.sp), color = appColors.text)
            }
        }
    }
}
