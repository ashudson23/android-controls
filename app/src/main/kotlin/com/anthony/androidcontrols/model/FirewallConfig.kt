package com.anthony.androidcontrols.model

/**
 * Active network classification used by the firewall VPN.
 */
enum class NetworkType {
  WIFI,
  MOBILE,
}

/**
 * Per-app network access rule. Defaults to allowed on both Wi-Fi and mobile/metered networks.
 */
data class AppNetworkRule(
  val allowWifi: Boolean = true,
  val allowMobile: Boolean = true,
) {
  fun isAllowed(networkType: NetworkType): Boolean = when (networkType) {
    NetworkType.WIFI -> allowWifi
    NetworkType.MOBILE -> allowMobile
  }

  val isDefault: Boolean
    get() = allowWifi && allowMobile
}

/**
 * Persistent configuration for the local VPN app firewall.
 */
data class FirewallConfig(
  val enabled: Boolean = false,
  val showSystemApps: Boolean = false,
  val appRules: Map<String, AppNetworkRule> = emptyMap(),
) {
  fun ruleFor(packageName: String): AppNetworkRule =
    appRules[packageName] ?: AppNetworkRule()
}

/**
 * Lightweight descriptor of an installed application shown in the firewall list.
 */
data class InstalledAppInfo(
  val packageName: String,
  val label: String,
  val versionName: String,
  val lastUpdatedMillis: Long,
  val isSystemApp: Boolean,
  val hasInternetPermission: Boolean,
)
