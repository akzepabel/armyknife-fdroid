package de.akzepabel.armyknife.tools.calculator.school

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import androidx.compose.foundation.layout.size
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.tools.calculator.CalculatorStore
import de.akzepabel.armyknife.tools.calculator.CalcKey
import de.akzepabel.armyknife.tools.calculator.CalcKeypad
import de.akzepabel.armyknife.tools.calculator.ExprInput
import de.akzepabel.armyknife.tools.calculator.ModesStore
import de.akzepabel.armyknife.tools.calculator.SchoolKeys
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.math.FormKind
import de.akzepabel.armyknife.tools.calculator.math.MathInput
import de.akzepabel.armyknife.tools.calculator.math.MathKey
import de.akzepabel.armyknife.tools.calculator.math.MathLayout
import de.akzepabel.armyknife.tools.calculator.math.MathNode
import de.akzepabel.armyknife.tools.calculator.math.MathText
import de.akzepabel.armyknife.tools.calculator.mathColors
import de.akzepabel.armyknife.tools.calculator.mathWords
import de.akzepabel.armyknife.tools.calculator.palette
import de.akzepabel.armyknife.tools.calculator.rememberLocalize
import de.akzepabel.armyknife.tools.money.ExprField
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.math.BigInteger

/** The open School mode's pane, in the display's place. */
@Composable
fun ColumnScope.SchoolModePane(mode: SchoolMode, modifier: Modifier) {
    when (mode) {
        SchoolMode.Equations -> EquationsPane(modifier)
        SchoolMode.Statistics -> StatisticsPane(modifier)
        SchoolMode.Binomial -> BinomialPane(modifier)
        SchoolMode.Table -> TablePane(modifier)
        SchoolMode.Primes -> PrimesPane(modifier)
    }
}

/** The keys for the open mode: the everyday keypad with "Next", and the School keys while f(x) is typed. */
@Composable
fun SchoolModeKeys(mode: SchoolMode, keyHeight: Dp?, fnHeight: Dp, modifier: Modifier) {
    when (mode) {
        SchoolMode.Equations -> pad(keyHeight, modifier) { c -> ModesStore.equation.value = ModesStore.equation.value.press(c) }
        SchoolMode.Statistics -> pad(keyHeight, modifier) { c -> ModesStore.stats.value = ModesStore.stats.value.press(c) }
        SchoolMode.Binomial -> pad(keyHeight, modifier) { c -> ModesStore.binomial.value = ModesStore.binomial.value.press(c) }
        SchoolMode.Primes -> pad(keyHeight, modifier) { c -> ModesStore.primes.value = ModesStore.primes.value.press(c) }
        SchoolMode.Table -> {
            val t by ModesStore.table.collectAsStateWithLifecycle()
            if (t.editingFunction) {
                var second by remember { mutableStateOf(false) }
                val type = { k: MathKey -> ModesStore.table.value = t.withFunction(MathInput.press(t.function, k)); second = false }
                SchoolKeys(palette, second, fnHeight, { k ->
                    when (k) {
                        CalcKey.Second -> second = !second
                        is CalcKey.Math -> type(k.key)
                        else -> {}
                    }
                }, x = true)
                // f(x) is a sum like any other: its keypad keeps %, a negative is typed with −
                pad(keyHeight, modifier, plusMinus = false) { c ->
                    when (c) {
                        NEXT_KEY -> ModesStore.table.value = t.next()
                        'C' -> ModesStore.table.value = t.withFunction("")
                        '<' -> type(MathKey.Delete)
                        '.' -> type(MathKey.Dot)
                        '%' -> type(MathKey.Percent)
                        in '0'..'9' -> type(MathKey.Digit(c))
                        else -> type(MathKey.Op(c))
                    }
                }
            } else if (t.keysShown) {
                pad(keyHeight, modifier) { c ->
                    val s = ModesStore.table.value
                    ModesStore.table.value = if (c == NEXT_KEY) s.next() else s.press(c)
                }
            }
        }
    }
}

