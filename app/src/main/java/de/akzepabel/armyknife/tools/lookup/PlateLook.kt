package de.akzepabel.armyknife.tools.lookup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.theme.Manrope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Close to the DIN-style lettering most European plates use (SIL Open Font License). */
private val PlateFont = FontFamily(Font(R.font.barlow_semi_condensed, FontWeight.SemiBold))

private val EuBlue = Color(0xFF1F3FA0)
private val Ink = Color(0xFF17181A)

enum class PlateBand { EU, NATIONAL, NONE }

enum class PlateEmblem { SEALS, SHIELD, SHIELD_CROSS }

/** What sits above the code in the right-hand band: France's regional logo, Italy's yellow circle. */
enum class BandTop { NONE, LOGO, YEAR }

/**
 * How a country's plates look, stylized after the current designs. [layout] is the sample with
 * `{c}` where the regional code goes and `|` where the emblem sits; [rightBand] puts the code in a
 * blue band on the right (France, Italy); [topLine] adds the county name above (Ireland).
 */
data class PlateStyle(
    val band: PlateBand,
    val layout: String,
    val sample: String,
    val background: Brush = Brush.verticalGradient(listOf(Color.White, Color.White)),
    val ink: Color = Ink,
    val frame: Color = Ink,
    val emblem: PlateEmblem? = null,
    val emblemColors: Pair<Color, Color> = Color.Black to Color.White,
    val rightBand: Boolean = false,
    val topLine: Boolean = false,
    /** The short form for lists: just enough to show where the code sits. */
    val compact: String = "{c}",
    val bandTop: BandTop = BandTop.NONE,
    /** Most plates have a dark rim; French and Italian ones are plain white to the edge. */
    val frameWidth: Float = 3f,
)

private fun solid(c: Long) = Brush.verticalGradient(listOf(Color(c), Color(c)))
private val NoRim = Color(0xFFC9CBCF)

private fun shield(a: Long, b: Long) = Color(a) to Color(b)

val PlateStyles: Map<String, PlateStyle> = mapOf(
    "D" to PlateStyle(PlateBand.EU, "{c}|AB 123", "HSK", emblem = PlateEmblem.SEALS),
    "A" to PlateStyle(
        PlateBand.EU, "{c}|123 AB", "VB",
        background = Brush.verticalGradient(0f to Color(0xFFC8102E), 0.11f to Color(0xFFC8102E), 0.11f to Color.White, 0.89f to Color.White, 0.89f to Color(0xFFC8102E), 1f to Color(0xFFC8102E)),
        emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFFC8102E, 0xFFFFFFFF),
    ),
    "CH" to PlateStyle(PlateBand.NONE, "{c} 123 456|", "ZH", emblem = PlateEmblem.SHIELD_CROSS, emblemColors = shield(0xFFD52B1E, 0xFFFFFFFF)),
    "BG" to PlateStyle(PlateBand.EU, "{c} 1234 AB", "CA"),
    "F" to PlateStyle(PlateBand.EU, "AB-123-CD", "75", frame = NoRim, rightBand = true, compact = "AB-123", bandTop = BandTop.LOGO, frameWidth = 1.2f),
    "GR" to PlateStyle(PlateBand.EU, "{c}A-1234", "YA", compact = "{c}A"),
    "HR" to PlateStyle(PlateBand.EU, "{c}|123-AB", "ZG", emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFFD52B1E, 0xFFFFFFFF)),
    "I" to PlateStyle(PlateBand.EU, "AB 123 CD", "MI", frame = NoRim, rightBand = true, compact = "AB 123", bandTop = BandTop.YEAR, frameWidth = 1.2f),
    "IRL" to PlateStyle(PlateBand.EU, "241-{c}-1234", "D", topLine = true, compact = "241-{c}"),
    "MNE" to PlateStyle(PlateBand.NATIONAL, "{c}|AB 123", "PG", emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFFC40308, 0xFFD4AF37)),
    "NMK" to PlateStyle(PlateBand.NATIONAL, "{c} 1234 AB", "SK"),
    "PL" to PlateStyle(PlateBand.EU, "{c} 12345", "WA"),
    "RKS" to PlateStyle(PlateBand.NATIONAL, "{c} 123 AB", "01"),
    "RO" to PlateStyle(PlateBand.EU, "{c} 12 ABC", "CJ"),
    "SK" to PlateStyle(PlateBand.EU, "{c}|123AB", "BA", emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFFEE1C25, 0xFF0B4EA2)),
    "SLO" to PlateStyle(PlateBand.EU, "{c}|12-ABC", "LJ", frame = Color(0xFF2E8540), emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFF005DA4, 0xFFFFFFFF)),
    "SRB" to PlateStyle(PlateBand.NATIONAL, "{c}|123-AB", "BG", emblem = PlateEmblem.SHIELD, emblemColors = shield(0xFFC6363C, 0xFFFFFFFF)),
    "CZ" to PlateStyle(PlateBand.EU, "1{c}2 3456", "A", compact = "1{c}2"),
    "TR" to PlateStyle(PlateBand.NATIONAL, "{c} AB 123", "34"),
    "UA" to PlateStyle(PlateBand.NATIONAL, "{c} 1234 AB", "AA"),
    // the region's number on the right, where the real plates have it above RUS and the flag
    "RUS" to PlateStyle(PlateBand.NONE, "A 123 BC  {c}", "77", compact = "A123BC {c}"),
    "UK" to PlateStyle(PlateBand.NATIONAL, "{c}24 ABC", "LA", background = Brush.verticalGradient(listOf(Color(0xFFF5C518), Color(0xFFF5C518))), compact = "{c}24"),
)

