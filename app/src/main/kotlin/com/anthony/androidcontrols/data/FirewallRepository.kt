package com.anthony.androidcontrols.data

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.anthony.androidcontrols.model.AppNetworkRule
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.InstalledAppInfo
import com.anthony.androidcontrols.model.NetworkType
import com.anthony.androidcontrols.service.FirewallPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Process-wide repository managing per-app firewall preferences and live VPN state.
 */
class FirewallRepository(private val prefs: SharedPreferences) {

  private val _config = MutableStateFlow(loadConfig())
  val config: StateFlow<FirewallConfig> = _config.asStateFlow()

  private val _isVpnRunning = MutableStateFlow(false)
  val isVpnRunning: StateFlow<Boolean> = _isVpnRunning.asStateFlow()

  private val _activeNetworkType = MutableStateFlow(NetworkType.WIFI)
  val activeNetworkType: StateFlow<NetworkType> = _activeNetworkType.asStateFlow()

  fun setEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    _config.update { it.copy(enabled = enabled) }
  }

  fun setShowSystemApps(show: Boolean) {
    prefs.edit().putBoolean(KEY_SHOW_SYSTEM_APPS, show).apply()
    _config.update { it.copy(showSystemApps = show) }
  }

  fun setAppRule(packageName: String, rule: AppNetworkRule) {
    val prefKey = ruleKey(packageName)
    prefs.edit().apply {
      if (rule.isDefault) {
        remove(prefKey)
      } else {
        putString(prefKey, "${if (rule.allowWifi) 1 else 0}:${if (rule.allowMobile) 1 else 0}")
      }
      apply()
    }
    _config.update { current ->
      val updatedRules = if (rule.isDefault) {
        current.appRules - packageName
      } else {
        current.appRules + (packageName to rule)
      }
      current.copy(appRules = updatedRules)
    }
  }

  fun setVpnRunning(running: Boolean) {
    _isVpnRunning.value = running
  }

  fun setActiveNetworkType(networkType: NetworkType) {
    _activeNetworkType.value = networkType
  }

  suspend fun loadInstalledApps(context: Context): List<InstalledAppInfo> =
    withContext(Dispatchers.IO) {
      val pm = context.packageManager
      val ownPackage = context.packageName
      val packages: List<PackageInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getInstalledPackages(
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
        )
      } else {
        @Suppress("DEPRECATION")
        pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
      }

      packages.mapNotNull { pkgInfo ->
        val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
        val pkgName = pkgInfo.packageName
        if (FirewallPolicy.isHiddenFromUi(pkgName, ownPackage)) {
          return@mapNotNull null
        }

        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val hasInternet = pkgInfo.requestedPermissions
          ?.any { it == Manifest.permission.INTERNET } == true
        val label = runCatching { appInfo.loadLabel(pm).toString() }
          .getOrDefault(pkgName)
          .ifBlank { pkgName }

        InstalledAppInfo(
          packageName = pkgName,
          label = label,
          versionName = pkgInfo.versionName ?: "",
          lastUpdatedMillis = pkgInfo.lastUpdateTime,
          isSystemApp = isSystem,
          hasInternetPermission = hasInternet,
        )
      }.sortedWith(
        compareBy<InstalledAppInfo> { it.isSystemApp }
          .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
          .thenBy { it.packageName }
      )
    }

  private fun loadConfig(): FirewallConfig {
    val rules = mutableMapOf<String, AppNetworkRule>()
    prefs.all.forEach { (key, value) ->
      if (key.startsWith(RULE_KEY_PREFIX) && value is String) {
        val pkg = key.removePrefix(RULE_KEY_PREFIX)
        val parts = value.split(':')
        if (parts.size == 2) {
          val allowWifi = parts[0] == "1"
          val allowMobile = parts[1] == "1"
          val rule = AppNetworkRule(allowWifi = allowWifi, allowMobile = allowMobile)
          if (!rule.isDefault) {
            rules[pkg] = rule
          }
        }
      }
    }
    return FirewallConfig(
      enabled = prefs.getBoolean(KEY_ENABLED, false),
      showSystemApps = prefs.getBoolean(KEY_SHOW_SYSTEM_APPS, false),
      appRules = rules,
    )
  }

  private fun ruleKey(packageName: String): String = "$RULE_KEY_PREFIX$packageName"

  companion object {
    private const val PREFS_NAME = "android_controls_firewall_prefs"
    private const val KEY_ENABLED = "firewall_enabled"
    private const val KEY_SHOW_SYSTEM_APPS = "show_system_apps"
    private const val RULE_KEY_PREFIX = "rule_"

    @Volatile private var instance: FirewallRepository? = null

    fun getInstance(context: Context): FirewallRepository =
      instance ?: synchronized(this) {
        instance ?: FirewallRepository(
          context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ).also { instance = it }
      }
  }
}
