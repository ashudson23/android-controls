package com.anthony.androidcontrols.service

import com.anthony.androidcontrols.model.AppNetworkRule
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirewallPolicyTest {

  private val ownPkg = "com.anthony.androidcontrols"

  @Test
  fun defaultConfig_blocksNothingIncludingNewlyInstalledApps() {
    val installed = listOf("com.example.browser", "com.example.game")
    val blocked = FirewallPolicy.computeBlockedPackages(
      installedPackages = installed,
      config = FirewallConfig(enabled = true),
      activeNetwork = NetworkType.WIFI,
      ownPackageName = ownPkg,
    )

    assertEquals(emptySet<String>(), blocked)
  }

  @Test
  fun blockedOnWifi_routedToSinkholeOnWifi_butNotOnMobile() {
    val installed = listOf("com.example.browser", "com.example.game")
    val config = FirewallConfig(
      enabled = true,
      appRules = mapOf(
        "com.example.browser" to AppNetworkRule(allowWifi = false, allowMobile = true),
      ),
    )

    val wifiBlocked = FirewallPolicy.computeBlockedPackages(
      installedPackages = installed,
      config = config,
      activeNetwork = NetworkType.WIFI,
      ownPackageName = ownPkg,
    )
    assertEquals(setOf("com.example.browser"), wifiBlocked)

    val mobileBlocked = FirewallPolicy.computeBlockedPackages(
      installedPackages = installed,
      config = config,
      activeNetwork = NetworkType.MOBILE,
      ownPackageName = ownPkg,
    )
    assertEquals(emptySet<String>(), mobileBlocked)
  }

  @Test
  fun protectedPackages_areHiddenFromUiAndNeverBlocked() {
    val protectedPackages = listOf(
      "com.google.android.apps.kids.familylinkhelper",
      "com.google.android.gms.supervision",
      "com.google.android.gms",
      "com.google.android.gsf",
      ownPkg,
    )
    val config = FirewallConfig(
      enabled = true,
      appRules = protectedPackages.associateWith {
        AppNetworkRule(allowWifi = false, allowMobile = false)
      },
    )

    val blocked = FirewallPolicy.computeBlockedPackages(
      installedPackages = protectedPackages,
      config = config,
      activeNetwork = NetworkType.WIFI,
      ownPackageName = ownPkg,
    )

    protectedPackages.forEach { pkg ->
      assertTrue(FirewallPolicy.isHiddenFromUi(pkg, ownPkg))
    }
    assertEquals(emptySet<String>(), blocked)
    assertFalse(FirewallPolicy.isHiddenFromUi("com.example.game", ownPkg))
  }
}
