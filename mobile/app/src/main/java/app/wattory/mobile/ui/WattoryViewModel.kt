package app.wattory.mobile.ui

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wattory.mobile.R
import app.wattory.mobile.alerts.AlertKind
import app.wattory.mobile.alerts.AndroidAlertEvaluator
import app.wattory.mobile.alerts.QuietHoursConfig
import app.wattory.mobile.alerts.ThresholdRule
import app.wattory.mobile.collector.AndroidBatteryCollector
import app.wattory.mobile.collector.BatteryCollector
import app.wattory.mobile.data.BatteryRepository
import app.wattory.mobile.data.BatterySampleEntity
import app.wattory.mobile.data.BatterySessionEntity
import app.wattory.mobile.data.LocalBatteryRepository
import app.wattory.mobile.data.WattoryDatabase
import app.wattory.mobile.domain.BatteryCalculations
import app.wattory.mobile.domain.BatteryCapabilities
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import app.wattory.mobile.domain.BatteryUnits
import app.wattory.mobile.domain.ChargeUnit
import app.wattory.mobile.domain.DataFreshness
import app.wattory.mobile.domain.FieldStatus
import app.wattory.mobile.domain.HealthCalculationResult
import app.wattory.mobile.domain.MetricReading
import app.wattory.mobile.domain.MetricSource
import app.wattory.mobile.domain.PowerSourceKind
import app.wattory.mobile.service.BatteryMonitorService
import app.wattory.mobile.service.MonitoringPreferences
import app.wattory.mobile.service.RetentionCleanupWorker
import app.wattory.mobile.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AnalyticsRange(
    val label: String,
) {
    Session("Session"),
    Daily("Daily"),
    Weekly("Weekly"),
    Monthly("Monthly"),
}

data class AlertRuleUi(
    val id: String,
    val kind: AlertKind,
    val title: String,
    val unitSuffix: String,
    val thresholdValue: Float,
    val minRange: Float,
    val maxRange: Float,
    val adjustable: Boolean = true,
    val enabled: Boolean,
    val requiresTemperatureSupport: Boolean = false,
) {
    val thresholdText: String
        get() =
            when (kind) {
                AlertKind.LowBattery -> "Below ${thresholdValue.toInt()}$unitSuffix"
                AlertKind.HighCharge -> "Reach ${thresholdValue.toInt()}$unitSuffix"
                AlertKind.FullyCharged -> "At 100%"
                AlertKind.HighTemperature -> "Above ${thresholdValue.toInt()} $unitSuffix"
                else -> "${thresholdValue.toInt()} $unitSuffix"
            }
}

data class WattoryUiState(
    val snapshot: BatterySnapshot? = null,
    val isLoading: Boolean = true,
    val recentSamples: List<BatterySampleEntity> = emptyList(),
    val sessions: List<BatterySessionEntity> = emptyList(),
    val sessionTags: Map<Long, String> = emptyMap(),
    val customDesignMah: Int? = null,
    val continuousMonitoringEnabled: Boolean = false,
    val demoModeEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val selectedRange: AnalyticsRange = AnalyticsRange.Session,
    val quietHoursEnabled: Boolean = true,
    val alertRules: List<AlertRuleUi> = defaultAlertRules(),
)

private fun defaultAlertRules(): List<AlertRuleUi> =
    listOf(
        AlertRuleUi(
            id = "low_battery",
            kind = AlertKind.LowBattery,
            title = "Low Battery Warning",
            unitSuffix = "%",
            thresholdValue = 20f,
            minRange = 5f,
            maxRange = 40f,
            enabled = true,
        ),
        AlertRuleUi(
            id = "high_charge",
            kind = AlertKind.HighCharge,
            title = "Charge Limit Reminder",
            unitSuffix = "%",
            thresholdValue = 80f,
            minRange = 60f,
            maxRange = 95f,
            enabled = false,
        ),
        AlertRuleUi(
            id = "full_charge",
            kind = AlertKind.FullyCharged,
            title = "Full Charge Alert",
            unitSuffix = "%",
            thresholdValue = 100f,
            minRange = 100f,
            maxRange = 100f,
            adjustable = false,
            enabled = false,
        ),
        AlertRuleUi(
            id = "high_temp",
            kind = AlertKind.HighTemperature,
            title = "High Temperature Alert",
            unitSuffix = "°C",
            thresholdValue = 42f,
            minRange = 36f,
            maxRange = 50f,
            enabled = true,
            requiresTemperatureSupport = true,
        ),
    )

class WattoryViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val collector: BatteryCollector = AndroidBatteryCollector(application)
    private val repository: BatteryRepository =
        LocalBatteryRepository(
            WattoryDatabase.getInstance(application).batteryDao(),
        )
    private val preferences = MonitoringPreferences(application)
    private val alertEvaluator = AndroidAlertEvaluator()

    private val liveSnapshot = MutableStateFlow<BatterySnapshot?>(null)
    private val demoMode = MutableStateFlow(false)
    private val themeMode = MutableStateFlow(ThemeMode.System)
    private val selectedRange = MutableStateFlow(AnalyticsRange.Session)
    private val quietHoursEnabled = MutableStateFlow(true)
    private val alertRules = MutableStateFlow(defaultAlertRules())
    private val customDesignMah = MutableStateFlow<Int?>(null)
    private val sessionTags = MutableStateFlow<Map<Long, String>>(emptyMap())

    private val uiPrefsFlow =
        combine(
            combine(demoMode, themeMode, selectedRange) { d, t, r -> Triple(d, t, r) },
            combine(quietHoursEnabled, alertRules, customDesignMah, sessionTags) { q, rules, cap, tags ->
                ExtraPrefs(q, rules, cap, tags)
            },
        ) { core, extra ->
            UiPrefs(
                demo = core.first,
                theme = core.second,
                range = core.third,
                quiet = extra.quiet,
                rules = extra.rules,
                customMah = extra.customMah,
                tags = extra.tags,
            )
        }

    val uiState: StateFlow<WattoryUiState> =
        combine(
            liveSnapshot,
            repository.observeRecentSamples(limit = 120),
            repository.observeSessions(limit = 50),
            preferences.continuousMonitoringEnabled,
            uiPrefsFlow,
        ) { snapshot, samples, sessions, monitoring, uiPrefs ->
            val baseSnapshot = if (uiPrefs.demo) demoChargingSnapshot() else snapshot
            val effectiveSnapshot = applyCustomCapacityIfSet(baseSnapshot, uiPrefs.customMah)
            WattoryUiState(
                snapshot = effectiveSnapshot,
                isLoading = effectiveSnapshot == null,
                recentSamples = samples,
                sessions = sessions,
                sessionTags = uiPrefs.tags,
                customDesignMah = uiPrefs.customMah,
                continuousMonitoringEnabled = monitoring,
                demoModeEnabled = uiPrefs.demo,
                themeMode = uiPrefs.theme,
                selectedRange = uiPrefs.range,
                quietHoursEnabled = uiPrefs.quiet,
                alertRules = uiPrefs.rules,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = WattoryUiState(),
        )

    init {
        RetentionCleanupWorker.scheduleDaily(application)
        viewModelScope.launch {
            collector.observeSnapshots(sampleIntervalMs = 5_000L).collect { snapshot ->
                liveSnapshot.value = snapshot
                repository.recordSnapshot(snapshot)
                evaluateAndNotifyAlerts(snapshot)
            }
        }
    }

    private fun applyCustomCapacityIfSet(
        snapshot: BatterySnapshot?,
        overrideMah: Int?,
    ): BatterySnapshot? {
        if (snapshot == null || overrideMah == null || overrideMah <= 0) return snapshot
        val designAh = BatteryUnits.normalizeChargeAh(overrideMah.toDouble(), ChargeUnit.MilliAmpHours)
        val designReading = MetricReading.supported(designAh, MetricSource.SystemReported, "Ah")
        val updatedChargeAh =
            if (snapshot.chargeAh.isValid) {
                snapshot.chargeAh
            } else {
                val pct = snapshot.percent.value
                if (pct != null) {
                    MetricReading.supported(designAh * (pct / 100.0), MetricSource.Estimated, "Ah")
                } else {
                    snapshot.chargeAh
                }
            }
        return snapshot.copy(
            chargeDesignAh = designReading,
            chargeAh = updatedChargeAh,
            capabilities = snapshot.capabilities.copy(supportsDesignCapacity = true),
        )
    }

    private fun evaluateAndNotifyAlerts(snapshot: BatterySnapshot) {
        val rules =
            alertRules.value.map {
                ThresholdRule(
                    kind = it.kind,
                    label = it.title,
                    threshold = it.thresholdValue.toDouble(),
                    enabled = it.enabled,
                )
            }
        val healthPct =
            (
                BatteryCalculations.computeHealthEstimate(
                    snapshot.chargeFullAh,
                    snapshot.chargeDesignAh,
                ) as? HealthCalculationResult.Valid
            )?.estimate?.healthPercent

        val fired =
            alertEvaluator.evaluate(
                snapshot = snapshot,
                rules = rules,
                quietHours = QuietHoursConfig(enabled = quietHoursEnabled.value),
                healthPercent = healthPct,
            )
        if (fired.isEmpty()) return

        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Battery Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        fired.forEachIndexed { idx, alert ->
            val notif =
                NotificationCompat
                    .Builder(app, ALERT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_wattory)
                    .setContentTitle("Wattory Alert")
                    .setContentText(alert.message)
                    .setAutoCancel(true)
                    .build()
            nm.notify(2000 + idx, notif)
        }
    }

    fun refreshNow() {
        viewModelScope.launch {
            val snapshot = collector.currentSnapshot()
            liveSnapshot.value = snapshot
            repository.recordSnapshot(snapshot)
        }
    }

    fun setContinuousMonitoring(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setContinuousMonitoringEnabled(enabled)
            val app = getApplication<Application>()
            if (enabled) {
                BatteryMonitorService.start(app)
            } else {
                BatteryMonitorService.stop(app)
            }
        }
    }

    fun setDemoMode(enabled: Boolean) {
        demoMode.value = enabled
    }

    fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
    }

    fun selectAnalyticsRange(range: AnalyticsRange) {
        selectedRange.value = range
    }

    fun toggleQuietHours(enabled: Boolean) {
        quietHoursEnabled.value = enabled
    }

    fun toggleAlertRule(id: String) {
        alertRules.value =
            alertRules.value.map { rule ->
                if (rule.id == id) rule.copy(enabled = !rule.enabled) else rule
            }
    }

    fun updateAlertThreshold(
        id: String,
        value: Float,
    ) {
        alertRules.value =
            alertRules.value.map { rule ->
                if (rule.id == id) rule.copy(thresholdValue = value) else rule
            }
    }

    fun setCustomDesignMah(mah: Int?) {
        customDesignMah.value = mah
    }

    fun tagSession(
        sessionId: Long,
        tag: String,
    ) {
        sessionTags.value = sessionTags.value + (sessionId to tag)
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    private data class ExtraPrefs(
        val quiet: Boolean,
        val rules: List<AlertRuleUi>,
        val customMah: Int?,
        val tags: Map<Long, String>,
    )

    private data class UiPrefs(
        val demo: Boolean,
        val theme: ThemeMode,
        val range: AnalyticsRange,
        val quiet: Boolean,
        val rules: List<AlertRuleUi>,
        val customMah: Int?,
        val tags: Map<Long, String>,
    )

    companion object {
        private const val ALERT_CHANNEL_ID = "wattory_alerts"

        fun demoChargingSnapshot(): BatterySnapshot =
            BatterySnapshot(
                batteryId = "demo-bat0",
                name = "Phone Battery",
                isPresent = true,
                state = BatteryState.Charging,
                sourceKind = PowerSourceKind.Usb,
                percent = MetricReading.supported(82.0, MetricSource.SystemReported, "%"),
                voltageVolts = MetricReading.supported(4.10, MetricSource.Measured, "V"),
                currentAmps = MetricReading.supported(2.05, MetricSource.Measured, "A"),
                powerWatts = MetricReading.supported(8.41, MetricSource.Derived, "W"),
                energyWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
                energyFullWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
                energyDesignWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
                chargeAh = MetricReading.supported(3.854, MetricSource.SystemReported, "Ah"),
                chargeFullAh = MetricReading.supported(4.70, MetricSource.SystemReported, "Ah"),
                chargeDesignAh = MetricReading.supported(5.00, MetricSource.SystemReported, "Ah"),
                cycleCount = MetricReading.supported(284, MetricSource.SystemReported, "cycles"),
                temperatureC = MetricReading.supported(32.0, MetricSource.Measured, "C"),
                timeToEmptySeconds = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s"),
                timeToFullSeconds = MetricReading.supported(4320L, MetricSource.Estimated, "s"),
                collectedAtUtcIso = "2026-12-28T15:05:00Z",
                freshness = DataFreshness.Live,
                platform = "android",
                sourceApi = "BatteryManager",
                capabilities =
                    BatteryCapabilities(
                        supportsVoltage = true,
                        supportsCurrent = true,
                        supportsPower = true,
                        supportsTemperature = true,
                        supportsDesignCapacity = true,
                        supportsFullCapacity = true,
                        supportsCycleCount = true,
                        supportsTimeToFull = true,
                    ),
                rawReadings =
                    mapOf(
                        "Battery Technology" to "Li-poly",
                        "System Health" to "Good",
                        "Rated Capacity" to "5000 mAh",
                        "Remaining Charge" to "3854 mAh",
                        "Voltage Sensor" to "4100 mV",
                        "Temperature Sensor" to "32.0 °C",
                        "Instant Current Sensor" to "2050 mA (2050000 µA)",
                    ),
            )
    }
}
