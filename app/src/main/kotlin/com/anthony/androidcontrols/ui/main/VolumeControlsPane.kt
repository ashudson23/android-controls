package com.anthony.androidcontrols.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anthony.androidcontrols.model.ControlsConfig
import com.anthony.androidcontrols.model.DisplayRotation
import com.anthony.androidcontrols.model.VolumeRule

@Composable
internal fun VolumeControlsPane(
  config: ControlsConfig,
  isServiceActive: Boolean,
  currentRotation: DisplayRotation,
  onOpenAccessibilitySettings: () -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
  onToggleRotationSwap: (DisplayRotation) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 760.dp)
        .fillMaxWidth()
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      ServiceStatusCard(
        isServiceActive = isServiceActive,
        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
      )

      MasterControlsCard(
        config = config,
        onToggleEnabled = onToggleEnabled,
      )

      RotationRulesCard(
        config = config,
        currentRotation = currentRotation,
        onToggleRotationSwap = onToggleRotationSwap,
      )
    }
  }
}

@Composable
private fun ServiceStatusCard(
  isServiceActive: Boolean,
  onOpenAccessibilitySettings: () -> Unit,
) {
  val containerColor = if (isServiceActive) {
    MaterialTheme.colorScheme.secondaryContainer
  } else {
    MaterialTheme.colorScheme.errorContainer
  }
  val contentColor = if (isServiceActive) {
    MaterialTheme.colorScheme.onSecondaryContainer
  } else {
    MaterialTheme.colorScheme.onErrorContainer
  }

  Card(
    colors = CardDefaults.cardColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = if (isServiceActive) {
          "Accessibility Service Connected"
        } else {
          "Accessibility Service Not Enabled"
        },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = if (isServiceActive) {
          "Hardware volume keys can be remapped."
        } else {
          "Enable \"Android Controls\" in System Accessibility Settings to allow volume button remapping."
        },
        style = MaterialTheme.typography.bodyMedium,
      )
      Button(onClick = onOpenAccessibilitySettings) {
        Text(
          if (isServiceActive) "Manage Accessibility Service" else "Open Accessibility Settings"
        )
      }
    }
  }
}

@Composable
private fun MasterControlsCard(
  config: ControlsConfig,
  onToggleEnabled: (Boolean) -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      Text(
        text = "General",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(12.dp))
      SwitchRow(
        title = "Enable Volume Remapping",
        subtitle = "Pause or resume without turning off the Accessibility Service.",
        checked = config.enabled,
        onCheckedChange = onToggleEnabled,
      )
    }
  }
}

@Composable
private fun RotationRulesCard(
  config: ControlsConfig,
  currentRotation: DisplayRotation,
  onToggleRotationSwap: (DisplayRotation) -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      Text(
        text = "Per-Rotation Volume Rules",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Rotate your tablet to see the active orientation highlighted below, then choose where Volume Up and Down should swap.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(12.dp))

      DisplayRotation.entries.forEachIndexed { index, rotation ->
        if (index > 0) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
        }
        val rule = config.ruleFor(rotation)
        val isCurrent = rotation == currentRotation
        RotationRuleRow(
          rotation = rotation,
          rule = rule,
          isCurrent = isCurrent,
          enabled = config.enabled,
          onToggle = { onToggleRotationSwap(rotation) },
        )
      }
    }
  }
}

@Composable
private fun RotationRuleRow(
  rotation: DisplayRotation,
  rule: VolumeRule,
  isCurrent: Boolean,
  enabled: Boolean,
  onToggle: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(end = 16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = rotation.title,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
        )
        if (isCurrent) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.small,
          ) {
            Text(
              text = "Current",
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }
      Text(
        text = "${rotation.description} · ${rule.label}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Switch(
      checked = rule == VolumeRule.SWAP_UP_DOWN,
      enabled = enabled,
      onCheckedChange = { onToggle() },
    )
  }
}

@Composable
internal fun SwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(end = 16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
