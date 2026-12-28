package app.wattory.mobile.collector

import app.wattory.mobile.domain.BatterySnapshot
import kotlinx.coroutines.flow.Flow

/**
 * Platform-agnostic battery collector boundary so repositories and tests
 * can swap in fake collectors without touching Android system services.
 */
interface BatteryCollector {
    fun currentSnapshot(): BatterySnapshot

    fun observeSnapshots(sampleIntervalMs: Long = 5_000L): Flow<BatterySnapshot>
}
