package de.akzepabel.armyknife.tools.lookup.school

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import de.akzepabel.armyknife.ui.theme.appColors

private data class Sketch(val width: Float, val height: Float, val de: String, val en: String, val parts: List<Part>)
private sealed interface Part {
    data class Shape(val path: String, val dashed: Boolean = false, val dot: Boolean = false) : Part
    data class Label(val x: Float, val y: Float, val text: String, val anchor: String = "middle") : Part
}
private val sketches = mapOf(
    "rechteck" to Sketch(260f, 130f, "Rechteck mit Seiten a und b", "Rectangle with sides a and b", listOf(
        Part.Shape("M40.0 20.0 h180.0 v80.0 h-180.0 Z", dashed = false, dot = false),
        Part.Label(130f, 120f, "a", "middle"),
        Part.Label(232f, 65f, "b", "start"),
        Part.Shape("M52 100 L52 88 L40 88", dashed = false, dot = false)
    )),
    "vierecke" to Sketch(520f, 140f, "Parallelogramm, Dreieck und Trapez mit Grundseite und Höhe", "Parallelogram, triangle and trapezoid with base and height", listOf(
        Part.Shape("M20,110 L150,110 L190,30 L60,30 Z", dashed = false, dot = false),
        Part.Shape("M60 30 L60 110", dashed = true, dot = false),
        Part.Label(85f, 130f, "g", "middle"),
        Part.Label(52f, 75f, "h", "end"),
        Part.Shape("M210,110 L340,110 L290,30 Z", dashed = false, dot = false),
        Part.Shape("M290 30 L290 110", dashed = true, dot = false),
        Part.Label(275f, 130f, "g", "middle"),
        Part.Label(298f, 75f, "h", "start"),
        Part.Shape("M360,110 L510,110 L470,30 L400,30 Z", dashed = false, dot = false),
        Part.Shape("M400 30 L400 110", dashed = true, dot = false),
        Part.Label(435f, 130f, "a", "middle"),
        Part.Label(435f, 22f, "c", "middle"),
        Part.Label(392f, 75f, "h", "end")
    )),
    "kreis" to Sketch(260f, 160f, "Kreis mit Radius r", "Circle with radius r", listOf(
        Part.Shape("M68.0 80.0 a62.0 62.0 0 1 0 124.0 0 a62.0 62.0 0 1 0 -124.0 0", dashed = false, dot = false),
        Part.Shape("M127.5 80.0 a2.5 2.5 0 1 0 5.0 0 a2.5 2.5 0 1 0 -5.0 0", dashed = false, dot = true),
        Part.Shape("M130 80 L192 80", dashed = false, dot = false),
        Part.Label(161f, 73f, "r", "middle"),
        Part.Label(200f, 30f, "u", "start")
    )),
    "pythagoras" to Sketch(260f, 160f, "Rechtwinkliges Dreieck mit Katheten a, b und Hypotenuse c", "Right triangle with legs a and b and hypotenuse c", listOf(
        Part.Shape("M40,130 L220,130 L40,30 Z", dashed = false, dot = false),
        Part.Shape("M52 130 L52 118 L40 118", dashed = false, dot = false),
        Part.Label(130f, 150f, "a", "middle"),
        Part.Label(28f, 84f, "b", "end"),
        Part.Label(138f, 72f, "c", "middle"),
        Part.Label(208f, 124f, "α", "end")
    )),
    "thales" to Sketch(260f, 170f, "Thaleskreis: Dreieck ABC mit C auf dem Kreis über AB", "Thales circle: triangle ABC with C on the circle over AB", listOf(
        Part.Shape("M60.0 95.0 a70.0 70.0 0 1 0 140.0 0 a70.0 70.0 0 1 0 -140.0 0", dashed = true, dot = false),
        Part.Shape("M60,95 L200,95 L95,34 Z", dashed = false, dot = false),
        Part.Label(50f, 100f, "A", "end"),
        Part.Label(210f, 100f, "B", "start"),
        Part.Label(90f, 26f, "C", "middle"),
        Part.Label(101f, 52f, "γ", "start")
    )),
    "strahlen" to Sketch(260f, 160f, "Strahlensatzfigur mit Scheitel Z und Parallelen AB und A′B′", "Intercept theorem figure with vertex Z and parallel lines", listOf(
        Part.Shape("M20 130 L240 30", dashed = false, dot = false),
        Part.Shape("M20 130 L240 130", dashed = false, dot = false),
        Part.Shape("M110 89 L110 130", dashed = false, dot = false),
        Part.Shape("M200 48 L200 130", dashed = false, dot = false),
        Part.Label(16f, 146f, "Z", "middle"),
        Part.Label(110f, 146f, "A", "middle"),
        Part.Label(200f, 146f, "A′", "middle"),
        Part.Label(104f, 80f, "B", "middle"),
        Part.Label(196f, 40f, "B′", "middle")
    )),
    "trig" to Sketch(290f, 160f, "Rechtwinkliges Dreieck mit Ankathete, Gegenkathete und Hypotenuse zu α", "Right triangle with adjacent, opposite and hypotenuse relative to alpha", listOf(
        Part.Shape("M30,130 L220,130 L220,30 Z", dashed = false, dot = false),
        Part.Shape("M208 130 L208 118 L220 118", dashed = false, dot = false),
        Part.Label(66f, 124f, "α", "middle"),
        Part.Label(125f, 150f, "Ankathete", "middle"),
        Part.Label(228f, 85f, "Gegen-", "start"),
        Part.Label(228f, 101f, "kathete", "start"),
        Part.Label(108f, 70f, "Hypotenuse", "end")
    )),
    "sinsatz" to Sketch(260f, 160f, "Allgemeines Dreieck mit Seiten a, b, c und Winkeln α, β, γ", "General triangle with sides a, b, c and angles alpha, beta, gamma", listOf(
        Part.Shape("M30,130 L230,130 L90,30 Z", dashed = false, dot = false),
        Part.Label(22f, 140f, "A", "end"),
        Part.Label(238f, 140f, "B", "start"),
        Part.Label(90f, 22f, "C", "middle"),
        Part.Label(130f, 150f, "c", "middle"),
        Part.Label(170f, 76f, "a", "start"),
        Part.Label(50f, 76f, "b", "end"),
        Part.Label(48f, 124f, "α", "start"),
        Part.Label(208f, 124f, "β", "end"),
        Part.Label(92f, 50f, "γ", "middle")
    )),
    "winkel" to Sketch(260f, 140f, "Nebenwinkel α und β an einer Geraden", "Supplementary angles alpha and beta on a straight line", listOf(
        Part.Shape("M20 100 L240 100", dashed = false, dot = false),
        Part.Shape("M130 100 L190 20", dashed = false, dot = false),
        Part.Shape("M160 100 A30 30 0 0 0 148 76", dashed = false, dot = false),
        Part.Shape("M100 100 A30 30 0 0 1 148 76", dashed = false, dot = false),
        Part.Label(170f, 92f, "β", "start"),
        Part.Label(112f, 86f, "α", "end")
    )),
    "innenwinkel" to Sketch(260f, 150f, "Dreieck mit Innenwinkeln α, β, γ", "Triangle with interior angles alpha, beta, gamma", listOf(
        Part.Shape("M30,120 L230,120 L110,30 Z", dashed = false, dot = false),
        Part.Label(52f, 114f, "α", "middle"),
        Part.Label(206f, 114f, "β", "middle"),
        Part.Label(110f, 54f, "γ", "middle")
    )),
    "quader" to Sketch(260f, 160f, "Quader mit Kanten a, b, c", "Cuboid with edges a, b, c", listOf(
        Part.Shape("M40 60 L170 60 L170 140 L40 140 Z M40 60 L80 25 L210 25 L170 60 M210 25 L210 105 L170 140", dashed = false, dot = false),
        Part.Shape("M40 140 L80 105 L210 105 M80 105 L80 25", dashed = true, dot = false),
        Part.Label(105f, 156f, "a", "middle"),
        Part.Label(196f, 128f, "b", "start"),
        Part.Label(30f, 104f, "c", "end")
    )),
    "prisma" to Sketch(260f, 170f, "Zylinder mit Radius r und Höhe h", "Cylinder with radius r and height h", listOf(
        Part.Shape("M60.0 35.0 a70.0 16.0 0 1 0 140.0 0 a70.0 16.0 0 1 0 -140.0 0", dashed = false, dot = false),
        Part.Shape("M60 35 L60 135 M200 35 L200 135", dashed = false, dot = false),
        Part.Shape("M60 135 A70 16 0 0 0 200 135", dashed = false, dot = false),
        Part.Shape("M60 135 A70 16 0 0 1 200 135", dashed = true, dot = false),
        Part.Shape("M130 135 L200 135", dashed = false, dot = false),
        Part.Shape("M215 35 L215 135", dashed = true, dot = false),
        Part.Label(165f, 130f, "r", "middle"),
        Part.Label(222f, 90f, "h", "start")
    )),
    "pyramide" to Sketch(260f, 170f, "Kegel mit Radius r und Höhe h", "Cone with radius r and height h", listOf(
        Part.Shape("M60 135 L130 20 L200 135", dashed = false, dot = false),
        Part.Shape("M60 135 A70 16 0 0 0 200 135", dashed = false, dot = false),
        Part.Shape("M60 135 A70 16 0 0 1 200 135", dashed = true, dot = false),
        Part.Shape("M130 20 L130 135", dashed = true, dot = false),
        Part.Shape("M130 135 L200 135", dashed = false, dot = false),
        Part.Label(138f, 85f, "h", "start"),
        Part.Label(165f, 130f, "r", "middle")
    )),
    "kugel" to Sketch(260f, 160f, "Kugel mit Radius r", "Sphere with radius r", listOf(
        Part.Shape("M68.0 80.0 a62.0 62.0 0 1 0 124.0 0 a62.0 62.0 0 1 0 -124.0 0", dashed = false, dot = false),
        Part.Shape("M68.0 80.0 a62.0 16.0 0 1 0 124.0 0 a62.0 16.0 0 1 0 -124.0 0", dashed = true, dot = false),
        Part.Shape("M127.5 80.0 a2.5 2.5 0 1 0 5.0 0 a2.5 2.5 0 1 0 -5.0 0", dashed = false, dot = true),
        Part.Shape("M130 80 L192 80", dashed = false, dot = false),
        Part.Label(161f, 72f, "r", "middle")
    )),
)
val sketchIds: Set<String> = sketches.keys

