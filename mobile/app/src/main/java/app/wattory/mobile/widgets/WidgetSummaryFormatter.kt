package app.wattory.mobile.widgets

import app.wattory.mobile.data.BatterySampleEntity
import app.wattory.mobile.data.BatterySessionEntity
import java.time.Duration
import java.time.Instant
import java.util.Locale

data class WidgetRenderModel(
    val percentText: String,
    val stateText: String,
    val powerText: String,
    val temperatureText: String,
    val healthOrSessionText: String,
    val isStale: Boolean,
    val staleNotice: String?,
)

object WidgetSummaryFormatter {
    fun format(
        sample: BatterySampleEntity?,
        latestSession: BatterySessionEntity?,
        config: WidgetConfig,
        now: Instant = Instant.now(),
        staleThresholdMinutes: Long = 35L,
    ): WidgetRenderModel {
        if (sample == null) {
            return WidgetRenderModel(
                percentText = "--",
                stateText = "No Data",
                powerText = "Open app to sample",
                temperatureText = "Temp: --",
                healthOrSessionText = "No recorded sessions",
                isStale = true,
                staleNotice = "No stored snapshot yet",
            )
        }

        if (!sample.isPresent) {
            return WidgetRenderModel(
                percentText = "--",
                stateText = "No Battery",
                powerText = "Not present",
                temperatureText = "Not present",
                healthOrSessionText = sample.sourceApi,
                isStale = false,
                staleNotice = null,
            )
        }

        val isStale =
            runCatching {
                val collected = Instant.parse(sample.collectedAtUtcIso)
                Duration.between(collected, now).toMinutes() >= staleThresholdMinutes
            }.getOrDefault(true)

        val pct = sample.percent?.let { "${it.toInt()}%" } ?: "--"
        val power =
            sample.powerWatts?.let {
                String.format(Locale.US, "%.1f W", it)
            } ?: "Power N/A"
        val temp =
            sample.temperatureC?.let { c ->
                if (config.useFahrenheit) {
                    String.format(Locale.US, "%.1f °F", (c * 9.0 / 5.0) + 32.0)
                } else {
                    String.format(Locale.US, "%.1f °C", c)
                }
            } ?: "Temp N/A"

        val sessionSummary =
            latestSession?.let { s ->
                val start = s.startPercent?.toInt()?.let { "$it%" } ?: "--"
                val end = s.endPercent?.toInt()?.let { "$it%" } ?: "--"
                "${s.sessionType}: $start -> $end"
            } ?: "No recorded session"

        return WidgetRenderModel(
            percentText = pct,
            stateText = sample.state,
            powerText = power,
            temperatureText = temp,
            healthOrSessionText = sessionSummary,
            isStale = isStale,
            staleNotice = if (isStale) "Stale (system widget quota)" else null,
        )
    }
}
