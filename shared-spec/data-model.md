# Wattory Shared Domain Model & Data Specification

This document defines the language-neutral domain model implemented identically in Rust (`wattory-domain`) and Kotlin (`app.wattory.mobile.domain`).

## 1. Core Principles

1. **Zero is not missing:** Missing, unsupported, or permission-gated readings are represented as `null` / `None` paired with a `FieldStatus` reason. Never coerce an unavailable reading to `0` or `0.0`.
2. **Raw vs. Normalized separation:** Raw platform values (and their native units/API names) are preserved in `raw_readings` for diagnostics and auditability, separate from normalized SI/standard fields.
3. **Explicit provenance & freshness:** Every snapshot records `collected_at` (UTC RFC 3339), `platform`, `source_api`, `freshness`, and per-field `FieldStatus` + `MetricSource` (`Measured`, `SystemReported`, `Derived`, `Estimated`).

---

## 2. Enumerations

### `BatteryState`
- `Charging`
- `Discharging`
- `Full`
- `NotCharging`
- `Unknown`

### `PowerSourceKind`
- `Ac`
- `Usb`
- `Wireless`
- `Battery`
- `Ups`
- `Unknown`

### `FieldStatus`
- `Supported` — reading is present and valid.
- `Unsupported` — hardware/OS/driver does not expose this field.
- `NotPresent` — no battery or device is currently present.
- `PermissionRequired` — OS requires explicit user permission to read this field.
- `Stale` — reading exists but exceeds freshness threshold.
- `Error` — collector encountered an error reading this field.
- `Unknown` — availability could not be determined.

### `DataFreshness`
- `Live` — collected within expected active sampling interval.
- `Recent` — slightly aged but still usable.
- `Stale` — older than freshness threshold (or marked stale by OS).
- `Unavailable` — no valid reading exists.

### `MetricSource`
- `Measured` — direct hardware/OS sensor reading.
- `SystemReported` — OS-reported aggregate or firmware-reported value.
- `Derived` — computed deterministically from valid measured inputs (e.g., `power = voltage × current`).
- `Estimated` — heuristic or statistical estimate (e.g., health wear, runtime).

### `Confidence`
- `High`
- `Medium`
- `Low`
- `Unavailable`

---

## 3. Normalized Units

| Quantity | Normalized Unit | Common Raw Units Converted |
|---|---|---|
| Percentage | `%` (`0.0..=100.0`) | integer or float `%` |
| Voltage | Volts (`V`) | `µV`, `mV`, `V` |
| Current | Amperes (`A`) | `µA`, `mA`, `A` |
| Power | Watts (`W`) | `µW`, `mW`, `W` |
| Energy | Watt-hours (`Wh`) | `µWh`, `mWh`, `Wh` |
| Charge | Ampere-hours (`Ah`) | `µAh`, `mAh`, `Ah` |
| Temperature | Celsius (`°C`) | tenths of `°C` (Android), `°C`, `K` |
| Duration | Seconds (`s`) | `ms`, `s`, `min` |

---

## 4. Structures

### `MetricReading<T>`
```json
{
  "value": 4.12,
  "status": "Supported",
  "source": "Measured",
  "unit": "V",
  "note": null
}
```
Invariant: When `status != "Supported"` and `status != "Stale"`, `value` **must** be `null`.

### `RawPlatformReadings`
Preserves un-normalized key-value pairs or raw numeric values as reported by the OS API (`source_api`), without unit coercion.

### `BatteryCapabilities`
Boolean/status summary of what the current device + OS exposes:
- `supports_voltage`, `supports_current`, `supports_power`, `supports_temperature`, `supports_design_capacity`, `supports_full_capacity`, `supports_cycle_count`, `supports_time_to_empty`, `supports_time_to_full`, `supports_multiple_batteries`.

### `BatterySnapshot`
- `battery_id`: string (stable local ID, no raw hardware serials)
- `name`: string
- `is_present`: boolean
- `state`: `BatteryState`
- `source_kind`: `PowerSourceKind`
- `percent`: `MetricReading<f64>`
- `voltage_volts`: `MetricReading<f64>`
- `current_amps`: `MetricReading<f64>`
- `power_watts`: `MetricReading<f64>`
- `energy_wh`: `MetricReading<f64>`
- `energy_full_wh`: `MetricReading<f64>`
- `energy_design_wh`: `MetricReading<f64>`
- `charge_ah`: `MetricReading<f64>`
- `charge_full_ah`: `MetricReading<f64>`
- `charge_design_ah`: `MetricReading<f64>`
- `cycle_count`: `MetricReading<u32>`
- `temperature_c`: `MetricReading<f64>`
- `time_to_empty_seconds`: `MetricReading<u64>`
- `time_to_full_seconds`: `MetricReading<u64>`
- `collected_at`: UTC ISO-8601 / RFC 3339 string
- `freshness`: `DataFreshness`
- `platform`: string (`"android"`, `"windows"`, `"macos"`, `"linux"`, `"fixture"`)
- `source_api`: string
- `capabilities`: `BatteryCapabilities`
- `raw_readings`: map of `string -> string`

---

## 5. Deterministic Formulas

- **Power (Derived):** `power_watts = voltage_volts × current_amps`, computed **only** when both inputs have `status == Supported` (or `Stale` if explicitly permitted) and valid finite values. Marked `MetricSource::Derived`.
- **Health Estimate:** `health_percent = (full_capacity / design_capacity) × 100.0`, computed **only** when both capacities are valid and `design_capacity > 0.0`. Marked `MetricSource::Estimated` (unless firmware reports an explicit health field).
- **Wear Estimate:** `wear_percent = (100.0 - health_percent).clamp(0.0, 100.0)`.
