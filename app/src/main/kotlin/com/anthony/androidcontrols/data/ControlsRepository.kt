package com.anthony.androidcontrols.data

import android.content.Context
import android.content.SharedPreferences
import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.VolumeRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared process-wide repository storing button remapping preferences and live service state.
 */
class ControlsRepository(private val prefs: SharedPreferences) {
  private val _config = MutableStateFlow(loadConfig())
  val config: StateFlow<ControlsConfig> = _config.asStateFlow()

  private val _isServiceConnected = MutableStateFlow(false)
  val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

  private val _currentRotation = MutableStateFlow(DisplayRotation.ROTATION_0)
  val currentRotation: StateFlow<DisplayRotation> = _currentRotation.asStateFlow()

  fun setEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    _config.update { it.copy(enabled = enabled) }
  }

  fun setShowVolumeUi(show: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_VOLUME_UI, show).apply()
    _config.update { it.copy(showVolumeUi = show) }
  }

  fun setRotationRule(rotation: DisplayRotation, rule: VolumeRule) {
    prefs.edit().putString(rotationKey(rotation), rule.name).apply()
    _config.update { current ->
      current.copy(rotationRules = current.rotationRules + (rotation to rule))
    }
  }

  fun resetDefaults() {
    val defaults = ControlsConfig.defaultMovink11()
    prefs.edit().apply {
      putBoolean(KEY_ENABLED, defaults.enabled)
      putBoolean(KEY_SHOW_VOLUME_UI, defaults.showVolumeUi)
      defaults.rotationRules.forEach { (rotation, rule) ->
        putString(rotationKey(rotation), rule.name)
      }
      apply()
    }
    _config.value = defaults
  }

  fun setServiceConnected(connected: Boolean) {
    _isServiceConnected.value = connected
  }

  fun setCurrentRotation(rotation: DisplayRotation) {
    _currentRotation.value = rotation
  }

  private fun loadConfig(): ControlsConfig {
    val defaults = ControlsConfig.defaultMovink11()
    val rules = DisplayRotation.entries.associateWith { rotation ->
      val savedName = prefs.getString(rotationKey(rotation), null)
      savedName?.let { name -> VolumeRule.entries.firstOrNull { it.name == name } }
        ?: defaults.ruleFor(rotation)
    }
    return ControlsConfig(
      enabled = prefs.getBoolean(KEY_ENABLED, defaults.enabled),
      showVolumeUi = prefs.getBoolean(KEY_SHOW_VOLUME_UI, defaults.showVolumeUi),
      rotationRules = rules,
    )
  }

  private fun rotationKey(rotation: DisplayRotation): String = "rule_rot_${rotation.degrees}"

  companion object {
    private const val PREFS_NAME = "android_controls_prefs"
    private const val KEY_ENABLED = "master_enabled"
    private const val KEY_SHOW_VOLUME_UI = "show_volume_ui"

    @Volatile private var instance: ControlsRepository? = null

    fun getInstance(context: Context): ControlsRepository =
      instance ?: synchronized(this) {
        instance ?: ControlsRepository(
          context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ).also { instance = it }
      }
  }
}
