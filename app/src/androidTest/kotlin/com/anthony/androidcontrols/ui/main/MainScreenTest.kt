package com.anthony.androidcontrols.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.NetworkType
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      MainScreenContent(
        config = ControlsConfig.defaultMovink11(),
        isServiceActive = true,
        currentRotation = DisplayRotation.ROTATION_0,
        firewallConfig = FirewallConfig(),
        isVpnRunning = false,
        activeNetworkType = NetworkType.WIFI,
        installedApps = emptyList(),
        isLoadingApps = false,
        searchQuery = "",
        onOpenAccessibilitySettings = {},
        onToggleVolumeEnabled = {},
        onToggleRotationSwap = {},
        onSearchQueryChange = {},
        onToggleFirewall = {},
        onToggleShowSystemApps = {},
        onToggleWifi = { _, _ -> },
        onToggleMobile = { _, _ -> },
      )
    }
  }

  @Test
  fun sectionsAndVolumeControls_areDisplayed() {
    composeTestRule.onNodeWithText("Volume Controls").assertExists()
    composeTestRule.onNodeWithText("App Firewall").assertExists()
    composeTestRule.onNodeWithText("Accessibility Service Connected").assertExists()
    composeTestRule.onNodeWithText("Per-Rotation Volume Rules").assertExists()
  }
}
