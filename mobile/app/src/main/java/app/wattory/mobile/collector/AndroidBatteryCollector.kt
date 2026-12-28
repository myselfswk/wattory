package app.wattory.mobile.collector

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import app.wattory.mobile.domain.BatteryCalculations
import app.wattory.mobile.domain.BatteryCapabilities
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.BatteryState
import app.wattory.mobile.domain.BatteryUnits
import app.wattory.mobile.domain.ChargeUnit
import app.wattory.mobile.domain.CurrentUnit
import app.wattory.mobile.domain.DataFreshness
import app.wattory.mobile.domain.EnergyUnit
import app.wattory.mobile.domain.FieldStatus
import app.wattory.mobile.domain.MetricReading
import app.wattory.mobile.domain.MetricSource
import app.wattory.mobile.domain.PowerSourceKind
import app.wattory.mobile.domain.TemperatureUnit
import app.wattory.mobile.domain.VoltageUnit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToLong

class AndroidBatteryCollector(
    private val context: Context,
) : BatteryCollector {
    private val batteryManager: BatteryManager? =
        context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

    private val cachedPowerProfileMah: Double? by lazy {
        readPowerProfileCapacityMah(context)
    }

    override fun currentSnapshot(): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return mapIntentAndManager(intent)
    }

    override fun observeSnapshots(sampleIntervalMs: Long): Flow<BatterySnapshot> =
        callbackFlow {
            val emitCurrent = { intent: Intent? ->
                trySend(mapIntentAndManager(intent))
            }

            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        ctx: Context?,
                        intent: Intent?,
                    ) {
                        emitCurrent(intent)
                    }
                }

            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    context.registerReceiver(receiver, filter)
                }
            emitCurrent(sticky)

            val ticker =
                launch {
                    while (isActive) {
                        delay(sampleIntervalMs.coerceAtLeast(2_000L))
                        val latest = context.registerReceiver(null, filter)
                        emitCurrent(latest)
                    }
                }

            awaitClose {
                ticker.cancel()
                runCatching { context.unregisterReceiver(receiver) }
            }
        }

    internal fun mapIntentAndManager(intent: Intent?): BatterySnapshot {
        val nowIso = Instant.now().toString()
        if (intent == null) {
            return noBatterySnapshot(
                collectedAtUtcIso = nowIso,
                note = "Battery status unavailable",
            )
        }

        val isPresent = intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
        if (!isPresent) {
            return noBatterySnapshot(
                collectedAtUtcIso = nowIso,
                note = "No battery detected",
            )
        }

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val statusExtra = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val healthExtra = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val pluggedExtra = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val tempDeciC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() } ?: "Li-ion"

        val state = mapBatteryState(statusExtra)
        val sourceKind = mapPowerSource(pluggedExtra, state)
        val osHealthLabel = mapBatteryHealthLabel(healthExtra)

        val percentVal =
            if (level >= 0 && scale > 0) {
                ((level.toDouble() / scale.toDouble()) * 100.0).coerceIn(0.0, 100.0)
            } else {
                null
            }

        val percentReading =
            if (percentVal != null) {
                MetricReading.supported(
                    value = percentVal,
                    source = MetricSource.SystemReported,
                    unit = "%",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.SystemReported,
                    unit = "%",
                )
            }

        // Some OEMs report EXTRA_VOLTAGE in V (e.g. 4) instead of mV (4100)
        val normalizedVoltageMv =
            when {
                voltageMv in 1..20 -> voltageMv * 1000
                voltageMv > 20 -> voltageMv
                else -> -1
            }

        val voltageReading =
            if (normalizedVoltageMv > 0) {
                MetricReading.supported(
                    value = BatteryUnits.normalizeVoltageVolts(normalizedVoltageMv.toDouble(), VoltageUnit.MilliVolts),
                    source = MetricSource.Measured,
                    unit = "V",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.Measured,
                    unit = "V",
                )
            }

        val tempReading =
            if (tempDeciC != Int.MIN_VALUE && tempDeciC in -400..1200) {
                MetricReading.supported(
                    value = BatteryUnits.normalizeTemperatureC(tempDeciC.toDouble(), TemperatureUnit.DeciCelsius),
                    source = MetricSource.Measured,
                    unit = "C",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.Measured,
                    unit = "C",
                )
            }

        val currentNowRaw = queryLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentAvgRaw = queryLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val chargeCounterUah = queryLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val energyCounterNwh = queryLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)

        val currentReading =
            if (currentNowRaw != null) {
                val amps = normalizeOemCurrentToAmps(currentNowRaw, state)
                MetricReading.supported(
                    value = amps,
                    source = MetricSource.Measured,
                    unit = "A",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.Measured,
                    unit = "A",
                )
            }

        val powerReading = BatteryCalculations.derivePowerWatts(voltageReading, currentReading)

        // Design capacity in Ah (from Android PowerProfile mAh)
        val designMah = cachedPowerProfileMah?.takeIf { it >= 500.0 && it <= 30_000.0 }
        val chargeDesignReading =
            if (designMah != null) {
                MetricReading.supported(
                    value = BatteryUnits.normalizeChargeAh(designMah, ChargeUnit.MilliAmpHours),
                    source = MetricSource.SystemReported,
                    unit = "Ah",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.SystemReported,
                    unit = "Ah",
                )
            }

        // Remaining charge in Ah (from CHARGE_COUNTER µAh, or derived from design capacity * %)
        val chargeReading =
            if (chargeCounterUah != null && chargeCounterUah > 0L) {
                val counterAh =
                    if (chargeCounterUah >= 100_000L) {
                        BatteryUnits.normalizeChargeAh(chargeCounterUah.toDouble(), ChargeUnit.MicroAmpHours)
                    } else {
                        BatteryUnits.normalizeChargeAh(chargeCounterUah.toDouble(), ChargeUnit.MilliAmpHours)
                    }
                MetricReading.supported(
                    value = counterAh,
                    source = MetricSource.Measured,
                    unit = "Ah",
                )
            } else if (designMah != null && percentVal != null) {
                MetricReading.supported(
                    value = BatteryUnits.normalizeChargeAh(designMah * (percentVal / 100.0), ChargeUnit.MilliAmpHours),
                    source = MetricSource.Estimated,
                    unit = "Ah",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.SystemReported,
                    unit = "Ah",
                )
            }

        // Estimated Full Charge Capacity in Ah from Coulomb counter at >= 20% SoC
        val chargeFullReading =
            if (chargeCounterUah != null && chargeCounterUah >= 100_000L && percentVal != null && percentVal >= 20.0) {
                val currentAh = BatteryUnits.normalizeChargeAh(chargeCounterUah.toDouble(), ChargeUnit.MicroAmpHours)
                val estimatedFullAh = currentAh / (percentVal / 100.0)
                if (designMah == null || (estimatedFullAh * 1000.0) in (designMah * 0.45)..(designMah * 1.12)) {
                    MetricReading.supported(
                        value = estimatedFullAh,
                        source = MetricSource.Estimated,
                        unit = "Ah",
                    )
                } else {
                    MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "Ah")
                }
            } else {
                MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "Ah")
            }

        val energyReading =
            if (energyCounterNwh != null && energyCounterNwh > 0L) {
                MetricReading.supported(
                    value = BatteryUnits.normalizeEnergyWh(energyCounterNwh.toDouble() / 1_000.0, EnergyUnit.MicroWattHours),
                    source = MetricSource.SystemReported,
                    unit = "Wh",
                )
            } else {
                MetricReading.unavailable(
                    status = FieldStatus.Unsupported,
                    source = MetricSource.SystemReported,
                    unit = "Wh",
                )
            }

        val raw = linkedMapOf<String, String>()
        raw["Battery Technology"] = technology
        raw["System Health"] = osHealthLabel
        designMah?.let { raw["Rated Capacity"] = "${it.roundToLong()} mAh" }
        chargeReading.value?.let { raw["Remaining Charge"] = "${(it * 1000.0).roundToLong()} mAh" }
        if (normalizedVoltageMv > 0) raw["Voltage Sensor"] = "$normalizedVoltageMv mV"
        if (tempReading.isValid) raw["Temperature Sensor"] = "${tempDeciC / 10.0} °C"
        currentNowRaw?.let { raw["Instant Current Sensor"] = formatRawCurrentLabel(it) }
        currentAvgRaw?.let { raw["Average Current Sensor"] = formatRawCurrentLabel(it) }

        val cycleCountReading = readCycleCount(intent, raw)

        val timeToFullReading =
            computeTimeToFullReading(
                state,
                percentVal,
                chargeReading.value,
                chargeFullReading.value ?: chargeDesignReading.value,
                currentReading.value,
            )
        val timeToEmptyReading = computeTimeToEmptyReading(state, chargeReading.value, currentReading.value)

        val unsupportedEnergy =
            MetricReading.unavailable<Double>(
                status = FieldStatus.Unsupported,
                source = MetricSource.SystemReported,
                unit = "Wh",
            )

        return BatterySnapshot(
            batteryId = "android-primary",
            name = "Device Battery",
            isPresent = true,
            state = state,
            sourceKind = sourceKind,
            percent = percentReading,
            voltageVolts = voltageReading,
            currentAmps = currentReading,
            powerWatts = powerReading,
            energyWh = energyReading,
            energyFullWh = unsupportedEnergy,
            energyDesignWh = unsupportedEnergy,
            chargeAh = chargeReading,
            chargeFullAh = chargeFullReading,
            chargeDesignAh = chargeDesignReading,
            cycleCount = cycleCountReading,
            temperatureC = tempReading,
            timeToEmptySeconds = timeToEmptyReading,
            timeToFullSeconds = timeToFullReading,
            collectedAtUtcIso = nowIso,
            freshness = DataFreshness.Live,
            platform = "android",
            sourceApi = "BatteryManager",
            capabilities =
                BatteryCapabilities(
                    supportsVoltage = voltageReading.isValid,
                    supportsCurrent = currentReading.isValid,
                    supportsPower = powerReading.isValid,
                    supportsTemperature = tempReading.isValid,
                    supportsDesignCapacity = chargeDesignReading.isValid,
                    supportsFullCapacity = chargeFullReading.isValid,
                    supportsCycleCount = cycleCountReading.isValid,
                    supportsTimeToEmpty = timeToEmptyReading.isValid,
                    supportsTimeToFull = timeToFullReading.isValid,
                    supportsMultipleBatteries = false,
                ),
            rawReadings = raw,
        )
    }

    private fun computeTimeToFullReading(
        state: BatteryState,
        percentVal: Double?,
        currentChargeAh: Double?,
        targetFullAh: Double?,
        currentAmps: Double?,
    ): MetricReading<Long> {
        if (state != BatteryState.Charging) {
            return MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ms = batteryManager?.computeChargeTimeRemaining() ?: -1L
            if (ms > 0L) {
                return MetricReading.supported(
                    value = (ms / 1_000L).coerceAtLeast(60L),
                    source = MetricSource.SystemReported,
                    unit = "s",
                )
            }
        }
        // Fallback live Coulomb-rate estimate when charging current > 80 mA
        if (currentAmps != null && abs(currentAmps) >= 0.08 && targetFullAh != null && targetFullAh > 0.0) {
            val remAh =
                if (currentChargeAh != null && currentChargeAh < targetFullAh) {
                    targetFullAh - currentChargeAh
                } else if (percentVal != null && percentVal < 100.0) {
                    targetFullAh * ((100.0 - percentVal) / 100.0)
                } else {
                    0.0
                }
            if (remAh > 0.0) {
                // Account for CC/CV taper (~1.15x near top)
                val hours = (remAh / abs(currentAmps)) * 1.15
                val secs = (hours * 3600.0).roundToLong().coerceIn(60L, 86_400L)
                return MetricReading.supported(secs, MetricSource.Estimated, "s")
            }
        }
        return MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s")
    }

    private fun computeTimeToEmptyReading(
        state: BatteryState,
        currentChargeAh: Double?,
        currentAmps: Double?,
    ): MetricReading<Long> {
        if (state != BatteryState.Discharging) {
            return MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s")
        }
        if (currentChargeAh != null && currentChargeAh > 0.0 && currentAmps != null && abs(currentAmps) >= 0.03) {
            val hours = currentChargeAh / abs(currentAmps)
            val secs = (hours * 3600.0).roundToLong().coerceIn(60L, 259_200L)
            return MetricReading.supported(secs, MetricSource.Estimated, "s")
        }
        return MetricReading.unavailable(FieldStatus.Unsupported, MetricSource.Estimated, "s")
    }

    private fun queryLongProperty(id: Int): Long? {
        val bm = batteryManager ?: return null
        val value = bm.getLongProperty(id)
        return if (value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) null else value
    }

    private fun readCycleCount(
        intent: Intent,
        raw: MutableMap<String, String>,
    ): MetricReading<Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val cycles = intent.getIntExtra("android.os.extra.CYCLE_COUNT", -1)
            if (cycles >= 0) {
                raw["Cycle Count"] = "$cycles cycles"
                return MetricReading.supported(
                    value = cycles,
                    source = MetricSource.SystemReported,
                    unit = "cycles",
                )
            }
        }
        return MetricReading.unavailable(
            status = FieldStatus.Unsupported,
            source = MetricSource.SystemReported,
            unit = "cycles",
        )
    }

    private fun mapBatteryState(status: Int): BatteryState =
        when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> BatteryState.Charging
            BatteryManager.BATTERY_STATUS_DISCHARGING -> BatteryState.Discharging
            BatteryManager.BATTERY_STATUS_FULL -> BatteryState.Full
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryState.NotCharging
            else -> BatteryState.Unknown
        }

    private fun mapBatteryHealthLabel(health: Int): String =
        when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Depleted / Replace"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over-voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Hardware fault"
            else -> "Normal"
        }

    private fun mapPowerSource(
        plugged: Int,
        state: BatteryState,
    ): PowerSourceKind =
        when {
            plugged and BatteryManager.BATTERY_PLUGGED_AC != 0 -> PowerSourceKind.Ac
            plugged and BatteryManager.BATTERY_PLUGGED_USB != 0 -> PowerSourceKind.Usb
            plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> PowerSourceKind.Wireless
            state == BatteryState.Discharging -> PowerSourceKind.Battery
            else -> PowerSourceKind.Unknown
        }

    companion object {
        /**
         * Normalizes OEM current readings (some report µA, some report mA, and sign conventions vary)
         * so charging is positive (+A) and discharging is negative (-A).
         */
        internal fun normalizeOemCurrentToAmps(
            rawValue: Long,
            state: BatteryState,
        ): Double {
            if (rawValue == 0L) return 0.0
            val absRaw = abs(rawValue.toDouble())
            val magnitudeAmps =
                if (absRaw >= 15_000.0) {
                    BatteryUnits.normalizeCurrentAmps(absRaw, CurrentUnit.MicroAmps)
                } else {
                    BatteryUnits.normalizeCurrentAmps(absRaw, CurrentUnit.MilliAmps)
                }
            return when (state) {
                BatteryState.Charging -> magnitudeAmps
                BatteryState.Discharging -> -magnitudeAmps
                else -> if (rawValue < 0) -magnitudeAmps else magnitudeAmps
            }
        }

        private fun formatRawCurrentLabel(rawValue: Long): String {
            val absRaw = abs(rawValue)
            return if (absRaw >= 15_000L) {
                "${rawValue / 1_000L} mA ($rawValue µA)"
            } else {
                "$rawValue mA"
            }
        }

        @SuppressLint("PrivateApi")
        internal fun readPowerProfileCapacityMah(context: Context): Double? =
            runCatching {
                val clazz = Class.forName("com.android.internal.os.PowerProfile")
                val instance = clazz.getConstructor(Context::class.java).newInstance(context)
                val capacity = clazz.getMethod("getBatteryCapacity").invoke(instance) as? Double
                capacity?.takeIf { it > 0.0 }
            }.getOrNull()

        fun noBatterySnapshot(
            collectedAtUtcIso: String,
            note: String,
        ): BatterySnapshot {
            val notPresentDouble = { unit: String ->
                MetricReading.unavailable<Double>(FieldStatus.NotPresent, MetricSource.SystemReported, unit, note)
            }
            return BatterySnapshot(
                batteryId = "android-primary",
                name = "No Battery Detected",
                isPresent = false,
                state = BatteryState.Unknown,
                sourceKind = PowerSourceKind.Unknown,
                percent = notPresentDouble("%"),
                voltageVolts = notPresentDouble("V"),
                currentAmps = notPresentDouble("A"),
                powerWatts = notPresentDouble("W"),
                energyWh = notPresentDouble("Wh"),
                energyFullWh = notPresentDouble("Wh"),
                energyDesignWh = notPresentDouble("Wh"),
                chargeAh = notPresentDouble("Ah"),
                chargeFullAh = notPresentDouble("Ah"),
                chargeDesignAh = notPresentDouble("Ah"),
                cycleCount = MetricReading.unavailable(FieldStatus.NotPresent, MetricSource.SystemReported, "cycles", note),
                temperatureC = notPresentDouble("C"),
                timeToEmptySeconds = MetricReading.unavailable(FieldStatus.NotPresent, MetricSource.Estimated, "s", note),
                timeToFullSeconds = MetricReading.unavailable(FieldStatus.NotPresent, MetricSource.Estimated, "s", note),
                collectedAtUtcIso = collectedAtUtcIso,
                freshness = DataFreshness.Unavailable,
                platform = "android",
                sourceApi = "BatteryManager",
                capabilities = BatteryCapabilities(),
                rawReadings = mapOf("Status" to note),
            )
        }
    }
}
