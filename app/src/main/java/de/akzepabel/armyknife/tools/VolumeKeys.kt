package de.akzepabel.armyknife.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Lets a screen take over the volume buttons while it is shown (the counter counts with them).
 * MainActivity routes volume key presses here first.
 */
object VolumeKeys {
    var handler: ((up: Boolean) -> Unit)? = null
}

@Composable
fun HandleVolumeKeys(onPress: (up: Boolean) -> Unit) {
    val current by rememberUpdatedState(onPress)
    DisposableEffect(Unit) {
        val h: (Boolean) -> Unit = { current(it) }
        VolumeKeys.handler = h
        onDispose { if (VolumeKeys.handler === h) VolumeKeys.handler = null }
    }
}
