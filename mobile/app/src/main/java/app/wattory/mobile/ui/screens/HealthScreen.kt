package app.wattory.mobile.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.domain.BatteryCalculations
import app.wattory.mobile.domain.HealthCalculationResult
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.DemoModeBanner
import app.wattory.mobile.ui.components.EmptyOrUnavailableState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryChoiceChip
import app.wattory.mobile.ui.components.WattoryLineChart
import app.wattory.mobile.ui.theme.LocalWattoryColors
import java.util.Locale

@Composable
fun HealthScreen(
    state: WattoryUiState,
    onSetCustomCapacityMah: (Int?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snapshot = state.snapshot
    val ext = LocalWattoryColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.demoModeEnabled) {
            item { DemoModeBanner() }
        }

        item {
            Text(
                text = "Battery Health",
                style = MaterialTheme.typography.headlineSmall,
            )
        }

        if (snapshot == null || !snapshot.isPresent) {
            item {
                EmptyOrUnavailableState(
                    title = "Battery Data Unavailable",
                    message = "Waiting for active battery readings.",
                )
            }
            return@LazyColumn
        }

        val healthResult =
            BatteryCalculations.computeHealthEstimate(
                fullCapacity = snapshot.chargeFullAh,
                designCapacity = snapshot.chargeDesignAh,
            )

        // Hero Health & Capacity Card
        item {
            SectionCard {
                when (healthResult) {
                    is HealthCalculationResult.Valid -> {
                        val est = healthResult.estimate
                        val isHealthy = est.healthPercent >= 80.0
                        val badgeColor = if (isHealthy) ext.healthyFg else ext.cautionFg
                        val badgeBg = if (isHealthy) ext.healthyBg else ext.cautionBg

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier =
                                    Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(badgeBg),
                            ) {
                                Icon(
                                    imageVector =
                                        if (isHealthy) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = String.format(Locale.US, "%.0f%%", est.healthPercent),
                                    style = MaterialTheme.typography.displaySmall,
                                )
                                Text(
                                    text =
                                        String.format(
                                            Locale.US,
                                            "Estimated Health: %.1f%%",
                                            est.healthPercent,
                                        ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = badgeColor,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LinearProgressIndicator(
                            progress = { (est.healthPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = badgeColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(CircleShape),
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CapacityStatCell(
                                label = "Design Capacity",
                                value =
                                    snapshot.chargeDesignAh.value?.let {
                                        String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                                    } ?: "--",
                                modifier = Modifier.weight(1f),
                            )
                            CapacityStatCell(
                                label = "Full Charge Capacity",
                                value =
                                    snapshot.chargeFullAh.value?.let {
                                        String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                                    } ?: "--",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CapacityStatCell(
                                label = "Capacity Loss",
                                value = String.format(Locale.US, "%.1f%%", est.wearPercent),
                                modifier = Modifier.weight(1f),
                            )
                            CapacityStatCell(
                                label = "Cycle Count",
                                value = snapshot.cycleCount.value?.toString() ?: "Not reported",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Surface(
                            color = badgeBg,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector =
                                        if (isHealthy) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text =
                                        if (isHealthy) {
                                            "Your battery is in good condition."
                                        } else {
                                            "Noticeable battery wear detected."
                                        },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = badgeColor,
                                )
                            }
                        }
                    }

                    is HealthCalculationResult.Unavailable -> {
                        val designMahText =
                            snapshot.chargeDesignAh.value?.let {
                                String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                            } ?: "Not set"
                        val currentMahText =
                            snapshot.chargeAh.value?.let {
                                String.format(Locale.US, "%,.0f mAh", it * 1000.0)
                            } ?: "--"

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier =
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ext.iconTileBg),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text =
                                        snapshot.chargeDesignAh.value?.let {
                                            String.format(Locale.US, "%,.0f mAh Battery", it * 1000.0)
                                        } ?: "Battery Capacity",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "System Health: ${snapshot.rawReadings["System Health"] ?: "Good"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CapacityStatCell(
                                label = "Design Capacity",
                                value = designMahText,
                                modifier = Modifier.weight(1f),
                            )
                            CapacityStatCell(
                                label = "Current Charge",
                                value = currentMahText,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CapacityStatCell(
                                label = "Cycle Count",
                                value = snapshot.cycleCount.value?.toString() ?: "Not reported",
                                modifier = Modifier.weight(1f),
                            )
                            CapacityStatCell(
                                label = "Battery Type",
                                value = snapshot.rawReadings["Battery Technology"] ?: "Li-ion",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Rated Battery Capacity Calibration (lets any phone user confirm or set exact mAh!)
        item {
            SectionCard {
                Text(
                    text = "Rated Capacity (mAh)",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Confirm your phone's rated battery size if not reported automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WattoryChoiceChip(
                        selected = state.customDesignMah == null,
                        label = "Auto",
                        onClick = { onSetCustomCapacityMah(null) },
                    )
                    listOf(4000, 4500, 5000).forEach { mah ->
                        WattoryChoiceChip(
                            selected = state.customDesignMah == mah,
                            label = "$mah",
                            onClick = { onSetCustomCapacityMah(mah) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(5500, 6000, 7000).forEach { mah ->
                        WattoryChoiceChip(
                            selected = state.customDesignMah == mah,
                            label = "$mah mAh",
                            onClick = { onSetCustomCapacityMah(mah) },
                        )
                    }
                }
            }
        }

        // Health Trend Card
        item {
            SectionCard {
                Text(
                    text = "Health & Level Trend",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val recorded =
                    state.recentSamples
                        .asReversed()
                        .mapNotNull { it.percent }
                val pts = if (recorded.isNotEmpty()) recorded else listOfNotNull(snapshot.percent.value)
                WattoryLineChart(
                    points = pts,
                    unitLabel = "Percent (%)",
                    startLabel = "Earlier",
                    endLabel = "Today",
                    fixedRange = 0.0..100.0,
                )
            }
        }

        // Subtle Footer Info
        item {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Battery health is estimated and may vary by device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CapacityStatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
