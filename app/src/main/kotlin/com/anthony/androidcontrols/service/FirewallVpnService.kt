package com.anthony.androidcontrols.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import androidx.core.content.ContextCompat
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.anthony.androidcontrols.MainActivity
import com.anthony.androidcontrols.R
import com.anthony.androidcontrols.data.FirewallRepository
import com.anthony.androidcontrols.model.NetworkType
import java.io.FileInputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Local sinkhole VPN service that routes only explicitly blocked apps into a sinkhole tunnel
 * via [VpnService.Builder.addAllowedApplication], so all other apps (including newly installed
 * ones) bypass the VPN directly.
 */
class FirewallVpnService : VpnService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private lateinit var repository: FirewallRepository
  private lateinit var connectivityManager: ConnectivityManager

  private val tunnelLock = Any()
  private var tunnelInterface: ParcelFileDescriptor? = null
  private var drainThread: Thread? = null
  private var observerJob: Job? = null
  private var networkCallbackRegistered = false
  private var packageReceiverRegistered = false

  private val packageReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      serviceScope.launch {
        if (repository.config.value.enabled) {
          rebuildTunnel()
        }
      }
    }
  }

  private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      updateActiveNetworkAndRebuild()
    }

    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
      updateActiveNetworkAndRebuild(networkCapabilities)
    }

    override fun onLost(network: Network) {
      updateActiveNetworkAndRebuild()
    }
  }

  override fun onCreate() {
    super.onCreate()
    repository = FirewallRepository.getInstance(this)
    connectivityManager = getSystemService(ConnectivityManager::class.java)
    ensureNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopFirewall()
      return START_NOT_STICKY
    }

    if (!repository.config.value.enabled) {
      repository.setEnabled(true)
    }
    startAsForeground()
    registerNetworkObserver()
    registerPackageObserver()
    startConfigObserver()
    updateActiveNetworkAndRebuild()
    return START_STICKY
  }

  override fun onRevoke() {
    if (::repository.isInitialized) {
      repository.setEnabled(false)
    }
    stopFirewall()
    super.onRevoke()
  }

  override fun onDestroy() {
    teardownTunnel()
    unregisterNetworkObserver()
    unregisterPackageObserver()
    observerJob?.cancel()
    serviceScope.cancel()
    if (::repository.isInitialized) {
      repository.setVpnRunning(false)
    }
    super.onDestroy()
  }

  private fun startAsForeground() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun buildNotification(): Notification {
    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return Notification.Builder(this, CHANNEL_ID)
      .setContentTitle(getString(R.string.firewall_service_label))
      .setContentText("Per-app network rules active")
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentIntent(openIntent)
      .setOngoing(true)
      .build()
  }

  private fun ensureNotificationChannel() {
    val nm = getSystemService(NotificationManager::class.java)
    if (nm.getNotificationChannel(CHANNEL_ID) == null) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.firewall_service_label),
        NotificationManager.IMPORTANCE_LOW,
      )
      nm.createNotificationChannel(channel)
    }
  }

  private fun registerNetworkObserver() {
    if (networkCallbackRegistered) return
    runCatching {
      connectivityManager.registerDefaultNetworkCallback(networkCallback)
      networkCallbackRegistered = true
    }
  }

  private fun unregisterNetworkObserver() {
    if (!networkCallbackRegistered) return
    runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
    networkCallbackRegistered = false
  }

  private fun registerPackageObserver() {
    if (packageReceiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(Intent.ACTION_PACKAGE_ADDED)
      addAction(Intent.ACTION_PACKAGE_REMOVED)
      addDataScheme("package")
    }
    runCatching {
      ContextCompat.registerReceiver(
        this,
        packageReceiver,
        filter,
        ContextCompat.RECEIVER_EXPORTED,
      )
      packageReceiverRegistered = true
    }
  }

  private fun unregisterPackageObserver() {
    if (!packageReceiverRegistered) return
    runCatching { unregisterReceiver(packageReceiver) }
    packageReceiverRegistered = false
  }

  private fun startConfigObserver() {
    if (observerJob != null) return
    observerJob = serviceScope.launch {
      repository.config.collectLatest { config ->
          if (!config.enabled) {
            stopFirewall()
          } else {
            rebuildTunnel()
          }
        }
    }
  }

  private fun updateActiveNetworkAndRebuild(explicitCaps: NetworkCapabilities? = null) {
    val caps = explicitCaps
      ?: connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
    val networkType = classifyNetwork(caps)
    val changed = repository.activeNetworkType.value != networkType
    repository.setActiveNetworkType(networkType)
    if (changed || tunnelInterface == null) {
      serviceScope.launch {
        if (repository.config.value.enabled) {
          rebuildTunnel()
        }
      }
    }
  }

  private fun classifyNetwork(caps: NetworkCapabilities?): NetworkType {
    if (caps == null) return NetworkType.WIFI
    val isMobile = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    val isUnmeteredWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    return when {
      isUnmeteredWifi -> NetworkType.WIFI
      isMobile || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ->
        NetworkType.MOBILE
      else -> NetworkType.WIFI
    }
  }

  private fun rebuildTunnel() {
    val config = repository.config.value
    if (!config.enabled) return

    val installedNames = getInstalledPackageNames()
    val blockedPackages = FirewallPolicy.computeBlockedPackages(
      installedPackages = installedNames,
      config = config,
      activeNetwork = repository.activeNetworkType.value,
      ownPackageName = packageName,
    )

    val builder = Builder()
      .setSession(getString(R.string.firewall_service_label))
      .setMtu(1500)
      .setBlocking(true)
      .addAddress("10.120.0.2", 32)
      .addAddress("fd00:120::2", 128)

    var appliedBlockedCount = 0
    for (pkg in blockedPackages) {
      if (runCatching { builder.addAllowedApplication(pkg) }.isSuccess) {
        appliedBlockedCount++
      }
    }

    // Only capture default routes & DNS when at least one blocked package is attached;
    // with 0 allowed apps in Builder, Android would otherwise route all apps through the VPN.
    if (appliedBlockedCount > 0) {
      builder
        .addRoute("0.0.0.0", 0)
        .addDnsServer("10.120.0.1")
        .addRoute("::", 0)
    } else {
      runCatching { builder.addAllowedApplication(packageName) }
    }

    val newTunnel = runCatching { builder.establish() }.getOrNull()
    if (newTunnel == null) {
      repository.setVpnRunning(false)
      return
    }

    synchronized(tunnelLock) {
      val oldTunnel = tunnelInterface
      val oldThread = drainThread
      tunnelInterface = newTunnel
      drainThread = Thread(
        { drainPackets(newTunnel) },
        "FirewallTunnelDrain",
      ).apply {
        isDaemon = true
        start()
      }
      runCatching { oldTunnel?.close() }
      oldThread?.interrupt()
    }
    repository.setVpnRunning(true)
  }

  private fun drainPackets(pfd: ParcelFileDescriptor) {
    val buffer = ByteArray(4096)
    try {
      FileInputStream(pfd.fileDescriptor).use { input ->
        while (!Thread.currentThread().isInterrupted) {
          val read = input.read(buffer)
          if (read < 0) break
        }
      }
    } catch (_: IOException) {
      // Expected when the tunnel closed during rebuild / shutdown
    }
  }

  private fun getInstalledPackageNames(): List<String> {
    val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.getInstalledPackages(PackageManagerFlagsCompat.zero)
    } else {
      @Suppress("DEPRECATION")
      packageManager.getInstalledPackages(0)
    }
    return packages.map { it.packageName }
  }

  private fun stopFirewall() {
    teardownTunnel()
    unregisterNetworkObserver()
    unregisterPackageObserver()
    if (::repository.isInitialized) {
      repository.setVpnRunning(false)
    }
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun teardownTunnel() {
    synchronized(tunnelLock) {
      runCatching { tunnelInterface?.close() }
      tunnelInterface = null
      drainThread?.interrupt()
      drainThread = null
    }
  }

  private object PackageManagerFlagsCompat {
    val zero: android.content.pm.PackageManager.PackageInfoFlags
      get() = android.content.pm.PackageManager.PackageInfoFlags.of(0L)
  }

  companion object {
    const val ACTION_START = "com.anthony.androidcontrols.action.START_FIREWALL"
    const val ACTION_STOP = "com.anthony.androidcontrols.action.STOP_FIREWALL"
    private const val CHANNEL_ID = "firewall_vpn"
    private const val NOTIFICATION_ID = 4101

    fun startIntent(context: Context): Intent =
      Intent(context, FirewallVpnService::class.java).setAction(ACTION_START)

    fun stopIntent(context: Context): Intent =
      Intent(context, FirewallVpnService::class.java).setAction(ACTION_STOP)
  }
}
