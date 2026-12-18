package com.anthony.androidcontrols.service

import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation

/**
 * Pure, framework-independent state machine for deciding how hardware volume key events
 * should be handled in a given rotation.
 */
class VolumeKeyProcessor {
  enum class VolumeKey { UP, DOWN }

  enum class Action { DOWN, UP }

  sealed interface Outcome {
    data object PassThrough : Outcome

    data class ConsumeAndStep(
      val key: VolumeKey,
      val adjustDirection: Int,
      val startRepeat: Boolean,
    ) : Outcome

    data object ConsumeOnly : Outcome

    data class ConsumeAndStopRepeat(val key: VolumeKey) : Outcome
  }

  private val activeInterceptedKeys = mutableSetOf<VolumeKey>()

  /**
   * Processes a volume key event and returns whether to pass it through or consume it.
   *
   * Keys intercepted on [Action.DOWN] remain tracked until [Action.UP] so a rotation or config
   * toggle mid-press never leaks an unmatched key-up event to the system.
   */
  fun process(
    key: VolumeKey?,
    action: Action?,
    repeatCount: Int,
    isCanceled: Boolean,
    config: ControlsConfig,
    rotation: DisplayRotation,
  ): Outcome {
    if (key == null || action == null) return Outcome.PassThrough

    return when (action) {
      Action.DOWN -> handleDown(key, repeatCount, config, rotation)
      Action.UP -> handleUp(key, isCanceled)
    }
  }

  fun clearActiveKeys() {
    activeInterceptedKeys.clear()
  }

  private fun handleDown(
    key: VolumeKey,
    repeatCount: Int,
    config: ControlsConfig,
    rotation: DisplayRotation,
  ): Outcome {
    if (!config.shouldSwap(rotation) && key !in activeInterceptedKeys) {
      return Outcome.PassThrough
    }

    // Ignore duplicate events. Drive repeats in Handler
    if (repeatCount > 0 && key in activeInterceptedKeys) {
      return Outcome.ConsumeOnly
    }

    activeInterceptedKeys.add(key)
    val swappedDirection = when (key) {
      VolumeKey.UP -> ADJUST_LOWER
      VolumeKey.DOWN -> ADJUST_RAISE
    }
    return Outcome.ConsumeAndStep(
      key = key,
      adjustDirection = swappedDirection,
      startRepeat = repeatCount == 0,
    )
  }

  private fun handleUp(key: VolumeKey, isCanceled: Boolean): Outcome {
    if (!activeInterceptedKeys.remove(key)) {
      return Outcome.PassThrough
    }
    return if (isCanceled) Outcome.ConsumeAndStopRepeat(key) else Outcome.ConsumeAndStopRepeat(key)
  }

  companion object {
    const val ADJUST_RAISE = 1
    const val ADJUST_LOWER = -1
  }
}
