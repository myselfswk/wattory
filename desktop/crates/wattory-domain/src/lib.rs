//! Core battery domain models, units, calculations, and availability statuses for Wattory.

pub mod calc;
pub mod error;
pub mod model;
pub mod units;

pub use calc::{HealthEstimate, compute_health_estimate, derive_power_watts};
pub use error::DomainError;
pub use model::{
    BatteryCapabilities, BatterySnapshot, BatteryState, Confidence, DataFreshness, FieldStatus,
    MetricReading, MetricSource, PowerSourceKind, SnapshotFixtureBundle,
};
pub use units::{
    ChargeUnit, CurrentUnit, EnergyUnit, PowerUnit, TemperatureUnit, VoltageUnit,
    normalize_charge_ah, normalize_current_amps, normalize_energy_wh, normalize_power_watts,
    normalize_temperature_c, normalize_voltage_volts,
};

#[cfg(test)]
mod fixture_tests {
    use super::*;

    const FIXTURES: [(&str, &str); 8] = [
        (
            "full",
            include_str!("../../../../shared-spec/fixtures/full.json"),
        ),
        (
            "charging",
            include_str!("../../../../shared-spec/fixtures/charging.json"),
        ),
        (
            "discharging",
            include_str!("../../../../shared-spec/fixtures/discharging.json"),
        ),
        (
            "multi-battery",
            include_str!("../../../../shared-spec/fixtures/multi-battery.json"),
        ),
        (
            "missing-temperature",
            include_str!("../../../../shared-spec/fixtures/missing-temperature.json"),
        ),
        (
            "unsupported-current",
            include_str!("../../../../shared-spec/fixtures/unsupported-current.json"),
        ),
        (
            "stale-sample",
            include_str!("../../../../shared-spec/fixtures/stale-sample.json"),
        ),
        (
            "no-battery",
            include_str!("../../../../shared-spec/fixtures/no-battery.json"),
        ),
    ];

    #[test]
    fn all_shared_spec_fixtures_deserialize_and_satisfy_invariants() {
        for (name, raw_json) in FIXTURES {
            let bundle: SnapshotFixtureBundle = serde_json::from_str(raw_json)
                .unwrap_or_else(|e| panic!("fixture {name} failed to parse: {e}"));
            assert_eq!(bundle.schema_version, 1, "fixture {name} schema_version");
            assert!(
                !bundle.snapshots.is_empty(),
                "fixture {name} must contain at least one snapshot"
            );

            for snap in &bundle.snapshots {
                if snap.is_present {
                    assert!(
                        snap.percent.status.has_value(),
                        "fixture {name} present battery should have percent"
                    );
                } else {
                    assert_eq!(snap.percent.value, None);
                    assert_eq!(snap.percent.status, FieldStatus::NotPresent);
                }
            }
        }
    }
}
