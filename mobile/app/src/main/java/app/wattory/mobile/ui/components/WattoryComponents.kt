package app.wattory.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wattory.mobile.R
import app.wattory.mobile.domain.BatteryState
import app.wattory.mobile.domain.MetricReading
import app.wattory.mobile.ui.theme.LocalWattoryColors
import kotlin.math.abs

@Composable
fun WattoryBrandMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(id = R.drawable.ic_wattory_logo),
        contentDescription = "Wattory",
        modifier = modifier.size(size),
    )
}

/**
 * High-contrast toggle switch clearly visible in both Light and Dark themes.
 */
@Composable
fun WattorySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val ext = LocalWattoryColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = ext.switchUncheckedThumb,
                uncheckedTrackColor = ext.switchUncheckedTrack,
                uncheckedBorderColor = ext.switchUncheckedBorder,
                disabledCheckedThumbColor = Color.White.copy(alpha = 0.6f),
                disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                disabledUncheckedThumbColor = ext.switchUncheckedThumb.copy(alpha = 0.45f),
                disabledUncheckedTrackColor = ext.switchUncheckedTrack.copy(alpha = 0.5f),
                disabledUncheckedBorderColor = ext.switchUncheckedBorder.copy(alpha = 0.4f),
            ),
    )
}

/**
 * High-contrast selection chip clearly visible in both Light and Dark themes.
 */
@Composable
fun WattoryChoiceChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalWattoryColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors =
            FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = Color.White,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = ext.switchUncheckedBorder,
                selectedBorderColor = MaterialTheme.colorScheme.primary,
                borderWidth = 1.dp,
                selectedBorderWidth = 1.dp,
            ),
    )
}

/**
 * Classifies charging wattage into user-friendly speed tiers (matching AmpereFlow Fast Charge indication).
 */
