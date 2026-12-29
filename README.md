<div align="center">

<img src="docs/logo.png" alt="Wattory Logo" width="110" />

# Wattory

### Open-Source, Offline-First Battery Intelligence — The Open Alternative to AmpereFlow

[![License: MIT](https://img.shields.io/badge/License-MIT-0D9488.svg?style=for-the-badge)](LICENSE)
[![Desktop: Rust](https://img.shields.io/badge/Desktop-Rust%202024%20%7C%20egui-3B82F6?style=for-the-badge&logo=rust&logoColor=white)](desktop/Cargo.toml)
[![Mobile: Android](https://img.shields.io/badge/Mobile-Kotlin%20%7C%20Compose-10B981?style=for-the-badge&logo=android&logoColor=white)](mobile/app/build.gradle.kts)
[![Platforms](https://img.shields.io/badge/Platforms-macOS%20%7C%20Windows%20%7C%20Linux%20%7C%20Android-1E293B?style=for-the-badge)](#runnable-builds--executables)
[![Privacy](https://img.shields.io/badge/Telemetry-100%25%20Local%20%26%20Offline-22C55E?style=for-the-badge)](docs/privacy.md)

**Real-time wattage, amperage, voltage, temperature, battery health, session history, home-screen widgets, AMOLED charging display, and desktop tray mini-panel — with zero ads, zero accounts, and zero cloud tracking.**

[Screenshots](#-screenshots) • [Why Wattory](#-why-wattory-open-source-ampereflow-alternative) • [Tech Stack](#-tech-stack) • [Runnable Builds](#-runnable-builds--executables) • [Architecture](#-architecture)

</div>

---

## 📸 Screenshots

| Desktop (macOS / Windows / Linux) | Mobile (Android) |
| :---: | :---: |
| <img src="docs/screenshots/desktop-dashboard.png" alt="Wattory Desktop Dashboard" width="540" /> | <img src="docs/screenshots/mobile-overview.png" alt="Wattory Android Overview" width="240" /> |
| *Native Rust `eframe`/`egui` Dark Slate Dashboard* | *Native Kotlin Jetpack Compose Material 3 UI* |

---

## ⚡ Why Wattory? (Open-Source AmpereFlow Alternative)

Most battery & charging meters are closed-source, ad-supported, or fabricate missing hardware readings as `0`. **Wattory** is built from the ground up to be transparent, cross-platform, and scientifically honest:

- **🔍 Honest Telemetry (`FieldStatus` Provenance):** Unavailable or permission-gated sensors are explicitly marked (`Unsupported`, `NotPresent`, `PermissionRequired`, `Stale`) — never coerced to `0.0`.
- **⚡ Live Charging & Power Analytics:** Real-time **Watts (W)**, **Current (A / mA)**, **Voltage (V)**, **Temperature (°C / °F)**, and charging speed tier detection (*Slow*, *Standard*, *Fast*, *Super Fast / Rapid*), with moving-average curve smoothing.
- **❤️ Battery Health & Wear Estimation:** Computes `(full_charge_capacity / design_capacity) × 100` with explicit confidence levels, cycle counts, and optional manual mAh calibration on Android.
- **🕒 Session History & Charger Tagging:** Automatically logs charging and discharging sessions locally in SQLite / Room, with charger/cable tagging on Android to compare adapters.
- **📱 Android Power Features:**
  - **Jetpack Glance Home Widgets** (*Small*, *Medium*, *Large*) with configurable tap actions and staleness indicators.
  - **AMOLED Charging Display (AOD)** with true `#000000` background, 4 meter styles (*Ring*, *Speedometer*, *Bar*, *Minimal*), auto-dimming, and OLED pixel-shift burn-in protection.
  - **App Screen Time** breakdown (optional `PACKAGE_USAGE_STATS` permission).
- **🖥️ Desktop Tray & Floating Mini-Panel:** Native macOS menu-bar / Windows & Linux system tray icon plus an always-on-top floating mini-panel.
- **🔔 Smart Alerts & Quiet Hours:** Low battery, charge-limit unplug reminder, full charge, wear, cycle count, and thermal alerts with cooldown suppression and quiet hours (`22:00 – 07:00`).
- **📄 Privacy-Safe Exports:** Export telemetry to **CSV**, **JSON**, or **PDF** (Android) with device identifiers redacted by default.

---

## 🛠️ Tech Stack

<table>
  <tr>
    <td valign="top" width="50%">
      <h3>🖥️ Desktop (<code>desktop/</code>)</h3>
      <ul>
        <li>🦀 <strong>Language:</strong> Rust (Edition 2024)</li>
        <li>🎨 <strong>UI & Plotting:</strong> <code>eframe</code> / <code>egui</code> (<code>glow</code> renderer) + <code>egui_plot</code></li>
        <li>🗄️ <strong>Persistence:</strong> <code>rusqlite</code> (bundled SQLite)</li>
        <li>🔌 <strong>OS Collectors:</strong>
          <ul>
            <li><strong>macOS:</strong> <code>IOPowerSources</code> (<code>battery</code> crate)</li>
            <li><strong>Linux:</strong> <code>UPower</code> via D-Bus (<code>zbus</code>) + <code>sysfs</code> fallback</li>
            <li><strong>Windows:</strong> Win32 <code>GetSystemPowerStatus</code> + <code>powercfg</code> HTML import</li>
          </ul>
        </li>
        <li>📌 <strong>System Tray:</strong> <code>tray-icon</code> + floating mini-panel viewport</li>
      </ul>
    </td>
    <td valign="top" width="50%">
      <h3>📱 Mobile (<code>mobile/</code>)</h3>
      <ul>
        <li>🟣 <strong>Language:</strong> Kotlin 2.1 + Coroutines / Flow</li>
        <li>🎨 <strong>UI:</strong> Jetpack Compose + Material 3 + Vico Charts</li>
        <li>🗄️ <strong>Persistence:</strong> Room (SQLite) + DataStore Preferences</li>
        <li>🧩 <strong>Home Widgets:</strong> Jetpack Glance (Small / Medium / Large)</li>
        <li>🔋 <strong>Collector:</strong> Android <code>BatteryManager</code> + <code>ACTION_BATTERY_CHANGED</code></li>
        <li>⚙️ <strong>Background:</strong> Opt-in Foreground Service + WorkManager retention cleanup</li>
        <li>🧹 <strong>Quality:</strong> Spotless + ktlint + Gradle Dependency Locking</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🚀 Runnable Builds & Executables

### 🍎 Desktop — macOS
Build the signed `.app` bundle, standalone executable, `.dmg`, and portable `.tar.gz`:

```bash
chmod +x desktop/packaging/package-macos.sh
./desktop/packaging/package-macos.sh
```

**Generated artifacts in `desktop/packaging/dist/`:**
- **App Bundle:** `desktop/packaging/dist/Wattory.app` — launch with `open desktop/packaging/dist/Wattory.app`
- **Standalone Executable:** `desktop/packaging/dist/wattory-macos/wattory`
- **Disk Image:** `desktop/packaging/dist/Wattory-macOS-<arch>.dmg`
- **Portable Archive:** `desktop/packaging/dist/wattory-macos-<arch>-portable.tar.gz`

Run directly from source:
```bash
cd desktop && cargo run --release -p wattory-app
```

---

### 🪟 Desktop — Windows
```powershell
.\desktop\packaging\package-windows.ps1
```
**Generated artifacts in `desktop/packaging/dist/`:**
- **Executable:** `desktop/packaging/dist/wattory-windows-x64/wattory.exe`
- **Portable Archive:** `desktop/packaging/dist/wattory-windows-x64-portable.zip`

---

### 🐧 Desktop — Linux
```bash
chmod +x desktop/packaging/package-linux.sh
./desktop/packaging/package-linux.sh
```
**Generated artifacts in `desktop/packaging/dist/`:**
- **Executable:** `desktop/packaging/dist/wattory-linux-x64/wattory`
- **Portable Archive:** `desktop/packaging/dist/wattory-linux-x64-portable.tar.gz`

> See [docs/setup-prerequisites.md](docs/setup-prerequisites.md) for Linux GTK3 / AppIndicator runtime packages.

---

### 🤖 Mobile — Android
```bash
cd mobile
sh ./gradlew assembleDebug
```
**Generated APK:**
- `mobile/app/build/outputs/apk/debug/app-debug.apk`

For release signing and Play Store preparation, see [docs/release-and-signing.md](docs/release-and-signing.md).

---

## 🧱 Architecture

```text
wattory/
├── shared-spec/          # Language-neutral domain model & 8 shared JSON test fixtures
├── desktop/              # 6-crate Rust workspace
│   ├── crates/
│   │   ├── wattory-domain/     # Models, SI units, derived power & health math
│   │   ├── wattory-collector/  # macOS, Linux (UPower/sysfs), Windows collectors
│   │   ├── wattory-storage/    # Local SQLite samples & session tracking
│   │   ├── wattory-analytics/  # Smoothing, time estimates, alerts, CSV/JSON export
│   │   ├── wattory-widgets/    # Tray icon controller & compact summaries
│   │   └── wattory-app/        # eframe/egui desktop UI & floating mini-panel
│   └── packaging/        # macOS (.app/.dmg), Windows (.exe/.zip), Linux (.tar.gz)
├── mobile/               # Android Kotlin + Jetpack Compose + Glance app
└── docs/                 # Architecture, privacy, testing, and platform matrix
```

---

## 🧪 Testing & Quality Gates

```bash
# Desktop (Rust workspace)
cd desktop
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings
cargo test --workspace

# Mobile (Android)
cd mobile
sh ./gradlew spotlessCheck testDebugUnitTest assembleDebug
```

---

## 📚 Documentation

- [Architecture Overview](docs/architecture.md)
- [Shared Data Model & Invariants](shared-spec/data-model.md)
- [Platform Capability Matrix](docs/platform-capabilities.md)
- [Setup Prerequisites](docs/setup-prerequisites.md)
- [Testing Guide](docs/testing.md)
- [Privacy Policy & Offline Guarantee](docs/privacy.md)
- [Release & Signing Guide](docs/release-and-signing.md)
- [Contributing](CONTRIBUTING.md)

---

<div align="center">
  <sub>Released under the <a href="LICENSE">MIT License</a> • Built for honest, offline-first battery telemetry.</sub>
</div>