fun plateStyle(sign: String) = PlateStyles[sign] ?: PlateStyles.getValue("D")

private val FrenchDiplomat = Regex("""\d+ CD""")

/**
 * The look for one code: special series have their own. German diplomats and federal numbers
 * (0 18-1, 0-1), Bundeswehr and NATO carry no seals; French diplomats are green, temporary plates
 * pink, German forces in France black, the overseas territories have no bands.
 */
fun plateLook(sign: String, code: String): PlateStyle {
    val s = plateStyle(sign)
    fun own(text: String, compact: String = code, band: PlateBand = s.band, background: Brush = s.background, ink: Color = s.ink, frame: Color = s.frame) =
        s.copy(layout = text, compact = compact, band = band, background = background, ink = ink, frame = frame, emblem = null, rightBand = false, frameWidth = 3f)
    return when (sign) {
        "D" -> when {
            '-' in code && (code[0].isDigit() || code[0] == 'Y') -> own(code)
            code[0].isDigit() -> own("$code-1")
            code == "Y" -> own("Y-123 456")
            code == "X" -> own("X-1234")
            else -> s
        }
        "F" -> {
            val green = solid(0xFF0E5A3A)
            val orange = Color(0xFFF39A2B)
            val silver = Color(0xFFD9DDE0)
            fun diplomat(text: String, ink: Color = orange) = own(text, band = PlateBand.NONE, background = green, ink = ink, frame = Color(0xFF083D27))
            when {
                FrenchDiplomat.matches(code) -> diplomat("$code 123")
                code == "CMD" -> diplomat("12 CMD 1")
                code == "CD" -> diplomat("12 CD 123")
                code == "C" -> diplomat("12 C 3 75", silver)
                code == "K" -> diplomat("12 K 1234", silver)
                code in setOf("E", "S", "U") -> diplomat("$code 212 CD 1")
                code == "W" -> s.copy(layout = "W-123-AB", compact = "W-123")
                code == "WW" -> s.copy(layout = "WW-123-AB", compact = "WW-123", background = solid(0xFFF6C9DA))
                code == "DF" -> own("DF 1234", band = PlateBand.NONE, background = solid(0xFF141414), ink = silver, frame = Color(0xFF141414))
                code == "RF" -> own("RF AB 123")
                code == "SPM" -> own("SPM 123 A", band = PlateBand.NONE)
                code in setOf("NC", "P", "WF") -> own("123456 $code", band = PlateBand.NONE)
                else -> s
            }
        }
        else -> s
    }
}

/**
 * A plate in its country's look showing [code] (the sample's code when null), [height] tall. Sizes
 * are in dp, not sp: a plate keeps its proportions whatever the font scale. [topText] is Ireland's
 * county line.
 */
