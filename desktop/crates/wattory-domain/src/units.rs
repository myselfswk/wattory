/// Current measurement units before normalization to Amperes (`A`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CurrentUnit {
    MicroAmps,
    MilliAmps,
    Amps,
}

/// Voltage measurement units before normalization to Volts (`V`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum VoltageUnit {
    MicroVolts,
    MilliVolts,
    Volts,
}

/// Power measurement units before normalization to Watts (`W`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PowerUnit {
    MicroWatts,
    MilliWatts,
    Watts,
}

/// Energy capacity units before normalization to Watt-hours (`Wh`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EnergyUnit {
    MicroWattHours,
    MilliWattHours,
    WattHours,
}

/// Charge capacity units before normalization to Ampere-hours (`Ah`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ChargeUnit {
    MicroAmpHours,
    MilliAmpHours,
    AmpHours,
}

/// Temperature units before normalization to Celsius (`°C`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TemperatureUnit {
    DeciCelsius,
    Celsius,
    Kelvin,
}

pub fn normalize_current_amps(value: f64, unit: CurrentUnit) -> f64 {
    match unit {
        CurrentUnit::MicroAmps => value / 1_000_000.0,
        CurrentUnit::MilliAmps => value / 1_000.0,
        CurrentUnit::Amps => value,
    }
}

pub fn normalize_voltage_volts(value: f64, unit: VoltageUnit) -> f64 {
    match unit {
        VoltageUnit::MicroVolts => value / 1_000_000.0,
        VoltageUnit::MilliVolts => value / 1_000.0,
        VoltageUnit::Volts => value,
    }
}

pub fn normalize_power_watts(value: f64, unit: PowerUnit) -> f64 {
    match unit {
        PowerUnit::MicroWatts => value / 1_000_000.0,
        PowerUnit::MilliWatts => value / 1_000.0,
        PowerUnit::Watts => value,
    }
}

pub fn normalize_energy_wh(value: f64, unit: EnergyUnit) -> f64 {
    match unit {
        EnergyUnit::MicroWattHours => value / 1_000_000.0,
        EnergyUnit::MilliWattHours => value / 1_000.0,
        EnergyUnit::WattHours => value,
    }
}

pub fn normalize_charge_ah(value: f64, unit: ChargeUnit) -> f64 {
    match unit {
        ChargeUnit::MicroAmpHours => value / 1_000_000.0,
        ChargeUnit::MilliAmpHours => value / 1_000.0,
        ChargeUnit::AmpHours => value,
    }
}

pub fn normalize_temperature_c(value: f64, unit: TemperatureUnit) -> f64 {
    match unit {
        TemperatureUnit::DeciCelsius => value / 10.0,
        TemperatureUnit::Celsius => value,
        TemperatureUnit::Kelvin => value - 273.15,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn approx_eq(a: f64, b: f64) -> bool {
        (a - b).abs() < 1e-9
    }

    #[test]
    fn converts_current_units() {
        assert!(approx_eq(
            normalize_current_amps(2_050_000.0, CurrentUnit::MicroAmps),
            2.05
        ));
        assert!(approx_eq(
            normalize_current_amps(-1_180.0, CurrentUnit::MilliAmps),
            -1.18
        ));
        assert!(approx_eq(
            normalize_current_amps(2.12, CurrentUnit::Amps),
            2.12
        ));
    }

    #[test]
    fn converts_voltage_power_energy_charge_and_temp() {
        assert!(approx_eq(
            normalize_voltage_volts(4_100.0, VoltageUnit::MilliVolts),
            4.1
        ));
        assert!(approx_eq(
            normalize_power_watts(8_400.0, PowerUnit::MilliWatts),
            8.4
        ));
        assert!(approx_eq(
            normalize_energy_wh(54_200_000.0, EnergyUnit::MicroWattHours),
            54.2
        ));
        assert!(approx_eq(
            normalize_charge_ah(4_700.0, ChargeUnit::MilliAmpHours),
            4.7
        ));
        assert!(approx_eq(
            normalize_temperature_c(320.0, TemperatureUnit::DeciCelsius),
            32.0
        ));
        assert!(approx_eq(
            normalize_temperature_c(300.15, TemperatureUnit::Kelvin),
            27.0
        ));
    }
}