@Composable
fun SchoolSketch(id: String, modifier: Modifier = Modifier) {
    val sketch = sketches[id] ?: return
    val german = LocalConfiguration.current.locales[0].language == "de"
    val text = appColors.text
    val measurer = rememberTextMeasurer()
    val description = if (german) sketch.de else sketch.en
    Canvas(modifier.aspectRatio(sketch.width / sketch.height).semantics { contentDescription = description }) {
        val scale = size.width / sketch.width
        drawContext.transform.scale(scale, scale, Offset.Zero)
        sketch.parts.forEach { part -> when (part) {
            is Part.Shape -> {
                val path = PathParser().parsePathString(part.path).toPath()
                if (part.dot) drawPath(path, text)
                else drawPath(path, text, style = Stroke(width = if (part.dashed) 1.2f else 2f,
                    pathEffect = if (part.dashed) PathEffect.dashPathEffect(floatArrayOf(4f, 3f)) else null))
            }
            is Part.Label -> {
                val label = if (!german && id == "trig") when (part.text) {
                    "Ankathete" -> "adjacent"; "Gegen-" -> "opposite"; "kathete" -> ""
                    "Hypotenuse" -> "hypotenuse"; else -> part.text
                } else part.text
                // the canvas is already scaled to viewBox units: 15 units of text, placed on its baseline as in the SVG
                if (label.isNotEmpty()) {
                    val layout = measurer.measure(label, TextStyle(color = text, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = maxOf(15f, 12.dp.toPx() / scale).toSp()))
                    val x = when (part.anchor) { "start" -> part.x; "end" -> part.x - layout.size.width; else -> part.x - layout.size.width / 2f }
                    drawText(layout, topLeft = Offset(x, part.y - layout.firstBaseline))
                }
            }
        } }
    }
}
