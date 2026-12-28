# Contributing to Wattory

Thank you for helping improve Wattory!

## Engineering Rules
1. **Honest telemetry only:** Never coerce unavailable/unsupported hardware readings to `0` or `0.0`. Use `FieldStatus` provenance.
2. **Offline-first:** Do not add network calls, telemetry SDKs, or accounts to v1.
3. **Pure native stacks:** Desktop UI must remain pure Rust (`eframe`/`egui`), and Android UI must remain Kotlin + Jetpack Compose.
4. **Quality gates before PR:**
   - Desktop: `cargo fmt --check`, `cargo clippy --workspace --all-targets -- -D warnings`, `cargo test --workspace`
   - Android: `./gradlew spotlessCheck testDebugUnitTest assembleDebug`
   - Document which OSes/devices were actually tested.
