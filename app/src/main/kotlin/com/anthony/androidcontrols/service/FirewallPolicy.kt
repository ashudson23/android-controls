package com.anthony.androidcontrols.service

import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.NetworkType

/**
 * Pure policy helper deciding which packages should be routed into the local sinkhole VPN
 * and which should remain hidden from the app list.
 */
object FirewallPolicy {

  private val excludedSystemPackages: Set<String> = setOf(
    "com.google.android.apps.kids.familylinkhelper",
    "com.google.android.gms.supervision",
    "com.google.android.gms",
    "com.google.android.gsf",
  )

  fun isHiddenFromUi(packageName: String, ownPackageName: String): Boolean =
    packageName == ownPackageName || packageName in excludedSystemPackages

  /**
   * Returns the package names that must be routed into the sinkhole VPN via
   * `addAllowedApplication` so they are blocked on [activeNetwork].
   *
   * Any app not in this set (including newly installed apps and protected system packages)
   * bypasses the VPN automatically
   */
  fun computeBlockedPackages(
    installedPackages: Collection<String>,
    config: FirewallConfig,
    activeNetwork: NetworkType,
    ownPackageName: String,
  ): Set<String> {
    if (!config.enabled) return emptySet()

    val blocked = LinkedHashSet<String>()
    for (pkg in installedPackages) {
      if (pkg == ownPackageName || pkg in excludedSystemPackages) continue
      if (!config.ruleFor(pkg).isAllowed(activeNetwork)) {
        blocked.add(pkg)
      }
    }
    return blocked
  }
}
