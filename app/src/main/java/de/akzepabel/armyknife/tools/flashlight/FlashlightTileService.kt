package de.akzepabel.armyknife.tools.flashlight

import de.akzepabel.armyknife.R
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: one tap toggles the torch without opening the app. */
class FlashlightTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        update()
    }

    override fun onClick() {
        super.onClick()
        TorchController.toggle()
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val s = TorchController.state.value
        tile.state = when {
            !s.available -> Tile.STATE_UNAVAILABLE
            s.on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = getString(if (s.on) R.string.status_on else R.string.status_off)
        tile.updateTile()
    }
}
