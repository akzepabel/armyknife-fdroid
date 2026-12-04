package de.akzepabel.armyknife.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Neutral tokens from the design's Foundations board. */
@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    val surface2: Color,
    val outline: Color,
    val muted: Color,
    val text: Color,
    val isDark: Boolean,
)

val LightAppColors = AppColors(
    background = Color(0xFFF3F1EC),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFE7E3DB),
    outline = Color(0xFFD6D1C7),
    muted = Color(0xFF5C5D61),
    text = Color(0xFF17181A),
    isDark = false,
)

val DarkAppColors = AppColors(
    background = Color(0xFF111214),
    surface = Color(0xFF1B1C1F),
    surface2 = Color(0xFF26282C),
    outline = Color(0xFF303237),
    muted = Color(0xFFA2A3A7),
    text = Color(0xFFF1EFEA),
    isDark = true,
)

val Brand = Color(0xFFC8102E)
val EmergencyCall = Color(0xFFC62828)

/**
 * A tool's fixed accent. [onAccent] is the glyph colour on [accent]; the tint/ink pairs are the
 * tile background and its text, per theme.
 */
@Immutable
data class ToolPalette(
    val accent: Color,
    val onAccent: Color,
    private val tintLight: Color,
    private val inkLight: Color,
    private val tintDark: Color,
    private val inkDark: Color,
) {
    fun tint(dark: Boolean) = if (dark) tintDark else tintLight
    fun ink(dark: Boolean) = if (dark) inkDark else inkLight
}

object ToolPalettes {
    val Flashlight = ToolPalette(Color(0xFFF5B323), Color(0xFF2A1D00), Color(0xFFFCEBC4), Color(0xFF5C3F00), Color(0xFF3A2E10), Color(0xFFFFD36B))
    val Converter = ToolPalette(Color(0xFF17836F), Color.White, Color(0xFFCDEFE7), Color(0xFF0B4D40), Color(0xFF10332C), Color(0xFF6FE0C6))
    val Timer = ToolPalette(Color(0xFFC4502F), Color.White, Color(0xFFFDDDD2), Color(0xFF7A2408), Color(0xFF3D1C13), Color(0xFFFF9C7E))
    val Stopwatch = ToolPalette(Color(0xFF5865F2), Color.White, Color(0xFFDDE0FD), Color(0xFF232C8C), Color(0xFF1D2142), Color(0xFFA7AFFF))
    val Compass = ToolPalette(Color(0xFFDA3538), Color.White, Color(0xFFFADADB), Color(0xFF7D1416), Color(0xFF3B1718), Color(0xFFFF8E90))
    val Level = ToolPalette(Color(0xFF368439), Color.White, Color(0xFFD8F0D6), Color(0xFF1B5E20), Color(0xFF17301A), Color(0xFF8FDB92))
    val Calculator = ToolPalette(Color(0xFF607089), Color.White, Color(0xFFE0E5EE), Color(0xFF2B3648), Color(0xFF22272F), Color(0xFFB4C1D6))
    val Magnifier = ToolPalette(Color(0xFF2877C7), Color.White, Color(0xFFD5E8FA), Color(0xFF0D3F70), Color(0xFF142B42), Color(0xFF8CC4FF))
    val Mirror = ToolPalette(Color(0xFF9857CB), Color.White, Color(0xFFEBDDF6), Color(0xFF4B1F70), Color(0xFF2C1D38), Color(0xFFD3A8F5))
    val Ruler = ToolPalette(Color(0xFFCA4276), Color.White, Color(0xFFF9D9E5), Color(0xFF7A1A40), Color(0xFF3A1A27), Color(0xFFFF9CC0))
    val Counter = ToolPalette(Color(0xFF098095), Color.White, Color(0xFFCCEFF4), Color(0xFF0B4F5C), Color(0xFF0F3238), Color(0xFF6FD9EA))
    val WorldClock = ToolPalette(Color(0xFF647E1A), Color.White, Color(0xFFE6EDD0), Color(0xFF384A08), Color(0xFF262E14), Color(0xFFC3D98A))
    val Dates = ToolPalette(Color(0xFFA3407A), Color.White, Color(0xFFF5DCE9), Color(0xFF5C1840), Color(0xFF36192A), Color(0xFFF0A3CB))
    val Money = ToolPalette(Color(0xFF2F7A55), Color.White, Color(0xFFD6EBDF), Color(0xFF154030), Color(0xFF15291F), Color(0xFF8FD3AE))
    val Spot = ToolPalette(Color(0xFF2B6E8F), Color.White, Color(0xFFD3E7F0), Color(0xFF0E3A4D), Color(0xFF12303B), Color(0xFF8CCDE6))
    val Sun = ToolPalette(Color(0xFF9C6B0F), Color.White, Color(0xFFF6E8C6), Color(0xFF563A00), Color(0xFF33280F), Color(0xFFF1C76A))
    val Lookup = ToolPalette(Color(0xFF5B4B8A), Color.White, Color(0xFFE3DFF0), Color(0xFF2E2450), Color(0xFF241F33), Color(0xFFBFB3E8))
    val Warning = ToolPalette(Color(0xFFAC3D26), Color.White, Color(0xFFF9DDD5), Color(0xFF68271A), Color(0xFF38221D), Color(0xFFFFA48E))
    // Look up's tools, each from its picture.
    val Travel = ToolPalette(Color(0xFF3E8430), Color.White, Color(0xFFDEF0D6), Color(0xFF1F4A16), Color(0xFF1A2E16), Color(0xFFA5DB92))
    val Language = ToolPalette(Color(0xFF4438AE), Color.White, Color(0xFFE3E0FA), Color(0xFF241D63), Color(0xFF1E1B38), Color(0xFFB8B1F2))
    val Household = ToolPalette(Color(0xFFAE4661), Color.White, Color(0xFFF9DFE5), Color(0xFF5F2334), Color(0xFF331A22), Color(0xFFF2AFC1))
    val Formulas = ToolPalette(Color(0xFF6B3592), Color.White, Color(0xFFECDEF4), Color(0xFF3B1D50), Color(0xFF251A30), Color(0xFFCFAEE2))
    val Sound = ToolPalette(Color(0xFF8E2C48), Color.White, Color(0xFFF1D8DF), Color(0xFF4D1023), Color(0xFF2F1820), Color(0xFFEBA3B8))
    val Colours = ToolPalette(Color(0xFFB8238F), Color.White, Color(0xFFF6DCEF), Color(0xFF5C0F47), Color(0xFF2F1A2A), Color(0xFFEFA8DC))
    // Cocoa brown, the one hue left among the tools.
    val Kitchen = ToolPalette(Color(0xFF8A5A3C), Color.White, Color(0xFFF2E4D9), Color(0xFF4A2A16), Color(0xFF2E2219), Color(0xFFE6B894))
    val Codes = ToolPalette(Color(0xFF426B23), Color.White, Color(0xFFE2EED6), Color(0xFF25450F), Color(0xFF1E2D16), Color(0xFFAED487))
    val Emergency = ToolPalette(Color(0xFFB21F1F), Color.White, Color(0xFFFBD9D7), Color(0xFF621111), Color(0xFF341516), Color(0xFFF5A09A))
    val Decide = ToolPalette(Color(0xFFAF611C), Color.White, Color(0xFFF3E2D2), Color(0xFF5E3210), Color(0xFF35241A), Color(0xFFE9B48A))
}
