use std::time::{Duration, Instant};

use wattory_analytics::{
    AlertEvaluator, AlertRule, QuietHours, TriggeredAlert, default_alert_rules,
};
use wattory_collector::{BatteryCollector, NativeCollector};
use wattory_domain::{BatterySnapshot, SnapshotFixtureBundle, compute_health_estimate};
use wattory_storage::{SqliteStorage, StoredSample, StoredSession};
use wattory_widgets::DesktopWidgetPreferences;

use crate::theme::DesktopTheme;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NavSection {
    Overview,
    Batteries,
    HealthAndWear,
    Analytics,
    History,
    PowerAndThermal,
    WidgetsAndTray,
    Alerts,
    Reports,
    Settings,
    Diagnostics,
}

impl NavSection {
    pub const ALL: [Self; 11] = [
        Self::Overview,
        Self::Batteries,
        Self::HealthAndWear,
        Self::Analytics,
        Self::History,
        Self::PowerAndThermal,
        Self::WidgetsAndTray,
        Self::Alerts,
        Self::Reports,
        Self::Settings,
        Self::Diagnostics,
    ];

    pub fn label(self) -> &'static str {
        match self {
            Self::Overview => "Dashboard",
            Self::Batteries => "Batteries",
            Self::HealthAndWear => "Health & Wear",
            Self::Analytics => "Analytics",
            Self::History => "History",
            Self::PowerAndThermal => "Power & Thermal",
            Self::WidgetsAndTray => "Widgets & Tray",
            Self::Alerts => "Alerts",
            Self::Reports => "Reports",
            Self::Settings => "Settings",
            Self::Diagnostics => "Battery Info",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TimeRange {
    Hour1,
    Hours24,
    Days7,
}

impl TimeRange {
    pub fn label(self) -> &'static str {
        match self {
            Self::Hour1 => "Last 1 Hour",
            Self::Hours24 => "Last 24 Hours",
            Self::Days7 => "Last 7 Days",
        }
    }
}

pub struct DesktopAppState {
    pub selected_nav: NavSection,
    pub theme: DesktopTheme,
    pub demo_mode: bool,
    pub time_range: TimeRange,
    pub snapshots: Vec<BatterySnapshot>,
    pub selected_battery_idx: usize,
    pub recent_samples: Vec<StoredSample>,
    pub recent_sessions: Vec<StoredSession>,
    pub last_error: Option<String>,
    pub sampling_interval_secs: u64,
    pub last_poll: Instant,
    pub widget_prefs: DesktopWidgetPreferences,
    pub main_window_visible: bool,
    pub alert_rules: Vec<AlertRule>,
    pub quiet_hours: QuietHours,
    pub triggered_alerts: Vec<TriggeredAlert>,
    pub redact_exports: bool,
    pub last_export_preview: Option<String>,
    pub show_smoothed_chart: bool,
    alert_evaluator: AlertEvaluator,
    collector: Box<dyn BatteryCollector>,
    storage: Option<SqliteStorage>,
}

impl DesktopAppState {
    pub fn new_live() -> Self {
        let storage = match SqliteStorage::open_default() {
            Ok(s) => Some(s),
            Err(e) => {
                tracing::error!(error = %e, "failed to open local SQLite storage");
                None
            }
        };
        let mut state = Self::with_dependencies(Box::new(NativeCollector), storage);
        state.refresh();
        state
    }

    pub fn with_dependencies(
        collector: Box<dyn BatteryCollector>,
        storage: Option<SqliteStorage>,
    ) -> Self {
        Self {
            selected_nav: NavSection::Overview,
            theme: DesktopTheme::Dark,
            demo_mode: false,
            time_range: TimeRange::Hour1,
            snapshots: Vec::new(),
            selected_battery_idx: 0,
            recent_samples: Vec::new(),
            recent_sessions: Vec::new(),
            last_error: None,
            sampling_interval_secs: 30,
            last_poll: Instant::now(),
            widget_prefs: DesktopWidgetPreferences::default(),
            main_window_visible: true,
            alert_rules: default_alert_rules(),
            quiet_hours: QuietHours::default(),
            triggered_alerts: Vec::new(),
            redact_exports: true,
            last_export_preview: None,
            show_smoothed_chart: true,
            alert_evaluator: AlertEvaluator::default(),
            collector,
            storage,
        }
    }

