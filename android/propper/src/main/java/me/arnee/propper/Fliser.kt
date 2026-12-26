package me.arnee.propper

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

open class Flis(private val modus: Modus) : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.state = if (Propper.sist(this) == modus) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        Propper.velg(this, modus)
        qsTile?.let {
            it.state = Tile.STATE_ACTIVE
            it.updateTile()
        }
    }
}

class StoyFlis : Flis(Modus.STOY)

class LyttFlis : Flis(Modus.LYTT)

class AvFlis : Flis(Modus.AV)
