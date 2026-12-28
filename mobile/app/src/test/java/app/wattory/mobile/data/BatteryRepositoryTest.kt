package app.wattory.mobile.data

import app.wattory.mobile.collector.AndroidBatteryCollector
import app.wattory.mobile.collector.BatteryCollector
import app.wattory.mobile.domain.BatteryCapabilities
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import app.wattory.mobile.domain.DataFreshness
import app.wattory.mobile.domain.FieldStatus
import app.wattory.mobile.domain.MetricReading
import app.wattory.mobile.domain.MetricSource
import app.wattory.mobile.domain.PowerSourceKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeBatteryCollector(
    private val snapshot: BatterySnapshot,
) : BatteryCollector {
    override fun currentSnapshot(): BatterySnapshot = snapshot

    override fun observeSnapshots(sampleIntervalMs: Long): Flow<BatterySnapshot> = flowOf(snapshot)
}

private class InMemoryBatteryDao : BatteryDao {
    private val devices = LinkedHashMap<String, BatteryDeviceEntity>()
    private val samples = mutableListOf<BatterySampleEntity>()
    private val healthSnapshots = mutableListOf<HealthSnapshotEntity>()
    private val sessions = mutableListOf<BatterySessionEntity>()

    private val devicesFlow = MutableStateFlow<List<BatteryDeviceEntity>>(emptyList())
    private val samplesFlow = MutableStateFlow<List<BatterySampleEntity>>(emptyList())
    private val healthFlow = MutableStateFlow<List<HealthSnapshotEntity>>(emptyList())
    private val sessionsFlow = MutableStateFlow<List<BatterySessionEntity>>(emptyList())

    override suspend fun upsertDevice(device: BatteryDeviceEntity) {
        devices[device.batteryId] = device
        devicesFlow.value = devices.values.toList()
    }

    override suspend fun getDevice(batteryId: String): BatteryDeviceEntity? = devices[batteryId]

    override fun observeDevices(): Flow<List<BatteryDeviceEntity>> = devicesFlow

    override suspend fun insertSample(sample: BatterySampleEntity): Long {
        val nextId = (samples.maxOfOrNull { it.id } ?: 0L) + 1L
        samples.add(sample.copy(id = nextId))
        samplesFlow.value = samples.toList()
        return nextId
    }

    override fun observeRecentSamples(limit: Int): Flow<List<BatterySampleEntity>> = samplesFlow.map { it.asReversed().take(limit) }

    override fun observeLatestSample(): Flow<BatterySampleEntity?> = samplesFlow.map { it.lastOrNull() }

    override fun observeSampleCount(): Flow<Int> = samplesFlow.map { it.size }

    override suspend fun deleteSamplesBefore(cutoffUtcIso: String): Int {
        val before = samples.size
        samples.removeAll { it.collectedAtUtcIso < cutoffUtcIso }
        samplesFlow.value = samples.toList()
        return before - samples.size
    }

    override suspend fun insertHealthSnapshot(snapshot: HealthSnapshotEntity): Long {
        val nextId = (healthSnapshots.maxOfOrNull { it.id } ?: 0L) + 1L
        healthSnapshots.add(snapshot.copy(id = nextId))
        healthFlow.value = healthSnapshots.toList()
        return nextId
    }

    override fun observeHealthSnapshots(limit: Int): Flow<List<HealthSnapshotEntity>> = healthFlow.map { it.asReversed().take(limit) }

    override suspend fun insertSession(session: BatterySessionEntity): Long {
        val nextId = (sessions.maxOfOrNull { it.id } ?: 0L) + 1L
        sessions.add(session.copy(id = nextId))
        sessionsFlow.value = sessions.toList()
        return nextId
    }

    override suspend fun updateSession(session: BatterySessionEntity) {
        val idx = sessions.indexOfFirst { it.id == session.id }
        if (idx >= 0) {
            sessions[idx] = session
            sessionsFlow.value = sessions.toList()
        }
    }

    override suspend fun getOpenSession(batteryId: String): BatterySessionEntity? =
        sessions.lastOrNull { it.batteryId == batteryId && it.isOpen }

    override fun observeSessions(limit: Int): Flow<List<BatterySessionEntity>> = sessionsFlow.map { it.asReversed().take(limit) }

    override suspend fun clearAllSamples() {
        samples.clear()
        samplesFlow.value = emptyList()
    }

