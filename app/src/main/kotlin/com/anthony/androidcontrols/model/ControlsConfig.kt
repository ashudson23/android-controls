package com.anthony.androidcontrols.model

import android.view.Surface

/**
 * Physical display rotations reported by [android.view.Display.getRotation].
 */
enum class DisplayRotation(
  val surfaceRotation: Int,
  val degrees: Int,
  val title: String,
  val description: String,
) {
  ROTATION_0(
    surfaceRotation = Surface.ROTATION_0,
    degrees = 0,
    title = "0° · Portrait (Natural)",
    description = "Natural panel orientation",
  ),
  ROTATION_90(
    surfaceRotation = Surface.ROTATION_90,
    degrees = 90,
    title = "90° · Landscape",
    description = "Rotated 90° from natural orientation",
  ),
  ROTATION_180(
    surfaceRotation = Surface.ROTATION_180,
    degrees = 180,
    title = "180° · Inverted Portrait",
    description = "Upside-down relative to natural orientation",
  ),
  ROTATION_270(
    surfaceRotation = Surface.ROTATION_270,
    degrees = 270,
    title = "270° · Inverted Landscape",
    description = "Rotated 270° from natural orientation",
  );

  companion object {
    fun fromSurfaceRotation(surfaceRotation: Int): DisplayRotation =
      entries.firstOrNull { it.surfaceRotation == surfaceRotation } ?: ROTATION_0
  }
}

/**
 * Action applied to hardware volume buttons for a given [DisplayRotation].
 */
enum class VolumeRule(val label: String) {
  NORMAL("Default"),
  SWAP_UP_DOWN("Swap Up / Down"),
}

/**
 * Persistent configuration for hardware button remapping.
 */
data class ControlsConfig(
  val enabled: Boolean = true,
  val showVolumeUi: Boolean = true,
  val rotationRules: Map<DisplayRotation, VolumeRule> = defaultRotationRules(),
) {
  fun ruleFor(rotation: DisplayRotation): VolumeRule =
    rotationRules[rotation] ?: VolumeRule.NORMAL

  fun shouldSwap(rotation: DisplayRotation): Boolean =
    enabled && ruleFor(rotation) == VolumeRule.SWAP_UP_DOWN

  companion object {
    fun defaultRotationRules(): Map<DisplayRotation, VolumeRule> = mapOf(
      DisplayRotation.ROTATION_0 to VolumeRule.SWAP_UP_DOWN,
      DisplayRotation.ROTATION_90 to VolumeRule.NORMAL,
      DisplayRotation.ROTATION_180 to VolumeRule.NORMAL,
      DisplayRotation.ROTATION_270 to VolumeRule.SWAP_UP_DOWN,
    )

    fun defaultMovink11(): ControlsConfig = ControlsConfig()
  }
}
