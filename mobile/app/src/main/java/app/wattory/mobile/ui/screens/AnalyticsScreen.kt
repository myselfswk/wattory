package app.wattory.mobile.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.analytics.BatteryAnalyticsEngine
import app.wattory.mobile.export.ReportExporter
import app.wattory.mobile.ui.AnalyticsRange
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.DemoModeBanner
import app.wattory.mobile.ui.components.EmptyOrUnavailableState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryLineChart
import app.wattory.mobile.ui.theme.LocalWattoryColors
import java.util.Locale

@Composable
fun AnalyticsScreen(
    state: WattoryUiState,
    onSelectRange: (AnalyticsRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = LocalWattoryColors.current
    val ranges = AnalyticsRange.entries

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
                text = "Charging Analytics",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Clean responsive TabRow matching Reference Screen 3 (never overflows narrow phones)
            TabRow(
                selectedTabIndex = ranges.indexOf(state.selectedRange).coerceAtLeast(0),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                ranges.forEach { range ->
                    Tab(
                        selected = state.selectedRange == range,
                        onClick = { onSelectRange(range) },
                        text = {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }

        val powerPoints =
            state.recentSamples
                .asReversed()
                .mapNotNull { it.powerWatts?.let { w -> kotlin.math.abs(w) } }
        val currentPoints =
            state.recentSamples
                .asReversed()
                .mapNotNull { it.currentAmps?.let { a -> kotlin.math.abs(a) } }
        val levelPoints =
            state.recentSamples
                .asReversed()
                .mapNotNull { it.percent }

        // Chart Card matching Reference Screen 3
        item {
            if (powerPoints.size < 2 && levelPoints.size < 2) {
                EmptyOrUnavailableState(
                    title = "Not Enough Samples for ${state.selectedRange.label} View",
                    message =
                        "Keep Wattory open or enable background monitoring to record " +
                            "charging and discharging curve points.",
                )
            } else {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendDot(
                            color = MaterialTheme.colorScheme.primary,
                            label = if (powerPoints.size >= 2) "Power (W)" else "Level (%)",
                        )
                        if (currentPoints.size >= 2 && powerPoints.size >= 2) {
                            Spacer(modifier = Modifier.width(18.dp))
                            LegendDot(
                                color = ext.chartSecondary,
                                label = "Current (A)",
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    val primarySeries =
                        if (powerPoints.size >= 2) {
                            BatteryAnalyticsEngine.smoothMovingAverage(powerPoints, window = 3)
                        } else {
                            levelPoints
                        }
                    val secondarySeries =
                        if (powerPoints.size >= 2 && currentPoints.size >= 2) {
                            BatteryAnalyticsEngine.smoothMovingAverage(currentPoints, window = 3)
                        } else {
                            emptyList()
                        }

                    WattoryLineChart(
                        points = primarySeries,
                        secondaryPoints = secondarySeries,
                        unitLabel = if (powerPoints.size >= 2) "Watts (W)" else "Percent (%)",
                        startLabel = "Start",
                        endLabel = "Latest",
                        fixedRange = if (powerPoints.size >= 2) null else 0.0..100.0,
                    )
                }
            }
        }

        // Session Summary Card matching Reference Screen 3
        item {
            val latestSession = state.sessions.firstOrNull()
            val summary = BatteryAnalyticsEngine.summarizePower(powerPoints)
            val startPct =
                latestSession?.startPercent?.toInt()?.let { "$it%" }
                    ?: levelPoints.firstOrNull()?.toInt()?.let { "$it%" }
                    ?: "--"
            val endPct =
                latestSession?.endPercent?.toInt()?.let { "$it%" }
                    ?: state.snapshot
                        ?.percent
                        ?.value
                        ?.toInt()
                        ?.let { "$it%" }
                    ?: "--"

            SectionCard {
                Text(
                    text = "Session Summary",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))

                SummaryKvRow("Start Level", startPct)
                SummaryKvRow("End Level", endPct)
                SummaryKvRow("Recorded Samples", "${state.recentSamples.size}")
                SummaryKvRow(
                    label = "Max Power (Est.)",
                    value = summary.peakWatts?.let { String.format(Locale.US, "%.1f W", it) } ?: "N/A",
                    accentValue = true,
                )
                SummaryKvRow(
                    label = "Average Power (Est.)",
                    value = summary.averageWatts?.let { String.format(Locale.US, "%.1f W", it) } ?: "N/A",
                    accentValue = true,
                    showDivider = false,
                )

                Spacer(modifier = Modifier.height(14.dp))

                FilledTonalButton(
                    onClick = {
                        val snaps = listOfNotNull(state.snapshot)
                        if (snaps.isNotEmpty()) {
                            val csv = ReportExporter.exportCsv(snaps)
                            val sendIntent =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Wattory Battery Report")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Battery Report"))
                        }
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Report")
                }
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SummaryKvRow(
    label: String,
    value: String,
    accentValue: Boolean = false,
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color =
                    if (accentValue) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
                softWrap = false,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}
