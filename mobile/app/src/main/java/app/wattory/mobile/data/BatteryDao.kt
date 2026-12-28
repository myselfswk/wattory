package app.wattory.mobile.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BatteryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: BatteryDeviceEntity)

    @Query("SELECT * FROM battery_devices WHERE batteryId = :batteryId LIMIT 1")
    suspend fun getDevice(batteryId: String): BatteryDeviceEntity?

    @Query("SELECT * FROM battery_devices ORDER BY lastSeenUtcIso DESC")
    fun observeDevices(): Flow<List<BatteryDeviceEntity>>

    @Insert
    suspend fun insertSample(sample: BatterySampleEntity): Long

    @Query("SELECT * FROM battery_samples ORDER BY id DESC LIMIT :limit")
    fun observeRecentSamples(limit: Int = 100): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples ORDER BY id DESC LIMIT 1")
    fun observeLatestSample(): Flow<BatterySampleEntity?>

    @Query("SELECT COUNT(*) FROM battery_samples")
    fun observeSampleCount(): Flow<Int>

    @Query("DELETE FROM battery_samples WHERE collectedAtUtcIso < :cutoffUtcIso")
    suspend fun deleteSamplesBefore(cutoffUtcIso: String): Int

    @Insert
    suspend fun insertHealthSnapshot(snapshot: HealthSnapshotEntity): Long

    @Query("SELECT * FROM health_snapshots ORDER BY id DESC LIMIT :limit")
    fun observeHealthSnapshots(limit: Int = 30): Flow<List<HealthSnapshotEntity>>

    @Insert
    suspend fun insertSession(session: BatterySessionEntity): Long

    @Update
    suspend fun updateSession(session: BatterySessionEntity)

    @Query("SELECT * FROM battery_sessions WHERE batteryId = :batteryId AND isOpen = 1 LIMIT 1")
    suspend fun getOpenSession(batteryId: String): BatterySessionEntity?

    @Query("SELECT * FROM battery_sessions ORDER BY id DESC LIMIT :limit")
    fun observeSessions(limit: Int = 50): Flow<List<BatterySessionEntity>>

    @Query("DELETE FROM battery_samples")
    suspend fun clearAllSamples()

    @Query("DELETE FROM health_snapshots")
    suspend fun clearAllHealthSnapshots()

    @Query("DELETE FROM battery_sessions")
    suspend fun clearAllSessions()
}
