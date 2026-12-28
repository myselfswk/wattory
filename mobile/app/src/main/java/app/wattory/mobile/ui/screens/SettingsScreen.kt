package app.wattory.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryBrandMark
import app.wattory.mobile.ui.components.WattoryChoiceChip
import app.wattory.mobile.ui.components.WattorySwitch
import app.wattory.mobile.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    state: WattoryUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenChargingScreen: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenWidgets: () -> Unit = {},
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WattoryBrandMark(size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("More & Settings", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Appearance, tools, alerts, and local history",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Appearance Card with high-contrast chips
        item {
            SectionCard {
                Text("Theme", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        WattoryChoiceChip(
                            selected = state.themeMode == mode,
                            label = mode.name,
                            onClick = { onThemeChange(mode) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // High-contrast Toggle Switches Card
        item {
            SectionCard {
                Text("Monitoring", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Background Monitoring",
                    subtitle = "Keep tracking charging and drain in the background",
                    checked = state.continuousMonitoringEnabled,
                    onCheckedChange = onToggleMonitoring,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                SettingToggleRow(
                    title = "Sample Data Preview",
                    subtitle = "Preview screens with sample charging and capacity data",
                    checked = state.demoModeEnabled,
                    onCheckedChange = onToggleDemoMode,
                )
            }
        }

        // Tools & Features Grid
        item {
            SectionCard {
                Text("Features & Tools", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenAlerts,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Alerts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onOpenChargingScreen,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Charging AOD", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenWidgets,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Home Widgets", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onOpenUsage,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("App Usage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Battery & Sensor Info", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Local Data Card
        item {
            SectionCard {
                Text("History & Storage", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "All battery history is stored locally on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onClearHistory,
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Clear Saved History (${state.recentSamples.size} samples)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        WattorySwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
