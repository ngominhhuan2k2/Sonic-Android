package com.sonic.app

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/** Ô Quick Settings: bật/tắt Sonic chạy nền từ thanh kéo xuống. */
class SonicTile : TileService() {
    override fun onStartListening() = show(SonicService.running)
    override fun onClick() {
        val i = Intent(this, SonicService::class.java); val on = !SonicService.running
        if (on) ContextCompat.startForegroundService(this, i) else stopService(i)
        show(on)
    }
    private fun show(on: Boolean) = qsTile?.let {
        it.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.label = "Sonic"
        if (Build.VERSION.SDK_INT >= 29) it.subtitle = if (on) Fx.preset else "Tắt"
        it.updateTile()
    }
}
