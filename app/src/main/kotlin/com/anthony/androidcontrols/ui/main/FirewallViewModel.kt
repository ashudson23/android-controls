package com.anthony.androidcontrols.ui.main

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anthony.androidcontrols.data.FirewallRepository
import com.anthony.androidcontrols.model.AppNetworkRule
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.InstalledAppInfo
import com.anthony.androidcontrols.model.NetworkType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel managing installed app inventory and per-app firewall preferences.
 */
class FirewallViewModel(
  private val repository: FirewallRepository,
  private val appContext: Context,
) : ViewModel() {

  val config: StateFlow<FirewallConfig> = repository.config
  val isVpnRunning: StateFlow<Boolean> = repository.isVpnRunning
  val activeNetworkType: StateFlow<NetworkType> = repository.activeNetworkType

  private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
  val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

  private val _isLoadingApps = MutableStateFlow(true)
  val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  init {
    refreshInstalledApps()
  }

  fun refreshInstalledApps() {
    viewModelScope.launch {
      _isLoadingApps.value = true
      _installedApps.value = repository.loadInstalledApps(appContext)
      _isLoadingApps.value = false
    }
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun setFirewallEnabled(enabled: Boolean) {
    repository.setEnabled(enabled)
  }

  fun setShowSystemApps(show: Boolean) {
    repository.setShowSystemApps(show)
  }

  fun setAllowWifi(packageName: String, allow: Boolean) {
    val current = repository.config.value.ruleFor(packageName)
    repository.setAppRule(packageName, current.copy(allowWifi = allow))
  }

  fun setAllowMobile(packageName: String, allow: Boolean) {
    val current = repository.config.value.ruleFor(packageName)
    repository.setAppRule(packageName, current.copy(allowMobile = allow))
  }

  fun getRule(packageName: String): AppNetworkRule =
    repository.config.value.ruleFor(packageName)
}