@Composable
fun PlateView(sign: String, code: String?, height: Dp, modifier: Modifier = Modifier, topText: String = "", compact: Boolean = false) {
    val c = code ?: plateStyle(sign).sample
    val s = plateLook(sign, c)
    val k = height.value / 64f
    val density = LocalDensity.current
    fun dpSp(v: Float) = with(density) { (v * k).dp.toSp() }
    val layout = if (compact) s.compact else s.layout
    val text = if (s.rightBand) layout else layout.replace("{c}", c)
    val (before, after) = text.split('|').let { it[0] to it.getOrElse(1) { "" } }
    val hasEmblem = '|' in text && s.emblem != null
    val textStyle = TextStyle(fontFamily = PlateFont, fontWeight = FontWeight.SemiBold, fontSize = dpSp(38f), letterSpacing = 0.03.em, color = s.ink, lineHeight = dpSp(40f))
    val shape = RoundedCornerShape((7 * k).dp)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(s.background)
            .border((s.frameWidth * k).coerceAtLeast(1f).dp, s.frame, shape)
            .padding((s.frameWidth * k).coerceAtLeast(1f).dp)
            .clearAndSetSemantics { },
    ) {
        if (s.band != PlateBand.NONE) {
            Column(
                Modifier.width((28 * k).dp).fillMaxHeight().background(EuBlue),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (s.band == PlateBand.EU) EuStars((18 * k).dp)
                Text(sign, style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = dpSp(if (sign.length > 2) 9f else 13f), color = Color.White, lineHeight = dpSp(14f)))
            }
        }
        Column(Modifier.fillMaxHeight().padding(horizontal = (12 * k).dp), verticalArrangement = Arrangement.Center) {
            if (s.topLine && topText.isNotEmpty() && !compact) {
                Text(topText.uppercase(), style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = dpSp(7f), color = s.ink, textAlign = TextAlign.Center, lineHeight = dpSp(9f)), maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * k).dp)) {
                if (before.isNotEmpty()) Text(before.trim(), style = textStyle, maxLines = 1, softWrap = false)
                if (hasEmblem) Emblem(s.emblem!!, s.emblemColors, k)
                if (after.isNotEmpty()) Text(after.trim(), style = textStyle, maxLines = 1, softWrap = false)
            }
        }
        if (s.rightBand) {
            // as wide as the EU band: the region's logo (France) or the yellow circle (Italy) above the code
            Column(
                Modifier.width((28 * k).dp).fillMaxHeight().background(EuBlue).padding(vertical = (5 * k).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                when (s.bandTop) {
                    BandTop.LOGO -> Canvas(Modifier.size((18 * k).dp, (14 * k).dp)) {
                        drawRoundRect(Color.White, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.18f))
                        drawCircle(Color(0xFFE5383B), size.height * 0.26f, Offset(size.width * 0.36f, size.height / 2))
                        drawCircle(EuBlue, size.height * 0.2f, Offset(size.width * 0.66f, size.height / 2))
                    }
                    BandTop.YEAR -> Canvas(Modifier.size((14 * k).dp)) { drawCircle(Color(0xFFFFD500)) }
                    BandTop.NONE -> Box(Modifier.size(1.dp))
                }
                // W and WW plates carry a département too: show the sample's
                val band = if (sign == "F" && !c[0].isDigit()) plateStyle(sign).sample else c
                Text(band, style = TextStyle(fontFamily = PlateFont, fontWeight = FontWeight.SemiBold, fontSize = dpSp(if (band.length > 2) 11f else 16f), color = Color.White, lineHeight = dpSp(17f)), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The ring of twelve gold stars, as dots. */
@Composable
private fun EuStars(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension * 0.36f
        val dot = this.size.minDimension * 0.075f
        repeat(12) { i ->
            val a = i * PI / 6
            drawCircle(Color(0xFFFFD500), dot, Offset(center.x + r * sin(a).toFloat(), center.y - r * cos(a).toFloat()))
        }
    }
}

/** Germany's two seals, or a simplified shield in the arms' colours (with the Swiss cross for cantons). */
@Composable
private fun Emblem(emblem: PlateEmblem, colors: Pair<Color, Color>, k: Float) {
    when (emblem) {
        PlateEmblem.SEALS -> Canvas(Modifier.size((10 * k).dp, (22 * k).dp)) {
            val r = size.width * 0.45f
            drawCircle(Color(0xFFE85A9A), r, Offset(size.width / 2, size.height * 0.25f))
            drawCircle(Color(0xFF8A9BB0), r, Offset(size.width / 2, size.height * 0.75f))
        }
        else -> Canvas(Modifier.size((16 * k).dp, (20 * k).dp)) {
            val w = size.width
            val h = size.height
            val outline = Path().apply {
                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.5f)
                cubicTo(w, h * 0.8f, w * 0.75f, h * 0.95f, w / 2, h)
                cubicTo(w * 0.25f, h * 0.95f, 0f, h * 0.8f, 0f, h * 0.5f); close()
            }
            drawPath(outline, colors.first)
            if (emblem == PlateEmblem.SHIELD_CROSS) {
                val t = w * 0.19f
                drawRect(colors.second, Offset(w / 2 - t / 2, h * 0.2f), androidx.compose.ui.geometry.Size(t, h * 0.55f))
                drawRect(colors.second, Offset(w * 0.22f, h * 0.475f - t / 2), androidx.compose.ui.geometry.Size(w * 0.56f, t))
            } else {
                drawRect(colors.second, Offset(0f, h * 0.35f), androidx.compose.ui.geometry.Size(w, h * 0.3f))
            }
            drawPath(outline, Ink, style = Stroke(w * 0.05f))
        }
    }
}
