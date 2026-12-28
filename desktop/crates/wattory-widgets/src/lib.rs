//! System tray / menu-bar icon, popover menu, and floating mini-panel state for Wattory desktop.

use thiserror::Error;
use tray_icon::menu::{Menu, MenuEvent, MenuItem, PredefinedMenuItem};
use tray_icon::{Icon, TrayIcon, TrayIconBuilder};
use wattory_domain::{BatterySnapshot, DataFreshness};

#[derive(Debug, Error)]
pub enum WidgetError {
    #[error("system tray unavailable on this desktop environment: {0}")]
    TrayUnavailable(String),
}

/// Persistent user preferences for desktop tray and floating mini-panel.
#[derive(Debug, Clone, PartialEq)]
pub struct DesktopWidgetPreferences {
    pub tray_enabled: bool,
    pub mini_panel_visible: bool,
    pub mini_panel_always_on_top: bool,
    pub mini_panel_opacity: f32,
    pub start_minimized: bool,
    pub close_to_tray: bool,
}

impl Default for DesktopWidgetPreferences {
    fn default() -> Self {
        Self {
            tray_enabled: true,
            mini_panel_visible: false,
            mini_panel_always_on_top: true,
            mini_panel_opacity: 0.94,
            start_minimized: false,
            close_to_tray: true,
        }
    }
}

/// High-level actions triggered from the system tray menu.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TrayAction {
    ToggleMainWindow,
    ToggleMiniPanel,
    RefreshNow,
    Quit,
}

/// Summary text formatted for tray tooltip and compact popover/mini-panel.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct CompactWidgetSummary {
    pub title: String,
    pub primary_line: String,
    pub secondary_line: String,
    pub is_stale: bool,
}

pub fn format_compact_summary(snapshot: Option<&BatterySnapshot>) -> CompactWidgetSummary {
    let Some(snap) = snapshot else {
        return CompactWidgetSummary {
            title: "Wattory".to_owned(),
            primary_line: "Waiting for sample...".to_owned(),
            secondary_line: "No data yet".to_owned(),
            is_stale: false,
        };
    };

    if !snap.is_present {
        return CompactWidgetSummary {
            title: "Wattory — No Battery".to_owned(),
            primary_line: "No battery detected".to_owned(),
            secondary_line: snap.source_api.clone(),
            is_stale: false,
        };
    }

    let pct = snap
        .percent
        .value
        .map(|p| format!("{p:.0}%"))
        .unwrap_or_else(|| "--".to_owned());
    let power = snap
        .power_watts
        .value
        .filter(|_| snap.power_watts.status.has_value())
        .map(|w| format!("{w:.1} W"))
        .unwrap_or_else(|| "Power N/A".to_owned());

    let is_stale = snap.freshness == DataFreshness::Stale;
    CompactWidgetSummary {
        title: format!("Wattory — {pct} ({:?})", snap.state),
        primary_line: format!("{pct} • {:?}", snap.state),
        secondary_line: if is_stale {
            format!("{power} • Stale")
        } else {
            power
        },
        is_stale,
    }
}

/// Manages the optional native system tray icon and degrades gracefully when no tray host exists.
pub struct TrayController {
    tray_icon: Option<TrayIcon>,
    status_item: Option<MenuItem>,
    show_id: Option<tray_icon::menu::MenuId>,
    mini_id: Option<tray_icon::menu::MenuId>,
    refresh_id: Option<tray_icon::menu::MenuId>,
    quit_id: Option<tray_icon::menu::MenuId>,
    pub availability_note: String,
}

impl TrayController {
    /// Attempts to initialize the native tray icon. Returns a graceful non-fatal
    /// disabled controller if the desktop environment lacks a tray host.
    pub fn try_new() -> Self {
        match Self::init_inner() {
            Ok(ctrl) => ctrl,
            Err(err) => {
                tracing::warn!(error = %err, "system tray unavailable; degrading gracefully");
                Self {
                    tray_icon: None,
                    status_item: None,
                    show_id: None,
                    mini_id: None,
                    refresh_id: None,
                    quit_id: None,
                    availability_note: err.to_string(),
                }
            }
        }
    }

