package app.wattory.mobile.domain

enum class CurrentUnit { MicroAmps, MilliAmps, Amps }

enum class VoltageUnit { MicroVolts, MilliVolts, Volts }

enum class PowerUnit { MicroWatts, MilliWatts, Watts }

enum class EnergyUnit { MicroWattHours, MilliWattHours, WattHours }

enum class ChargeUnit { MicroAmpHours, MilliAmpHours, AmpHours }

enum class TemperatureUnit { DeciCelsius, Celsius, Kelvin }

object BatteryUnits {
    fun normalizeCurrentAmps(
        value: Double,
        unit: CurrentUnit,
    ): Double =
        when (unit) {
            CurrentUnit.MicroAmps -> value / 1_000_000.0
            CurrentUnit.MilliAmps -> value / 1_000.0
            CurrentUnit.Amps -> value
        }

    fun normalizeVoltageVolts(
        value: Double,
        unit: VoltageUnit,
    ): Double =
        when (unit) {
            VoltageUnit.MicroVolts -> value / 1_000_000.0
            VoltageUnit.MilliVolts -> value / 1_000.0
            VoltageUnit.Volts -> value
        }

    fun normalizePowerWatts(
        value: Double,
        unit: PowerUnit,
    ): Double =
        when (unit) {
            PowerUnit.MicroWatts -> value / 1_000_000.0
            PowerUnit.MilliWatts -> value / 1_000.0
            PowerUnit.Watts -> value
        }

    fun normalizeEnergyWh(
        value: Double,
        unit: EnergyUnit,
    ): Double =
        when (unit) {
            EnergyUnit.MicroWattHours -> value / 1_000_000.0
            EnergyUnit.MilliWattHours -> value / 1_000.0
            EnergyUnit.WattHours -> value
        }

    fun normalizeChargeAh(
        value: Double,
        unit: ChargeUnit,
    ): Double =
        when (unit) {
            ChargeUnit.MicroAmpHours -> value / 1_000_000.0
            ChargeUnit.MilliAmpHours -> value / 1_000.0
            ChargeUnit.AmpHours -> value
        }

    fun normalizeTemperatureC(
        value: Double,
        unit: TemperatureUnit,
    ): Double =
        when (unit) {
            TemperatureUnit.DeciCelsius -> value / 10.0
            TemperatureUnit.Celsius -> value
            TemperatureUnit.Kelvin -> value - 273.15
        }
}
