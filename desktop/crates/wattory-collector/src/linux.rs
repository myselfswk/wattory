use std::collections::BTreeMap;
use std::fs;
use std::path::Path;

use time::OffsetDateTime;
use wattory_domain::{
    BatteryCapabilities, BatterySnapshot, BatteryState, CurrentUnit, DataFreshness, EnergyUnit,
    FieldStatus, MetricReading, MetricSource, PowerSourceKind, VoltageUnit, derive_power_watts,
    normalize_current_amps, normalize_energy_wh, normalize_voltage_volts,
};

use crate::error::CollectorError;
use crate::no_battery_snapshot;

/// Collects Linux battery and UPS telemetry using UPower over D-Bus first,
/// falling back to read-only `/sys/class/power_supply` if D-Bus/UPower is unavailable.
pub fn collect_linux() -> Result<Vec<BatterySnapshot>, CollectorError> {
    match collect_via_upower() {
        Ok(snaps) if !snaps.is_empty() => return Ok(snaps),
        Ok(_) => {}
        Err(err) => {
            tracing::warn!(error = %err, "UPower D-Bus unavailable; falling back to sysfs");
        }
    }

    let sysfs_snaps = collect_via_sysfs(Path::new("/sys/class/power_supply"))?;
    if sysfs_snaps.is_empty() {
        Ok(vec![no_battery_snapshot(
            "linux",
            "UPower/sysfs",
            "No battery or UPS devices found",
        )])
    } else {
        Ok(sysfs_snaps)
    }
}

