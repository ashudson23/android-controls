package com.anthony.androidcontrols.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.anthony.androidcontrols.data.ControlsRepository

/**
 * Quick Settings tile to toggle volume button remapping without opening the app.
 */
class ControlsTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    updateTile()
  }

  override fun onClick() {
    super.onClick()
    val repository = ControlsRepository.getInstance(this)
    if (!repository.isServiceConnected.value) {
      openAccessibilitySettings()
      return
    }
    repository.setEnabled(!repository.config.value.enabled)
    updateTile()
  }

  private fun updateTile() {
    val tile = qsTile ?: return
    val repository = ControlsRepository.getInstance(this)
    val connected = repository.isServiceConnected.value
    val enabled = repository.config.value.enabled

    tile.state = when {
      !connected -> Tile.STATE_INACTIVE
      enabled -> Tile.STATE_ACTIVE
      else -> Tile.STATE_INACTIVE
    }
    tile.subtitle = when {
      !connected -> "Enable in Accessibility"
      enabled -> "Active"
      else -> "Paused"
    }
    tile.updateTile()
  }

  @Suppress("DEPRECATION")
  private fun openAccessibilitySettings() {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pendingIntent = PendingIntent.getActivity(
        this,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
      startActivityAndCollapse(pendingIntent)
    } else {
      startActivityAndCollapse(intent)
    }
  }
}
