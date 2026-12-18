package com.anthony.androidcontrols.ui.main

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anthony.androidcontrols.model.AppNetworkRule
import com.anthony.androidcontrols.model.FirewallConfig
import com.anthony.androidcontrols.model.InstalledAppInfo
import com.anthony.androidcontrols.model.NetworkType
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AppIconCache {
  private val cache = ConcurrentHashMap<String, ImageBitmap>()

  suspend fun load(context: Context, packageName: String): ImageBitmap? {
    cache[packageName]?.let { return it }
    return withContext(Dispatchers.IO) {
      val drawable = runCatching {
        context.packageManager.getApplicationIcon(packageName)
      }.getOrNull() ?: return@withContext null

      val bitmap = drawableToBitmap(drawable).asImageBitmap()
      cache[packageName] = bitmap
      bitmap
    }
  }

  private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
      return drawable.bitmap
    }
    val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
    val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
  }
}

@Composable
internal fun FirewallPane(
  config: FirewallConfig,
  isVpnRunning: Boolean,
  activeNetworkType: NetworkType,
  apps: List<InstalledAppInfo>,
  isLoadingApps: Boolean,
  searchQuery: String,
  onSearchQueryChange: (String) -> Unit,
  onToggleFirewall: (Boolean) -> Unit,
  onToggleShowSystemApps: (Boolean) -> Unit,
  onToggleWifi: (String, Boolean) -> Unit,
  onToggleMobile: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val visibleApps = remember(apps, config.showSystemApps, searchQuery) {
    val q = searchQuery.trim()
    apps.filter { app ->
      val matchesSystemFilter = config.showSystemApps || !app.isSystemApp
      val matchesQuery = q.isEmpty() ||
        app.label.contains(q, ignoreCase = true) ||
        app.packageName.contains(q, ignoreCase = true)
      matchesSystemFilter && matchesQuery
    }
  }

  val blockedCount = remember(visibleApps, config.appRules) {
    visibleApps.count { app ->
      val rule = config.ruleFor(app.packageName)
      !rule.allowWifi || !rule.allowMobile
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "firewall_header") {
        FirewallHeaderCard(
          enabled = config.enabled,
          isVpnRunning = isVpnRunning,
          activeNetworkType = activeNetworkType,
          onToggleFirewall = onToggleFirewall,
        )
      }

      item(key = "firewall_filters") {
        FirewallFilterCard(
          searchQuery = searchQuery,
          showSystemApps = config.showSystemApps,
          visibleCount = visibleApps.size,
          blockedCount = blockedCount,
          onSearchQueryChange = onSearchQueryChange,
          onToggleShowSystemApps = onToggleShowSystemApps,
        )
      }

      if (isLoadingApps) {
        item(key = "loading") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 32.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }
      } else if (visibleApps.isEmpty()) {
        item(key = "empty") {
          Card(
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "No matching apps found.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
      } else {
        items(
          items = visibleApps,
          key = { app -> app.packageName },
        ) { app ->
          val rule = config.ruleFor(app.packageName)
          AppFirewallRow(
            app = app,
            rule = rule,
            onToggleWifi = { allow -> onToggleWifi(app.packageName, allow) },
            onToggleMobile = { allow -> onToggleMobile(app.packageName, allow) },
          )
        }
      }
    }
  }
}

@Composable
private fun FirewallHeaderCard(
  enabled: Boolean,
  isVpnRunning: Boolean,
  activeNetworkType: NetworkType,
  onToggleFirewall: (Boolean) -> Unit,
) {
  val networkLabel = when (activeNetworkType) {
    NetworkType.WIFI -> "Wi-Fi"
    NetworkType.MOBILE -> "Mobile / Metered"
  }
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      SwitchRow(
        title = "Enable App Firewall",
        subtitle = if (enabled && isVpnRunning) {
          "VPN active ($networkLabel). Blocked apps cannot access the network once they're restarted."
        } else if (enabled) {
          "Starting local VPN firewall..."
        } else {
          "Uses a local VPN to block selected apps on Wi-Fi or mobile data."
        },
        checked = enabled,
        onCheckedChange = onToggleFirewall,
      )
    }
  }
}

@Composable
private fun FirewallFilterCard(
  searchQuery: String,
  showSystemApps: Boolean,
  visibleCount: Int,
  blockedCount: Int,
  onSearchQueryChange: (String) -> Unit,
  onToggleShowSystemApps: (Boolean) -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        singleLine = true,
        label = { Text("Search apps or package name") },
        modifier = Modifier.fillMaxWidth(),
      )
      SwitchRow(
        title = "Show system apps",
        subtitle = "$visibleCount apps shown · $blockedCount with restrictions",
        checked = showSystemApps,
        onCheckedChange = onToggleShowSystemApps,
      )
    }
  }
}

@Composable
private fun AppFirewallRow(
  app: InstalledAppInfo,
  rule: AppNetworkRule,
  onToggleWifi: (Boolean) -> Unit,
  onToggleMobile: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val updatedText = remember(app.lastUpdatedMillis) {
    if (app.lastUpdatedMillis > 0L) {
      DateFormat.getMediumDateFormat(context).format(Date(app.lastUpdatedMillis))
    } else {
      ""
    }
  }
  val metadataParts = remember(app, updatedText) {
    buildList {
      if (app.versionName.isNotBlank()) add("v${app.versionName}")
      if (updatedText.isNotBlank()) add("Updated $updatedText")
      if (app.isSystemApp) add("System")
      if (!app.hasInternetPermission) add("No network permission")
    }.joinToString(" · ")
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      AppIconView(packageName = app.packageName)

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = app.label,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (metadataParts.isNotEmpty()) {
          Text(
            text = metadataParts,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.width(4.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CompactNetworkToggle(
          label = "Wi-Fi",
          allowed = rule.allowWifi,
          onToggle = onToggleWifi,
        )
        CompactNetworkToggle(
          label = "Mobile",
          allowed = rule.allowMobile,
          onToggle = onToggleMobile,
        )
      }
    }
  }
}

@Composable
private fun CompactNetworkToggle(
  label: String,
  allowed: Boolean,
  onToggle: (Boolean) -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (allowed) {
        MaterialTheme.colorScheme.onSurfaceVariant
      } else {
        MaterialTheme.colorScheme.error
      },
    )
    Switch(
      checked = allowed,
      onCheckedChange = onToggle,
    )
  }
}

@Composable
private fun AppIconView(packageName: String) {
  val context = LocalContext.current
  val iconBitmap by produceState<ImageBitmap?>(initialValue = null, packageName) {
    value = AppIconCache.load(context.applicationContext, packageName)
  }

  val loaded = iconBitmap
  if (loaded != null) {
    Image(
      bitmap = loaded,
      contentDescription = null,
      modifier = Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(8.dp)),
    )
  } else {
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier.size(40.dp),
    ) {}
  }
}
