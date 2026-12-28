# Platform Capability Matrix

Different operating systems and OEM firmware expose different subsets of battery telemetry. Wattory never fabricates missing fields.

| Metric / Capability | Android (`BatteryManager`) | Windows (`Win32` / WMI) | macOS (`IOKit`) | Linux (`UPower` / `sysfs`) |
|---|---|---|---|---|
| Percentage & State | Supported | Supported | Supported | Supported |
| Voltage | Supported (most devices) | Partial (OEM dependent) | Supported | Partial (driver dependent) |
| Current / Power | Partial (OEM unit/sign varies) | Partial (OEM dependent) | Supported | Partial (driver dependent) |
| Temperature | Supported (most devices) | Rarely exposed | Supported (internal) | Partial (driver dependent) |
| Design / Full Capacity | Partial (API 21+ / OEM varies) | Partial (WMI / `powercfg`) | Supported | Supported (most drivers) |
| Cycle Count | API 34+ / OEM dependent | Rarely exposed | Supported | Partial (driver dependent) |
| Multi-Battery / UPS | Not typical | Supported (where exposed) | Supported (UPS/internal) | Supported |

*Detailed per-OS adapter notes will be expanded in Phases 04 and 05.*

## Desktop Tray & Compact Widget Differences
Desktop OSes do not share a universal native home-screen widget API. Wattory provides a portable system tray/menu-bar icon + floating mini-panel:
- **Windows:** Native `Shell_NotifyIcon` tray icon and context menu; floating mini-panel supports always-on-top.
- **macOS:** Menu-bar status item (`NSStatusItem`) and menu; floating mini-panel supports always-on-top.
- **Linux:** `StatusNotifierItem` / `libayatana-appindicator3` (see `docs/setup-prerequisites.md`). GNOME requires an AppIndicator extension; if no tray host is available, Wattory degrades gracefully without crashing and keeps the main window and floating mini-panel usable.
