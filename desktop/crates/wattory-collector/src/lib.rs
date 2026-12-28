//! Platform-specific read-only battery collectors for Windows, macOS, and Linux.

pub mod baseline;
pub mod error;
pub mod powercfg_import;

#[cfg(target_os = "linux")]
pub mod linux;
#[cfg(target_os = "macos")]
pub mod macos;
#[cfg(target_os = "windows")]
pub mod windows;

use std::collections::BTreeMap;

use time::OffsetDateTime;
use wattory_domain::{
    BatteryCapabilities, BatterySnapshot, BatteryState, DataFreshness, FieldStatus, MetricReading,
    MetricSource, PowerSourceKind,
};

pub use error::CollectorError;

/// Read-only collector interface for desktop battery telemetry.
pub trait BatteryCollector: Send + Sync {
    fn collect(&self) -> Result<Vec<BatterySnapshot>, CollectorError>;
}

/// Native OS collector dispatching to the active `target_os` adapter.
#[derive(Debug, Default)]
pub struct NativeCollector;

impl BatteryCollector for NativeCollector {
    fn collect(&self) -> Result<Vec<BatterySnapshot>, CollectorError> {
        #[cfg(target_os = "windows")]
        {
            windows::collect_windows()
        }
        #[cfg(target_os = "macos")]
        {
            macos::collect_macos()
        }
        #[cfg(target_os = "linux")]
        {
            linux::collect_linux()
        }
        #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
        {
            Err(CollectorError::PlatformUnavailable(
                "unsupported desktop target OS".to_owned(),
            ))
        }
    }
}

/// Helper to construct an explicit `NotPresent` snapshot without fabricating `0.0` readings.
pub fn no_battery_snapshot(platform: &str, source_api: &str, note: &str) -> BatterySnapshot {
    let np_f64 = |unit: &str, src: MetricSource| {
        MetricReading::unavailable(FieldStatus::NotPresent, src, unit, Some(note.to_owned()))
    };
    BatterySnapshot {
        battery_id: "none".to_owned(),
        name: "No Battery Detected".to_owned(),
        is_present: false,
        state: BatteryState::Unknown,
        source_kind: PowerSourceKind::Ac,
        percent: np_f64("%", MetricSource::SystemReported),
        voltage_volts: np_f64("V", MetricSource::Measured),
        current_amps: np_f64("A", MetricSource::Measured),
        power_watts: np_f64("W", MetricSource::Derived),
        energy_wh: np_f64("Wh", MetricSource::SystemReported),
        energy_full_wh: np_f64("Wh", MetricSource::SystemReported),
        energy_design_wh: np_f64("Wh", MetricSource::SystemReported),
        charge_ah: np_f64("Ah", MetricSource::SystemReported),
        charge_full_ah: np_f64("Ah", MetricSource::SystemReported),
        charge_design_ah: np_f64("Ah", MetricSource::SystemReported),
        cycle_count: MetricReading::unavailable(
            FieldStatus::NotPresent,
            MetricSource::SystemReported,
            "cycles",
            Some(note.to_owned()),
        ),
        temperature_c: np_f64("C", MetricSource::Measured),
        time_to_empty_seconds: MetricReading::unavailable(
            FieldStatus::NotPresent,
            MetricSource::Estimated,
            "s",
            Some(note.to_owned()),
        ),
        time_to_full_seconds: MetricReading::unavailable(
            FieldStatus::NotPresent,
            MetricSource::Estimated,
            "s",
            Some(note.to_owned()),
        ),
        collected_at: OffsetDateTime::now_utc(),
        freshness: DataFreshness::Unavailable,
        platform: platform.to_owned(),
        source_api: source_api.to_owned(),
        capabilities: BatteryCapabilities::default(),
        raw_readings: BTreeMap::from([("note".to_owned(), note.to_owned())]),
    }
}

/// Detects whether a time gap between two consecutive snapshots indicates sleep/suspension.
pub fn is_sleep_or_suspension_gap(
    prev: OffsetDateTime,
    next: OffsetDateTime,
    threshold_secs: i64,
) -> bool {
    (next - prev).whole_seconds() > threshold_secs
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::powercfg_import::parse_powercfg_battery_report_html;
    use wattory_domain::SnapshotFixtureBundle;

    struct FailingCollector;
    impl BatteryCollector for FailingCollector {
        fn collect(&self) -> Result<Vec<BatterySnapshot>, CollectorError> {
            Err(CollectorError::PermissionDenied(
                "/sys/class/power_supply".to_owned(),
            ))
        }
    }

    #[test]
    fn no_battery_snapshot_never_uses_zero_for_missing_fields() {
        let snap = no_battery_snapshot("windows", "GetSystemPowerStatus", "No battery");
        assert!(!snap.is_present);
        assert_eq!(snap.percent.value, None);
        assert_eq!(snap.percent.status, FieldStatus::NotPresent);
        assert_eq!(snap.temperature_c.value, None);
    }

    #[test]
    fn multi_battery_and_missing_fields_fixtures_validate() {
        let multi: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/multi-battery.json"
        ))
        .expect("multi-battery fixture");
        assert_eq!(multi.snapshots.len(), 2);
        assert_eq!(multi.snapshots[1].source_kind, PowerSourceKind::Ups);
        assert_eq!(multi.snapshots[1].current_amps.value, None);
        assert_eq!(
            multi.snapshots[1].current_amps.status,
            FieldStatus::Unsupported
        );
    }

    #[test]
    fn detects_sleep_resume_gap_and_collector_failure() {
        let t1 = OffsetDateTime::UNIX_EPOCH;
        let t2 = t1 + time::Duration::minutes(20);
        assert!(is_sleep_or_suspension_gap(t1, t2, 180));
        assert!(!is_sleep_or_suspension_gap(
            t1,
            t1 + time::Duration::seconds(30),
            180
        ));

        let err = FailingCollector.collect().unwrap_err();
        assert!(matches!(err, CollectorError::PermissionDenied(_)));
    }

    #[test]
    fn parses_powercfg_battery_report_html() {
        let html = r#"
            <table>
                <tr><td>DESIGN CAPACITY</td><td>58,000 mWh</td></tr>
                <tr><td>FULL CHARGE CAPACITY</td><td>54,200 mWh</td></tr>
                <tr><td>CYCLE COUNT</td><td>142</td></tr>
            </table>
        "#;
        let summary = parse_powercfg_battery_report_html(html).expect("should parse HTML");
        assert_eq!(summary.design_capacity_mwh, Some(58_000));
        assert_eq!(summary.full_charge_capacity_mwh, Some(54_200));
        assert_eq!(summary.cycle_count, Some(142));
    }
}