fn collect_via_upower() -> Result<Vec<BatterySnapshot>, String> {
    let conn = zbus::blocking::Connection::system().map_err(|e| format!("D-Bus connect: {e}"))?;
    let proxy = zbus::blocking::Proxy::new(
        &conn,
        "org.freedesktop.UPower",
        "/org/freedesktop/UPower",
        "org.freedesktop.UPower",
    )
    .map_err(|e| format!("UPower proxy: {e}"))?;

    let devices: Vec<zbus::zvariant::OwnedObjectPath> = proxy
        .call("EnumerateDevices", &())
        .map_err(|e| format!("EnumerateDevices: {e}"))?;

    let now = OffsetDateTime::now_utc();
    let mut snapshots = Vec::new();

    for path in devices {
        let dev = match zbus::blocking::Proxy::new(
            &conn,
            "org.freedesktop.UPower",
            path.as_str(),
            "org.freedesktop.UPower.Device",
        ) {
            Ok(p) => p,
            Err(_) => continue,
        };

        let dev_type: u32 = dev.get_property("Type").unwrap_or(0);
        // UPower Type: 2 = Battery, 3 = UPS.
        if dev_type != 2 && dev_type != 3 {
            continue;
        }
        let is_present: bool = dev.get_property("IsPresent").unwrap_or(true);
        if !is_present {
            continue;
        }

        let mut raw = BTreeMap::new();
        raw.insert("upower_path".to_owned(), path.as_str().to_owned());

        let pct: f64 = dev.get_property("Percentage").unwrap_or(0.0);
        let state_code: u32 = dev.get_property("State").unwrap_or(0);
        let state = match state_code {
            1 => BatteryState::Charging,
            2 => BatteryState::Discharging,
            4 => BatteryState::Full,
            5 | 6 => BatteryState::NotCharging,
            _ => BatteryState::Unknown,
        };
        let source_kind = if dev_type == 3 {
            PowerSourceKind::Ups
        } else if state == BatteryState::Charging || state == BatteryState::Full {
            PowerSourceKind::Ac
        } else if state == BatteryState::Discharging {
            PowerSourceKind::Battery
        } else {
            PowerSourceKind::Unknown
        };

        let voltage_v: f64 = dev.get_property("Voltage").unwrap_or(0.0);
        let energy_rate_w: f64 = dev.get_property("EnergyRate").unwrap_or(0.0);
        let energy_wh: f64 = dev.get_property("Energy").unwrap_or(0.0);
        let energy_full_wh: f64 = dev.get_property("EnergyFull").unwrap_or(0.0);
        let energy_design_wh: f64 = dev.get_property("EnergyFullDesign").unwrap_or(0.0);
        let temp_c: f64 = dev.get_property("Temperature").unwrap_or(0.0);
        let cycles: i32 = dev.get_property("ChargeCycles").unwrap_or(-1);
        let tte: i64 = dev.get_property("TimeToEmpty").unwrap_or(0);
        let ttf: i64 = dev.get_property("TimeToFull").unwrap_or(0);
        let model: String = dev.get_property("Model").unwrap_or_default();

        let voltage_reading = if voltage_v > 0.0 {
            MetricReading::supported(voltage_v, MetricSource::Measured, "V")
        } else {
            MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Measured, "V", None)
        };
        let signed_power = if state == BatteryState::Discharging {
            -energy_rate_w
        } else {
            energy_rate_w
        };
        let power_reading = if energy_rate_w > 0.0 || state == BatteryState::Full {
            MetricReading::supported(signed_power, MetricSource::SystemReported, "W")
        } else {
            MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::SystemReported,
                "W",
                None,
            )
        };
        let current_reading = if voltage_v > 0.0 && energy_rate_w > 0.0 {
            MetricReading::supported(signed_power / voltage_v, MetricSource::Derived, "A")
        } else {
            MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Derived, "A", None)
        };

        let name = if model.trim().is_empty() {
            if dev_type == 3 {
                "UPS Device"
            } else {
                "Internal Battery"
            }
            .to_owned()
        } else {
            model
        };

        snapshots.push(BatterySnapshot {
            battery_id: path
                .as_str()
                .rsplit('/')
                .next()
                .unwrap_or("upower0")
                .to_owned(),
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
            energy_wh: opt_pos(energy_wh, "Wh"),
            energy_full_wh: opt_pos(energy_full_wh, "Wh"),
            energy_design_wh: opt_pos(energy_design_wh, "Wh"),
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
            cycle_count: if cycles >= 0 {
                MetricReading::supported(cycles as u32, MetricSource::SystemReported, "cycles")
            } else {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "cycles",
                    None,
                )
            },
            temperature_c: if temp_c > 0.0 {
                MetricReading::supported(temp_c, MetricSource::Measured, "C")
            } else {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Measured,
                    "C",
                    None,
                )
            },
            time_to_empty_seconds: if tte > 0 {
                MetricReading::supported(tte as u64, MetricSource::Estimated, "s")
            } else {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Estimated,
                    "s",
                    None,
                )
            },
            time_to_full_seconds: if ttf > 0 {
                MetricReading::supported(ttf as u64, MetricSource::Estimated, "s")
            } else {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Estimated,
                    "s",
                    None,
                )
            },
            collected_at: now,
            freshness: DataFreshness::Live,
            platform: "linux".to_owned(),
            source_api: "UPower".to_owned(),
            capabilities: BatteryCapabilities {
                supports_voltage: voltage_reading.is_valid(),
                supports_current: current_reading.is_valid(),
                supports_power: power_reading.is_valid(),
                supports_temperature: temp_c > 0.0,
                supports_design_capacity: energy_design_wh > 0.0,
                supports_full_capacity: energy_full_wh > 0.0,
                supports_cycle_count: cycles >= 0,
                supports_time_to_empty: tte > 0,
                supports_time_to_full: ttf > 0,
                supports_multiple_batteries: true,
            },
            raw_readings: raw,
        });
    }

    Ok(snapshots)
}

