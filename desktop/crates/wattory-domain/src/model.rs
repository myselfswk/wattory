use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};
use time::OffsetDateTime;

/// Charging/discharging state reported by the OS or firmware.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum BatteryState {
    Charging,
    Discharging,
    Full,
    NotCharging,
    Unknown,
}

/// Active power source category.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum PowerSourceKind {
    Ac,
    Usb,
    Wireless,
    Battery,
    Ups,
    Unknown,
}

/// Availability status for any individual telemetry field.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum FieldStatus {
    Supported,
    Unsupported,
    NotPresent,
    PermissionRequired,
    Stale,
    Error,
    Unknown,
}

impl FieldStatus {
    /// Returns `true` if a reading holds a usable value (`Supported` or `Stale`).
    pub fn has_value(self) -> bool {
        matches!(self, Self::Supported | Self::Stale)
    }
}

/// Freshness of a collected snapshot.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum DataFreshness {
    Live,
    Recent,
    Stale,
    Unavailable,
}

/// Provenance of a metric value.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum MetricSource {
    Measured,
    SystemReported,
    Derived,
    Estimated,
}

/// Confidence level for derived or estimated metrics.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Confidence {
    High,
    Medium,
    Low,
    Unavailable,
}

/// A typed reading paired with its availability status, provenance, and unit.
/// Missing or unsupported values are `None` with an explicit non-`Supported` status.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct MetricReading<T> {
    pub value: Option<T>,
    pub status: FieldStatus,
    pub source: MetricSource,
    pub unit: String,
    pub note: Option<String>,
}

impl<T> MetricReading<T> {
    pub fn supported(value: T, source: MetricSource, unit: impl Into<String>) -> Self {
        Self {
            value: Some(value),
            status: FieldStatus::Supported,
            source,
            unit: unit.into(),
            note: None,
        }
    }

    pub fn unavailable(
        status: FieldStatus,
        source: MetricSource,
        unit: impl Into<String>,
        note: Option<String>,
    ) -> Self {
        debug_assert!(!matches!(status, FieldStatus::Supported));
        Self {
            value: None,
            status,
            source,
            unit: unit.into(),
            note,
        }
    }

    pub fn is_valid(&self) -> bool {
        self.value.is_some() && self.status.has_value()
    }
}

/// Summary of platform/device capability flags for a battery.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
pub struct BatteryCapabilities {
    pub supports_voltage: bool,
    pub supports_current: bool,
    pub supports_power: bool,
    pub supports_temperature: bool,
    pub supports_design_capacity: bool,
    pub supports_full_capacity: bool,
    pub supports_cycle_count: bool,
    pub supports_time_to_empty: bool,
    pub supports_time_to_full: bool,
    pub supports_multiple_batteries: bool,
}

/// Normalized battery snapshot with per-field provenance and preserved raw readings.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BatterySnapshot {
    pub battery_id: String,
    pub name: String,
    pub is_present: bool,
    pub state: BatteryState,
    pub source_kind: PowerSourceKind,
    pub percent: MetricReading<f64>,
    pub voltage_volts: MetricReading<f64>,
    pub current_amps: MetricReading<f64>,
    pub power_watts: MetricReading<f64>,
    pub energy_wh: MetricReading<f64>,
    pub energy_full_wh: MetricReading<f64>,
    pub energy_design_wh: MetricReading<f64>,
    pub charge_ah: MetricReading<f64>,
    pub charge_full_ah: MetricReading<f64>,
    pub charge_design_ah: MetricReading<f64>,
    pub cycle_count: MetricReading<u32>,
    pub temperature_c: MetricReading<f64>,
    pub time_to_empty_seconds: MetricReading<u64>,
    pub time_to_full_seconds: MetricReading<u64>,
    #[serde(with = "time::serde::rfc3339")]
    pub collected_at: OffsetDateTime,
    pub freshness: DataFreshness,
    pub platform: String,
    pub source_api: String,
    pub capabilities: BatteryCapabilities,
    pub raw_readings: BTreeMap<String, String>,
}

/// Versioned container matching `shared-spec/fixtures/*.json`.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SnapshotFixtureBundle {
    pub schema_version: u32,
    pub snapshots: Vec<BatterySnapshot>,
}