fun classifyChargingSpeedLabel(
    state: BatteryState,
    powerWatts: Double?,
): String? {
    if (state != BatteryState.Charging) return null
    val w = powerWatts?.let { abs(it) } ?: return null
    return when {
        w >= 25.0 -> "Super Fast Charging"
        w >= 14.0 -> "Fast Charging"
        w >= 5.0 -> "Standard Charging"
        w > 0.1 -> "Slow / Trickle Charging"
        else -> null
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ext = LocalWattoryColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ext.cardBorder),
        shadowElevation = 0.5.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun DemoModeBanner(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Sample Data Preview Active",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun BatteryRingGauge(
    percent: MetricReading<Double>,
    state: BatteryState,
    subtitle: String,
    modifier: Modifier = Modifier,
    diameter: Dp = 200.dp,
    speedBadge: String? = null,
) {
    val ext = LocalWattoryColors.current
    val pctValue = percent.value?.toFloat()?.coerceIn(0f, 100f)
    val accessibilityText =
        if (pctValue != null && percent.status.hasValue()) {
            "Battery ${pctValue.toInt()} percent, ${state.name}, $subtitle"
        } else {
            "Battery level unavailable"
        }

    val ringBrush =
        Brush.linearGradient(
            colors = listOf(ext.gaugeStart, ext.gaugeMid, ext.gaugeEnd),
        )
    val batteryIconColor = ext.gaugeMid

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(diameter)
                .semantics { contentDescription = accessibilityText },
    ) {
        Canvas(modifier = Modifier.size(diameter - 12.dp)) {
            val stroke = 14.dp.toPx()
            drawArc(
                color = ext.gaugeTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (pctValue != null && percent.status.hasValue()) {
                drawArc(
                    brush = ringBrush,
                    startAngle = -90f,
                    sweepAngle = (pctValue / 100f) * 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 20.dp, height = 30.dp)) {
                val capW = size.width * 0.44f
                val capH = 3.dp.toPx()
                drawRoundRect(
                    color = batteryIconColor,
                    topLeft = Offset((size.width - capW) / 2f, 0f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
                val bodyTop = capH + 1.5.dp.toPx()
                val bodyH = size.height - bodyTop
                drawRoundRect(
                    color = batteryIconColor.copy(alpha = 0.22f),
                    topLeft = Offset(0f, bodyTop),
                    size = Size(size.width, bodyH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(
                    color = batteryIconColor,
                    topLeft = Offset(0f, bodyTop),
                    size = Size(size.width, bodyH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = 1.8.dp.toPx()),
                )
                val fillRatio = ((pctValue ?: 0f) / 100f).coerceIn(0.12f, 1f)
                val pad = 2.5.dp.toPx()
                val availH = (bodyH - pad * 2f).coerceAtLeast(2f)
                val fillH = availH * fillRatio
                drawRoundRect(
                    color = batteryIconColor,
                    topLeft = Offset(pad, bodyTop + pad + (availH - fillH)),
                    size = Size((size.width - pad * 2f).coerceAtLeast(2f), fillH),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = if (pctValue != null && percent.status.hasValue()) "${pctValue.toInt()}%" else "--",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )

            val labelState = speedBadge ?: state.name
            val statusLine =
                if (subtitle.isNotBlank()) {
                    "$labelState • $subtitle"
                } else {
                    labelState
                }

            Text(
                text = statusLine,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            if (state == BatteryState.Charging) {
                Spacer(modifier = Modifier.height(2.dp))
                Icon(
                    imageVector = Icons.Outlined.Bolt,
                    contentDescription = null,
                    tint = ext.gaugeEnd,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun MetricTileCard(
    icon: ImageVector,
    iconTint: Color,
    valueText: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val ext = LocalWattoryColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ext.cardBorder),
        shadowElevation = 0.5.dp,
        modifier = modifier,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ext.iconTileBg),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MetricRow(
    label: String,
    valueText: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}

@Composable
fun EmptyOrUnavailableState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun WattoryLineChart(
    points: List<Double>,
    unitLabel: String,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    fixedRange: ClosedFloatingPointRange<Double>? = null,
    secondaryPoints: List<Double> = emptyList(),
    secondaryColor: Color = LocalWattoryColors.current.chartSecondary,
) {
    if (points.isEmpty()) {
        EmptyOrUnavailableState(
            title = "No Samples Yet",
            message = "Keep the app open while charging or discharging to record history.",
            modifier = modifier,
        )
        return
    }

    val ext = LocalWattoryColors.current
    val allPts = if (secondaryPoints.isNotEmpty()) points + secondaryPoints else points
    val minVal = fixedRange?.start ?: ((allPts.minOrNull() ?: 0.0) * 0.9).coerceAtMost(0.0)
    val maxVal = fixedRange?.endInclusive ?: ((allPts.maxOrNull() ?: 100.0) * 1.1).coerceAtLeast(minVal + 1.0)
    val span = (maxVal - minVal).takeIf { it > 1e-6 } ?: 1.0
    val midVal = minVal + span * 0.5
    val gridColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(148.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .width(38.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatAxisTick(maxVal, unitLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = formatAxisTick(midVal, unitLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = formatAxisTick(minVal, unitLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Canvas(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            ) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val botPad = 8.dp.toPx()
                val plotH = (h - topPad - botPad).coerceAtLeast(10f)

                for (frac in listOf(0f, 0.5f, 1f)) {
                    val gy = topPad + plotH * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                fun yFor(v: Double): Float {
                    val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                    return topPad + plotH * (1f - norm)
                }

                if (points.size == 1) {
                    val y = yFor(points.first())
                    drawLine(
                        color = lineColor.copy(alpha = 0.4f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 2.dp.toPx(),
                    )
                    drawCircle(
                        color = lineColor.copy(alpha = 0.25f),
                        radius = 8.dp.toPx(),
                        center = Offset(w * 0.5f, y),
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 4.dp.toPx(),
                        center = Offset(w * 0.5f, y),
                    )
                } else {
                    val linePath = Path()
                    val areaPath = Path()
                    points.forEachIndexed { idx, value ->
                        val x = (idx.toFloat() / (points.size - 1).toFloat()) * w
                        val y = yFor(value)
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            areaPath.moveTo(x, topPad + plotH)
                            areaPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            areaPath.lineTo(x, y)
                        }
                    }
                    areaPath.lineTo(w, topPad + plotH)
                    areaPath.close()

                    drawPath(
                        path = areaPath,
                        brush =
                            Brush.verticalGradient(
                                colors = listOf(ext.chartAreaTop, Color.Transparent),
                                startY = topPad,
                                endY = topPad + plotH,
                            ),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style =
                            Stroke(
                                width = 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                    )

                    if (points.size <= 14) {
                        points.forEachIndexed { idx, value ->
                            val x = (idx.toFloat() / (points.size - 1).toFloat()) * w
                            val y = yFor(value)
                            drawCircle(
                                color = lineColor,
                                radius = 3.2.dp.toPx(),
                                center = Offset(x, y),
                            )
                        }
                    } else {
                        val lastY = yFor(points.last())
                        drawCircle(
                            color = lineColor,
                            radius = 3.8.dp.toPx(),
                            center = Offset(w, lastY),
                        )
                    }

                    if (secondaryPoints.size >= 2) {
                        val secPath = Path()
                        secondaryPoints.forEachIndexed { idx, value ->
                            val x = (idx.toFloat() / (secondaryPoints.size - 1).toFloat()) * w
                            val y = yFor(value)
                            if (idx == 0) secPath.moveTo(x, y) else secPath.lineTo(x, y)
                        }
                        drawPath(
                            path = secPath,
                            color = secondaryColor,
                            style =
                                Stroke(
                                    width = 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = startLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = endLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatAxisTick(
    value: Double,
    unitLabel: String,
): String =
    if (unitLabel.contains("%")) {
        "${value.toInt()}%"
    } else {
        String.format(java.util.Locale.US, "%.0f", value)
    }
