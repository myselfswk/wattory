package app.wattory.mobile.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wattory.mobile.data.BatterySessionEntity
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.EmptyOrUnavailableState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.TimeFormatters
import app.wattory.mobile.ui.components.WattoryChoiceChip

private val chargerLabels =
    listOf(
        "Fast Charger",
        "Standard Adapter",
        "USB Port",
        "Power Bank",
        "Wireless Pad",
        "Car Charger",
    )

@Composable
fun HistoryScreen(
    state: WattoryUiState,
    onTagSession: (Long, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var selectedSession by remember { mutableStateOf<BatterySessionEntity?>(null) }

    val detail = selectedSession
    if (detail != null) {
        val currentTag = state.sessionTags[detail.id]
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Session Details",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { selectedSession = null }) {
                    Text("Back")
                }
            }
            SectionCard {
                Text(
                    text = currentTag?.let { "${detail.sessionType} • $it" } ?: "${detail.sessionType} Session",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(10.dp))
                DetailRow("Power Source", detail.sourceKind)
                DetailRow("Started", TimeFormatters.formatShortDateTime(detail.startedAtUtcIso))
                DetailRow(
                    "Ended",
                    detail.endedAtUtcIso?.let(TimeFormatters::formatShortDateTime) ?: "Active now",
                )
                val startPct = detail.startPercent?.toInt()?.let { "$it%" } ?: "--"
                val endPct = detail.endPercent?.toInt()?.let { "$it%" } ?: "--"
                DetailRow("Level Change", "$startPct → $endPct", showDivider = false)
            }

            if (detail.sessionType == "Charging") {
                SectionCard {
                    Text(
                        text = "Label Charger / Cable",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tag this session to compare different chargers and cables.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    chargerLabels.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { tag ->
                                WattoryChoiceChip(
                                    selected = currentTag == tag,
                                    label = tag,
                                    onClick = { onTagSession(detail.id, tag) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Charging & Drain History", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Tap a session to view details or label your charger",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (state.sessions.isEmpty()) {
            item {
                EmptyOrUnavailableState(
                    title = "No Sessions Yet",
                    message = "Plug in or unplug your phone while Wattory is running to log sessions.",
                )
            }
        } else {
            items(state.sessions, key = { it.id }) { session ->
                val startPct = session.startPercent?.toInt()?.let { "$it%" } ?: "--"
                val endPct = session.endPercent?.toInt()?.let { "$it%" } ?: "--"
                val tag = state.sessionTags[session.id]
                SectionCard(
                    contentPadding = 14.dp,
                    modifier = Modifier.clickable { selectedSession = session },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tag?.let { "${session.sessionType} • $it" } ?: "${session.sessionType} (${session.sourceKind})",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = TimeFormatters.formatShortDateTime(session.startedAtUtcIso),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "$startPct → $endPct",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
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
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}
