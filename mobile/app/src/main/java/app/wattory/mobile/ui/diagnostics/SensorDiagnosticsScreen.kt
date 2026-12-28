package app.wattory.mobile.ui.diagnostics

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.TimeFormatters
import app.wattory.mobile.ui.components.WattorySwitch
import app.wattory.mobile.ui.theme.LocalWattoryColors
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun SensorDiagnosticsScreen(
    state: DiagnosticsUiState,
    onRefresh: () -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val notificationLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) {
                onToggleMonitoring(true)
            }
        }

    var showTechnicalValues by remember { mutableStateOf(false) }
    val snapshot = state.snapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Battery & Sensor Info",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Hardware details and live sensor support",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                FilledTonalButton(onClick = onRefresh) {
                    Text("Refresh")
                }
            }
        }

        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Monitoring",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "${state.storedSampleCount} samples • ${state.storedSessionCount} sessions saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    WattorySwitch(
                        checked = state.continuousMonitoringEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted =
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onToggleMonitoring(true)
                                } else {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onToggleMonitoring(enable)
                            }
                        },
                    )
                }
            }
        }

        if (state.isLoading || snapshot == null) {
            item {
                SectionCard {
                    Text(
                        text = "Reading battery sensors...",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else if (!snapshot.isPresent) {
            item {
                SectionCard {
                    Text(
                        text = "No Battery Detected",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "This device did not report an installed battery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(onClick = onRefresh) {
                        Text("Check Again")
                    }
                }
            }
        } else {
            item { HardwareOverviewCard(snapshot) }
            item { LiveReadingsCard(snapshot) }
            item { SensorSupportCard(snapshot) }
            if (snapshot.rawReadings.isNotEmpty()) {
                item {
                    TechnicalDetailsAccordion(
                        rawReadings = snapshot.rawReadings,
                        expanded = showTechnicalValues,
                        onToggle = { showTechnicalValues = !showTechnicalValues },
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareOverviewCard(snapshot: BatterySnapshot) {
    SectionCard {
        Text("Battery Hardware", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        InfoRow("Status", snapshot.state.name)
        InfoRow(
            "Power Source",
            when (snapshot.sourceKind.name) {
                "Ac" -> "AC Charger"
                "Usb" -> "USB Port"
                "Wireless" -> "Wireless Pad"
                "Battery" -> "On Battery"
                else -> snapshot.sourceKind.name
            },
        )
        InfoRow("Battery Type", snapshot.rawReadings["Battery Technology"] ?: "Li-ion")
        InfoRow("Condition", snapshot.rawReadings["System Health"] ?: "Good")
        InfoRow(
            label = "Rated Capacity",
            value =
                snapshot.chargeDesignAh.value?.let {
                    String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                } ?: "Not reported",
        )
        InfoRow(
            label = "Last Updated",
            value = TimeFormatters.formatShortDateTime(snapshot.collectedAtUtcIso),
            showDivider = false,
        )
    }
}

@Composable
private fun LiveReadingsCard(snapshot: BatterySnapshot) {
    SectionCard {
        Text("Live Sensor Readings", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        InfoRow(
            "Battery Level",
            snapshot.percent.value?.let { String.format(Locale.US, "%.0f%%", it) } ?: "Not available",
        )
        InfoRow(
            "Remaining Charge",
            snapshot.chargeAh.value?.let { String.format(Locale.US, "%,.0f mAh", it * 1000.0) } ?: "Not reported",
        )
        InfoRow(
            "Current Flow",
            snapshot.currentAmps.value?.let {
                val ma = (it * 1000.0).roundToLong()
                val sign = if (ma > 0) "+" else ""
                "$sign$ma mA"
            } ?: "Not reported",
        )
        InfoRow(
            "Power",
            snapshot.powerWatts.value?.let { String.format(Locale.US, "%.2f W", kotlin.math.abs(it)) } ?: "Not reported",
        )
        InfoRow(
            "Voltage",
            snapshot.voltageVolts.value?.let { String.format(Locale.US, "%.2f V (%.0f mV)", it, it * 1000.0) } ?: "Not reported",
        )
        InfoRow(
            "Temperature",
            snapshot.temperatureC.value?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Not reported",
        )
        InfoRow(
            label = "Cycle Count",
            value = snapshot.cycleCount.value?.toString() ?: "Not reported",
            showDivider = false,
        )
    }
}

@Composable
private fun SensorSupportCard(snapshot: BatterySnapshot) {
    val caps = snapshot.capabilities
    SectionCard {
        Text("Sensor Support on This Phone", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        SupportRow("Current Sensor (mA)", caps.supportsCurrent)
        SupportRow("Voltage Sensor (mV)", caps.supportsVoltage)
        SupportRow("Temperature Sensor (°C)", caps.supportsTemperature)
        SupportRow("Battery Capacity (mAh)", caps.supportsDesignCapacity || snapshot.chargeAh.isValid)
        SupportRow("Cycle Counter", caps.supportsCycleCount, showDivider = false)
    }
}

@Composable
private fun TechnicalDetailsAccordion(
    rawReadings: Map<String, String>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    SectionCard(
        modifier = Modifier.clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Technical Sensor Details",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = if (expanded) "Hide" else "Show",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(10.dp))
            val entries = rawReadings.entries.toList()
            entries.forEachIndexed { idx, (key, value) ->
                InfoRow(
                    label = humanizeKey(key),
                    value = value,
                    showDivider = idx < entries.lastIndex,
                )
            }
        }
    }
}

private fun humanizeKey(key: String): String =
    when (key) {
        "EXTRA_VOLTAGE_MV" -> "Voltage Sensor"
        "EXTRA_TEMPERATURE_DECIC" -> "Temperature Sensor"
        "BATTERY_PROPERTY_CURRENT_NOW_UA" -> "Instant Current"
        "BATTERY_PROPERTY_CURRENT_AVERAGE_UA" -> "Average Current"
        "BATTERY_PROPERTY_CHARGE_COUNTER_UAH" -> "Charge Counter"
        "BATTERY_PROPERTY_ENERGY_COUNTER_NWH" -> "Energy Counter"
        "EXTRA_CYCLE_COUNT" -> "Cycle Count"
        else -> key
    }

@Composable
private fun SupportRow(
    label: String,
    supported: Boolean,
    showDivider: Boolean = true,
) {
    val ext = LocalWattoryColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (supported) "Supported" else "Not exposed",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color =
                    if (supported) {
                        ext.healthyFg
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.46f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.54f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}
