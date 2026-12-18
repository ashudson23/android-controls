package com.anthony.androidcontrols.service

import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.VolumeRule
import com.anthony.androidcontrols.service.VolumeKeyProcessor.Action
import com.anthony.androidcontrols.service.VolumeKeyProcessor.Outcome
import com.anthony.androidcontrols.service.VolumeKeyProcessor.VolumeKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyProcessorTest {

  @Test
  fun normalRotation_passesThroughBothKeys() {
    val processor = VolumeKeyProcessor()
    val config = ControlsConfig.defaultMovink11()

    assertEquals(
      Outcome.PassThrough,
      processor.process(
        key = VolumeKey.UP,
        action = Action.DOWN,
        repeatCount = 0,
        isCanceled = false,
        config = config,
        rotation = DisplayRotation.ROTATION_90,
      ),
    )
    assertEquals(
      Outcome.PassThrough,
      processor.process(
        key = VolumeKey.UP,
        action = Action.UP,
        repeatCount = 0,
        isCanceled = false,
        config = config,
        rotation = DisplayRotation.ROTATION_90,
      ),
    )
  }

  @Test
  fun swappedRotation_invertsUpAndDownAndConsumesMatchingUp() {
    val processor = VolumeKeyProcessor()
    val config = ControlsConfig.defaultMovink11()

    val downOutcome = processor.process(
      key = VolumeKey.UP,
      action = Action.DOWN,
      repeatCount = 0,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_0,
    )
    assertEquals(
      Outcome.ConsumeAndStep(
        key = VolumeKey.UP,
        adjustDirection = VolumeKeyProcessor.ADJUST_LOWER,
        startRepeat = true,
      ),
      downOutcome,
    )

    val repeatOutcome = processor.process(
      key = VolumeKey.UP,
      action = Action.DOWN,
      repeatCount = 1,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_0,
    )
    assertEquals(Outcome.ConsumeOnly, repeatOutcome)

    val upOutcome = processor.process(
      key = VolumeKey.UP,
      action = Action.UP,
      repeatCount = 0,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_0,
    )
    assertEquals(Outcome.ConsumeAndStopRepeat(VolumeKey.UP), upOutcome)

    // Next unrelated key-up passes through
    assertEquals(
      Outcome.PassThrough,
      processor.process(
        key = VolumeKey.UP,
        action = Action.UP,
        repeatCount = 0,
        isCanceled = false,
        config = config,
        rotation = DisplayRotation.ROTATION_0,
      ),
    )
  }

  @Test
  fun volumeDown_inSwappedRotation_raisesVolume() {
    val processor = VolumeKeyProcessor()
    val config = ControlsConfig.defaultMovink11()

    val outcome = processor.process(
      key = VolumeKey.DOWN,
      action = Action.DOWN,
      repeatCount = 0,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_270,
    )
    assertEquals(
      Outcome.ConsumeAndStep(
        key = VolumeKey.DOWN,
        adjustDirection = VolumeKeyProcessor.ADJUST_RAISE,
        startRepeat = true,
      ),
      outcome,
    )
  }

  @Test
  fun rotationChangeMidPress_stillConsumesMatchingKeyUp() {
    val processor = VolumeKeyProcessor()
    val config = ControlsConfig.defaultMovink11()

    processor.process(
      key = VolumeKey.DOWN,
      action = Action.DOWN,
      repeatCount = 0,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_0,
    )

    // rotate to ROTATION_90 before releasing the button
    val upOutcome = processor.process(
      key = VolumeKey.DOWN,
      action = Action.UP,
      repeatCount = 0,
      isCanceled = false,
      config = config,
      rotation = DisplayRotation.ROTATION_90,
    )
    assertEquals(Outcome.ConsumeAndStopRepeat(VolumeKey.DOWN), upOutcome)
  }

  @Test
  fun masterDisabled_passesThroughEvenInSwappedRotation() {
    val processor = VolumeKeyProcessor()
    val config = ControlsConfig.defaultMovink11().copy(enabled = false)

    assertFalse(config.shouldSwap(DisplayRotation.ROTATION_0))
    assertEquals(
      Outcome.PassThrough,
      processor.process(
        key = VolumeKey.UP,
        action = Action.DOWN,
        repeatCount = 0,
        isCanceled = false,
        config = config,
        rotation = DisplayRotation.ROTATION_0,
      ),
    )
  }

  @Test
  fun customRotationRules_respected() {
    val config = ControlsConfig(
      enabled = true,
      rotationRules = mapOf(
        DisplayRotation.ROTATION_0 to VolumeRule.NORMAL,
        DisplayRotation.ROTATION_90 to VolumeRule.SWAP_UP_DOWN,
        DisplayRotation.ROTATION_180 to VolumeRule.NORMAL,
        DisplayRotation.ROTATION_270 to VolumeRule.NORMAL,
      ),
    )
    assertFalse(config.shouldSwap(DisplayRotation.ROTATION_0))
    assertTrue(config.shouldSwap(DisplayRotation.ROTATION_90))
  }
}
