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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wattory.mobile.ui.WattoryUiState
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryChoiceChip
import app.wattory.mobile.ui.components.WattorySwitch
import app.wattory.mobile.widgets.WidgetConfig
import app.wattory.mobile.widgets.WidgetPreferences
import app.wattory.mobile.widgets.WidgetSummaryFormatter
import app.wattory.mobile.widgets.WidgetTapDestination
import kotlinx.coroutines.launch

@Composable
fun WidgetsScreen(
    state: WattoryUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { WidgetPreferences(context) }
    val config by prefs.config.collectAsState(initial = WidgetConfig())

    val previewModel =
        WidgetSummaryFormatter.format(
            sample = state.recentSamples.firstOrNull(),
            latestSession = state.sessions.firstOrNull(),
            config = config,
        )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Home Screen Widgets", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Preview and customize Small, Medium, and Large widgets",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Live Preview Card
        item {
            SectionCard {
                Text("Large Widget Preview", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(10.dp))
                SectionCard(contentPadding = 14.dp) {
                    Text(
                        text = previewModel.percentText,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = previewModel.stateText,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${previewModel.powerText} • ${previewModel.temperatureText}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = previewModel.healthOrSessionText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Customization Card
        item {
            SectionCard {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Use Fahrenheit (°F)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Display widget temperature in °F instead of °C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    WattorySwitch(
                        checked = config.useFahrenheit,
                        onCheckedChange = { useF ->
                            scope.launch {
                                prefs.updateConfig(config.copy(useFahrenheit = useF))
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Tap Action Screen", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                WidgetTapDestination.entries.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { dest ->
                            WattoryChoiceChip(
                                selected = config.tapDestination == dest,
                                label = dest.label,
                                onClick = {
                                    scope.launch {
                                        prefs.updateConfig(config.copy(tapDestination = dest))
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}
