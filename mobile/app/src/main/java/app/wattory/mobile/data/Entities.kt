package app.wattory.mobile.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "battery_devices")
data class BatteryDeviceEntity(
    @PrimaryKey val batteryId: String,
    val name: String,
    val platform: String,
    val firstSeenUtcIso: String,
    val lastSeenUtcIso: String,
)

@Entity(
    tableName = "battery_samples",
    foreignKeys = [
        ForeignKey(
            entity = BatteryDeviceEntity::class,
            parentColumns = ["batteryId"],
            childColumns = ["batteryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("batteryId"), Index("collectedAtUtcIso")],
)
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batteryId: String,
    val collectedAtUtcIso: String,
    val isPresent: Boolean,
    val state: String,
    val sourceKind: String,
    val percent: Double?,
    val percentStatus: String,
    val voltageVolts: Double?,
    val voltageStatus: String,
    val currentAmps: Double?,
    val currentStatus: String,
    val powerWatts: Double?,
    val powerStatus: String,
    val temperatureC: Double?,
    val temperatureStatus: String,
    val chargeAh: Double?,
    val energyWh: Double?,
    val cycleCount: Int?,
    val sourceApi: String,
    val freshness: String,
)

@Entity(
    tableName = "health_snapshots",
    indices = [Index("batteryId"), Index("collectedAtUtcIso")],
)
data class HealthSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batteryId: String,
    val collectedAtUtcIso: String,
    val designCapacityAh: Double?,
    val fullChargeCapacityAh: Double?,
    val healthPercent: Double?,
    val cycleCount: Int?,
    val confidence: String,
    val source: String,
)

@Entity(
    tableName = "battery_sessions",
    indices = [Index("batteryId"), Index("startedAtUtcIso")],
)
data class BatterySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batteryId: String,
    val sessionType: String,
    val startedAtUtcIso: String,
    val endedAtUtcIso: String?,
    val startPercent: Double?,
    val endPercent: Double?,
    val sourceKind: String,
    val isOpen: Boolean,
)
