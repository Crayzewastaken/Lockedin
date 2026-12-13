package com.lockedin.morning.guard

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.lockedin.morning.App

/** Quick Settings tile: tap to start a 25-minute focus session, tap again to end it. */
class FocusTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (Guard.focusActive()) {
            Guard.endFocus(false)
            Toast.makeText(this, "Focus ended", Toast.LENGTH_SHORT).show()
        } else {
            Guard.startFocus(App.settings.tileFocusMin)
            Toast.makeText(this, "Focus on for ${App.settings.tileFocusMin} min. Distracting apps are blocked.", Toast.LENGTH_SHORT).show()
        }
        refresh()
    }

    private fun refresh() {
        val t = qsTile ?: return
        val on = Guard.focusActive()
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Focus"
        if (android.os.Build.VERSION.SDK_INT >= 29) t.subtitle = if (on) "${Guard.focusLeftSec() / 60 + 1} min left" else "${App.settings.tileFocusMin} min"
        t.updateTile()
    }
}
