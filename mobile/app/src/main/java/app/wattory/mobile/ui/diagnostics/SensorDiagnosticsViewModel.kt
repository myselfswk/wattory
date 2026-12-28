package app.wattory.mobile.ui.diagnostics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wattory.mobile.collector.AndroidBatteryCollector
import app.wattory.mobile.collector.BatteryCollector
import app.wattory.mobile.data.BatteryRepository
import app.wattory.mobile.data.LocalBatteryRepository
import app.wattory.mobile.data.WattoryDatabase
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.service.BatteryMonitorService
import app.wattory.mobile.service.MonitoringPreferences
import app.wattory.mobile.service.RetentionCleanupWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val snapshot: BatterySnapshot? = null,
    val isLoading: Boolean = true,
    val continuousMonitoringEnabled: Boolean = false,
    val storedSampleCount: Int = 0,
    val storedSessionCount: Int = 0,
)

class SensorDiagnosticsViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val collector: BatteryCollector = AndroidBatteryCollector(application)
    private val repository: BatteryRepository =
        LocalBatteryRepository(
            WattoryDatabase.getInstance(application).batteryDao(),
        )
    private val preferences = MonitoringPreferences(application)
    private val liveSnapshot = MutableStateFlow<BatterySnapshot?>(null)

    val uiState: StateFlow<DiagnosticsUiState> =
        combine(
            liveSnapshot,
            preferences.continuousMonitoringEnabled,
            repository.observeSampleCount(),
            repository.observeSessions(limit = 100),
        ) { snapshot, monitoring, sampleCount, sessions ->
            DiagnosticsUiState(
                snapshot = snapshot,
                isLoading = snapshot == null,
                continuousMonitoringEnabled = monitoring,
                storedSampleCount = sampleCount,
                storedSessionCount = sessions.size,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DiagnosticsUiState(),
        )

    init {
        RetentionCleanupWorker.scheduleDaily(application)
        viewModelScope.launch {
            collector.observeSnapshots(sampleIntervalMs = 5_000L).collect { snapshot ->
                liveSnapshot.value = snapshot
                repository.recordSnapshot(snapshot)
            }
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
}