pub fn collect_via_sysfs(root: &Path) -> Result<Vec<BatterySnapshot>, CollectorError> {
    if !root.exists() {
        return Ok(Vec::new());
    }
    let now = OffsetDateTime::now_utc();
    let mut snapshots = Vec::new();

    for entry in fs::read_dir(root)? {
        let entry = entry?;
        let dir = entry.path();
        let supply_type = read_trimmed(&dir.join("type")).unwrap_or_default();
        if !supply_type.eq_ignore_ascii_case("Battery") {
            continue;
        }
        let present = read_trimmed(&dir.join("present")).as_deref() == Some("1");
        if !present {
            continue;
        }

        let name = dir
            .file_name()
            .and_then(|n| n.to_str())
            .unwrap_or("BAT0")
            .to_owned();
        let status_str = read_trimmed(&dir.join("status")).unwrap_or_default();
        let state = match status_str.as_str() {
            "Charging" => BatteryState::Charging,
            "Discharging" => BatteryState::Discharging,
            "Full" => BatteryState::Full,
            "Not charging" => BatteryState::NotCharging,
            _ => BatteryState::Unknown,
        };

        let percent = read_f64(&dir.join("capacity"))
            .map(|p| {
                MetricReading::supported(p.clamp(0.0, 100.0), MetricSource::SystemReported, "%")
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "%",
                    None,
                )
            });

        let voltage = read_f64(&dir.join("voltage_now"))
            .map(|uv| {
                MetricReading::supported(
                    normalize_voltage_volts(uv, VoltageUnit::MicroVolts),
                    MetricSource::Measured,
                    "V",
                )
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Measured,
                    "V",
                    None,
                )
            });

        let current = read_f64(&dir.join("current_now"))
            .map(|ua| {
                let amps = normalize_current_amps(ua, CurrentUnit::MicroAmps);
                let signed = if state == BatteryState::Discharging && amps > 0.0 {
                    -amps
                } else {
                    amps
                };
                MetricReading::supported(signed, MetricSource::Measured, "A")
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::Measured,
                    "A",
                    None,
                )
            });

        let power = derive_power_watts(&voltage, &current).unwrap_or_else(|_| {
            MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Derived, "W", None)
        });

        let energy_now = read_f64(&dir.join("energy_now"))
            .map(|uwh| {
                MetricReading::supported(
                    normalize_energy_wh(uwh, EnergyUnit::MicroWattHours),
                    MetricSource::SystemReported,
                    "Wh",
                )
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "Wh",
                    None,
                )
            });
        let energy_full = read_f64(&dir.join("energy_full"))
            .map(|uwh| {
                MetricReading::supported(
                    normalize_energy_wh(uwh, EnergyUnit::MicroWattHours),
                    MetricSource::SystemReported,
                    "Wh",
                )
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "Wh",
                    None,
                )
            });
        let energy_design = read_f64(&dir.join("energy_full_design"))
            .map(|uwh| {
                MetricReading::supported(
                    normalize_energy_wh(uwh, EnergyUnit::MicroWattHours),
                    MetricSource::SystemReported,
                    "Wh",
                )
            })
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "Wh",
                    None,
                )
            });

        let cycle_count = read_trimmed(&dir.join("cycle_count"))
            .and_then(|s| s.parse::<u32>().ok())
            .map(|c| MetricReading::supported(c, MetricSource::SystemReported, "cycles"))
            .unwrap_or_else(|| {
                MetricReading::unavailable(
                    FieldStatus::Unsupported,
                    MetricSource::SystemReported,
                    "cycles",
                    None,
                )
            });

        let unsupported_ah = MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::SystemReported,
            "Ah",
            None,
        );

        snapshots.push(BatterySnapshot {
            battery_id: name.clone(),
            name,
            is_present: true,
            state,
            source_kind: if state == BatteryState::Discharging {
                PowerSourceKind::Battery
            } else {
                PowerSourceKind::Ac
            },
            percent,
            voltage_volts: voltage.clone(),
            current_amps: current.clone(),
            power_watts: power.clone(),
            energy_wh: energy_now,
            energy_full_wh: energy_full.clone(),
            energy_design_wh: energy_design.clone(),
            charge_ah: unsupported_ah.clone(),
            charge_full_ah: unsupported_ah.clone(),
            charge_design_ah: unsupported_ah,
            cycle_count: cycle_count.clone(),
            temperature_c: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Measured,
                "C",
                None,
            ),
            time_to_empty_seconds: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Estimated,
                "s",
                None,
            ),
            time_to_full_seconds: MetricReading::unavailable(
                FieldStatus::Unsupported,
                MetricSource::Estimated,
                "s",
                None,
            ),
            collected_at: now,
            freshness: DataFreshness::Live,
            platform: "linux".to_owned(),
            source_api: "sysfs".to_owned(),
            capabilities: BatteryCapabilities {
                supports_voltage: voltage.is_valid(),
                supports_current: current.is_valid(),
                supports_power: power.is_valid(),
                supports_temperature: false,
                supports_design_capacity: energy_design.is_valid(),
                supports_full_capacity: energy_full.is_valid(),
                supports_cycle_count: cycle_count.is_valid(),
                supports_time_to_empty: false,
                supports_time_to_full: false,
                supports_multiple_batteries: true,
            },
            raw_readings: BTreeMap::from([("sysfs_status".to_owned(), status_str)]),
        });
    }

    Ok(snapshots)
}

fn opt_pos(value: f64, unit: &str) -> MetricReading<f64> {
    if value > 0.0 {
        MetricReading::supported(value, MetricSource::SystemReported, unit)
    } else {
        MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::SystemReported,
            unit,
            None,
        )
    }
}

fn read_trimmed(path: &Path) -> Option<String> {
    fs::read_to_string(path).ok().map(|s| s.trim().to_owned())
}

fn read_f64(path: &Path) -> Option<f64> {
    read_trimmed(path)?.parse::<f64>().ok()
}
