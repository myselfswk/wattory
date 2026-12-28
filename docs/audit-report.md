# Wattory Engineering Audit Report (Phase 11)

## 1. Accuracy & Provenance Audit
- **Missing-value handling:** Verified across `wattory-domain`, `wattory-collector`, `wattory-storage`, `wattory-widgets`, `wattory-app`, and Android `domain`/`collector`/`ui`/`widgets` that unavailable/unsupported fields use `Option::None` / `null` + `FieldStatus` (`Unsupported`, `NotPresent`, `PermissionRequired`, `Stale`, `Error`, `Unknown`), never `0.0`.
- **Battery-side power wording:** Power metrics are labeled `Est. Battery-Side Power` / `battery_side_power_w` in UI and CSV/JSON exports; no claim of USB-C PD adapter output is made.
- **Health & capacity:** Health uses `(full_charge_capacity / design_capacity) * 100` with safe zero-denominator handling and explicit `MetricSource::Estimated` + `Confidence` labels. Cycle count and temperature are never fabricated when omitted by firmware/OS.
- **Time estimates:** `estimate_remaining_minutes` (Rust & Kotlin) requires a minimum sample window (`min_samples = 5` by default) and returns a `min..max` range + `Confidence` rather than false single-second precision.

## 2. Privacy, Permissions & Security Audit
- **Offline-first:** Verified via repository-wide search that zero `INTERNET` permissions, HTTP clients, analytics SDKs, ad SDKs, or account/sign-in flows exist in v1.
- **Identifiers:** No hardware serial numbers or personal identifiers are collected. CSV/JSON/PDF exports redact `battery_id` to `battery_1`, `battery_2`, etc. by default (`redact_identifiers = true`).
- **Android permissions & background rules:**
  - `BatteryMonitorService` uses `FOREGROUND_SERVICE_SPECIAL_USE` (`specialUse`) with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, runs only when explicitly toggled on, and posts an ongoing notification with a Stop action.
  - `RetentionCleanupWorker` uses WorkManager strictly for deferrable daily retention pruning.
  - `SYSTEM_ALERT_WINDOW` (Charging Screen) and `PACKAGE_USAGE_STATS` (Usage Insights) are opt-in with dedicated education/permission-denial UI states; notification contents are never read.

## 3. Performance & Hardening Fixes Applied
- **Tray repaint overhead fixed:** Moved `tray.update_summary(...)` out of every `egui` frame in `wattory-app/src/main.rs` so tray tooltip/menu updates only occur on actual collector refreshes.
- **Crate manifest hygiene:** Cleaned up `wattory-domain/Cargo.toml` (`serde_json` moved to `dev-dependencies`) and `wattory-storage/Cargo.toml` (removed unused `tracing`), achieving zero compiler/clippy warnings across the workspace.

## 4. Platform Test Matrix

| Target / Area | Check | Status | Notes |
|---|---|---|---|
| Windows (`wattory-domain`, `collector`, `storage`, `analytics`, `widgets`, `app`) | `cargo fmt --check`, `cargo clippy -- -D warnings`, `cargo test --workspace`, `cargo build -p wattory-app` | **Passed** | 18 unit/fixture tests passed on Windows host; zero warnings |
| Windows Live Hardware | Interactive GUI launch + live battery/no-battery host run | **Not Tested** | Requires interactive desktop session |
| macOS (`macos.rs`, `tray-icon`, `eframe`) | Build & tests on macOS | **Not Tested** | Not run on Windows host |
| Linux (`linux.rs` UPower/sysfs, `tray-icon`, `eframe`) | Build & tests on Linux | **Not Tested** | Not run on Windows host |
| Android (`mobile/` unit tests, Spotless, Debug APK) | `.\gradlew.bat spotlessCheck testDebugUnitTest assembleDebug` | **Passed** | All Kotlin/Compose/Room/Glance sources, unit tests, and `app-debug.apk` built cleanly with JDK 17 + Android SDK 35 |
| Android Physical OEM / Emulator | `connectedAndroidTest` & live `BatteryManager` / FGS / Overlay validation | **Not Tested** | Requires connected physical Android device or AVD emulator |