@Composable
private fun pad(keyHeight: Dp?, modifier: Modifier, plusMinus: Boolean = true, onKey: (Char) -> Unit) =
    CalcKeypad(palette, allClear = false, next = true, keyHeight = keyHeight, onKey = onKey, modifier = modifier, plusMinus = plusMinus)

/** A small number field in a mode: its label and what is typed, ringed while it is the one typed into. */
@Composable
private fun Field(label: String, text: String, active: Boolean, onClick: () -> Unit, modifier: Modifier, sum: String = "", suffix: String = "") =
    ExprField(
        label, text, sum, active, onClick, modifier,
        height = 52.dp, maxSize = 22.sp, minSize = 14.sp, suffix = suffix, small = true, palette = palette,
        inactiveBackground = if (appColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f),
    )

/** A result card: a label, the value as in a school book, and its decimal when that adds anything. */
@Composable
private fun ResultCard(label: String, value: Exact) {
    val localize = rememberLocalize()
    val forms = remember(value) { ExactFormat.forms(value) }
    val words = mathWords()
    val node = remember(forms) { MathLayout.of(forms.first().shown, words, group = true, cursor = false) }
    val decimal = forms.firstOrNull { it.kind == FormKind.Decimal }?.takeIf { forms.size > 1 }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = AppType.title, color = palette.ink(appColors.isDark))
        MathText(node, AppType.numeric, mathColors(), 34.sp, 16.sp, Modifier.weight(1f), localize = localize)
        if (decimal != null) {
            Text(localize(decimal.shown.removePrefix("≈").let { (if (decimal.approx) "≈ " else "= ") + it }), style = AppType.label, color = appColors.muted, maxLines = 1)
        }
    }
}

@Composable
private fun Note(text: String) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = AppType.label, color = appColors.muted) }
}

// --- Equations ---

private val UNKNOWNS = listOf("x", "y", "z")

