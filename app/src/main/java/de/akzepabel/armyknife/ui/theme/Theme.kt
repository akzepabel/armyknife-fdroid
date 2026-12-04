package de.akzepabel.armyknife.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.AppTheme

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** Shorthand for the current neutral tokens. */
val appColors: AppColors
    @Composable get() = LocalAppColors.current

/** Whether to draw dark: the in-app choice, or the phone's when that is System. */
@Composable
fun isAppInDarkTheme(): Boolean {
    val mode by AppTheme.mode.collectAsStateWithLifecycle()
    return when (mode) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
}

@Composable
fun ArmyKnifeTheme(darkTheme: Boolean = isAppInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkAppColors else LightAppColors
    // Material components (sliders, dialogs, ripples) read these; our own surfaces read LocalAppColors.
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.text, onPrimary = c.background,
            secondary = Brand, onSecondary = Color.White,
            background = c.background, onBackground = c.text,
            surface = c.surface, onSurface = c.text,
            surfaceVariant = c.surface2, onSurfaceVariant = c.muted,
            surfaceContainer = c.surface, surfaceContainerHigh = c.surface2,
            outline = c.outline, outlineVariant = c.outline,
        )
    } else {
        lightColorScheme(
            primary = c.text, onPrimary = Color.White,
            secondary = Brand, onSecondary = Color.White,
            background = c.background, onBackground = c.text,
            surface = c.surface, onSurface = c.text,
            surfaceVariant = c.surface2, onSurfaceVariant = c.muted,
            surfaceContainer = c.surface, surfaceContainerHigh = c.surface2,
            outline = c.outline, outlineVariant = c.outline,
        )
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
