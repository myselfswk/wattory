use std::collections::BTreeMap;

use time::OffsetDateTime;
use wattory_domain::{
    BatteryCapabilities, BatterySnapshot, BatteryState, DataFreshness, FieldStatus, MetricReading,
    MetricSource, PowerSourceKind,
};
use windows::Win32::System::Power::{GetSystemPowerStatus, SYSTEM_POWER_STATUS};

use crate::baseline::collect_via_battery_crate;
use crate::error::CollectorError;
use crate::no_battery_snapshot;

pub fn collect_windows() -> Result<Vec<BatterySnapshot>, CollectorError> {
    let mut sys_status = SYSTEM_POWER_STATUS::default();
    // SAFETY: `sys_status` is a valid mutable pointer to `SYSTEM_POWER_STATUS`.
    let win32_ok = unsafe { GetSystemPowerStatus(&mut sys_status) }.is_ok();

    if win32_ok && (sys_status.BatteryFlag & 128) != 0 {
        return Ok(vec![no_battery_snapshot(
            "windows",
            "GetSystemPowerStatus",
            "BatteryFlag=128 (no system battery)",
        )]);
    }

    match collect_via_battery_crate("windows") {
        Ok(mut snapshots) if !snapshots.is_empty() => {
            if win32_ok {
                for snap in &mut snapshots {
                    snap.raw_readings.insert(
                        "win32.ACLineStatus".to_owned(),
                        sys_status.ACLineStatus.to_string(),
                    );
                    snap.raw_readings.insert(
                        "win32.BatteryFlag".to_owned(),
                        sys_status.BatteryFlag.to_string(),
                    );
                }
            }
            Ok(snapshots)
        }
        Ok(_) => {
            if win32_ok {
                Ok(vec![snapshot_from_system_power_status(&sys_status)])
            } else {
                Ok(vec![no_battery_snapshot(
                    "windows",
                    "GetSystemPowerStatus",
                    "No batteries enumerated",
                )])
            }
        }
        Err(err) => {
            tracing::warn!(error = %err, "battery crate failed on Windows; falling back to GetSystemPowerStatus");
            if win32_ok {
                Ok(vec![snapshot_from_system_power_status(&sys_status)])
            } else {
                Err(CollectorError::PlatformUnavailable(err))
            }
        }
    }
}

fn snapshot_from_system_power_status(status: &SYSTEM_POWER_STATUS) -> BatterySnapshot {
    let mut raw = BTreeMap::new();
    raw.insert("ACLineStatus".to_owned(), status.ACLineStatus.to_string());
    raw.insert("BatteryFlag".to_owned(), status.BatteryFlag.to_string());
    raw.insert(
        "BatteryLifePercent".to_owned(),
        status.BatteryLifePercent.to_string(),
    );
    raw.insert(
        "BatteryLifeTime".to_owned(),
        status.BatteryLifeTime.to_string(),
    );

    let state = if status.ACLineStatus == 1 {
        if (status.BatteryFlag & 8) != 0 {
            BatteryState::Charging
        } else if status.BatteryLifePercent == 100 {
            BatteryState::Full
        } else {
            BatteryState::NotCharging
        }
    } else if status.ACLineStatus == 0 {
        BatteryState::Discharging
    } else {
        BatteryState::Unknown
    };

    let source_kind = match status.ACLineStatus {
        1 => PowerSourceKind::Ac,
        0 => PowerSourceKind::Battery,
        _ => PowerSourceKind::Unknown,
    };

    let percent = if status.BatteryLifePercent <= 100 {
        MetricReading::supported(
            f64::from(status.BatteryLifePercent),
            MetricSource::SystemReported,
            "%",
        )
    } else {
        MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::SystemReported,
            "%",
            Some("BatteryLifePercent=255 (unknown)".to_owned()),
        )
    };

    let tte = if status.BatteryLifeTime != u32::MAX && state == BatteryState::Discharging {
        MetricReading::supported(
            u64::from(status.BatteryLifeTime),
            MetricSource::Estimated,
            "s",
        )
    } else {
        MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Estimated, "s", None)
    };

    let unsupported_f64 = |unit: &str, src: MetricSource| {
        MetricReading::unavailable(FieldStatus::Unsupported, src, unit, None)
    };

    BatterySnapshot {
        battery_id: "bat0".to_owned(),
        name: "System Battery".to_owned(),
        is_present: true,
        state,
        source_kind,
        percent,
        voltage_volts: unsupported_f64("V", MetricSource::Measured),
        current_amps: unsupported_f64("A", MetricSource::Measured),
        power_watts: unsupported_f64("W", MetricSource::Derived),
        energy_wh: unsupported_f64("Wh", MetricSource::SystemReported),
        energy_full_wh: unsupported_f64("Wh", MetricSource::SystemReported),
        energy_design_wh: unsupported_f64("Wh", MetricSource::SystemReported),
        charge_ah: unsupported_f64("Ah", MetricSource::SystemReported),
        charge_full_ah: unsupported_f64("Ah", MetricSource::SystemReported),
        charge_design_ah: unsupported_f64("Ah", MetricSource::SystemReported),
        cycle_count: MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::SystemReported,
            "cycles",
            None,
        ),
        temperature_c: unsupported_f64("C", MetricSource::Measured),
        time_to_empty_seconds: tte.clone(),
        time_to_full_seconds: MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::Estimated,
            "s",
            None,
        ),
        collected_at: OffsetDateTime::now_utc(),
        freshness: DataFreshness::Live,
        platform: "windows".to_owned(),
        source_api: "GetSystemPowerStatus".to_owned(),
        capabilities: BatteryCapabilities {
            supports_time_to_empty: tte.is_valid(),
            ..BatteryCapabilities::default()
        },
        raw_readings: raw,
    }
}
