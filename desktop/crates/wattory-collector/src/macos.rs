use crate::baseline::collect_via_battery_crate;
use crate::error::CollectorError;
use crate::no_battery_snapshot;
use wattory_domain::BatterySnapshot;

/// Read-only macOS adapter using public `IOPowerSources` / `battery` crate baseline.
/// Never uses private APIs or undocumented SMC writes.
pub fn collect_macos() -> Result<Vec<BatterySnapshot>, CollectorError> {
    match collect_via_battery_crate("macos") {
        Ok(snapshots) if !snapshots.is_empty() => Ok(snapshots),
        Ok(_) => Ok(vec![no_battery_snapshot(
            "macos",
            "IOPowerSources",
            "No internal or UPS batteries detected",
        )]),
        Err(err) => Err(CollectorError::PlatformUnavailable(err)),
    }
}
