package de.akzepabel.armyknife.tools.lookup.school

import android.annotation.SuppressLint
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex as RendererLatex
import com.hrm.latex.renderer.LatexAutoWrap as RendererLatexAutoWrap
import com.hrm.latex.renderer.measure.LatexDimensions
import com.hrm.latex.renderer.measure.rememberLatexMeasurer as rendererMeasurer
import com.hrm.latex.renderer.measure.LatexMeasurerState
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.hrm.latex.renderer.model.LatexFontFamilies
import androidx.compose.ui.platform.LocalContext
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.theme.appColors

/** Renderer fixes and overflow collection stay behind this one wrapper. */
object SchoolMath {
    val overflows = mutableListOf<String>()
    fun record(id: String, where: String, measured: Float, available: Float) {
        if (measured > available) synchronized(overflows) { overflows += "$id\t$where\t$measured\t$available" }
    }
    fun normalize(tex: String): String {
        var s = tex.replace("\\begin{align*}", "\\begin{aligned}").replace("\\end{align*}", "\\end{aligned}")
            .replace("\\begin{align}", "\\begin{aligned}").replace("\\end{align}", "\\end{aligned}")
            .replace("\\textstyle", "")
            .replace(Regex("\\\\color\\{[^}]*\\}"), "")
        val out = StringBuilder()
        // text groups (\text{p-Wert}) keep their hyphens
        val plain = BooleanArray(s.length)
        Regex("\\\\(?:text|mathrm|textrm|mbox|operatorname)\\{[^}]*\\}").findAll(s).forEach { m -> for (k in m.range) plain[k] = true }
        for (i in s.indices) {
            if (!plain[i] && (s[i] == '-' || s[i] == '−') && (i == 0 || s[i-1] != '\\') && !s.substring(0, i).endsWith("\\mathord{") && !s.substring(0, i).endsWith("\\mathbin{")) {
                val before = s.substring(0, i).trimEnd().lastOrNull()
                val unary = before == null || before in "([{=+−*/^_,"
                out.append(if (unary) "\\mathord{−}" else "\\mathbin{−}")
            } else out.append(s[i])
        }
        return out.toString()
    }
}

/** The only entry points to the renderer used by school UI. */
@Composable
fun Latex(tex: String, modifier: Modifier = Modifier, config: LatexConfig = schoolLatexConfig(16.sp)) {
    RendererLatex(SchoolMath.normalize(tex), modifier, config)
}

@Composable
fun LatexAutoWrap(tex: String, modifier: Modifier = Modifier, config: LatexConfig = schoolLatexConfig(16.sp)) {
    RendererLatexAutoWrap(SchoolMath.normalize(tex), modifier, config)
}

class SchoolLatexMeasurer(private val delegate: LatexMeasurerState) {
    fun measure(tex: String, config: LatexConfig, isDark: Boolean): LatexDimensions? =
        delegate.measure(SchoolMath.normalize(tex), config, isDark)
}

@Composable
fun rememberLatexMeasurer(config: LatexConfig): SchoolLatexMeasurer {
    val delegate = rendererMeasurer(config)
    return remember(delegate) { SchoolLatexMeasurer(delegate) }
}

/**
 * KaTeX's text face (\\text{…}) has no ä ö ü. The fonts are the library's own KaTeX files (shipped in the APK's assets by
 * latex-fonts-katex), grouped as its loader groups them, with one change: the main face is res/font/school_math_main.ttf,
 * KaTeX_Main with the umlauts added as composites of its own glyphs (data/fonts/patch_katex_main.py, SIL OFL, renamed).
 */
