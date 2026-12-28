use std::collections::BTreeMap;

use time::OffsetDateTime;
use wattory_domain::{
    BatteryCapabilities, BatterySnapshot, BatteryState, DataFreshness, FieldStatus, MetricReading,
    MetricSource, PowerSourceKind, derive_power_watts,
};

/// Evaluates the `battery` crate as a cross-platform baseline.
///
/// Known limitations of `battery` v0.7.8:
/// - Does not expose `BatteryFullChargedCapacity` / `DesignCapacity` reliably on all Windows OEMs
///   when WMI is needed.
/// - Does not enumerate HID UPS devices on Linux (`UPower` is richer).
/// - Temperature may be absent on Windows/Linux depending on driver support.
pub fn collect_via_battery_crate(platform_name: &str) -> Result<Vec<BatterySnapshot>, String> {
    let manager = battery::Manager::new().map_err(|e| format!("battery::Manager::new: {e}"))?;
    let batteries = manager
        .batteries()
        .map_err(|e| format!("battery::Manager::batteries: {e}"))?;

    let now = OffsetDateTime::now_utc();
    let mut snapshots = Vec::new();

    for (idx, maybe_bat) in batteries.enumerate() {
        let bat = match maybe_bat {
            Ok(b) => b,
            Err(e) => {
                tracing::warn!(index = idx, error = %e, "failed to read battery entry");
                continue;
            }
        };

        let mut raw = BTreeMap::new();
        let state = match bat.state() {
            battery::State::Charging => BatteryState::Charging,
            battery::State::Discharging => BatteryState::Discharging,
            battery::State::Full => BatteryState::Full,
            battery::State::Empty => BatteryState::Discharging,
            _ => BatteryState::Unknown,
        };
        raw.insert(
            "battery_crate.state".to_owned(),
            format!("{:?}", bat.state()),
        );

        let source_kind = match state {
            BatteryState::Charging | BatteryState::Full => PowerSourceKind::Ac,
            BatteryState::Discharging => PowerSourceKind::Battery,
            _ => PowerSourceKind::Unknown,
        };

        let pct = f64::from(bat.state_of_charge().value) * 100.0;
        raw.insert(
            "battery_crate.soc_ratio".to_owned(),
            format!("{:.4}", bat.state_of_charge().value),
        );

        let voltage_v = f64::from(bat.voltage().value);
        let voltage_reading = if voltage_v > 0.0 {
            raw.insert(
                "battery_crate.voltage_v".to_owned(),
                format!("{voltage_v:.4}"),
            );
            MetricReading::supported(voltage_v, MetricSource::Measured, "V")
        } else {
            MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Measured, "V", None)
        };

        // `battery` crate reports energy_rate in Watts (always non-negative); sign is inferred from state.
        let rate_w = f64::from(bat.energy_rate().value);
        raw.insert(
            "battery_crate.energy_rate_w".to_owned(),
            format!("{rate_w:.4}"),
        );

        let signed_power = match state {
            BatteryState::Discharging => -rate_w,
            BatteryState::Charging => rate_w,
            _ => rate_w,
        };

        let current_reading = if voltage_v > 0.0 && rate_w > 0.0 {
            MetricReading::supported(signed_power / voltage_v, MetricSource::Derived, "A")
        } else {
            MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Measured,
                "A",
                Some("Current not directly exposed by battery crate".to_owned()),
            )
        };

        let power_reading = if rate_w > 0.0 || state == BatteryState::Full {
            MetricReading::supported(signed_power, MetricSource::SystemReported, "W")
        } else {
            derive_power_watts(&voltage_reading, &current_reading).unwrap_or_else(|_| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Derived,
                    "W",
                    None,
                )
            })
        };

        let energy_wh = f64::from(bat.energy().value) / 3600.0;
        let energy_full_wh = f64::from(bat.energy_full().value) / 3600.0;
        let energy_design_wh = f64::from(bat.energy_full_design().value) / 3600.0;

        let energy_reading = if energy_wh > 0.0 {
            MetricReading::supported(energy_wh, MetricSource::SystemReported, "Wh")
        } else {
            MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Wh",
                None,
            )
        };
        let energy_full_reading = if energy_full_wh > 0.0 {
            MetricReading::supported(energy_full_wh, MetricSource::SystemReported, "Wh")
        } else {
            MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Wh",
                None,
            )
        };
        let energy_design_reading = if energy_design_wh > 0.0 {
            MetricReading::supported(energy_design_wh, MetricSource::SystemReported, "Wh")
        } else {
            MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Wh",
                None,
            )
        };

        let cycle_reading = match bat.cycle_count() {
            Some(c) => MetricReading::supported(c, MetricSource::SystemReported, "cycles"),
            None => MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "cycles",
                Some("Not reported by firmware".to_owned()),
            ),
        };

        let temp_reading = match bat.temperature() {
            Some(t) => {
                // `battery` crate ThermodynamicTemperature base unit is Kelvin.
                let celsius = f64::from(t.value) - 273.15;
                MetricReading::supported(celsius, MetricSource::Measured, "C")
            }
            None => MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Measured,
                "C",
                Some("Temperature not exposed".to_owned()),
            ),
        };

        let tte_reading = match bat.time_to_empty() {
            Some(d) => MetricReading::supported(
                d.value.round().max(0.0) as u64,
                MetricSource::Estimated,
                "s",
            ),
            None => MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Estimated,
                "s",
                None,
            ),
        };
        let ttf_reading = match bat.time_to_full() {
            Some(d) => MetricReading::supported(
                d.value.round().max(0.0) as u64,
                MetricSource::Estimated,
                "s",
            ),
            None => MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Estimated,
                "s",
                None,
            ),
        };

        let name = bat
            .model()
            .filter(|s| !s.trim().is_empty())
            .unwrap_or("Internal Battery")
            .to_owned();

        snapshots.push(BatterySnapshot {
            battery_id: format!("bat{idx}"),
            name,
            is_present: true,
            state,
            source_kind,
            percent: MetricReading::supported(
                pct.clamp(0.0, 100.0),
                MetricSource::SystemReported,
                "%",
            ),
            voltage_volts: voltage_reading.clone(),
            current_amps: current_reading.clone(),
            power_watts: power_reading.clone(),
            energy_wh: energy_reading,
            energy_full_wh: energy_full_reading.clone(),
            energy_design_wh: energy_design_reading.clone(),
            charge_ah: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Ah",
                None,
            ),
            charge_full_ah: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Ah",
                None,
            ),
            charge_design_ah: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "Ah",
                None,
            ),
            cycle_count: cycle_reading.clone(),
            temperature_c: temp_reading.clone(),
            time_to_empty_seconds: tte_reading.clone(),
            time_to_full_seconds: ttf_reading.clone(),
            collected_at: now,
            freshness: DataFreshness::Live,
            platform: platform_name.to_owned(),
            source_api: "battery-crate".to_owned(),
            capabilities: BatteryCapabilities {
                supports_voltage: voltage_reading.is_valid(),
                supports_current: current_reading.is_valid(),
                supports_power: power_reading.is_valid(),
                supports_temperature: temp_reading.is_valid(),
                supports_design_capacity: energy_design_reading.is_valid(),
                supports_full_capacity: energy_full_reading.is_valid(),
                supports_cycle_count: cycle_reading.is_valid(),
                supports_time_to_empty: tte_reading.is_valid(),
                supports_time_to_full: ttf_reading.is_valid(),
                supports_multiple_batteries: true,
            },
            raw_readings: raw,
        });
    }

    Ok(snapshots)
}
