package app.wattory.mobile.usage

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.ui.components.EmptyOrUnavailableState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryChoiceChip

private enum class UsageWindow(
    val label: String,
) {
    Today("Today"),
    SevenDays("Last 7 Days"),
}

@Composable
fun UsageScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var result by remember { mutableStateOf(UsageStatsReader.loadSummaries(context)) }
    var window by remember { mutableStateOf(UsageWindow.Today) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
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
                    Text("App Screen Time", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "See which apps kept your screen active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(onClick = { result = UsageStatsReader.loadSummaries(context) }) {
                    Text("Refresh")
                }
            }
        }

        when (val current = result) {
            UsageStatsResult.PermissionRequired -> {
                item {
                    SectionCard {
                        Text("Allow Usage Access", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Grant Usage Access in Android Settings to view foreground app screen time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { UsageStatsReader.openUsageAccessSettings(context) }) {
                            Text("Open Settings")
                        }
                    }
                }
            }

            is UsageStatsResult.Available -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UsageWindow.entries.forEach { w ->
                            WattoryChoiceChip(
                                selected = window == w,
                                label = w.label,
                                onClick = { window = w },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                val entries =
                    if (window == UsageWindow.Today) {
                        current.todayTopApps
                    } else {
                        current.sevenDayTopApps
                    }

                if (entries.isEmpty()) {
                    item {
                        EmptyOrUnavailableState(
                            title = "No App Usage Recorded",
                            message = "No foreground app activity was reported for this time range.",
                        )
                    }
                } else {
                    item {
                        SectionCard {
                            entries.forEachIndexed { idx, entry ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = formatUsageMinutes(entry.foregroundMinutes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (idx < entries.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatUsageMinutes(mins: Long): String =
    if (mins >= 60L) {
        "${mins / 60L}h ${mins % 60L}m"
    } else {
        "${mins}m"
    }
