package de.akzepabel.armyknife.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R

// Both families are bundled variable fonts (the app has no network access for downloadable fonts).
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val SpaceGrotesk = FontFamily((400..700 step 100).map { variable(R.font.space_grotesk, it) })
val Manrope = FontFamily((400..800 step 100).map { variable(R.font.manrope, it) })

/** Maya numerals (𝋠–𝋳), which the phone's own fonts lack; other characters fall back to the system's. */
val MayanNumerals = FontFamily(Font(R.font.noto_sans_mayan_numerals))

private const val TABULAR = "tnum"

/**
 * Manrope without its standard ligatures: besides fi and ff they turn "(c)" into ©, "->" and "<-" into arrows, "--" into
 * a dash and " <3 " into a heart, which data must show as written (a paragraph's "(c)", Morse's dashes).
 */
private const val TEXT = "liga 0"
private const val TEXT_TABULAR = "liga 0, tnum"

/** The type scale from the design's Foundations board. */
@Immutable
object AppType {
    val numeric = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium, fontSize = 64.sp, letterSpacing = (-0.02).em, fontFeatureSettings = TABULAR)
    val headline = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.02).em)
    val screenTitle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 24.sp)
    val title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
    val tileTitle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    val body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = TEXT)
    val label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFeatureSettings = TEXT_TABULAR)
    val small = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFeatureSettings = TEXT_TABULAR)
    val button = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, fontFeatureSettings = TEXT_TABULAR)
    val overline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 0.08.em, fontFeatureSettings = TEXT)
}

val AppTypography = Typography().run {
    copy(
        displayLarge = AppType.numeric,
        headlineLarge = AppType.headline,
        headlineSmall = AppType.screenTitle,
        titleLarge = AppType.title,
        titleMedium = AppType.tileTitle,
        bodyLarge = AppType.body,
        bodyMedium = bodyMedium.copy(fontFamily = Manrope, fontFeatureSettings = TEXT),
        labelLarge = AppType.button,
        labelMedium = AppType.label,
        labelSmall = labelSmall.copy(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontFeatureSettings = TEXT),
    )
}
