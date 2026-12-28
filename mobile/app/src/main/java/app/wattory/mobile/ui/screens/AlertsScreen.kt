package app.wattory.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattorySwitch

@Composable
fun AlertsScreen(
    state: WattoryUiState,
    onToggleQuietHours: (Boolean) -> Unit,
    onToggleRule: (String) -> Unit,
    onUpdateThreshold: (String, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val tempSupported = state.snapshot?.capabilities?.supportsTemperature == true

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Battery Alerts", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Get notified at custom charge levels and temperatures",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Quiet Hours (22:00 – 07:00)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Mute battery alerts overnight",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    WattorySwitch(
                        checked = state.quietHoursEnabled,
                        onCheckedChange = onToggleQuietHours,
                    )
                }
            }
        }

        item {
            SectionCard {
                state.alertRules.forEachIndexed { idx, rule ->
                    val enabledByCapability = !rule.requiresTemperatureSupport || tempSupported
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text =
                                        if (enabledByCapability) {
                                            rule.thresholdText
                                        } else {
                                            "Temperature sensor not available"
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            WattorySwitch(
                                checked = rule.enabled && enabledByCapability,
                                enabled = enabledByCapability,
                                onCheckedChange = { onToggleRule(rule.id) },
                            )
                        }
                        if (rule.adjustable && rule.enabled && enabledByCapability) {
                            Slider(
                                value = rule.thresholdValue,
                                onValueChange = { onUpdateThreshold(rule.id, it) },
                                valueRange = rule.minRange..rule.maxRange,
                            )
                        }
                    }
                    if (idx < state.alertRules.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
    }
}
