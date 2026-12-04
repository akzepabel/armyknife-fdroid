package de.akzepabel.armyknife

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.core.util.Consumer
import androidx.navigation.compose.rememberNavController
import de.akzepabel.armyknife.tools.VolumeKeys
import de.akzepabel.armyknife.ui.theme.ArmyKnifeTheme
import de.akzepabel.armyknife.ui.theme.isAppInDarkTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLanguage.wrap(newBase))

    /** Volume buttons go to the open tool when it wants them (the counter); otherwise to the system. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!wantsVolumeKey(keyCode)) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) VolumeKeys.handler?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        wantsVolumeKey(keyCode) || super.onKeyUp(keyCode, event)

    private fun wantsVolumeKey(keyCode: Int) =
        VolumeKeys.handler != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val nav = rememberNavController()
            // Shortcuts reuse this activity (singleTop); route their tool links to the graph.
            DisposableEffect(nav) {
                val listener = Consumer<Intent> { nav.handleDeepLink(it) }
                addOnNewIntentListener(listener)
                onDispose { removeOnNewIntentListener(listener) }
            }
            // The in-app theme can differ from the phone's, so the bar icons follow it, not the system.
            val dark = isAppInDarkTheme()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { dark },
                )
                onDispose {}
            }
            ArmyKnifeTheme(dark) { ArmyKnifeApp(nav) }
        }
    }

    private companion object {
        // androidx.activity's defaults for the three-button navigation bar.
        val LightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DarkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
