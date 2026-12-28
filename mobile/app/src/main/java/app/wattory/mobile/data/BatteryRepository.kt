package app.wattory.mobile.data

import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import kotlinx.coroutines.flow.Flow

interface BatteryRepository {
    fun observeDevices(): Flow<List<BatteryDeviceEntity>>

    fun observeLatestSample(): Flow<BatterySampleEntity?>

    fun observeRecentSamples(limit: Int = 100): Flow<List<BatterySampleEntity>>

    fun observeSampleCount(): Flow<Int>

    fun observeSessions(limit: Int = 50): Flow<List<BatterySessionEntity>>

    suspend fun recordSnapshot(snapshot: BatterySnapshot)

    suspend fun pruneSamplesBefore(cutoffUtcIso: String): Int

    suspend fun clearHistory()
}

class LocalBatteryRepository(
    private val dao: BatteryDao,
) : BatteryRepository {
    override fun observeDevices(): Flow<List<BatteryDeviceEntity>> = dao.observeDevices()

    override fun observeLatestSample(): Flow<BatterySampleEntity?> = dao.observeLatestSample()

    override fun observeRecentSamples(limit: Int): Flow<List<BatterySampleEntity>> = dao.observeRecentSamples(limit)

    override fun observeSampleCount(): Flow<Int> = dao.observeSampleCount()

    override fun observeSessions(limit: Int): Flow<List<BatterySessionEntity>> = dao.observeSessions(limit)

    override suspend fun recordSnapshot(snapshot: BatterySnapshot) {
        val existingDevice = dao.getDevice(snapshot.batteryId)
        dao.upsertDevice(
            BatteryDeviceEntity(
                batteryId = snapshot.batteryId,
                name = snapshot.name,
                platform = snapshot.platform,
                firstSeenUtcIso = existingDevice?.firstSeenUtcIso ?: snapshot.collectedAtUtcIso,
                lastSeenUtcIso = snapshot.collectedAtUtcIso,
            ),
        )

        dao.insertSample(snapshot.toSampleEntity())
        updateSessionTracking(snapshot)
    }

    override suspend fun pruneSamplesBefore(cutoffUtcIso: String): Int = dao.deleteSamplesBefore(cutoffUtcIso)

    override suspend fun clearHistory() {
        dao.clearAllSamples()
        dao.clearAllHealthSnapshots()
        dao.clearAllSessions()
    }

    private suspend fun updateSessionTracking(snapshot: BatterySnapshot) {
        if (!snapshot.isPresent) return
        val sessionType =
            when (snapshot.state) {
                BatteryState.Charging -> "Charging"
                BatteryState.Discharging -> "Discharging"
                else -> null
            }

        val openSession = dao.getOpenSession(snapshot.batteryId)
        if (sessionType == null) {
            if (openSession != null) {
                dao.updateSession(
                    openSession.copy(
                        endedAtUtcIso = snapshot.collectedAtUtcIso,
                        endPercent = snapshot.percent.value,
                        isOpen = false,
                    ),
                )
            }
            return
        }

        if (openSession == null) {
            dao.insertSession(
                BatterySessionEntity(
                    batteryId = snapshot.batteryId,
                    sessionType = sessionType,
                    startedAtUtcIso = snapshot.collectedAtUtcIso,
                    endedAtUtcIso = null,
                    startPercent = snapshot.percent.value,
                    endPercent = snapshot.percent.value,
                    sourceKind = snapshot.sourceKind.name,
                    isOpen = true,
                ),
            )
        } else if (openSession.sessionType != sessionType) {
            dao.updateSession(
                openSession.copy(
                    endedAtUtcIso = snapshot.collectedAtUtcIso,
                    endPercent = snapshot.percent.value,
                    isOpen = false,
                ),
            )
            dao.insertSession(
                BatterySessionEntity(
                    batteryId = snapshot.batteryId,
                    sessionType = sessionType,
                    startedAtUtcIso = snapshot.collectedAtUtcIso,
                    endedAtUtcIso = null,
                    startPercent = snapshot.percent.value,
                    endPercent = snapshot.percent.value,
                    sourceKind = snapshot.sourceKind.name,
                    isOpen = true,
                ),
            )
        } else {
            dao.updateSession(
                openSession.copy(
                    endPercent = snapshot.percent.value,
                ),
            )
        }
    }
}

fun BatterySnapshot.toSampleEntity(): BatterySampleEntity =
    BatterySampleEntity(
        batteryId = batteryId,
        collectedAtUtcIso = collectedAtUtcIso,
        isPresent = isPresent,
        state = state.name,
        sourceKind = sourceKind.name,
        percent = percent.value,
        percentStatus = percent.status.name,
        voltageVolts = voltageVolts.value,
        voltageStatus = voltageVolts.status.name,
        currentAmps = currentAmps.value,
        currentStatus = currentAmps.status.name,
        powerWatts = powerWatts.value,
        powerStatus = powerWatts.status.name,
        temperatureC = temperatureC.value,
        temperatureStatus = temperatureC.status.name,
        chargeAh = chargeAh.value,
        energyWh = energyWh.value,
        cycleCount = cycleCount.value,
        sourceApi = sourceApi,
        freshness = freshness.name,
    )
