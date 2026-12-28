# Wattory Release, Packaging & Signing Guide

## 1. Android Release & Play Store Preparation

### Keystore Security
**Never commit `.jks` / `.keystore` files or passwords to git.** `.gitignore` excludes `*.jks` and `*.keystore`.

Generate a local release keystore outside the repository:
```sh
keytool -genkeypair -v -keystore ~/wattory-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias wattory
```

Provide signing credentials via environment variables when building a release APK/AAB:
```sh
export WATTORY_KEYSTORE_PATH="$HOME/wattory-release.jks"
export WATTORY_KEYSTORE_PASSWORD="..."
export WATTORY_KEY_ALIAS="wattory"
export WATTORY_KEY_PASSWORD="..."
cd mobile && ./gradlew assembleRelease bundleRelease
```

### Play Store Preparation Checklist
- Verify `versionCode` and `versionName` in `mobile/app/build.gradle.kts`.
- Prepare Data Safety declaration: 100% offline, no data collected or shared off-device.
- Prepare Foreground Service (`specialUse`) declaration explaining user-toggled local battery telemetry.

---

## 2. Desktop Packaging & Signing

Portable release packaging scripts are in `desktop/packaging/`:
- **Windows:** `desktop/packaging/package-windows.ps1` (builds `wattory-app.exe` and creates a portable `.zip` archive). Code signing (`signtool.exe`) requires the owner's Authenticode certificate.
- **macOS:** `desktop/packaging/package-macos.sh` (builds universal/host binary and `.tar.gz` archive). Code signing (`codesign`) and notarization (`xcrun notarytool`) require the owner's Apple Developer ID credentials.
- **Linux:** `desktop/packaging/package-linux.sh` (builds release binary and portable `.tar.gz` archive). Runtime dependencies: GTK 3 (`libgtk-3-0`), OpenGL (`libgl1`), `libxkbcommon0`, `libdbus-1-3`, and `libayatana-appindicator3-1` (optional for tray).
