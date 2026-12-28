# Wattory Architecture

## Overview

Wattory consists of two independent native applications sharing a common conceptual domain model and test fixtures:

1. **Android (`mobile/`)**: Kotlin, Jetpack Compose, Material 3, Room, DataStore, and Jetpack Glance.
2. **Desktop (`desktop/`)**: Pure Rust Cargo workspace (`wattory-domain`, `wattory-collector`, `wattory-storage`, `wattory-analytics`, `wattory-widgets`, `wattory-app`) using `eframe`/`egui`.

## Crate & Module Responsibilities

### Desktop (`desktop/crates/`)
- `wattory-domain`: Normalized battery snapshot types, units, states, field availability statuses, and pure domain calculations.
- `wattory-collector`: OS-specific read-only battery collectors (Windows, macOS, Linux) behind a normalized trait boundary.
- `wattory-storage`: Local SQLite persistence for devices, samples, health snapshots, sessions, alerts, and preferences.
- `wattory-analytics`: Session detection, smoothing, runtime/charge-time estimation, and report generation.
- `wattory-widgets`: System tray / menu-bar icon, popover, and floating mini-panel.
- `wattory-app`: `eframe`/`egui` native desktop application shell and UI views.

### Mobile (`mobile/app/`)
- Single-module Compose application (`app.wattory.mobile`) structured around unidirectional data flow, local Room persistence, and platform `BatteryManager` adapters.

## Data Flow Boundary

Platform Collectors -> Normalized `BatterySnapshot` (with `FieldStatus` provenance) -> Local Storage & Analytics -> Native UI & Widgets.