object SchoolFonts {
    private const val ROOT = "composeResources/com.hrm.latex.fonts.katex.resources/font/"
    @Volatile private var cached: LatexFontFamilies? = null
    fun get(context: android.content.Context): LatexFontFamilies = cached ?: synchronized(this) {
        cached ?: build(context).also { cached = it }
    }
    private fun build(context: android.content.Context): LatexFontFamilies {
        val assets = context.assets
        fun bytes(name: String) = assets.open("$ROOT$name.ttf").use { it.readBytes() }
        fun font(name: String, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal) = Font("$ROOT$name.ttf", assets, weight, style)
        // A res/font TTF is kept as a plain file, which openRawResource reads; lint only knows it takes R.raw ids.
        @SuppressLint("ResourceType")
        val mainBytes = context.resources.openRawResource(R.font.school_math_main).use { it.readBytes() }
        return LatexFontFamilies(
            main = FontFamily(
                Font(R.font.school_math_main, FontWeight.Normal, FontStyle.Normal),
                font("katex_main_bold", FontWeight.Bold),
                font("katex_main_italic", style = FontStyle.Italic),
                font("katex_main_bolditalic", FontWeight.Bold, FontStyle.Italic),
            ),
            math = FontFamily(font("katex_math_italic", style = FontStyle.Italic), font("katex_math_bolditalic", FontWeight.Bold, FontStyle.Italic)),
            ams = FontFamily(font("katex_ams_regular")),
            sansSerif = FontFamily(font("katex_sansserif_regular"), font("katex_sansserif_bold", FontWeight.Bold), font("katex_sansserif_italic", style = FontStyle.Italic)),
            monospace = FontFamily(font("katex_typewriter_regular")),
            caligraphic = FontFamily(font("katex_caligraphic_regular"), font("katex_caligraphic_bold", FontWeight.Bold)),
            fraktur = FontFamily(font("katex_fraktur_regular"), font("katex_fraktur_bold", FontWeight.Bold)),
            script = FontFamily(font("katex_script_regular")),
            size1 = FontFamily(font("katex_size1_regular")),
            size2 = FontFamily(font("katex_size2_regular")),
            size3 = FontFamily(font("katex_size3_regular")),
            size4 = FontFamily(font("katex_size4_regular")),
            mainBytes = mainBytes,
            mathBytes = bytes("katex_math_italic"),
            amsBytes = bytes("katex_ams_regular"),
            size1Bytes = bytes("katex_size1_regular"),
            size2Bytes = bytes("katex_size2_regular"),
            size3Bytes = bytes("katex_size3_regular"),
            size4Bytes = bytes("katex_size4_regular"),
        )
    }
}

@Composable
fun schoolLatexConfig(fontSize: TextUnit): LatexConfig {
    val context = LocalContext.current
    val families = remember { SchoolFonts.get(context) }
    return LatexConfig(fontSize = fontSize, theme = LatexTheme.light(appColors.text, Color.Transparent), fontFamilies = families)
}

/**
 * A display formula. Too wide for the line, it first shrinks (to 75 % at most), then wraps at its operators;
 * environments (aligned, matrices) can't wrap and scroll sideways instead. [stack] puts the formulas of a rule box
 * that the source separates with \\qquad on lines of their own.
 */
@Composable
fun MathDisplay(tex: String, fontSize: TextUnit = 21.sp, modifier: Modifier = Modifier, id: String = "", where: String = "rule", centered: Boolean = true, scrollable: Boolean = true, stack: Boolean = false, split: Boolean = true) {
    val parts = remember(tex, stack) { if (stack) splitTopLevel(tex, "\\qquad").map { it.trim() }.filter { it.isNotEmpty() } else listOf(tex) }
    if (parts.size > 1) {
        Column(modifier.fillMaxWidth(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            parts.forEach { MathDisplay(it, fontSize, Modifier, id, where, centered, scrollable) }
        }
        return
    }
    val normalized = remember(tex) { SchoolMath.normalize(tex) }
    val base = schoolLatexConfig(fontSize)
    val measurer = rememberLatexMeasurer(base)
    val dark = appColors.isDark
    val width = measurer.measure(normalized, base, dark)?.widthPx ?: 0f
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = with(density) { maxWidth.toPx() }
        val shrink = if (width > available && width > 0f) (available / width).coerceAtLeast(.75f) else 1f
        val config = if (shrink < 1f) schoolLatexConfig(fontSize * shrink) else base
        val fits = width * shrink <= available
        val wraps = split && !fits && "\\begin" !in normalized && breakAt(tex) != null
        LaunchedEffect(id, where, width, available) { if (id.isNotEmpty() && !fits && !wraps) SchoolMath.record(id, where, width * shrink, available) }
        val align = if (centered) Alignment.Center else Alignment.CenterStart
        when {
            // the library's own wrapping overlaps lines with fractions: break at the top-level ⇒ (else "=") instead,
            // one step per line, the first as it stands and the rest left-aligned under it
            wraps -> Column(Modifier.fillMaxWidth()) {
                val sep = breakAt(tex)!!
                splitTopLevel(tex, sep).forEachIndexed { i, step ->
                    if (step.isNotBlank()) MathDisplay(if (i == 0) step else "$sep $step", fontSize, Modifier, id, where, centered = false, scrollable = scrollable, split = false)
                }
            }
            fits || !scrollable -> Box(Modifier.fillMaxWidth().wrapContentWidth(if (centered) Alignment.CenterHorizontally else Alignment.Start, unbounded = !scrollable), contentAlignment = align) { RendererLatex(normalized, config = config) }
            else -> Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), contentAlignment = align) { RendererLatex(normalized, config = config) }
        }
    }
}

