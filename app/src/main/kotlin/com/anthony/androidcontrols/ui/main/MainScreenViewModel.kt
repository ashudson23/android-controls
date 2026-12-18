package com.anthony.androidcontrols.ui.main

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.ViewModel
import com.anthony.androidcontrols.data.ControlsRepository
import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.VolumeRule
import com.anthony.androidcontrols.service.ControlsTileService
import com.anthony.androidcontrols.service.VolumeRemapAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel exposing hardware control settings, live rotation, and Accessibility service status.
 */
class MainScreenViewModel(
  private val repository: ControlsRepository,
  private val appContext: Context? = null,
) : ViewModel() {

  val config: StateFlow<ControlsConfig> = repository.config
  val isServiceConnected: StateFlow<Boolean> = repository.isServiceConnected
  val currentRotation: StateFlow<DisplayRotation> = repository.currentRotation

  private val _isServiceEnabledInSettings = MutableStateFlow(false)
  val isServiceEnabledInSettings: StateFlow<Boolean> = _isServiceEnabledInSettings.asStateFlow()

  fun refreshSystemState() {
    val context = appContext ?: return
    val am = context.getSystemService(AccessibilityManager::class.java)
    val expectedId = ComponentName(context, VolumeRemapAccessibilityService::class.java)
      .flattenToShortString()
    val enabled = am
      ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
      ?.any { it.id == expectedId } == true
    _isServiceEnabledInSettings.value = enabled
  }

  fun setEnabled(enabled: Boolean) {
    repository.setEnabled(enabled)
    requestTileRefresh()
  }

  fun setShowVolumeUi(show: Boolean) {
    repository.setShowVolumeUi(show)
  }

  fun toggleRotationSwap(rotation: DisplayRotation) {
    val nextRule = if (repository.config.value.ruleFor(rotation) == VolumeRule.SWAP_UP_DOWN) {
      VolumeRule.NORMAL
    } else {
      VolumeRule.SWAP_UP_DOWN
    }
    repository.setRotationRule(rotation, nextRule)
  }

  fun resetDefaults() {
    repository.resetDefaults()
    requestTileRefresh()
  }

  fun updateCurrentRotation(rotation: DisplayRotation) {
    repository.setCurrentRotation(rotation)
  }

  private fun requestTileRefresh() {
    val context = appContext ?: return
    TileService.requestListeningState(
      context,
      ComponentName(context, ControlsTileService::class.java),
    )
  }
}
