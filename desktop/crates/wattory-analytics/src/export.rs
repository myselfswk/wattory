use serde::Serialize;
use wattory_domain::{BatterySnapshot, Confidence, compute_health_estimate};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ExportOptions {
    pub redact_identifiers: bool,
}

impl Default for ExportOptions {
    fn default() -> Self {
        Self {
            redact_identifiers: true,
        }
    }
}

#[derive(Debug, Serialize)]
struct ExportReportJson<'a> {
    schema_version: u32,
    redacted_identifiers: bool,
    health_formula: &'static str,
    notes: &'static str,
    snapshots: Vec<ExportSnapshotRow<'a>>,
}

#[derive(Debug, Serialize)]
struct ExportSnapshotRow<'a> {
    battery_id: &'a str,
    collected_at_utc: String,
    source_api: &'a str,
    state: String,
    percent: Option<f64>,
    voltage_volts: Option<f64>,
    current_amps: Option<f64>,
    battery_side_power_watts: Option<f64>,
    temperature_c: Option<f64>,
    estimated_health_percent: Option<f64>,
    health_confidence: Confidence,
    unavailable_fields: Vec<&'static str>,
}

/// Exports snapshots to CSV with explicit units, source API, and redacted IDs by default.
pub fn export_snapshots_csv(snapshots: &[BatterySnapshot], opts: ExportOptions) -> String {
    let mut out = String::from(
        "battery_id,collected_at_utc,source_api,state,percent_pct,voltage_v,current_a,battery_side_power_w,temperature_c,estimated_health_pct,health_confidence,unavailable_fields\n",
    );

    for (idx, snap) in snapshots.iter().enumerate() {
        let id = if opts.redact_identifiers {
            format!("battery_{}", idx + 1)
        } else {
            snap.battery_id.clone()
        };
        let ts = snap.collected_at.to_string();
        let health = compute_health_estimate(&snap.energy_full_wh, &snap.energy_design_wh).ok();
        let unavailable = collect_unavailable_fields(snap).join(";");

        out.push_str(&format!(
            "{},{},{},{:?},{},{},{},{},{},{},{:?},{}\n",
            id,
            ts,
            snap.source_api,
            snap.state,
            opt_f64(snap.percent.value),
            opt_f64(snap.voltage_volts.value),
            opt_f64(snap.current_amps.value),
            opt_f64(snap.power_watts.value),
            opt_f64(snap.temperature_c.value),
            opt_f64(health.as_ref().map(|h| h.health_percent)),
            health
                .as_ref()
                .map_or(Confidence::Unavailable, |h| h.confidence),
            unavailable,
        ));
    }

    out
}

/// Exports snapshots to structured JSON including formula metadata and confidence.
pub fn export_snapshots_json(
    snapshots: &[BatterySnapshot],
    opts: ExportOptions,
) -> Result<String, serde_json::Error> {
    let rows: Vec<ExportSnapshotRow<'_>> = snapshots
        .iter()
        .enumerate()
        .map(|(idx, snap)| {
            let health = compute_health_estimate(&snap.energy_full_wh, &snap.energy_design_wh).ok();
            ExportSnapshotRow {
                battery_id: if opts.redact_identifiers {
                    if idx == 0 { "battery_1" } else { "battery_n" }
                } else {
                    &snap.battery_id
                },
                collected_at_utc: snap.collected_at.to_string(),
                source_api: &snap.source_api,
                state: format!("{:?}", snap.state),
                percent: snap.percent.value,
                voltage_volts: snap.voltage_volts.value,
                current_amps: snap.current_amps.value,
                battery_side_power_watts: snap.power_watts.value,
                temperature_c: snap.temperature_c.value,
                estimated_health_percent: health.as_ref().map(|h| h.health_percent),
                health_confidence: health
                    .as_ref()
                    .map_or(Confidence::Unavailable, |h| h.confidence),
                unavailable_fields: collect_unavailable_fields(snap),
            }
        })
        .collect();

    let bundle = ExportReportJson {
        schema_version: 1,
        redacted_identifiers: opts.redact_identifiers,
        health_formula: "(full_charge_capacity / design_capacity) * 100",
        notes: "Power values are battery-side/system-reported estimates, not USB-C adapter output.",
        snapshots: rows,
    };

    serde_json::to_string_pretty(&bundle)
}

fn collect_unavailable_fields(snap: &BatterySnapshot) -> Vec<&'static str> {
    let mut missing = Vec::new();
    if !snap.voltage_volts.is_valid() {
        missing.push("voltage_v");
    }
    if !snap.current_amps.is_valid() {
        missing.push("current_a");
    }
    if !snap.power_watts.is_valid() {
        missing.push("power_w");
    }
    if !snap.temperature_c.is_valid() {
        missing.push("temperature_c");
    }
    if !snap.cycle_count.is_valid() {
        missing.push("cycle_count");
    }
    missing
}

fn opt_f64(val: Option<f64>) -> String {
    val.map(|v| format!("{v:.3}")).unwrap_or_default()
}

#[cfg(test)]
mod tests {
    use super::*;
    use wattory_domain::SnapshotFixtureBundle;

    #[test]
    fn csv_and_json_exports_redact_ids_and_list_unavailable_fields() {
        let bundle: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/missing-temperature.json"
        ))
        .unwrap();
        let csv = export_snapshots_csv(&bundle.snapshots, ExportOptions::default());
        assert!(csv.contains("battery_1,"));
        assert!(!csv.contains("bat0,"));
        assert!(csv.contains("temperature_c"));
        assert!(csv.contains("cycle_count"));

        let json = export_snapshots_json(&bundle.snapshots, ExportOptions::default()).unwrap();
        assert!(json.contains("\"redacted_identifiers\": true"));
        assert!(json.contains("battery-side/system-reported"));
    }
}
