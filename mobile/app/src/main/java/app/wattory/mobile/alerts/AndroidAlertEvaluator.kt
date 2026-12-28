package app.wattory.mobile.alerts

import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

enum class AlertKind {
    LowBattery,
    HighCharge,
    LowCharge,
    FullyCharged,
    HealthWear,
    CycleCount,
    HighTemperature,
}

data class ThresholdRule(
    val kind: AlertKind,
    val label: String,
    val threshold: Double,
    val enabled: Boolean,
)

data class QuietHoursConfig(
    val enabled: Boolean = true,
    val startHour: Int = 22,
    val endHour: Int = 7,
) {
    fun isQuietAt(localTime: LocalTime): Boolean {
        if (!enabled) return false
        val h = localTime.hour
        return if (startHour <= endHour) h in startHour until endHour else h >= startHour || h < endHour
    }
}

data class FiredAlert(
    val kind: AlertKind,
    val message: String,
    val triggeredAt: Instant,
)

class AndroidAlertEvaluator(
    private val cooldownSeconds: Long = 900L,
) {
    private val lastTriggered = mutableMapOf<AlertKind, Instant>()

    fun evaluate(
        snapshot: BatterySnapshot,
        rules: List<ThresholdRule>,
        quietHours: QuietHoursConfig,
        healthPercent: Double?,
        now: Instant = Instant.now(),
        localTime: LocalTime = LocalTime.now(),
    ): List<FiredAlert> {
        if (!snapshot.isPresent || quietHours.isQuietAt(localTime)) return emptyList()

        val fired = mutableListOf<FiredAlert>()
        for (rule in rules.filter { it.enabled }) {
            val prev = lastTriggered[rule.kind]
            if (prev != null && Duration.between(prev, now).seconds < cooldownSeconds) {
                continue
            }

            val matched =
                when (rule.kind) {
                    AlertKind.LowBattery, AlertKind.LowCharge ->
                        snapshot.percent.isValid && (snapshot.percent.value ?: 100.0) <= rule.threshold
                    AlertKind.HighCharge ->
                        snapshot.state == BatteryState.Charging &&
                            snapshot.percent.isValid &&
                            (snapshot.percent.value ?: 0.0) >= rule.threshold
                    AlertKind.FullyCharged ->
                        snapshot.state == BatteryState.Full ||
                            (snapshot.percent.isValid && (snapshot.percent.value ?: 0.0) >= 99.5)
                    AlertKind.HealthWear ->
                        healthPercent != null && (100.0 - healthPercent) >= rule.threshold
                    AlertKind.CycleCount ->
                        snapshot.cycleCount.isValid && (snapshot.cycleCount.value ?: 0) >= rule.threshold
                    AlertKind.HighTemperature ->
                        snapshot.capabilities.supportsTemperature &&
                            snapshot.temperatureC.isValid &&
                            (snapshot.temperatureC.value ?: -999.0) >= rule.threshold
                }

            if (matched) {
                lastTriggered[rule.kind] = now
                fired.add(FiredAlert(rule.kind, "${rule.label} (${rule.threshold})", now))
            }
        }
        return fired
    }
}
