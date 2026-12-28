# Wattory Testing Strategy

## Domain & Unit Tests
- Unit conversions (`µA/mA/A`, `µV/V`, `µWh/Wh`, time units).
- Power calculations and sign conventions.
- Health/wear formulas and safe divide-by-zero / missing-denominator handling.
- Session boundary detection, sleep gaps, and time-estimate confidence windows.
- Export formatting and identifier redaction.

## Platform & Integration Tests
- Fake collectors and repositories for deterministic UI/state testing (`Unavailable`, `Unsupported`, `PermissionRequired`, `Stale`, `Error`, `NotPresent`).
- Real-hardware validation matrix across Android OEMs, Windows laptops/desktops, macOS, and Linux (`UPower`/`sysfs` and tray hosts).

## Quality Gates
- Rust: `cargo fmt --check`, `cargo clippy -- -D warnings`, `cargo test`.
- Android: Gradle lint, unit tests, and build verification.
