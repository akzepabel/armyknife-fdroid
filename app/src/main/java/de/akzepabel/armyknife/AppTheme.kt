package de.akzepabel.armyknife

import android.app.UiModeManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Light or dark: the phone's own, or either regardless of it.
 *
 * Compose reads [mode] directly. On Android 12+ the choice is also handed to the system as the
 * app's night mode, so the window background and splash screen match from the first frame.
 */
enum class AppTheme(@param:StringRes val label: Int, private val uiMode: Int) {
    SYSTEM(R.string.theme_system, UiModeManager.MODE_NIGHT_AUTO),
    LIGHT(R.string.theme_light, UiModeManager.MODE_NIGHT_NO),
    DARK(R.string.theme_dark, UiModeManager.MODE_NIGHT_YES);

    companion object {
        private lateinit var prefs: SharedPreferences
        private lateinit var uiModeManager: UiModeManager

        private val _mode = MutableStateFlow(SYSTEM)
        val mode: StateFlow<AppTheme> = _mode.asStateFlow()

        fun init(context: Context) {
            prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
            uiModeManager = context.getSystemService(UiModeManager::class.java)
            _mode.value = entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: SYSTEM
        }

        fun set(theme: AppTheme) {
            _mode.value = theme
            prefs.edit { putString("mode", theme.name) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) uiModeManager.setApplicationNightMode(theme.uiMode)
        }
    }
}
