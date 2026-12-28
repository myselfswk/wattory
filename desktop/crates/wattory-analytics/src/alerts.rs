use std::collections::HashMap;

use time::{OffsetDateTime, Time};
use wattory_domain::{BatterySnapshot, BatteryState};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum AlertKind {
    LowBattery,
    HighCharge,
    LowCharge,
    FullyCharged,
    HealthWear,
    CycleCount,
    HighTemperature,
}

#[derive(Debug, Clone, PartialEq)]
pub struct AlertRule {
    pub kind: AlertKind,
    pub label: String,
    pub threshold: f64,
    pub enabled: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct QuietHours {
    pub enabled: bool,
    pub start_hour: u8,
    pub end_hour: u8,
}

impl Default for QuietHours {
    fn default() -> Self {
        Self {
            enabled: true,
            start_hour: 22,
            end_hour: 7,
        }
    }
}

impl QuietHours {
    pub fn is_quiet_at(self, local_time: Time) -> bool {
        if !self.enabled {
            return false;
        }
        let h = local_time.hour();
        if self.start_hour <= self.end_hour {
            h >= self.start_hour && h < self.end_hour
        } else {
            h >= self.start_hour || h < self.end_hour
        }
    }
}

#[derive(Debug, Clone, PartialEq)]
pub struct TriggeredAlert {
    pub kind: AlertKind,
    pub message: String,
    pub triggered_at: OffsetDateTime,
}

/// Evaluates threshold rules with capability gating, quiet hours, and duplicate suppression.
pub struct AlertEvaluator {
    last_triggered: HashMap<AlertKind, OffsetDateTime>,
    pub cooldown_seconds: i64,
}

impl Default for AlertEvaluator {
    fn default() -> Self {
        Self {
            last_triggered: HashMap::new(),
            cooldown_seconds: 900, // 15 minutes duplicate suppression
        }
    }
}

impl AlertEvaluator {
    pub fn evaluate(
        &mut self,
        snap: &BatterySnapshot,
        rules: &[AlertRule],
        quiet_hours: QuietHours,
        health_percent: Option<f64>,
        now: OffsetDateTime,
    ) -> Vec<TriggeredAlert> {
        if !snap.is_present || quiet_hours.is_quiet_at(now.time()) {
            return Vec::new();
        }

        let mut fired = Vec::new();
        for rule in rules.iter().filter(|r| r.enabled) {
            if let Some(prev) = self.last_triggered.get(&rule.kind)
                && (now - *prev).whole_seconds() < self.cooldown_seconds
            {
                continue;
            }

            let matched = match rule.kind {
                AlertKind::LowBattery | AlertKind::LowCharge => snap
                    .percent
                    .value
                    .filter(|_| snap.percent.status.has_value())
                    .is_some_and(|p| p <= rule.threshold),
                AlertKind::HighCharge => snap
                    .percent
                    .value
                    .filter(|_| snap.percent.status.has_value())
                    .is_some_and(|p| p >= rule.threshold && snap.state == BatteryState::Charging),
                AlertKind::FullyCharged => {
                    snap.state == BatteryState::Full
                        || snap
                            .percent
                            .value
                            .filter(|_| snap.percent.status.has_value())
                            .is_some_and(|p| p >= 99.5)
                }
                AlertKind::HealthWear => {
                    health_percent.is_some_and(|h| (100.0 - h) >= rule.threshold)
                }
                AlertKind::CycleCount => snap
                    .cycle_count
                    .value
                    .filter(|_| snap.cycle_count.status.has_value())
                    .is_some_and(|c| f64::from(c) >= rule.threshold),
                AlertKind::HighTemperature => {
                    snap.capabilities.supports_temperature
                        && snap
                            .temperature_c
                            .value
                            .filter(|_| snap.temperature_c.status.has_value())
                            .is_some_and(|t| t >= rule.threshold)
                }
            };

            if matched {
                self.last_triggered.insert(rule.kind, now);
                fired.push(TriggeredAlert {
                    kind: rule.kind,
                    message: format!("{} threshold reached ({})", rule.label, rule.threshold),
                    triggered_at: now,
                });
            }
        }

        fired
    }
}

pub fn default_alert_rules() -> Vec<AlertRule> {
    vec![
        AlertRule {
            kind: AlertKind::LowBattery,
            label: "Low Battery (%)".to_owned(),
            threshold: 20.0,
            enabled: true,
        },
        AlertRule {
            kind: AlertKind::HighCharge,
            label: "Unplug Reminder (%)".to_owned(),
            threshold: 80.0,
            enabled: false,
        },
        AlertRule {
            kind: AlertKind::FullyCharged,
            label: "Fully Charged".to_owned(),
            threshold: 100.0,
            enabled: false,
        },
        AlertRule {
            kind: AlertKind::HealthWear,
            label: "Battery Wear (%)".to_owned(),
            threshold: 20.0,
            enabled: false,
        },
        AlertRule {
            kind: AlertKind::CycleCount,
            label: "Cycle Count".to_owned(),
            threshold: 500.0,
            enabled: false,
        },
        AlertRule {
            kind: AlertKind::HighTemperature,
            label: "High Temperature (°C)".to_owned(),
            threshold: 42.0,
            enabled: true,
        },
    ]
}

#[cfg(test)]
mod tests {
    use super::*;
    use wattory_domain::SnapshotFixtureBundle;

    #[test]
    fn suppresses_duplicates_respects_quiet_hours_and_gates_temperature() {
        let missing_temp: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/missing-temperature.json"
        ))
        .unwrap();
        let snap = &missing_temp.snapshots[0];
        let rules = vec![
            AlertRule {
                kind: AlertKind::LowBattery,
                label: "Low".to_owned(),
                threshold: 60.0,
                enabled: true,
            },
            AlertRule {
                kind: AlertKind::HighTemperature,
                label: "Temp".to_owned(),
                threshold: 20.0,
                enabled: true,
            },
        ];

        let mut eval = AlertEvaluator::default();
        let daytime = OffsetDateTime::UNIX_EPOCH + time::Duration::hours(14);
        let quiet = QuietHours {
            enabled: true,
            start_hour: 22,
            end_hour: 7,
        };

        let first = eval.evaluate(snap, &rules, quiet, None, daytime);
        assert_eq!(first.len(), 1); // LowBattery only; HighTemperature gated off
        assert_eq!(first[0].kind, AlertKind::LowBattery);

        // Immediate second evaluation is suppressed by cooldown
        let second = eval.evaluate(
            snap,
            &rules,
            quiet,
            None,
            daytime + time::Duration::seconds(60),
        );
        assert!(second.is_empty());

        // Quiet hours suppress all alerts
        let nighttime = OffsetDateTime::UNIX_EPOCH + time::Duration::hours(23);
        let night_res = eval.evaluate(snap, &rules, quiet, None, nighttime);
        assert!(night_res.is_empty());
    }
}
