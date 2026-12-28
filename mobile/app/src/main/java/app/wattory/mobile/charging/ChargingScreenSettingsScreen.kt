package app.wattory.mobile.charging

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.ui.components.BatteryRingGauge
import app.wattory.mobile.ui.components.SectionCard
import app.wattory.mobile.ui.components.WattoryChoiceChip
import app.wattory.mobile.ui.components.WattorySwitch
import app.wattory.mobile.ui.components.classifyChargingSpeedLabel
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

fun openOverlayPermissionSettings(context: Context) {
    val intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    context.startActivity(intent)
}

@Composable
fun ChargingScreenSettingsScreen(
    snapshot: BatterySnapshot?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(ChargingScreenConfig()) }
    var overlayGranted by remember { mutableStateOf(hasOverlayPermission(context)) }
    var previewActive by remember { mutableStateOf(false) }

    if (previewActive) {
        AppManagedChargingOverlay(
            snapshot = snapshot,
            config = config,
            onExit = { previewActive = false },
            onDisable = {
                config = config.copy(enabled = false)
                previewActive = false
            },
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Charging Display (AMOLED)", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Pitch-black charging speedometer with live watts, mA, and OLED protection",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SectionCard {
                Text(
                    text = if (overlayGranted) "Display Permission Granted" else "Display Permission Needed",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            openOverlayPermissionSettings(context)
                            overlayGranted = hasOverlayPermission(context)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (overlayGranted) "Permission" else "Allow Overlay")
                    }
                    Button(
                        onClick = { previewActive = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Open Display")
                    }
                }
            }
        }

        item {
            SectionCard {
                ChargingToggleRow(
                    label = "Enable Charging Display",
                    checked = config.enabled,
                    enabled = overlayGranted,
                    onCheckedChange = { config = config.copy(enabled = it) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                ChargingToggleRow(
                    label = "OLED Pixel Shift Protection",
                    checked = config.burnInShiftEnabled,
                    onCheckedChange = { config = config.copy(burnInShiftEnabled = it) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                ChargingToggleRow(
                    label = "Reduced Motion",
                    checked = config.reducedMotion,
                    onCheckedChange = { config = config.copy(reducedMotion = it) },
                )
            }
        }

        item {
            SectionCard {
                Text("Meter Style", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                MeterLayout.entries.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { layout ->
                            WattoryChoiceChip(
                                selected = config.meterLayout == layout,
                                label = layout.label,
                                onClick = { config = config.copy(meterLayout = layout) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Accent Color", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AodAccentTheme.entries.forEach { accent ->
                        WattoryChoiceChip(
                            selected = config.accentTheme == accent,
                            label = accent.label,
                            onClick = { config = config.copy(accentTheme = accent) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Auto-Dim After: ${config.clampedDimTimeoutSeconds()}s",
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = config.clampedDimTimeoutSeconds().toFloat(),
                    onValueChange = { config = config.copy(dimTimeoutSeconds = it.toInt()) },
                    valueRange = 5f..120f,
                )
            }
        }
    }
}

@Composable
private fun ChargingToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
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
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        WattorySwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
fun AppManagedChargingOverlay(
    snapshot: BatterySnapshot?,
    config: ChargingScreenConfig,
    onExit: () -> Unit,
    onDisable: () -> Unit,
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            elapsedSec += 1L
        }
    }

    val isDimmed = elapsedSec >= config.clampedDimTimeoutSeconds()
    val shift =
        BurnInMitigation.offsetForTick(
            tick = elapsedSec / 30L,
            enabled = config.burnInShiftEnabled,
            reducedMotion = config.reducedMotion,
        )
    val contentAlpha = if (isDimmed) config.dimmedAlpha else 1f
    val accentColor = Color(config.accentTheme.colorHex)
    val clockText =
        remember(elapsedSec) {
            LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
        }

    // True #000000 pitch-black AMOLED canvas
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(24.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(shift.first, shift.second) }
                    .alpha(contentAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Light,
                color = Color(0xFFF1F5F9),
            )
            if (snapshot != null && snapshot.isPresent) {
                val wattsText =
                    snapshot.powerWatts.value?.let {
                        String.format(Locale.US, "%.1f W", abs(it))
                    } ?: "-- W"
                val maText =
                    snapshot.currentAmps.value?.let {
                        "${(it * 1000.0).roundToLong()} mA"
                    } ?: "-- mA"
                val voltTempText =
                    listOfNotNull(
                        snapshot.voltageVolts.value?.let { String.format(Locale.US, "%.2f V", it) },
                        snapshot.temperatureC.value?.let { String.format(Locale.US, "%.1f°C", it) },
                    ).joinToString(" • ")
                val speedLabel = classifyChargingSpeedLabel(snapshot.state, snapshot.powerWatts.value) ?: snapshot.state.name

                when (config.meterLayout) {
                    MeterLayout.Ring ->
                        BatteryRingGauge(
                            percent = snapshot.percent,
                            state = snapshot.state,
                            subtitle = wattsText,
                            speedBadge = speedLabel,
                        )

                    MeterLayout.Speedometer -> {
                        val pct = (snapshot.percent.value?.toFloat() ?: 0f).coerceIn(0f, 100f)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(210.dp),
                        ) {
                            Canvas(modifier = Modifier.size(196.dp)) {
                                val sw = 14.dp.toPx()
                                drawArc(
                                    color = Color(0xFF1E293B),
                                    startAngle = 140f,
                                    sweepAngle = 260f,
                                    useCenter = false,
                                    style = Stroke(width = sw, cap = StrokeCap.Round),
                                )
                                drawArc(
                                    color = accentColor,
                                    startAngle = 140f,
                                    sweepAngle = 260f * (pct / 100f),
                                    useCenter = false,
                                    style = Stroke(width = sw, cap = StrokeCap.Round),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = wattsText,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = accentColor,
                                )
                                Text(
                                    text = "${pct.toInt()}% • $maText",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                )
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                )
                            }
                        }
                    }

                    MeterLayout.CompactBar -> {
                        val pct =
                            snapshot.percent.value
                                ?.toFloat()
                                ?.div(100f) ?: 0f
                        Text(
                            text = "${snapshot.percent.value?.toInt() ?: "--"}% • $wattsText",
                            style = MaterialTheme.typography.headlineMedium,
                            color = accentColor,
                        )
                        LinearProgressIndicator(
                            progress = { pct.coerceIn(0f, 1f) },
                            color = accentColor,
                            trackColor = Color(0xFF1E293B),
                            modifier =
                                Modifier
                                    .fillMaxWidth(0.68f)
                                    .height(10.dp),
                        )
                    }

                    MeterLayout.Minimal -> {
                        Text(
                            text = "${snapshot.percent.value?.toInt() ?: "--"}%",
                            style = MaterialTheme.typography.displaySmall,
                            color = accentColor,
                        )
                        Text(
                            text = "$wattsText • $maText",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFFCBD5E1),
                        )
                    }
                }

                if (voltTempText.isNotBlank()) {
                    Text(
                        text = voltTempText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onDisable) { Text("Turn Off") }
            Button(onClick = onExit) { Text("Close") }
        }
    }
}