/** Where a too-wide formula breaks: at its top-level implication arrows if it has any, else at its "=" signs. */
internal fun breakAt(tex: String): String? =
    listOf("\\Rightarrow", "\\Leftrightarrow", "\\iff", "⇒", "\\longrightarrow", "=").firstOrNull { splitTopLevel(tex, it).count { p -> p.isNotBlank() } > 1 }

/** Splits [tex] at [sep] where it stands outside any braces or environment. */
internal fun splitTopLevel(tex: String, sep: String): List<String> {
    val out = mutableListOf<String>()
    var depth = 0; var env = 0; var start = 0; var i = 0
    while (i < tex.length) {
        when {
            tex.startsWith("\\begin", i) -> { env++; i += 6 }
            tex.startsWith("\\end", i) -> { env--; i += 4 }
            // \left( … \right) pairs stay whole (but not \leftarrow, \rightarrow)
            tex.startsWith("\\left", i) && tex.getOrNull(i + 5)?.isLetter() != true -> { env++; i += 5 }
            tex.startsWith("\\right", i) && tex.getOrNull(i + 6)?.isLetter() != true -> { env--; i += 6 }
            tex[i] == '{' -> { depth++; i++ }
            tex[i] == '}' -> { depth--; i++ }
            depth == 0 && env == 0 && tex.startsWith(sep, i) && (i + sep.length >= tex.length || !sep.last().isLetter() || !tex[i + sep.length].isLetter()) -> { out += tex.substring(start, i); i += sep.length; start = i }
            else -> i++
        }
    }
    out += tex.substring(start)
    return out
}

@Composable
fun MathInlineText(runs: List<SchoolRun>, style: TextStyle, modifier: Modifier = Modifier, id: String = "", where: String = "body") {
    val config = schoolLatexConfig(style.fontSize)
    val measurer = rememberLatexMeasurer(config)
    val density = LocalDensity.current
    val dark = appColors.isDark
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = with(density) { maxWidth.toPx() }
        val wide = runs.indexOfFirst { it.kind == "m" && (measurer.measure(SchoolMath.normalize(it.text), config, dark)?.widthPx ?: 0f) > available }
        if (wide >= 0) {
            Column {
                if (wide > 0) MathInlineText(runs.take(wide), style, id = id, where = where)
                MathDisplay(runs[wide].text, style.fontSize, id = id, where = where)
                if (wide < runs.lastIndex) MathInlineText(runs.drop(wide + 1), style, id = id, where = where)
            }
        } else {
            val content = mutableMapOf<String, InlineTextContent>()
            val value = buildAnnotatedString {
                runs.forEachIndexed { i, run ->
                    when (run.kind) {
                        "m" -> {
                            val tex = SchoolMath.normalize(run.text)
                            val dim: LatexDimensions = measurer.measure(tex, config, dark) ?: LatexDimensions(0f, 0f, 0f, 0f, 0f, 0f)
                            if (id.isNotEmpty()) SchoolMath.record(id, where, dim.widthPx, available)
                            val key = "m$i"
                            content[key] = InlineTextContent(Placeholder(with(density) { dim.widthPx.toSp() }, with(density) { dim.heightPx.toSp() }, PlaceholderVerticalAlign.TextCenter)) {
                                Latex(tex, config = config)
                            }
                            appendInlineContent(key, run.text)
                        }
                        "b", "i", "sup", "sub" -> {
                            val span = when (run.kind) {
                                "b" -> SpanStyle(fontWeight = FontWeight.Bold)
                                "i" -> SpanStyle(fontStyle = FontStyle.Italic)
                                "sup" -> SpanStyle(fontSize = style.fontSize * .75f, baselineShift = BaselineShift.Superscript)
                                else -> SpanStyle(fontSize = style.fontSize * .75f, baselineShift = BaselineShift.Subscript)
                            }
                            pushStyle(span); append(run.text); pop()
                        }
                        "br" -> append('\n')
                        else -> append(run.text)
                    }
                }
            }
            // a fixed line height would let tall inline formulas (fractions) overlap the lines around them
            val tall = runs.any { it.kind == "m" && (measurer.measure(SchoolMath.normalize(it.text), config, dark)?.heightPx ?: 0f) > with(density) { (if (style.lineHeight.isSp) style.lineHeight else style.fontSize * 1.4f).toPx() } }
            Text(value, modifier = Modifier.fillMaxWidth(), style = if (tall) style.copy(lineHeight = TextUnit.Unspecified) else style, color = appColors.text, inlineContent = content)
        }
    }
}
