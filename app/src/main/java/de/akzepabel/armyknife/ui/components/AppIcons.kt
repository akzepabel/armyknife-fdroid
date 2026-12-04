package de.akzepabel.armyknife.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The design's icon set: 24-unit SVG paths, stroked at 2 with round caps (or filled). Icon tints
 * them, so the colour here is irrelevant.
 */
object AppIcons {
    private fun stroke(name: String, path: String, width: Float = 2f) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    private fun fill(name: String, path: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = SolidColor(Color.Black),
        ).build()

    // Tools
    val Flashlight by lazy { stroke("flashlight", "M8 2h8v4l-2 4v11a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V10L8 6z M12 13v3") }
    val Converter by lazy { stroke("converter", "M7 7h13 M16 3l4 4-4 4 M17 17H4 M8 13l-4 4 4 4") }
    val Timer by lazy { stroke("timer", "M5 3h14 M5 21h14 M7 3v2.5c0 2.6 2.2 4.6 5 6.5 2.8-1.9 5-3.9 5-6.5V3 M7 21v-2.5c0-2.6 2.2-4.6 5-6.5 2.8 1.9 5 3.9 5 6.5V21") }
    val Stopwatch by lazy { stroke("stopwatch", "M5 14a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M12 14v-4 M10 2h4 M12 2v5 M18.5 7.5 20 6") }
    val Compass by lazy { stroke("compass", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M15.5 8.5l-2 5-5 2 2-5z") }
    val Level by lazy { stroke("level", "M5 9h14a3 3 0 0 1 3 3a3 3 0 0 1-3 3H5a3 3 0 0 1-3-3a3 3 0 0 1 3-3z M9 9v6 M15 9v6 M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0") }
    val Calculator by lazy { stroke("calculator", "M8 2h8a3 3 0 0 1 3 3v14a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3V5a3 3 0 0 1 3-3z M8.5 6.5h7 M8.5 11h.01 M12 11h.01 M15.5 11h.01 M8.5 14.5h.01 M12 14.5h.01 M15.5 14.5h.01 M8.5 18h.01 M12 18h.01 M15.5 18h.01") }
    val Magnifier by lazy { stroke("magnifier", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M20 20l-4-4 M11 8v6 M8 11h6") }
    val Mirror by lazy { stroke("mirror", "M6 10a6 8 0 1 0 12 0a6 8 0 1 0-12 0 M12 18v4 M8 22h8 M10 5.5 8 8.5 M12.5 6 8.5 11.5") }
    val Ruler by lazy { stroke("ruler", "M4 8h16a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2z M6 8v3 M10 8v4 M14 8v3 M18 8v4") }

    val Counter by lazy { stroke("counter", "M6 5v14 M10 5v14 M14 5v14 M18 5v14 M3 17 21 7") }
    val WorldClock by lazy { stroke("worldclock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M3 12h18 M12 3c2.5 2.5 3.8 5.5 3.8 9s-1.3 6.5-3.8 9 M12 3c-2.5 2.5-3.8 5.5-3.8 9s1.3 6.5 3.8 9") }
    val Dates by lazy { stroke("dates", "M6 4h12a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M4 10h16 M8 2v4 M16 2v4 M8 14h.01 M12 14h.01 M16 14h.01 M8 17.5h.01 M12 17.5h.01") }
    val Money by lazy { stroke("money", "M3 6h18v12H3z M12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5 M6.5 12h.01 M17.5 12h.01") }
    val Decide by lazy { stroke("decide", "M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4z M8.5 8.5h.01 M15.5 8.5h.01 M12 12h.01 M8.5 15.5h.01 M15.5 15.5h.01") }

    val Road by lazy { stroke("road", "M9.5 3 5 21 M14.5 3 19 21 M12 5v2.5 M12 11v2.5 M12 17v3") }
    val Bubbles by lazy { stroke("bubbles", "M4 3h9a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1H8l-3 3v-3H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z M18 9h2a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-1v3l-3-3h-5a1 1 0 0 1-1-1v-1") }
    val Drawer by lazy { stroke("drawer", "M3 10h18v10H3z M3 10l2-5h14l2 5 M10 15h4") }

    // Look up sections
    val Spell by lazy { stroke("spell", "M3 19 8 5l5 14 M4.8 14h6.4 M15 9h6 M15 13h6 M15 17h4") }
    val WashTub by lazy { stroke("washtub", "M2 7l2.5 12h15L22 7 M2 7c2.5 2 5 2 7.5 0s5-2 7.5 0 3.5 1.5 5 0 M10 14h.01 M14 14h.01") }
    val Warning by lazy { stroke("warning", "M12 3.5l9.5 16.5h-19z M12 10v4.5 M12 17.2v.1", 2.2f) }
    val Handset by lazy { stroke("handset", "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z") }
    val HandsetPlus by lazy { stroke("handsetplus", "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z M17 3v6 M14 6h6") }
    val HazardPlate by lazy { stroke("hazardplate", "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z M3 12h18 M8 8.5h3 M13 8.5h3 M8 15.5h8") }
    val Plate by lazy { stroke("plate", "M4 7h16a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z M6 7v10 M9.5 12h3 M15 12h3") }
    val Camera by lazy { stroke("camera", "M4 8h3l2-3h6l2 3h3v11H4z M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0", 2.2f) }
    val Sound by lazy { stroke("sound", "M4 10v4 M8 7v10 M12 4v16 M16 8v8 M20 11v2", 2.2f) }
    val Wave by lazy { stroke("wave", "M2 12h3l2-6 3 12 3-9 2 6 2-3h5", 2.2f) }
    val Expand by lazy { stroke("expand", "M15 3h6v6 M9 21H3v-6 M21 3l-7 7 M3 21l7-7", 2.4f) }
    val Grid by lazy { stroke("grid", "M4 9h16 M4 15h16 M9 4v16 M15 4v16") }
    val Flag by lazy { stroke("flag", "M5 21V4 M5 4h11l-2 4 2 4H5") }
    /** Two sheets of paper, a small one on a big one. */
    val Paper by lazy { stroke("paper", "M5 3h10l4 4v14H5z M15 3v4h4 M8 13h5v6H8z", 2.0f) }
    /** A T-shirt, for clothing sizes. */
    val Shirt by lazy { stroke("shirt", "M9 3 3 6.5l2 4 2.5-1V21h9V9.5l2.5 1 2-4L15 3a3 3 0 0 1-6 0z") }
    val Wind by lazy { stroke("wind", "M3 8h10a3 3 0 1 0-3-3 M3 12h15a3 3 0 1 1-3 3 M3 16h7", 2.2f) }
    /** An omega: the other alphabets. */
    val Omega by lazy { stroke("omega", "M4 20h5v-2.5a7.5 7.5 0 1 1 6 0V20h5", 2.2f) }
    /** "U+": a character's code. */
    val UnicodeSign by lazy { stroke("unicode", "M3 6v7a4.5 4.5 0 0 0 9 0V6 M17.5 9v7 M14 12.5h7", 2.2f) }
    /** A battery standing, plus on top. */
    val Battery by lazy { stroke("battery", "M10 2.5h4 M8 4.5h8a1 1 0 0 1 1 1V20a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V5.5a1 1 0 0 1 1-1z M12 8.5v4 M10 10.5h4 M10 17h4") }
    /** An airliner from above. */
    val Plane by lazy { stroke("plane", "M12 2.5c.9 0 1.5.9 1.5 2V9l7 4v2l-7-2v5l2 1.5V21L12 20l-3.5 1v-1.5l2-1.5v-5l-7 2v-2l7-4V4.5c0-1.1.6-2 1.5-2z", 1.9f) }
    /** Four element tiles, one with its symbol's bar. */
    val Elements by lazy { stroke("elements", "M3.5 3.5h7v7h-7z M13.5 3.5h7v7h-7z M3.5 13.5h7v7h-7z M13.5 13.5h7v7h-7z M5.5 7h3") }
    val MorseDots by lazy { stroke("morse", "M4 12h.01 M8 12h5 M17 12h.01 M20 12h.01", 2.6f) }
    val SignalFlags by lazy { stroke("signalflags", "M3 21V4 M3 5h7v7H3 M14 21V4 M14 5h7v7h-7 M3 8l7 4 M14 5l7 7") }
    /** A speech bubble with a schwa-like hook: phonetics. */
    val Ipa by lazy { stroke("ipa", "M5 4.5h14a2 2 0 0 1 2 2V15a2 2 0 0 1-2 2h-7l-4.5 3.5V17H5a2 2 0 0 1-2-2V6.5a2 2 0 0 1 2-2z M9 9.5h6a3 3 0 0 1-6 0") }
    val Key by lazy { stroke("key", "M8 15a4 4 0 1 0 0-8a4 4 0 1 0 0 8 M12 11h9 M18 11v3 M15.5 11v2.5") }

    // UI
    val Search by lazy { stroke("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M20 20l-4-4", 2.2f) }
    val Back by lazy { stroke("back", "M15 18l-6-6 6-6", 2.2f) }
    val MoreVertical by lazy { stroke("more_vertical", "M12 5h.01 M12 12h.01 M12 19h.01", 3f) }
    val Tune by lazy { stroke("tune", "M4 7h9 M17 7h3 M4 17h3 M11 17h9 M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0 M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0") }
    val FirstAidCross by lazy { stroke("first_aid_cross", "M9.5 3.5h5v6h6v5h-6v6h-5v-6h-6v-5h6z", 2.2f) }
    val ArrowRight by lazy { stroke("arrow_right", "M5 12h14 M13 6l6 6-6 6", 2.4f) }
    val SpeakerOn by lazy { stroke("speaker_on", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z M15.5 9a4.5 4.5 0 0 1 0 6 M18 6.5a8 8 0 0 1 0 11", 2.2f) }
    val SpeakerOff by lazy { stroke("speaker_off", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z M16 9.5l5 5 M21 9.5l-5 5", 2.2f) }
    val Plus by lazy { stroke("plus", "M12 5v14 M5 12h14", 2.6f) }
    val Minus by lazy { stroke("minus", "M5 12h14", 2.6f) }
    // Colours: the tool's tabs and its pencil.
    val Codes by lazy { stroke("codes", "M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h3v3h-3z M20 14v3 M18 20h3 M14 21v-2") }
    val Palette by lazy { stroke("palette", "M12 3a9 9 0 0 0 0 18h2a2 2 0 0 0 1.6-3.2 2 2 0 0 1 1.6-3.2H18a3 3 0 0 0 3-3A9 9 0 0 0 12 3z M7 12h.01 M9 8h.01 M14 7h.01 M17 11h.01") }
    val Photo by lazy { stroke("photo", "M4 5h16v14H4z M4 16l5-5 4 4 2-2 5 5 M15 8.5h.01") }
    val Edit by lazy { stroke("edit", "M4 20h4L19 9l-4-4L4 16z M13 7l4 4") }
    // Kitchen: the tool (a whisk) and its tabs.
    val Kitchen by lazy { stroke("kitchen", "M12 13v8 M12 13c-3 0-5-3.5-5-7a5 5 0 0 1 10 0c0 3.5-2 7-5 7z M9.5 4.5c-.5 2.5.2 6 2.5 8.5 M14.5 4.5c.5 2.5-.2 6-2.5 8.5") }
    val Servings by lazy { stroke("servings", "M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7 M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6 M16 4.5a3 3 0 0 1 0 6 M18 14.5c1.8.8 3 2.6 3 5.5") }
    val BakingTin by lazy { stroke("baking_tin", "M3 9c0-1.7 4-3 9-3s9 1.3 9 3-4 3-9 3-9-1.3-9-3z M3 9v6c0 1.7 4 3 9 3s9-1.3 9-3V9") }
    val Jug by lazy { stroke("jug", "M5 4h12l-1.5 16h-9z M17 7h2a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-2.5 M7.5 9h3 M8 13h2.5") }
    val Oven by lazy { stroke("oven", "M4 3h16v18H4z M4 8h16 M7.5 5.5h.01 M10.5 5.5h.01 M8 12h8v5H8z") }
    val Egg by lazy { stroke("egg", "M12 3c3.6 0 6.5 5.6 6.5 10.5a6.5 6.5 0 0 1-13 0C5.5 8.6 8.4 3 12 3z", 2.2f) }
    val Close by lazy { stroke("close", "M6 6l12 12 M18 6 6 18", 2.4f) }
    val Power by lazy { stroke("power", "M12 3v9 M6.3 6.3a8 8 0 1 0 11.4 0", 2.2f) }
    val SwapVertical by lazy { stroke("swap", "M7 4v16 M3 8l4-4 4 4 M17 20V4 M13 16l4 4 4-4", 2.4f) }
    val Reset by lazy { stroke("reset", "M3 12a9 9 0 1 0 3-6.7L3 8 M3 3v5h5", 2.2f) }
    val History by lazy { stroke("history", "M3 12a9 9 0 1 0 3-6.7L3 8 M3 3v5h5 M12 7v5l3 2", 2.2f) }
    val Receipt by lazy { stroke("receipt", "M6 3h12v18l-3-2-3 2-3-2-3 2z M9 8h6 M9 12h6 M9 16h3") }
    val Bars by lazy { stroke("bars", "M4 20h16 M6 16v-3 M10 16v-6 M14 16V8 M18 16V4") }
    val EyeOff by lazy { stroke("eye_off", "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M3 3l18 18") }
    val Eye by lazy { stroke("eye", "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0") }
    val Coin by lazy { stroke("coin", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18 M12 6.5a5.5 5.5 0 1 0 0 11a5.5 5.5 0 1 0 0-11") }
    val Hash by lazy { stroke("hash", "M4 9h16 M4 15h16 M10 3 8 21 M16 3l-2 18") }
    val ListBullets by lazy { stroke("list", "M9 6h11 M9 12h11 M9 18h11 M4.5 6h.01 M4.5 12h.01 M4.5 18h.01") }
    val Hand by lazy { stroke("hand", "M9 11V5a1.5 1.5 0 0 1 3 0v6 M12 10V4a1.5 1.5 0 0 1 3 0v7 M15 10.5V7a1.5 1.5 0 0 1 3 0v7a7 7 0 0 1-7 7h-1a6 6 0 0 1-5-3l-2.5-4a1.5 1.5 0 0 1 2.5-1.6L9 15") }
    val Tag by lazy { stroke("tag", "M3 12V4a1 1 0 0 1 1-1h8l9 9-9 9z M8 8h.01") }
    val Chevron by lazy { stroke("chevron", "M9 6l6 6-6 6", 2.2f) }
    val ChevronDown by lazy { stroke("chevron_down", "M6 9l6 6 6-6", 2.4f) }
    val ChevronUp by lazy { stroke("chevron_up", "M6 15l6-6 6 6", 2.4f) }
    val Sun by lazy { stroke("sun", "M12 3v2 M12 19v2 M3 12h2 M19 12h2 M5.6 5.6l1.4 1.4 M17 17l1.4 1.4 M5.6 18.4 7 17 M17 7l1.4-1.4 M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0", 2.2f) }
    /** The sun over a desk: daytime and working hours there. */
    val SunDesk by lazy { stroke("sun_desk", "M9 9a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M12 2.5v1.5 M6.7 4.2l1 1 M17.3 4.2l-1 1 M5 9h1.5 M17.5 9h1.5 M3 15h18 M5 15v6 M19 15v6 M14 15v3h5") }
    val Moon by lazy { stroke("moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z") }
    val Pin by lazy { stroke("pin", "M12 21s-7-6.2-7-11a7 7 0 1 1 14 0c0 4.8-7 11-7 11z M9.5 10a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0") }
    val Copy by lazy { stroke("copy", "M9 7h9a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z M5 15a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2") }
    /** Android's share glyph: three linked dots (not the box with an arrow, which is Apple's). */
    val Share by lazy { stroke("share", "M18 8a3 3 0 1 0 0-6a3 3 0 1 0 0 6 M6 15a3 3 0 1 0 0-6a3 3 0 1 0 0 6 M18 22a3 3 0 1 0 0-6a3 3 0 1 0 0 6 M8.6 13.5l6.8 4 M15.4 6.5l-6.8 4") }
    val Forward by lazy { stroke("forward", "M9 18l6-6-6-6", 2.2f) }
    val Check by lazy { stroke("check", "M5 12.5l4.5 4.5L19 7.5", 2.4f) }
    val Navigate by lazy { stroke("navigate", "M3 11 21 3l-8 18-2-8z") }
    val Trash by lazy { stroke("trash", "M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13") }
    /** Half a sun over the horizon: the Sun tool. */
    val Sunrise by lazy { stroke("sunrise", "M3 18h18 M7 18a5 5 0 0 1 10 0 M12 4v3 M4.9 9.9l1.4 1.4 M19.1 9.9l-1.4 1.4 M2 14.5h2 M20 14.5h2 M8 21h8") }
    /** An arrow pointing up: turned to a compass bearing, it shows a direction. */
    val ArrowUp by lazy { stroke("arrow_up", "M12 19V5 M6 11l6-6 6 6", 2.4f) }
    /** A sun and a ring around a pole: the turning seasons. */
    val Clock by lazy { stroke("clock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 7v5l3 2", 2.2f) }
    val Seasons by lazy { stroke("seasons", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 3v18 M12 7a5 5 0 0 1 0 10", 2.2f) }
    val Card by lazy { stroke("card", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z M3 10h18 M7 15h3") }
    val Phone by lazy { stroke("phone", "M8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z M11 18h2") }
    /** A sign board with two lines of text: the Flashlight's Schild. */
    val Sign by lazy { stroke("sign", "M4.5 5.5h15a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z M7 10h10 M8.5 14h7") }
    /** Turn round (half a circle with an arrow). */
    val Rotate by lazy { stroke("rotate", "M20 12a8 8 0 1 1-2.3-5.7 M20 4v4h-4") }
    /** Text running to the right: Laufschrift. */
    val Marquee by lazy { stroke("marquee", "M3 12h14 M13 7l5 5-5 5 M21 6v12") }
    /** Four corners: show full screen. */
    val FullScreen by lazy { stroke("full_screen", "M8 4H5a1 1 0 0 0-1 1v3 M16 4h3a1 1 0 0 1 1 1v3 M8 20H5a1 1 0 0 1-1-1v-3 M16 20h3a1 1 0 0 0 1-1v-3", 2.2f) }
    val RingLight by lazy { stroke("ring_light", "M4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0 M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0") }
    val Pause by lazy { fill("pause", "M7.5 4h1a1.5 1.5 0 0 1 1.5 1.5v13A1.5 1.5 0 0 1 8.5 20h-1A1.5 1.5 0 0 1 6 18.5v-13A1.5 1.5 0 0 1 7.5 4z M15.5 4h1a1.5 1.5 0 0 1 1.5 1.5v13a1.5 1.5 0 0 1-1.5 1.5h-1a1.5 1.5 0 0 1-1.5-1.5v-13A1.5 1.5 0 0 1 15.5 4z") }
    val Play by lazy { fill("play", "M7 4.5v15a1 1 0 0 0 1.5.9l12-7.5a1 1 0 0 0 0-1.8l-12-7.5A1 1 0 0 0 7 4.5z") }
    val Stop by lazy { fill("stop", "M7.5 5h9A2.5 2.5 0 0 1 19 7.5v9a2.5 2.5 0 0 1-2.5 2.5h-9A2.5 2.5 0 0 1 5 16.5v-9A2.5 2.5 0 0 1 7.5 5z") }
    val Grip by lazy { fill("grip", "M7.4 6a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0 M13.4 6a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0 M7.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0 M13.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0 M7.4 18a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0 M13.4 18a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0") }

    // Calculator pages and school modes
    val School by lazy { stroke("school", "M2 9l10-5 10 5-10 5z M6 11v5c3 2 9 2 12 0v-5 M22 9v5") }
    val Book by lazy { stroke("book", "M5 4.5A1.5 1.5 0 0 1 6.5 3H19v15H6.5A1.5 1.5 0 0 0 5 19.5z M5 19.5A1.5 1.5 0 0 0 6.5 21H19v-3") }
    val Open by lazy { stroke("open", "M8 16L18 6 M9 6h9v9") }
    val Paste by lazy { stroke("paste", "M9 4h6v3H9z M9 5.5H6.5A1.5 1.5 0 0 0 5 7v12.5A1.5 1.5 0 0 0 6.5 21h11a1.5 1.5 0 0 0 1.5-1.5V7a1.5 1.5 0 0 0-1.5-1.5H15") }
    val Envelope by lazy { stroke("envelope", "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z M3.5 6.8L12 13l8.5-6.2") }
    val MyLocation by lazy { stroke("mylocation", "M12 2v3 M12 19v3 M2 12h3 M19 12h3 M12 18a6 6 0 1 0 0-12 6 6 0 0 0 0 12z M12 14a2 2 0 1 0 0-4 2 2 0 0 0 0 4z") }
    val Bank by lazy { stroke("bank", "M3 10l9-6 9 6 M5 10v8 M10 10v8 M14 10v8 M19 10v8 M3 20h18") }
    val Equation by lazy { stroke("equation", "M4 9h7 M4 15h7 M15 8l5 8 M20 8l-5 8") }
    val Binary by lazy { stroke("binary", "M6 4v7 M4 5.5 6 4 M11 4h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-3a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M9 13h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z M18 13v7 M16 14.5 18 13") }
    val Distribution by lazy { stroke("distribution", "M3 20h18 M5 20v-3 M9 20v-8 M13 20V6 M17 20v-6 M21 20v-2") }
}