    override suspend fun clearAllHealthSnapshots() {
        healthSnapshots.clear()
        healthFlow.value = emptyList()
    }

    override suspend fun clearAllSessions() {
        sessions.clear()
        sessionsFlow.value = emptyList()
    }
}

class BatteryRepositoryTest {
    @Test
    fun recordsSnapshotAndPreservesUnsupportedCurrentWithoutZeroCoercion() =
        runTest {
            val dao = InMemoryBatteryDao()
            val repo = LocalBatteryRepository(dao)
            val collector =
                FakeBatteryCollector(
                    sampleSnapshot(
                        state = BatteryState.Charging,
                        percent = 65.0,
                        currentAmps = null,
                        collectedAt = "2026-12-28T16:00:00Z",
                    ),
                )

            repo.recordSnapshot(collector.currentSnapshot())

            val latest = repo.observeLatestSample().first()!!
            assertEquals(65.0, latest.percent!!, 1e-9)
            assertNull(latest.currentAmps)
            assertEquals(FieldStatus.Unsupported.name, latest.currentStatus)
            assertNull(latest.powerWatts)
        }

    @Test
    fun tracksSessionTransitionsAndClearHistory() =
        runTest {
            val dao = InMemoryBatteryDao()
            val repo = LocalBatteryRepository(dao)

            repo.recordSnapshot(sampleSnapshot(BatteryState.Charging, 50.0, 1.5, "2026-12-28T16:00:00Z"))
            repo.recordSnapshot(sampleSnapshot(BatteryState.Charging, 58.0, 1.4, "2026-12-28T16:05:00Z"))
            repo.recordSnapshot(sampleSnapshot(BatteryState.Discharging, 57.0, -0.8, "2026-12-28T16:10:00Z"))

            val sessions = repo.observeSessions().first()
            assertEquals(2, sessions.size)
            assertEquals("Discharging", sessions[0].sessionType)
            assertTrue(sessions[0].isOpen)
            assertEquals("Charging", sessions[1].sessionType)
            assertFalse(sessions[1].isOpen)

            repo.clearHistory()
            assertEquals(0, repo.observeSampleCount().first())
            assertTrue(repo.observeSessions().first().isEmpty())
        }

    @Test
    fun noBatterySnapshotMarksIsPresentFalseAndFieldsNotPresent() {
        val snap = AndroidBatteryCollector.noBatterySnapshot("2026-12-28T16:00:00Z", "Emulator")
        assertFalse(snap.isPresent)
        assertNull(snap.percent.value)
        assertEquals(FieldStatus.NotPresent, snap.percent.status)
    }

    private fun sampleSnapshot(
        state: BatteryState,
        percent: Double,
        currentAmps: Double?,
        collectedAt: String,
    ): BatterySnapshot {
        val currentReading =
            if (currentAmps != null) {
                MetricReading.supported(currentAmps, MetricSource.Measured, "A")
            } else {
                MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Measured, "A")
            }
        val powerReading =
            if (currentAmps != null) {
                MetricReading.supported(4.0 * currentAmps, MetricSource.Derived, "W")
            } else {
                MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Derived, "W")
            }
        return BatterySnapshot(
            batteryId = "android-primary",
            name = "Device Battery",
            isPresent = true,
            state = state,
            sourceKind = if (state == BatteryState.Charging) PowerSourceKind.Usb else PowerSourceKind.Battery,
            percent = MetricReading.supported(percent, MetricSource.SystemReported, "%"),
            voltageVolts = MetricReading.supported(4.0, MetricSource.Measured, "V"),
            currentAmps = currentReading,
            powerWatts = powerReading,
            energyWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
            energyFullWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
            energyDesignWh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Wh"),
            chargeAh = MetricReading.supported(2.5, MetricSource.SystemReported, "Ah"),
            chargeFullAh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Ah"),
            chargeDesignAh = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "Ah"),
            cycleCount = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.SystemReported, "cycles"),
            temperatureC = MetricReading.supported(31.0, MetricSource.Measured, "C"),
            timeToEmptySeconds = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s"),
            timeToFullSeconds = MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s"),
            collectedAtUtcIso = collectedAt,
            freshness = DataFreshness.Live,
            platform = "android",
            sourceApi = "BatteryManager",
            capabilities = BatteryCapabilities(supportsVoltage = true, supportsCurrent = currentAmps != null),
        )
    }
}
