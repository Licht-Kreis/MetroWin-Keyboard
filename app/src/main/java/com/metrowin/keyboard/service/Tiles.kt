package com.metrowin.keyboard.service

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.metrowin.keyboard.KeyboardApp
import com.metrowin.keyboard.R
import com.metrowin.keyboard.settings.HelperActivity

/** A tile of the quick settings that turns incognito typing on and off: nothing learned, no clipboard history, until it is turned off. */
class IncognitoTile : TileService() {
    override fun onStartListening() = paint()

    override fun onClick() {
        val p = KeyboardApp.of(this).prefs
        p.incognito = !p.incognito
        paint()
    }

    private fun paint() {
        val t = qsTile ?: return
        t.label = getString(R.string.tile_incognito)
        t.state = if (KeyboardApp.of(this).prefs.incognito) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }
}

/** A tile that opens the phone's choice of keyboards: the quickest way to switch to or from this one without opening a text field. */
class PickerTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply { label = getString(R.string.tile_picker); state = Tile.STATE_INACTIVE; updateTile() }
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, HelperActivity::class.java).putExtra(HelperActivity.EXTRA_MODE, HelperActivity.MODE_PICKER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(android.app.PendingIntent.getActivity(this, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
}
