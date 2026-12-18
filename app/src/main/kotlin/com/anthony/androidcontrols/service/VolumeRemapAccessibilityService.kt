package com.anthony.androidcontrols.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.anthony.androidcontrols.data.ControlsRepository
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.service.VolumeKeyProcessor.Action
import com.anthony.androidcontrols.service.VolumeKeyProcessor.Outcome
import com.anthony.androidcontrols.service.VolumeKeyProcessor.VolumeKey

/**
 * Intercepts hardware volume button events and remaps them based on the active display rotation.
 */
class VolumeRemapAccessibilityService : AccessibilityService() {

  private lateinit var repository: ControlsRepository
  private lateinit var audioManager: AudioManager
  private lateinit var displayManager: DisplayManager

  private val processor = VolumeKeyProcessor()
  private val handler = Handler(Looper.getMainLooper())
  private val repeatRunnables = mutableMapOf<VolumeKey, Runnable>()

  private val displayListener = object : DisplayManager.DisplayListener {
    override fun onDisplayAdded(displayId: Int) = Unit

    override fun onDisplayRemoved(displayId: Int) = Unit

    override fun onDisplayChanged(displayId: Int) {
      if (displayId == Display.DEFAULT_DISPLAY) {
        refreshRotation()
      }
    }
  }

  override fun onServiceConnected() {
    super.onServiceConnected()
    repository = ControlsRepository.getInstance(this)
    audioManager = getSystemService(AudioManager::class.java)
    displayManager = getSystemService(DisplayManager::class.java)

    serviceInfo = serviceInfo.apply {
      flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
    }

    displayManager.registerDisplayListener(displayListener, handler)
    refreshRotation()
    repository.setServiceConnected(true)
    TileService.requestListeningState(this, ComponentName(this, ControlsTileService::class.java))
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

  override fun onInterrupt() {
    stopAllRepeats()
  }

  override fun onKeyEvent(event: KeyEvent): Boolean {
    if (!::repository.isInitialized) return false

    val key = when (event.keyCode) {
      KeyEvent.KEYCODE_VOLUME_UP -> VolumeKey.UP
      KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeKey.DOWN
      else -> null
    }
    val action = when (event.action) {
      KeyEvent.ACTION_DOWN -> Action.DOWN
      KeyEvent.ACTION_UP -> Action.UP
      else -> null
    }

    refreshRotation()
    val outcome = processor.process(
      key = key,
      action = action,
      repeatCount = event.repeatCount,
      isCanceled = event.isCanceled,
      config = repository.config.value,
      rotation = repository.currentRotation.value,
    )

    return when (outcome) {
      Outcome.PassThrough -> false
      Outcome.ConsumeOnly -> true
      is Outcome.ConsumeAndStep -> {
        adjustVolume(outcome.adjustDirection)
        if (outcome.startRepeat) {
          scheduleRepeat(outcome.key, outcome.adjustDirection)
        }
        true
      }
      is Outcome.ConsumeAndStopRepeat -> {
        stopRepeat(outcome.key)
        true
      }
    }
  }

  override fun onUnbind(intent: Intent?): Boolean {
    cleanup()
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    cleanup()
    super.onDestroy()
  }

  private fun cleanup() {
    stopAllRepeats()
    if (::displayManager.isInitialized) {
      displayManager.unregisterDisplayListener(displayListener)
    }
    if (::repository.isInitialized) {
      repository.setServiceConnected(false)
      TileService.requestListeningState(this, ComponentName(this, ControlsTileService::class.java))
    }
  }

  private fun refreshRotation() {
    if (!::displayManager.isInitialized || !::repository.isInitialized) return
    val defaultDisplay = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
    repository.setCurrentRotation(DisplayRotation.fromSurfaceRotation(defaultDisplay.rotation))
  }

  private fun adjustVolume(direction: Int) {
    val flags = if (repository.config.value.showVolumeUi) AudioManager.FLAG_SHOW_UI else 0
    audioManager.adjustSuggestedStreamVolume(direction, AudioManager.USE_DEFAULT_STREAM_TYPE, flags)
  }

  private fun scheduleRepeat(key: VolumeKey, direction: Int) {
    stopRepeat(key)
    val runnable = object : Runnable {
      override fun run() {
        if (!repository.config.value.shouldSwap(repository.currentRotation.value)) {
          stopRepeat(key)
          return
        }
        adjustVolume(direction)
        handler.postDelayed(this, REPEAT_INTERVAL_MS)
      }
    }
    repeatRunnables[key] = runnable
    handler.postDelayed(runnable, INITIAL_REPEAT_DELAY_MS)
  }

  private fun stopRepeat(key: VolumeKey) {
    repeatRunnables.remove(key)?.let(handler::removeCallbacks)
  }

  private fun stopAllRepeats() {
    repeatRunnables.values.forEach(handler::removeCallbacks)
    repeatRunnables.clear()
    processor.clearActiveKeys()
  }

  private companion object {
    const val INITIAL_REPEAT_DELAY_MS = 400L
    const val REPEAT_INTERVAL_MS = 75L
  }
}