    fn init_inner() -> Result<Self, WidgetError> {
        let menu = Menu::new();
        let status_item = MenuItem::new("Wattory: Initializing...", false, None);
        let show_item = MenuItem::new("Show / Hide Wattory", true, None);
        let mini_item = MenuItem::new("Toggle Floating Mini-Panel", true, None);
        let refresh_item = MenuItem::new("Refresh Now", true, None);
        let quit_item = MenuItem::new("Quit", true, None);

        let show_id = show_item.id().clone();
        let mini_id = mini_item.id().clone();
        let refresh_id = refresh_item.id().clone();
        let quit_id = quit_item.id().clone();

        menu.append(&status_item)
            .and_then(|()| menu.append(&PredefinedMenuItem::separator()))
            .and_then(|()| menu.append(&show_item))
            .and_then(|()| menu.append(&mini_item))
            .and_then(|()| menu.append(&refresh_item))
            .and_then(|()| menu.append(&PredefinedMenuItem::separator()))
            .and_then(|()| menu.append(&quit_item))
            .map_err(|e| WidgetError::TrayUnavailable(e.to_string()))?;

        let icon = build_teal_badge_icon()?;
        let tray_icon = TrayIconBuilder::new()
            .with_menu(Box::new(menu))
            .with_tooltip("Wattory Battery Intelligence")
            .with_icon(icon)
            .build()
            .map_err(|e| WidgetError::TrayUnavailable(e.to_string()))?;

        Ok(Self {
            tray_icon: Some(tray_icon),
            status_item: Some(status_item),
            show_id: Some(show_id),
            mini_id: Some(mini_id),
            refresh_id: Some(refresh_id),
            quit_id: Some(quit_id),
            availability_note: "System tray active".to_owned(),
        })
    }

    pub fn is_available(&self) -> bool {
        self.tray_icon.is_some()
    }

    pub fn update_summary(&self, snapshot: Option<&BatterySnapshot>) {
        let summary = format_compact_summary(snapshot);
        if let Some(tray) = &self.tray_icon {
            let _ = tray.set_tooltip(Some(&summary.title));
        }
        if let Some(item) = &self.status_item {
            item.set_text(format!(
                "{} ({})",
                summary.primary_line, summary.secondary_line
            ));
        }
    }

    pub fn poll_actions(&self) -> Vec<TrayAction> {
        let mut actions = Vec::new();
        while let Ok(event) = MenuEvent::receiver().try_recv() {
            if Some(&event.id) == self.show_id.as_ref() {
                actions.push(TrayAction::ToggleMainWindow);
            } else if Some(&event.id) == self.mini_id.as_ref() {
                actions.push(TrayAction::ToggleMiniPanel);
            } else if Some(&event.id) == self.refresh_id.as_ref() {
                actions.push(TrayAction::RefreshNow);
            } else if Some(&event.id) == self.quit_id.as_ref() {
                actions.push(TrayAction::Quit);
            }
        }
        actions
    }
}

fn build_teal_badge_icon() -> Result<Icon, WidgetError> {
    const LOGO_32_RGBA: &[u8] = include_bytes!("../../../assets/icon_32.rgba");
    Icon::from_rgba(LOGO_32_RGBA.to_vec(), 32, 32)
        .map_err(|e| WidgetError::TrayUnavailable(e.to_string()))
}

#[cfg(test)]
mod tests {
    use super::*;
    use wattory_domain::SnapshotFixtureBundle;

    #[test]
    fn formats_no_battery_and_stale_summaries_honestly() {
        let empty = format_compact_summary(None);
        assert!(!empty.is_stale);

        let no_bat: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/no-battery.json"
        ))
        .unwrap();
        let nb_summary = format_compact_summary(no_bat.snapshots.first());
        assert_eq!(nb_summary.primary_line, "No battery detected");

        let stale: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/stale-sample.json"
        ))
        .unwrap();
        let stale_summary = format_compact_summary(stale.snapshots.first());
        assert!(stale_summary.is_stale);
        assert!(stale_summary.secondary_line.contains("Stale"));
    }
}