    pub fn refresh(&mut self) {
        self.last_poll = Instant::now();
        if self.demo_mode {
            self.load_demo_fixtures();
            return;
        }

        match self.collector.collect() {
            Ok(snaps) => {
                self.last_error = None;
                if let Some(storage) = &self.storage {
                    for snap in &snaps {
                        if let Err(e) = storage.record_snapshot(snap) {
                            tracing::warn!(error = %e, "failed to persist sample");
                        }
                    }
                    self.recent_samples = storage.recent_samples(120).unwrap_or_default();
                    self.recent_sessions = storage.recent_sessions(50).unwrap_or_default();
                }
                self.snapshots = snaps;
                if self.selected_battery_idx >= self.snapshots.len() {
                    self.selected_battery_idx = 0;
                }
                if let Some(active) = self.snapshots.get(self.selected_battery_idx) {
                    let health_pct =
                        compute_health_estimate(&active.energy_full_wh, &active.energy_design_wh)
                            .ok()
                            .map(|h| h.health_percent);
                    let fired = self.alert_evaluator.evaluate(
                        active,
                        &self.alert_rules,
                        self.quiet_hours,
                        health_pct,
                        time::OffsetDateTime::now_utc(),
                    );
                    self.triggered_alerts.extend(fired);
                }
            }
            Err(err) => {
                self.last_error = Some(err.to_string());
            }
        }
    }

    pub fn tick_if_due(&mut self) -> bool {
        if self.last_poll.elapsed() >= Duration::from_secs(self.sampling_interval_secs) {
            self.refresh();
            true
        } else {
            false
        }
    }

    pub fn set_demo_mode(&mut self, enabled: bool) {
        self.demo_mode = enabled;
        self.refresh();
    }

    pub fn active_snapshot(&self) -> Option<&BatterySnapshot> {
        self.snapshots.get(self.selected_battery_idx)
    }

    pub fn clear_history(&mut self) {
        if let Some(storage) = &self.storage
            && let Err(e) = storage.clear_history()
        {
            self.last_error = Some(e.to_string());
            return;
        }
        self.recent_samples.clear();
        self.recent_sessions.clear();
    }

    fn load_demo_fixtures(&mut self) {
        let raw = include_str!("../../../../shared-spec/fixtures/multi-battery.json");
        match serde_json::from_str::<SnapshotFixtureBundle>(raw) {
            Ok(bundle) => {
                self.snapshots = bundle.snapshots;
                self.last_error = None;
                if self.selected_battery_idx >= self.snapshots.len() {
                    self.selected_battery_idx = 0;
                }
            }
            Err(e) => {
                self.last_error = Some(format!("Demo fixture parse error: {e}"));
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use wattory_collector::CollectorError;

    struct FakeOkCollector(Vec<BatterySnapshot>);
    impl BatteryCollector for FakeOkCollector {
        fn collect(&self) -> Result<Vec<BatterySnapshot>, CollectorError> {
            Ok(self.0.clone())
        }
    }

    struct FakeErrCollector;
    impl BatteryCollector for FakeErrCollector {
        fn collect(&self) -> Result<Vec<BatterySnapshot>, CollectorError> {
            Err(CollectorError::PlatformUnavailable(
                "mock failure".to_owned(),
            ))
        }
    }

    #[test]
    fn demo_mode_loads_multi_battery_fixture_and_allows_selection() {
        let storage = SqliteStorage::open_in_memory().ok();
        let mut state =
            DesktopAppState::with_dependencies(Box::new(FakeOkCollector(vec![])), storage);
        state.set_demo_mode(true);
        assert_eq!(state.snapshots.len(), 2);
        assert_eq!(state.active_snapshot().unwrap().battery_id, "bat0");
        state.selected_battery_idx = 1;
        assert_eq!(state.active_snapshot().unwrap().battery_id, "ups0");
    }

    #[test]
    fn collector_error_surfaces_without_faking_metrics() {
        let mut state = DesktopAppState::with_dependencies(Box::new(FakeErrCollector), None);
        state.refresh();
        assert!(state.last_error.is_some());
        assert!(state.snapshots.is_empty());
    }
}
