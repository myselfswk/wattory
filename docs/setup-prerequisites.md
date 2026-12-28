# Wattory Build & Setup Prerequisites

## Desktop (Pure Rust)

### Common
- Rust `stable` toolchain (configured via `desktop/rust-toolchain.toml`, includes `rustfmt` and `clippy`).
- Standard quality gates inside `desktop/`:
  ```sh
  cargo fmt --check
  cargo clippy --workspace --all-targets -- -D warnings
  cargo test --workspace
  ```

### Windows
- Visual Studio Build Tools (MSVC C++ toolchain + Windows SDK).

### macOS
- Xcode Command Line Tools (`xcode-select --install`) for IOKit/CoreFoundation linking.

### Linux
`eframe`/`egui` and `tray-icon` require native GUI and system-tray development libraries on Linux:
- **Debian / Ubuntu:**
  ```sh
  sudo apt-get install -y \
    pkg-config libxkbcommon-dev libwayland-dev libx11-dev libxcursor-dev \
    libxi-dev libxrandr-dev libgl1-mesa-dev libgtk-3-dev \
    libayatana-appindicator3-dev libdbus-1-dev
  ```
- **Fedora:**
  ```sh
  sudo dnf install -y \
    pkgconf-pkg-config libxkbcommon-devel wayland-devel libX11-devel \
    libXcursor-devel libXi-devel libXrandr-devel mesa-libGL-devel \
    gtk3-devel libayatana-appindicator-gtk3-devel dbus-devel
  ```
- **Runtime note (Linux Tray):** `tray-icon` uses `StatusNotifierItem` / AppIndicator. On GNOME, the `AppIndicator and KStatusNotifierItem Support` extension may be needed; when no tray host is available, Wattory degrades gracefully.

---

## Mobile (Android / Kotlin)

- JDK 17
- Android Studio (Ladybug or newer) or Android SDK Command-Line Tools with:
  - Android SDK Platform 35 (`compileSdk = 35`, `targetSdk = 35`)
  - Android SDK Build-Tools 35.x
- Standard quality gates inside `mobile/`:
  ```sh
  ./gradlew spotlessCheck
  ./gradlew testDebugUnitTest
  ./gradlew assembleDebug
  ```
- Generate/update Gradle dependency lockfiles once the SDK/wrapper is initialized:
  ```sh
  ./gradlew dependencies --write-locks
  ```
