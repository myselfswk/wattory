package app.wattory.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import app.wattory.mobile.domain.MetricReading
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.BatteryRingGauge
import app.wattory.mobile.ui.components.DemoModeBanner
import app.wattory.mobile.ui.components.EmptyOrUnavailableState
import app.wattory.mobile.ui.components.MetricRow
import app.wattory.mobile.ui.components.MetricTileCard
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.TimeFormatters
import app.wattory.mobile.ui.components.WattoryBrandMark
import app.wattory.mobile.ui.components.WattoryLineChart
import app.wattory.mobile.ui.components.classifyChargingSpeedLabel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun OverviewScreen(
    state: WattoryUiState,
    onRefresh: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        val isCompact = maxWidth < 360.dp
        val gaugeSize = if (isCompact) 176.dp else 208.dp
        val horizontalPad = if (isCompact) 12.dp else 16.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.demoModeEnabled) {
                item { DemoModeBanner() }
            }

            if (state.isLoading || snapshot == null) {
                item {
                    EmptyOrUnavailableState(
                        title = "Reading Battery Telemetry",
                        message = "Checking live battery status...",
                    )
                }
                return@LazyColumn
            }

            if (!snapshot.isPresent) {
                item {
                    EmptyOrUnavailableState(
                        title = "No Battery Detected",
                        message = "No battery was reported by this device.",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(onClick = onRefresh) { Text("Retry") }
                }
                return@LazyColumn
            }

            // Clean Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WattoryBrandMark(size = 34.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wattory",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val capHint =
                            (snapshot.chargeDesignAh.value ?: snapshot.chargeFullAh.value)?.let {
                                String.format(Locale.US, " • %,.0f mAh", it * 1000.0)
                            } ?: ""
                        Text(
                            text = "Updated ${TimeFormatters.formatClock(snapshot.collectedAtUtcIso)}$capHint",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalIconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    FilledTonalIconButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Battery Info",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // Hero Gauge + 2x2 Metric Grid
            item {
                val ringPowerText =
                    if (snapshot.powerWatts.isValid && snapshot.powerWatts.value != null) {
                        String.format(Locale.US, "%.1f W", abs(snapshot.powerWatts.value))
                    } else {
                        ""
                    }
                val speedTier = classifyChargingSpeedLabel(snapshot.state, snapshot.powerWatts.value)

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionCard(modifier = Modifier.weight(0.45f)) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                BatteryRingGauge(
                                    percent = snapshot.percent,
                                    state = snapshot.state,
                                    subtitle = ringPowerText,
                                    diameter = 192.dp,
                                    speedBadge = speedTier,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(0.55f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OverviewMetricGrid(snapshot = snapshot)
                        }
                    }
                } else {
                    SectionCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BatteryRingGauge(
                                percent = snapshot.percent,
                                state = snapshot.state,
                                subtitle = ringPowerText,
                                diameter = gaugeSize,
                                speedBadge = speedTier,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OverviewMetricGrid(snapshot = snapshot)
                }
            }

            // 24h Level Chart Card
            item {
                SectionCard {
                    Text(
                        text = "24h Battery Level",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val recordedPoints =
                        state.recentSamples
                            .asReversed()
                            .mapNotNull { it.percent }
                    val chartPoints =
                        if (recordedPoints.isNotEmpty()) {
                            recordedPoints
                        } else {
                            listOfNotNull(snapshot.percent.value)
                        }
                    WattoryLineChart(
                        points = chartPoints,
                        unitLabel = "Level (%)",
                        startLabel = "Earlier",
                        endLabel = "Now",
                        fixedRange = 0.0..100.0,
                    )
                }
            }

            // Capacity (mAh), Current (mA), and Charge Estimates Card
            item {
                SectionCard {
                    Text(
                        text = "Capacity & Charge Details",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    val ratedMah =
                        (snapshot.chargeDesignAh.value ?: snapshot.chargeFullAh.value)?.let {
                            String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                        } ?: "Tap Health tab to set"

                    val remainingMah =
                        snapshot.chargeAh.value?.let {
                            String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                        } ?: "--"

                    val currentMa =
                        snapshot.currentAmps.value?.let { amps ->
                            val ma = (amps * 1000.0).roundToLong()
                            val prefix = if (ma > 0) "+" else ""
                            "$prefix$ma mA"
                        } ?: "Not reported"

                    val timeTo80Text = computeTimeTo80Label(snapshot)

                    MetricRow(
                        label = "Battery Capacity",
                        valueText = ratedMah,
                        subtitle = if (snapshot.chargeAh.isValid) "Remaining: $remainingMah" else null,
                    )
                    MetricRow(
                        label = "Live Current",
                        valueText = currentMa,
                        subtitle = "Source: ${formatPowerSource(snapshot.sourceKind.name)}",
                    )
                    MetricRow(
                        label = if (snapshot.state == BatteryState.Charging) "Time to 80%" else "Power Source",
                        valueText =
                            if (snapshot.state == BatteryState.Charging) {
                                timeTo80Text
                            } else {
                                formatPowerSource(snapshot.sourceKind.name)
                            },
                        showDivider = false,
                    )
                }
            }
        }
    }
}

private fun computeTimeTo80Label(snapshot: BatterySnapshot): String {
    val pct = snapshot.percent.value ?: return "--"
    if (pct >= 80.0) return "Reached"
    val ttf = snapshot.timeToFullSeconds.value ?: return "Calculating..."
    val remTotal = (100.0 - pct).coerceAtLeast(1.0)
    val rem80 = (80.0 - pct).coerceAtLeast(0.0)
    val secs80 = ((ttf.toDouble()) * (rem80 / remTotal)).roundToLong()
    return "≈ ${TimeFormatters.formatDurationSeconds(secs80)}"
}

private fun formatPowerSource(raw: String): String =
    when (raw) {
        "Ac" -> "AC Charger"
        "Usb" -> "USB Port"
        "Wireless" -> "Wireless Pad"
        "Battery" -> "On Battery"
        else -> raw
    }

@Composable
private fun OverviewMetricGrid(snapshot: BatterySnapshot) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val fourthTile =
        when {
            snapshot.state == BatteryState.Charging &&
                snapshot.timeToFullSeconds.isValid &&
                snapshot.timeToFullSeconds.value != null -> {
                Triple(
                    Icons.Outlined.Schedule,
                    "≈ ${TimeFormatters.formatDurationSeconds(snapshot.timeToFullSeconds.value)}",
                    "To 100%",
                )
            }
            snapshot.state == BatteryState.Discharging &&
                snapshot.timeToEmptySeconds.isValid &&
                snapshot.timeToEmptySeconds.value != null -> {
                Triple(
                    Icons.Outlined.Schedule,
                    "≈ ${TimeFormatters.formatDurationSeconds(snapshot.timeToEmptySeconds.value)}",
                    "Est. Runtime",
                )
            }
            snapshot.chargeDesignAh.isValid && snapshot.chargeDesignAh.value != null -> {
                Triple(
                    Icons.Outlined.BatteryStd,
                    String.format(Locale.US, "%,.0f mAh", snapshot.chargeDesignAh.value * 1000.0),
                    "Capacity",
                )
            }
            else -> {
                Triple(
                    Icons.Outlined.BatteryStd,
                    snapshot.chargeAh.value?.let { String.format(Locale.US, "%,.0f mAh", it * 1000.0) } ?: "--",
                    "Current Charge",
                )
            }
        }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricTileCard(
                icon = Icons.Outlined.Bolt,
                iconTint = primary,
                valueText =
                    formatTileValue(snapshot.powerWatts) {
                        String.format(Locale.US, "%.1f W", abs(it))
                    },
                label = "Power",
                modifier = Modifier.weight(1f),
            )
            MetricTileCard(
                icon = Icons.AutoMirrored.Outlined.ShowChart,
                iconTint = secondary,
                valueText =
                    formatTileValue(snapshot.voltageVolts) {
                        String.format(Locale.US, "%.2f V", it)
                    },
                label = "Voltage",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricTileCard(
                icon = Icons.Outlined.Thermostat,
                iconTint = primary,
                valueText =
                    formatTileValue(snapshot.temperatureC) {
                        String.format(Locale.US, "%.1f°C", it)
                    },
                label = "Temperature",
                modifier = Modifier.weight(1f),
            )
            MetricTileCard(
                icon = fourthTile.first,
                iconTint = secondary,
                valueText = fourthTile.second,
                label = fourthTile.third,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun <T> formatTileValue(
    reading: MetricReading<T>,
    formatter: (T) -> String,
): String =
    if (reading.value != null && reading.status.hasValue()) {
        formatter(reading.value)
    } else {
        "--"
    }
