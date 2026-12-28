package app.wattory.mobile.domain

enum class BatteryState {
    Charging,
    Discharging,
    Full,
    NotCharging,
    Unknown,
}

enum class PowerSourceKind {
    Ac,
    Usb,
    Wireless,
    Battery,
    Ups,
    Unknown,
}

enum class FieldStatus {
    Supported,
    Unsupported,
    NotPresent,
    PermissionRequired,
    Stale,
    Error,
    Unknown,
    ;

    fun hasValue(): Boolean = this == Supported || this == Stale
}

enum class DataFreshness {
    Live,
    Recent,
    Stale,
    Unavailable,
}

enum class MetricSource {
    Measured,
    SystemReported,
    Derived,
    Estimated,
}

enum class Confidence {
    High,
    Medium,
    Low,
    Unavailable,
}

data class MetricReading<T>(
    val value: T?,
    val status: FieldStatus,
    val source: MetricSource,
    val unit: String,
    val note: String? = null,
) {
    val isValid: Boolean
        get() = value != null && status.hasValue()

    companion object {
        fun <T> supported(
            value: T,
            source: MetricSource,
            unit: String,
            note: String? = null,
        ): MetricReading<T> =
            MetricReading(
                value = value,
                status = FieldStatus.Supported,
                source = source,
                unit = unit,
                note = note,
            )

        fun <T> unavailable(
            status: FieldStatus,
            source: MetricSource,
            unit: String,
            note: String? = null,
        ): MetricReading<T> {
            require(status != FieldStatus.Supported) {
                "Unavailable reading cannot have Supported status"
            }
            return MetricReading(
                value = null,
                status = status,
                source = source,
                unit = unit,
                note = note,
            )
        }
    }
}

data class BatteryCapabilities(
    val supportsVoltage: Boolean = false,
    val supportsCurrent: Boolean = false,
    val supportsPower: Boolean = false,
    val supportsTemperature: Boolean = false,
    val supportsDesignCapacity: Boolean = false,
    val supportsFullCapacity: Boolean = false,
    val supportsCycleCount: Boolean = false,
    val supportsTimeToEmpty: Boolean = false,
    val supportsTimeToFull: Boolean = false,
    val supportsMultipleBatteries: Boolean = false,
)

data class BatterySnapshot(
    val batteryId: String,
    val name: String,
    val isPresent: Boolean,
    val state: BatteryState,
    val sourceKind: PowerSourceKind,
    val percent: MetricReading<Double>,
    val voltageVolts: MetricReading<Double>,
    val currentAmps: MetricReading<Double>,
    val powerWatts: MetricReading<Double>,
    val energyWh: MetricReading<Double>,
    val energyFullWh: MetricReading<Double>,
    val energyDesignWh: MetricReading<Double>,
    val chargeAh: MetricReading<Double>,
    val chargeFullAh: MetricReading<Double>,
    val chargeDesignAh: MetricReading<Double>,
    val cycleCount: MetricReading<Int>,
    val temperatureC: MetricReading<Double>,
    val timeToEmptySeconds: MetricReading<Long>,
    val timeToFullSeconds: MetricReading<Long>,
    val collectedAtUtcIso: String,
    val freshness: DataFreshness,
    val platform: String,
    val sourceApi: String,
    val capabilities: BatteryCapabilities,
    val rawReadings: Map<String, String> = emptyMap(),
)