@Composable
private fun EquationsPane(modifier: Modifier) {
    val s by ModesStore.equation.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Segmented(
            EquationKind.entries, s.kind, { k -> ModesStore.equation.value = s.withKind(k) },
            label = {
                stringResource(
                    when (it) {
                        EquationKind.Quadratic -> R.string.calc_eq_quadratic
                        EquationKind.Linear2 -> R.string.calc_eq_two
                        EquationKind.Linear3 -> R.string.calc_eq_three
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(), height = 40.dp,
        )
        if (s.kind == EquationKind.Quadratic) {
            val line = remember { MathNode.Row(listOf(MathNode.Text("a"), MathNode.Text("x", MathNode.Role.Word), MathNode.Sup(MathNode.Row(listOf(MathNode.Text("2")))), MathNode.Text("+", MathNode.Role.Operator), MathNode.Text("b"), MathNode.Text("x", MathNode.Role.Word), MathNode.Text("+", MathNode.Role.Operator), MathNode.Text("c"), MathNode.Text("=", MathNode.Role.Operator), MathNode.Text("0"))) }
            MathText(line, AppType.numeric, mathColors().let { it.copy(text = it.muted) }, 26.sp, 16.sp, Modifier.fillMaxWidth().padding(vertical = 2.dp), alignEnd = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("a", "b", "c").forEachIndexed { i, l ->
                    Field(l, s.texts[i], s.active == i, { ModesStore.equation.value = s.pick(i) }, Modifier.weight(1f))
                }
            }
        } else {
            val n = s.kind.unknowns
            val names = UNKNOWNS.take(n) + "="
            for (r in 0 until n) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEachIndexed { c, l ->
                        val i = r * (n + 1) + c
                        Field(if (l == "=") "=" else "·$l", s.texts[i], s.active == i, { ModesStore.equation.value = s.pick(i) }, Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        when (val sol = s.solution) {
            is Solution.Values -> sol.values.forEachIndexed { i, v ->
                val label = if (s.kind == EquationKind.Quadratic) (if (sol.values.size == 1) "x" else "x" + "₁₂"[i]) else UNKNOWNS[i]
                ResultCard(label, v)
            }
            Solution.NoReal -> Note(stringResource(R.string.calc_no_real))
            Solution.NoUnique -> Note(stringResource(R.string.calc_no_unique))
            Solution.Waiting -> {}
        }
    }
}

// --- Statistics ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatisticsPane(modifier: Modifier) {
    val s by ModesStore.stats.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    val dark = appColors.isDark
    val chipStyle = AppType.numeric.copy(fontSize = 16.sp, letterSpacing = 0.sp)
    @Composable
    fun Typed(text: String, modifier: Modifier = Modifier) {
        val (value, times) = StatsState.parts(text)
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(localize(ExprInput.pretty(value)), style = chipStyle, color = appColors.text)
            if (times.isNotEmpty()) Text(" " + times, style = chipStyle.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = palette.ink(dark))
        }
    }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            s.values.forEachIndexed { i, v ->
                Typed(v, Modifier.clip(RoundedCornerShape(50)).background(palette.tint(dark)).pressable { ModesStore.stats.value = s.remove(i) }.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Typed(s.input)
            Box(Modifier.width(3.dp).height(22.dp).background(palette.accent))
        }
        val sum = s.summary
        if (sum != null) {
            BoxPlot(s.entries, sum)
            val tiles = listOf(
                Triple("n", sum.n.toString(), false), Triple("x̄", show(sum.mean), true), Triple(stringResource(R.string.calc_median), show(sum.median), false),
                Triple("Q₁", show(sum.q1), false), Triple("Q₃", show(sum.q3), false), Triple("σ", show(sum.sigma), false),
                Triple("s", sum.s?.let(::show) ?: "–", false), Triple(stringResource(R.string.calc_min), show(sum.min), false), Triple(stringResource(R.string.calc_max), show(sum.max), false),
                Triple("Σx", show(sum.sum), false), Triple(stringResource(R.string.calc_range), show(sum.max - sum.min), false), Triple("Q₃ − Q₁", show(sum.q3 - sum.q1), false),
            )
            tiles.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, value, hi) -> StatTile(label, localize(value), hi, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A value for a tile: the exact number when short, else a rounded decimal with "≈". */
private fun show(v: Exact): String {
    val f = ExactFormat.forms(v)
    val r = v.rational
    if (r != null && Exact.parts(r).second == BigInteger.ONE) return f.first().shown
    val d = f.last()
    return if (d.approx) "≈" + ExactFormat.display(v.toBigDecimal(4)) else d.shown
}

@Composable
private fun StatTile(label: String, value: String, highlight: Boolean, modifier: Modifier) {
    val bg = if (highlight) palette.accent else appColors.surface
    val fg = if (highlight) palette.onAccent else appColors.text
    Column(
        modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label $value" },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        FitText(label, style = AppType.small.copy(fontSize = 12.sp), color = if (highlight) fg.copy(alpha = 0.8f) else palette.ink(appColors.isDark))
        Text(value, style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp), color = fg, maxLines = 1, modifier = Modifier.align(Alignment.End))
    }
}

/**
 * A bar per value with its count over it, a box plot under the line (whiskers to min and max, box
 * from Q₁ to Q₃, the median in it), and the mean dashed across both. Many different values
 * become thin bars, and their labels thin out to fit.
 */
@Composable
private fun BoxPlot(entries: List<Pair<Exact, Int>>, sum: StatsState.Summary) {
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val accent = palette.accent
    val text = appColors.text
    val surface = appColors.surface
    val line = ink.copy(alpha = if (dark) 0.18f else 0.12f)
    val measurer = rememberTextMeasurer()
    val localize = rememberLocalize()
    val bars = remember(entries) {
        entries.groupBy { it.first.toDouble() }.map { (v, es) -> Triple(v, es.sumOf { it.second }, show(es.first().first)) }.sortedBy { it.first }
    }
    val countStyle = AppType.small.copy(fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = ink)
    val valueStyle = AppType.numeric.copy(fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = text)
    val description = "n ${sum.n}, " + localize("Median ${show(sum.median)}, Q₁ ${show(sum.q1)}, Q₃ ${show(sum.q3)}, x̄ ${show(sum.mean)}")
    Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = description }) {
        val lo = sum.min.toDouble()
        val hi = sum.max.toDouble()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        // The narrowest gap between two values sets how wide a bar can be.
        val pad = 20.dp.toPx()
        val usable = size.width - 2 * pad
        fun x(v: Double) = if (hi > lo) pad + ((v - lo) / span * usable).toFloat() else size.width / 2
        val minGap = bars.zipWithNext { a, b -> x(b.first) - x(a.first) }.minOrNull() ?: usable
        val barW = (minGap - 4.dp.toPx()).coerceIn(2.dp.toPx(), 30.dp.toPx())
        val base = 52.dp.toPx()
        val tall = 36.dp.toPx()
        val maxCount = bars.maxOf { it.second }.toFloat()
        val wide = barW >= 14.dp.toPx()
        bars.forEach { (v, c, _) ->
            val h = (c / maxCount * tall).coerceAtLeast(2.dp.toPx())
            drawRoundRect(accent.copy(alpha = 0.85f), Offset(x(v) - barW / 2, base - h), androidx.compose.ui.geometry.Size(barW, h), androidx.compose.ui.geometry.CornerRadius(minOf(4.dp.toPx(), barW / 2)))
            if (wide) {
                val t = measurer.measure(c.toString(), countStyle)
                drawText(t, topLeft = Offset(x(v) - t.size.width / 2f, base - h - t.size.height - 1.dp.toPx()))
            }
        }
        drawLine(line, Offset(pad - 8.dp.toPx(), base), Offset(size.width - pad + 8.dp.toPx(), base), 2.dp.toPx())
        val by = base + 14.dp.toPx()
        val bh = 16.dp.toPx()
        val stroke = 2.dp.toPx()
        val q1 = x(sum.q1.toDouble())
        val q3 = x(sum.q3.toDouble())
        drawLine(ink, Offset(x(lo), by + bh / 2), Offset(q1, by + bh / 2), stroke)
        drawLine(ink, Offset(q3, by + bh / 2), Offset(x(hi), by + bh / 2), stroke)
        drawLine(ink, Offset(x(lo), by + 2.dp.toPx()), Offset(x(lo), by + bh - 2.dp.toPx()), stroke)
        drawLine(ink, Offset(x(hi), by + 2.dp.toPx()), Offset(x(hi), by + bh - 2.dp.toPx()), stroke)
        val cr = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
        drawRoundRect(surface, Offset(q1, by), androidx.compose.ui.geometry.Size((q3 - q1).coerceAtLeast(1f), bh), cr)
        drawRoundRect(ink, Offset(q1, by), androidx.compose.ui.geometry.Size((q3 - q1).coerceAtLeast(1f), bh), cr, style = Stroke(stroke))
        val med = x(sum.median.toDouble())
        drawLine(ink, Offset(med, by), Offset(med, by + bh), 3.dp.toPx())
        val mean = x(sum.mean.toDouble())
        drawLine(text, Offset(mean, base - tall), Offset(mean, by + bh + 4.dp.toPx()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        // Value labels under everything, left to right, skipping one that would touch the last.
        var right = Float.NEGATIVE_INFINITY
        val labels = if (wide || bars.size <= 2) bars else listOf(bars.first(), bars.last())
        labels.forEach { (v, _, shown) ->
            val t = measurer.measure(localize(shown.removePrefix("≈")), valueStyle)
            val left = (x(v) - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
            if (left > right + 4.dp.toPx()) {
                drawText(t, topLeft = Offset(left, size.height - t.size.height))
                right = left + t.size.width
            }
        }
    }
}

// --- Binomial ---

@Composable
private fun BinomialPane(modifier: Modifier) {
    val s by ModesStore.binomial.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    val dark = appColors.isDark
    val tagMeasurer = rememberTextMeasurer()
    val tagStyle = AppType.numeric.copy(fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = palette.onAccent)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.shown.forEach { i ->
                Field("npkab"[i].toString(), s.texts[i], s.active == i, { ModesStore.binomial.value = s.pick(i) }, Modifier.weight(1f))
            }
        }
        Segmented(
            BinomialKind.entries, s.kind, { k -> ModesStore.binomial.value = s.withKind(k) },
            label = { when (it) { BinomialKind.Exactly -> "X = k"; BinomialKind.AtMost -> "X ≤ k"; BinomialKind.AtLeast -> "X ≥ k"; BinomialKind.Between -> "a ≤ X ≤ b" } },
            modifier = Modifier.fillMaxWidth(), height = 40.dp, byLabel = true,
        )
        val p = s.probability
        val dist = s.distribution
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.what ?: "", style = AppType.numeric.copy(fontSize = 18.sp, letterSpacing = 0.sp), color = palette.ink(dark), maxLines = 1)
            if (p != null) {
                Text(localize("≈ " + ExactFormat.display(p.toBigDecimal(16).movePointRight(2).round(java.math.MathContext(3))) + " %"), style = AppType.label, color = appColors.muted, maxLines = 1, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                val d = ExactFormat.forms(p).last()
                BasicText(
                    localize(if (d.approx) ExactFormat.display(p.toBigDecimal(10)) else d.shown), maxLines = 1,
                    style = AppType.numeric.copy(color = appColors.text),
                    autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 34.sp),
                )
            } else {
                Spacer(Modifier.weight(1f))
                Text("–", style = AppType.numeric.copy(fontSize = 34.sp), color = appColors.muted)
            }
        }
        if (dist != null) {
            val values = remember(dist) { dist.map { it.toDouble() } }
            val max = values.max().takeIf { it > 0 } ?: 1.0
            val accent = palette.accent
            val rest = if (dark) Color(0x47B4C1D6) else Color(0x292B3648)
            val n = values.size
            Canvas(
                Modifier.fillMaxWidth().weight(1f).heightIn(min = 60.dp)
                    .semantics { contentDescription = "B(${s.texts[0]}, ${s.texts[1]})" }
                    .pointerInput(n) {
                        detectTapGestures { o -> ModesStore.binomial.value = ModesStore.binomial.value.tapBar((o.x / size.width * n).toInt().coerceIn(0, n - 1)) }
                    },
            ) {
                val gap = if (n > 40) 1.dp.toPx() else 3.dp.toPx()
                val w = (size.width - gap * (n - 1)) / n
                values.forEachIndexed { i, v ->
                    val h = (v / max * size.height * 0.95).toFloat().coerceAtLeast(1.5f)
                    drawRoundRect(
                        if (s.counts(i)) accent else rest,
                        Offset(i * (w + gap), size.height - h),
                        androidx.compose.ui.geometry.Size(w, h),
                        androidx.compose.ui.geometry.CornerRadius(minOf(4.dp.toPx(), w / 2)),
                    )
                }
            }
            if (n <= 21) {
                Row(Modifier.fillMaxWidth()) {
                    values.indices.forEach { i ->
                        val tagged = s.tag(i) != null
                        Text(i.toString(), style = AppType.small.copy(fontSize = 10.sp, fontWeight = if (tagged) androidx.compose.ui.text.font.FontWeight.ExtraBold else null), color = if (tagged) appColors.text else appColors.muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            // k (or a and b) marked under its bar.
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                val gap = if (n > 40) 1.dp.toPx() else 3.dp.toPx()
                val w = (size.width - gap * (n - 1)) / n
                values.indices.forEach { i ->
                    val tag = s.tag(i) ?: return@forEach
                    val cx = i * (w + gap) + w / 2
                    val pw = maxOf(w, 20.dp.toPx())
                    val left = (cx - pw / 2).coerceIn(0f, size.width - pw)
                    drawRoundRect(accent, Offset(left, 0f), androidx.compose.ui.geometry.Size(pw, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                    val t = tagMeasurer.measure(tag, tagStyle)
                    drawText(t, topLeft = Offset(left + (pw - t.size.width) / 2, (size.height - t.size.height) / 2))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(localize("μ = " + show(s.mean!!)), style = AppType.label, color = palette.ink(dark))
                Text(localize("σ " + show(s.sigma!!).let { if (it.startsWith('≈')) "≈ " + it.drop(1) else "= $it" }), style = AppType.label, color = palette.ink(dark))
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

// --- Value table ---

@Composable
private fun TablePane(modifier: Modifier) {
    val s by ModesStore.table.collectAsStateWithLifecycle()
    val calc by CalculatorStore.state.collectAsStateWithLifecycle()
    val degrees = calc.degrees
    val localize = rememberLocalize()
    val words = mathWords()
    val dark = appColors.isDark
    val gCol = gColor()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FunctionRow("f(x) =", s.f, s.editingF, palette.accent, { ModesStore.table.value = ModesStore.table.value.copy(active = TableState.EDIT_F) })
        s.g?.let { g ->
            FunctionRow("g(x) =", g, s.editingG, gCol, { ModesStore.table.value = ModesStore.table.value.copy(active = TableState.EDIT_G) }) {
                val label = stringResource(R.string.calc_remove_g)
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).pressable(label = label) { ModesStore.table.value = ModesStore.table.value.removeG() }, contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(AppIcons.Close, label, tint = appColors.muted, modifier = Modifier.size(18.dp))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Segmented(
                TableView.entries, s.view, { v -> ModesStore.table.value = ModesStore.table.value.copy(view = v, active = if (v == TableView.Graph) 0 else ModesStore.table.value.active) },
                label = { stringResource(if (it == TableView.Table) R.string.calc_view_table else R.string.calc_view_graph) },
                modifier = Modifier.weight(1f), height = 40.dp,
            )
            if (s.g == null) {
                Box(
                    Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(appColors.surface2).pressable { ModesStore.table.value = ModesStore.table.value.addG() }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("+ g(x)", style = AppType.button, color = palette.ink(dark), maxLines = 1) }
            }
        }
        if (s.view == TableView.Graph) {
            val start = FieldInput.value(s.texts[0])?.toDouble() ?: -5.0
            val end = FieldInput.value(s.texts[1])?.toDouble()?.takeIf { it > start } ?: (start + 10)
            FunctionGraph(s.f, s.g, degrees, start, end, Modifier.fillMaxWidth().weight(1f), facts = !s.editingFunction)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.calc_start, R.string.calc_end, R.string.calc_step).forEachIndexed { i, l ->
                Field(stringResource(l), s.texts[i], s.active == i, { ModesStore.table.value = s.pick(i) }, Modifier.weight(1f))
            }
        }
        val rows = remember(s.f, s.g, s.texts, degrees) { s.rows(degrees) }
        if (rows.isEmpty()) {
            Note(stringResource(R.string.calc_table_none))
            Spacer(Modifier.weight(1f))
            return@Column
        }
        // While a function is typed the School keys take the room; the graph shows the curve.
        if (s.editingFunction) {
            Spacer(Modifier.weight(1f))
            return@Column
        }
        val list = rememberLazyListState()
        LaunchedEffect(s.selected) { if (s.selected in rows.indices) list.animateScrollToItem(maxOf(0, s.selected - 1)) }
        val cell = AppType.numeric.copy(fontSize = 16.sp, letterSpacing = 0.sp)
        @Composable
        fun Value(y: Exact?, color: Color, modifier: Modifier) {
            if (y == null) Text("–", style = cell, color = appColors.muted, modifier = modifier, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            else MathText(remember(y) { MathLayout.of(ExactFormat.forms(y).let { f -> if (f.first().kind == FormKind.Exact && f.first().shown.length <= 12) f.first().shown else f.last().shown }, words, group = true, cursor = false) }, AppType.numeric, mathColors().copy(text = color), 17.sp, 12.sp, modifier, localize = localize)
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(4.dp), state = list) {
            itemsIndexed(rows) { i, r ->
                val on = i == s.selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 32.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) palette.tint(dark) else Color.Transparent)
                        .pressable { ModesStore.table.value = ModesStore.table.value.copy(selected = i) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(localize(ExactFormat.display(r.x.toBigDecimal(12))), style = cell, color = palette.ink(dark), modifier = Modifier.weight(1f))
                    Value(r.y, appColors.text, Modifier.weight(1.4f))
                    if (s.g != null) Value(r.gy, gCol, Modifier.weight(1.4f))
                }
            }
        }
    }
}

/** f(x) = … or g(x) = …: tap to type it, ringed while typed; a dot in the curve's colour. */
@Composable
private fun FunctionRow(label: String, text: String, editing: Boolean, dot: Color, onClick: () -> Unit, end: @Composable () -> Unit = {}) {
    val dark = appColors.isDark
    val localize = rememberLocalize()
    val words = mathWords()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface)
            .then(if (editing) Modifier.background(palette.tint(dark)) else Modifier)
            .pressable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(dot))
        Text(label, style = AppType.title.copy(fontSize = 18.sp), color = palette.ink(dark))
        val node = remember(text, editing, words) { if (text.isEmpty()) MathNode.Row(listOf(MathNode.Slot)) else MathLayout.of(text, words, cursor = editing) }
        MathText(node, AppType.numeric, mathColors(), 26.sp, 14.sp, Modifier.weight(1f).padding(end = 10.dp), alignEnd = false, localize = localize)
        end()
    }
}

// --- Primes ---

@Composable
private fun PrimesPane(modifier: Modifier) {
    val s by ModesStore.primes.collectAsStateWithLifecycle()
    val localize = rememberLocalize()
    val words = mathWords()
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(stringResource(R.string.calc_number), s.texts[0], s.active == 0, { ModesStore.primes.value = s.pick(0) }, Modifier.fillMaxWidth())
        val f = s.factors
        if (f != null) {
            val node = remember(f, words) { factorNode(f) }
            MathText(node, AppType.numeric, mathColors(), 40.sp, 18.sp, Modifier.fillMaxWidth().padding(top = 8.dp), localize = localize)
            Text(
                if (f.size == 1 && f[0].second == 1) stringResource(R.string.calc_prime) else pluralStringResource(R.plurals.calc_divisors, s.divisors!!.toInt(), s.divisors!!.toInt()),
                style = AppType.label, color = palette.ink(appColors.isDark), modifier = Modifier.align(Alignment.End),
            )
        } else if (s.texts[0].isNotEmpty() && FieldInput.value(s.texts[0]) != null) {
            Text(stringResource(R.string.calc_too_big), style = AppType.label, color = appColors.muted, modifier = Modifier.align(Alignment.End))
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2).forEach { i -> Field("", s.texts[i], s.active == i, { ModesStore.primes.value = s.pick(i) }, Modifier.weight(1f)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.calc_gcd to s.gcd, R.string.calc_lcm to s.lcm).forEach { (l, v) ->
                    Row(Modifier.weight(1f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(l), style = AppType.label, color = palette.ink(appColors.isDark), modifier = Modifier.weight(1f))
                        Text(v?.let { localize(ExactFormat.display(java.math.BigDecimal(it))) } ?: "–", style = AppType.numeric.copy(fontSize = 24.sp), color = appColors.text, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** 2³ · 3² · 5 */
private fun factorNode(f: List<Pair<BigInteger, Int>>): MathNode.Row {
    val items = ArrayList<MathNode>()
    f.forEachIndexed { i, (p, e) ->
        if (i > 0) items += MathNode.Text("·", MathNode.Role.Operator)
        items += MathNode.Text(p.toString())
        if (e > 1) items += MathNode.Sup(MathNode.Row(listOf(MathNode.Text(e.toString()))))
    }
    return MathNode.Row(items)
}
