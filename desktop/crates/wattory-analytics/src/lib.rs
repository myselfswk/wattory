//! Session detection, smoothing, alerts, runtime estimation, and report exports.

pub mod alerts;
pub mod analytics;
pub mod export;

pub use alerts::{
    AlertEvaluator, AlertKind, AlertRule, QuietHours, TriggeredAlert, default_alert_rules,
};
pub use analytics::{
    RateSummary, TimeEstimate, estimate_remaining_minutes, smooth_moving_average,
    summarize_power_samples,
};
pub use export::{ExportOptions, export_snapshots_csv, export_snapshots_json};
