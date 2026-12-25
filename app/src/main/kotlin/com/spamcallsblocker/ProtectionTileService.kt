package com.spamcallsblocker

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class ProtectionTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        super.onClick()
        val config = Store.get(this).config.value
        val active = config.enabled && config.pausedUntil <= System.currentTimeMillis()
        Protection.setEnabled(this, !active)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val config = Store.get(this).config.value
        val now = System.currentTimeMillis()
        val paused = config.enabled && config.pausedUntil > now
        tile.icon = Icon.createWithResource(this, R.drawable.ic_status_shield)
        val c = Lang.wrap(this)
        tile.label = c.getString(R.string.tile_label)
        tile.state = if (config.enabled && !paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = when {
            !config.enabled -> c.getString(R.string.tile_off)
            paused -> c.getString(R.string.tile_paused, Protection.formatClock(config.pausedUntil))
            else -> c.getString(R.string.tile_on)
        }
        tile.updateTile()
    }
}
