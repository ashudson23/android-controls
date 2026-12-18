package com.anthony.androidcontrols.ui.main

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anthony.androidcontrols.R
import com.anthony.androidcontrols.data.ControlsRepository
import com.anthony.androidcontrols.data.FirewallRepository
import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.InstalledAppInfo
import com.anthony.androidcontrols.model.NetworkType
import com.anthony.androidcontrols.service.FirewallVpnService
import com.anthony.androidcontrols.ui.theme.AndroidControlsTheme

enum class ControlsSection(val title: String, val subtitle: String) {
  VOLUME("Volume Controls", "Orientation-aware buttons"),
  FIREWALL("App Firewall", "Wi-Fi & mobile access"),
}

@Composable
fun MainScreen(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val appContext = context.applicationContext
  val viewModel: MainScreenViewModel = viewModel {
    MainScreenViewModel(
      repository = ControlsRepository.getInstance(appContext),
      appContext = appContext,
    )
  }
  val firewallViewModel: FirewallViewModel = viewModel {
    FirewallViewModel(
      repository = FirewallRepository.getInstance(appContext),
      appContext = appContext,
    )
  }

  val vpnConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      firewallViewModel.setFirewallEnabled(true)
      ContextCompat.startForegroundService(appContext, FirewallVpnService.startIntent(appContext))
    } else {
      firewallViewModel.setFirewallEnabled(false)
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, appContext) {
    val displayManager = appContext.getSystemService(DisplayManager::class.java)
    val updateRotation = {
      val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: 0
      viewModel.updateCurrentRotation(DisplayRotation.fromSurfaceRotation(rotation))
    }
    val listener = object : DisplayManager.DisplayListener {
      override fun onDisplayAdded(displayId: Int) = Unit
      override fun onDisplayRemoved(displayId: Int) = Unit
      override fun onDisplayChanged(displayId: Int) {
        if (displayId == Display.DEFAULT_DISPLAY) updateRotation()
      }
    }
    displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
    updateRotation()
    viewModel.refreshSystemState()

    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemState()
        firewallViewModel.refreshInstalledApps()
        updateRotation()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)

    onDispose {
      displayManager?.unregisterDisplayListener(listener)
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val config by viewModel.config.collectAsStateWithLifecycle()
  val isServiceConnected by viewModel.isServiceConnected.collectAsStateWithLifecycle()
  val isServiceEnabledInSettings by viewModel.isServiceEnabledInSettings.collectAsStateWithLifecycle()
  val currentRotation by viewModel.currentRotation.collectAsStateWithLifecycle()

  val firewallConfig by firewallViewModel.config.collectAsStateWithLifecycle()
  val isVpnRunning by firewallViewModel.isVpnRunning.collectAsStateWithLifecycle()
  val activeNetworkType by firewallViewModel.activeNetworkType.collectAsStateWithLifecycle()
  val installedApps by firewallViewModel.installedApps.collectAsStateWithLifecycle()
  val isLoadingApps by firewallViewModel.isLoadingApps.collectAsStateWithLifecycle()
  val searchQuery by firewallViewModel.searchQuery.collectAsStateWithLifecycle()

  LaunchedEffect(firewallConfig.enabled, isVpnRunning) {
    if (firewallConfig.enabled && !isVpnRunning) {
      if (VpnService.prepare(appContext) == null) {
        ContextCompat.startForegroundService(appContext, FirewallVpnService.startIntent(appContext))
      } else {
        firewallViewModel.setFirewallEnabled(false)
      }
    }
  }

  MainScreenContent(
    config = config,
    isServiceActive = isServiceConnected || isServiceEnabledInSettings,
    currentRotation = currentRotation,
    firewallConfig = firewallConfig,
    isVpnRunning = isVpnRunning,
    activeNetworkType = activeNetworkType,
    installedApps = installedApps,
    isLoadingApps = isLoadingApps,
    searchQuery = searchQuery,
    onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
    onToggleVolumeEnabled = viewModel::setEnabled,
    onToggleRotationSwap = viewModel::toggleRotationSwap,
    onSearchQueryChange = firewallViewModel::setSearchQuery,
    onToggleFirewall = { enable ->
      if (!enable) {
        firewallViewModel.setFirewallEnabled(false)
        appContext.startService(FirewallVpnService.stopIntent(appContext))
      } else {
        val prepareIntent = VpnService.prepare(appContext)
        if (prepareIntent != null) {
          vpnConsentLauncher.launch(prepareIntent)
        } else {
          firewallViewModel.setFirewallEnabled(true)
          ContextCompat.startForegroundService(appContext, FirewallVpnService.startIntent(appContext))
        }
      }
    },
    onToggleShowSystemApps = firewallViewModel::setShowSystemApps,
    onToggleWifi = firewallViewModel::setAllowWifi,
    onToggleMobile = firewallViewModel::setAllowMobile,
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreenContent(
  config: ControlsConfig,
  isServiceActive: Boolean,
  currentRotation: DisplayRotation,
  firewallConfig: FirewallConfig,
  isVpnRunning: Boolean,
  activeNetworkType: NetworkType,
  installedApps: List<InstalledAppInfo>,
  isLoadingApps: Boolean,
  searchQuery: String,
  onOpenAccessibilitySettings: () -> Unit,
  onToggleVolumeEnabled: (Boolean) -> Unit,
  onToggleRotationSwap: (DisplayRotation) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleFirewall: (Boolean) -> Unit,
  onToggleShowSystemApps: (Boolean) -> Unit,
  onToggleWifi: (String, Boolean) -> Unit,
  onToggleMobile: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedSection by rememberSaveable { mutableStateOf(ControlsSection.VOLUME) }

  Scaffold(
    modifier = modifier,
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Text(
            text = stringResource(R.string.app_name),
            fontWeight = FontWeight.SemiBold,
          )
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      val useSidePanel = maxWidth >= 640.dp

      if (useSidePanel) {
        Row(modifier = Modifier.fillMaxSize()) {
          SectionSidePanel(
            selectedSection = selectedSection,
            onSelectSection = { selectedSection = it },
          )
          VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          SectionDetailPane(
            selectedSection = selectedSection,
            config = config,
            isServiceActive = isServiceActive,
            currentRotation = currentRotation,
            firewallConfig = firewallConfig,
            isVpnRunning = isVpnRunning,
            activeNetworkType = activeNetworkType,
            installedApps = installedApps,
            isLoadingApps = isLoadingApps,
            searchQuery = searchQuery,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onToggleVolumeEnabled = onToggleVolumeEnabled,
            onToggleRotationSwap = onToggleRotationSwap,
            onSearchQueryChange = onSearchQueryChange,
            onToggleFirewall = onToggleFirewall,
            onToggleShowSystemApps = onToggleShowSystemApps,
            onToggleWifi = onToggleWifi,
            onToggleMobile = onToggleMobile,
            modifier = Modifier.weight(1f),
          )
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          PrimaryTabRow(
            selectedTabIndex = selectedSection.ordinal,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
          ) {
            ControlsSection.entries.forEach { section ->
              Tab(
                selected = section == selectedSection,
                onClick = { selectedSection = section },
                text = { Text(section.title) },
              )
            }
          }
          SectionDetailPane(
            selectedSection = selectedSection,
            config = config,
            isServiceActive = isServiceActive,
            currentRotation = currentRotation,
            firewallConfig = firewallConfig,
            isVpnRunning = isVpnRunning,
            activeNetworkType = activeNetworkType,
            installedApps = installedApps,
            isLoadingApps = isLoadingApps,
            searchQuery = searchQuery,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onToggleVolumeEnabled = onToggleVolumeEnabled,
            onToggleRotationSwap = onToggleRotationSwap,
            onSearchQueryChange = onSearchQueryChange,
            onToggleFirewall = onToggleFirewall,
            onToggleShowSystemApps = onToggleShowSystemApps,
            onToggleWifi = onToggleWifi,
            onToggleMobile = onToggleMobile,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun SectionSidePanel(
  selectedSection: ControlsSection,
  onSelectSection: (ControlsSection) -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier
      .width(248.dp)
      .fillMaxHeight(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ControlsSection.entries.forEach { section ->
        val selected = section == selectedSection
        Surface(
          selected = selected,
          onClick = { onSelectSection(section) },
          shape = RoundedCornerShape(12.dp),
          color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          },
          contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = section.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            Text(
              text = section.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SectionDetailPane(
  selectedSection: ControlsSection,
  config: ControlsConfig,
  isServiceActive: Boolean,
  currentRotation: DisplayRotation,
  firewallConfig: FirewallConfig,
  isVpnRunning: Boolean,
  activeNetworkType: NetworkType,
  installedApps: List<InstalledAppInfo>,
  isLoadingApps: Boolean,
  searchQuery: String,
  onOpenAccessibilitySettings: () -> Unit,
  onToggleVolumeEnabled: (Boolean) -> Unit,
  onToggleRotationSwap: (DisplayRotation) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleFirewall: (Boolean) -> Unit,
  onToggleShowSystemApps: (Boolean) -> Unit,
  onToggleWifi: (String, Boolean) -> Unit,
  onToggleMobile: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  when (selectedSection) {
    ControlsSection.VOLUME -> VolumeControlsPane(
      config = config,
      isServiceActive = isServiceActive,
      currentRotation = currentRotation,
      onOpenAccessibilitySettings = onOpenAccessibilitySettings,
      onToggleEnabled = onToggleVolumeEnabled,
      onToggleRotationSwap = onToggleRotationSwap,
      modifier = modifier,
    )
    ControlsSection.FIREWALL -> FirewallPane(
      config = firewallConfig,
      isVpnRunning = isVpnRunning,
      activeNetworkType = activeNetworkType,
      apps = installedApps,
      isLoadingApps = isLoadingApps,
      searchQuery = searchQuery,
      onSearchQueryChange = onSearchQueryChange,
      onToggleFirewall = onToggleFirewall,
      onToggleShowSystemApps = onToggleShowSystemApps,
      onToggleWifi = onToggleWifi,
      onToggleMobile = onToggleMobile,
      modifier = modifier,
    )
  }
}

private fun openAccessibilitySettings(context: Context) {
  context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

@Preview(showBackground = true, widthDp = 960, heightDp = 1200)
@Composable
fun MainScreenPreview() {
  AndroidControlsTheme {
    MainScreenContent(
      config = ControlsConfig.defaultMovink11(),
      isServiceActive = true,
      currentRotation = DisplayRotation.ROTATION_0,
      firewallConfig = FirewallConfig(),
      isVpnRunning = false,
      activeNetworkType = NetworkType.WIFI,
      installedApps = listOf(
        InstalledAppInfo(
          packageName = "com.brakefield.painter",
          label = "Infinite Painter",
          versionName = "7.1.3",
          lastUpdatedMillis = 1700000000000L,
          isSystemApp = false,
          hasInternetPermission = true,
        ),
      ),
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
