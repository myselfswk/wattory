//! Local SQLite persistence for Wattory desktop.

pub mod error;

use std::path::{Path, PathBuf};

use directories::ProjectDirs;
use rusqlite::{Connection, params};
use time::format_description::well_known::Rfc3339;
use wattory_domain::{BatterySnapshot, BatteryState};

pub use error::StorageError;

/// Stored battery sample row.
#[derive(Debug, Clone, PartialEq)]
pub struct StoredSample {
    pub id: i64,
    pub battery_id: String,
    pub collected_at: String,
    pub is_present: bool,
    pub state: String,
    pub percent: Option<f64>,
    pub voltage_volts: Option<f64>,
    pub current_amps: Option<f64>,
    pub power_watts: Option<f64>,
    pub temperature_c: Option<f64>,
    pub source_api: String,
}

/// Stored charging/discharging session summary.
#[derive(Debug, Clone, PartialEq)]
pub struct StoredSession {
    pub id: i64,
    pub battery_id: String,
    pub session_type: String,
    pub started_at: String,
    pub ended_at: Option<String>,
    pub start_percent: Option<f64>,
    pub end_percent: Option<f64>,
    pub source_kind: String,
    pub is_open: bool,
}

/// Local SQLite repository for Wattory desktop.
pub struct SqliteStorage {
    conn: Connection,
}

impl SqliteStorage {
    /// Opens (or creates) the SQLite database in the OS-standard application data directory.
    pub fn open_default() -> Result<Self, StorageError> {
        let path = default_db_path()?;
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent)?;
        }
        Self::open_at(&path)
    }

    /// Opens a SQLite database at a specific file path.
    pub fn open_at(path: &Path) -> Result<Self, StorageError> {
        let conn = Connection::open(path)?;
        let storage = Self { conn };
        storage.init_schema()?;
        Ok(storage)
    }

    /// Opens an in-memory SQLite database (for unit tests).
    pub fn open_in_memory() -> Result<Self, StorageError> {
        let conn = Connection::open_in_memory()?;
        let storage = Self { conn };
        storage.init_schema()?;
        Ok(storage)
    }

    fn init_schema(&self) -> Result<(), StorageError> {
        self.conn.execute_batch(
            "
            PRAGMA foreign_keys = ON;

            CREATE TABLE IF NOT EXISTS battery_devices (
                battery_id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                platform TEXT NOT NULL,
                first_seen TEXT NOT NULL,
                last_seen TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS battery_samples (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                battery_id TEXT NOT NULL REFERENCES battery_devices(battery_id) ON DELETE CASCADE,
                collected_at TEXT NOT NULL,
                is_present INTEGER NOT NULL,
                state TEXT NOT NULL,
                source_kind TEXT NOT NULL,
                percent REAL,
                percent_status TEXT NOT NULL,
                voltage_volts REAL,
                voltage_status TEXT NOT NULL,
                current_amps REAL,
                current_status TEXT NOT NULL,
                power_watts REAL,
                power_status TEXT NOT NULL,
                temperature_c REAL,
                temperature_status TEXT NOT NULL,
                energy_wh REAL,
                energy_full_wh REAL,
                energy_design_wh REAL,
                cycle_count INTEGER,
                source_api TEXT NOT NULL,
                freshness TEXT NOT NULL
            );

            CREATE INDEX IF NOT EXISTS idx_samples_battery_time
                ON battery_samples(battery_id, collected_at);

            CREATE TABLE IF NOT EXISTS sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                battery_id TEXT NOT NULL,
                session_type TEXT NOT NULL,
                started_at TEXT NOT NULL,
                ended_at TEXT,
                start_percent REAL,
                end_percent REAL,
                source_kind TEXT NOT NULL,
                is_open INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS annotations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                session_id INTEGER NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
                created_at TEXT NOT NULL,
                note TEXT NOT NULL,
                tag TEXT
            );

            CREATE TABLE IF NOT EXISTS preferences (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            );
            ",
        )?;
        Ok(())
    }

    pub fn record_snapshot(&self, snap: &BatterySnapshot) -> Result<(), StorageError> {
        let ts = snap
            .collected_at
            .format(&Rfc3339)
            .unwrap_or_else(|_| snap.collected_at.unix_timestamp().to_string());

        self.conn.execute(
            "
            INSERT INTO battery_devices (battery_id, name, platform, first_seen, last_seen)
            VALUES (?1, ?2, ?3, ?4, ?4)
            ON CONFLICT(battery_id) DO UPDATE SET
                name = excluded.name,
                last_seen = excluded.last_seen
            ",
            params![snap.battery_id, snap.name, snap.platform, ts],
        )?;

        self.conn.execute(
            "
            INSERT INTO battery_samples (
                battery_id, collected_at, is_present, state, source_kind,
                percent, percent_status, voltage_volts, voltage_status,
                current_amps, current_status, power_watts, power_status,
                temperature_c, temperature_status, energy_wh, energy_full_wh,
                energy_design_wh, cycle_count, source_api, freshness
            ) VALUES (
                ?1, ?2, ?3, ?4, ?5,
                ?6, ?7, ?8, ?9,
                ?10, ?11, ?12, ?13,
                ?14, ?15, ?16, ?17,
                ?18, ?19, ?20, ?21
            )
            ",
            params![
                snap.battery_id,
                ts,
                i32::from(snap.is_present),
                format!("{:?}", snap.state),
                format!("{:?}", snap.source_kind),
                snap.percent.value,
                format!("{:?}", snap.percent.status),
                snap.voltage_volts.value,
                format!("{:?}", snap.voltage_volts.status),
                snap.current_amps.value,
                format!("{:?}", snap.current_amps.status),
                snap.power_watts.value,
                format!("{:?}", snap.power_watts.status),
                snap.temperature_c.value,
                format!("{:?}", snap.temperature_c.status),
                snap.energy_wh.value,
                snap.energy_full_wh.value,
                snap.energy_design_wh.value,
                snap.cycle_count.value.map(i64::from),
                snap.source_api,
                format!("{:?}", snap.freshness),
            ],
        )?;

        self.update_session(snap, &ts)?;
        Ok(())
    }

    fn update_session(&self, snap: &BatterySnapshot, ts: &str) -> Result<(), StorageError> {
        if !snap.is_present {
            return Ok(());
        }
        let next_type = match snap.state {
            BatteryState::Charging => Some("Charging"),
            BatteryState::Discharging => Some("Discharging"),
            _ => None,
        };

        let open: Option<(i64, String)> = {
            let mut stmt = self.conn.prepare(
                "SELECT id, session_type FROM sessions WHERE battery_id = ?1 AND is_open = 1 ORDER BY id DESC LIMIT 1",
            )?;
            let mut rows = stmt.query(params![snap.battery_id])?;
            if let Some(row) = rows.next()? {
                Some((row.get(0)?, row.get(1)?))
            } else {
                None
            }
        };

        match (open, next_type) {
            (Some((id, _)), None) => {
                self.conn.execute(
                    "UPDATE sessions SET ended_at = ?1, end_percent = ?2, is_open = 0 WHERE id = ?3",
                    params![ts, snap.percent.value, id],
                )?;
            }
            (None, Some(kind)) => {
                self.conn.execute(
                    "INSERT INTO sessions (battery_id, session_type, started_at, start_percent, end_percent, source_kind, is_open)
                     VALUES (?1, ?2, ?3, ?4, ?4, ?5, 1)",
                    params![snap.battery_id, kind, ts, snap.percent.value, format!("{:?}", snap.source_kind)],
                )?;
            }
            (Some((id, current_kind)), Some(kind)) if current_kind != kind => {
                self.conn.execute(
                    "UPDATE sessions SET ended_at = ?1, end_percent = ?2, is_open = 0 WHERE id = ?3",
                    params![ts, snap.percent.value, id],
                )?;
                self.conn.execute(
                    "INSERT INTO sessions (battery_id, session_type, started_at, start_percent, end_percent, source_kind, is_open)
                     VALUES (?1, ?2, ?3, ?4, ?4, ?5, 1)",
                    params![snap.battery_id, kind, ts, snap.percent.value, format!("{:?}", snap.source_kind)],
                )?;
            }
            (Some((id, _)), Some(_)) => {
                self.conn.execute(
                    "UPDATE sessions SET end_percent = ?1 WHERE id = ?2",
                    params![snap.percent.value, id],
                )?;
            }
            (None, None) => {}
        }

        Ok(())
    }

    pub fn recent_samples(&self, limit: usize) -> Result<Vec<StoredSample>, StorageError> {
        let mut stmt = self.conn.prepare(
            "SELECT id, battery_id, collected_at, is_present, state, percent, voltage_volts,
                    current_amps, power_watts, temperature_c, source_api
             FROM battery_samples ORDER BY id DESC LIMIT ?1",
        )?;
        let rows = stmt.query_map(params![limit as i64], |row| {
            Ok(StoredSample {
                id: row.get(0)?,
                battery_id: row.get(1)?,
                collected_at: row.get(2)?,
                is_present: row.get::<_, i32>(3)? != 0,
                state: row.get(4)?,
                percent: row.get(5)?,
                voltage_volts: row.get(6)?,
                current_amps: row.get(7)?,
                power_watts: row.get(8)?,
                temperature_c: row.get(9)?,
                source_api: row.get(10)?,
            })
        })?;
        rows.collect::<Result<Vec<_>, _>>().map_err(Into::into)
    }

    pub fn recent_sessions(&self, limit: usize) -> Result<Vec<StoredSession>, StorageError> {
        let mut stmt = self.conn.prepare(
            "SELECT id, battery_id, session_type, started_at, ended_at, start_percent, end_percent, source_kind, is_open
             FROM sessions ORDER BY id DESC LIMIT ?1",
        )?;
        let rows = stmt.query_map(params![limit as i64], |row| {
            Ok(StoredSession {
                id: row.get(0)?,
                battery_id: row.get(1)?,
                session_type: row.get(2)?,
                started_at: row.get(3)?,
                ended_at: row.get(4)?,
                start_percent: row.get(5)?,
                end_percent: row.get(6)?,
                source_kind: row.get(7)?,
                is_open: row.get::<_, i32>(8)? != 0,
            })
        })?;
        rows.collect::<Result<Vec<_>, _>>().map_err(Into::into)
    }

    pub fn clear_history(&self) -> Result<(), StorageError> {
        self.conn.execute_batch(
            "
            DELETE FROM battery_samples;
            DELETE FROM sessions;
            ",
        )?;
        Ok(())
    }
}

pub fn default_db_path() -> Result<PathBuf, StorageError> {
    let dirs = ProjectDirs::from("app", "wattory", "Wattory").ok_or(StorageError::NoDataDir)?;
    Ok(dirs.data_local_dir().join("wattory.db"))
}

#[cfg(test)]
mod tests {
    use super::*;
    use wattory_domain::SnapshotFixtureBundle;

    #[test]
    fn records_and_queries_samples_and_sessions() {
        let storage = SqliteStorage::open_in_memory().expect("in-memory db");
        let charging: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/charging.json"
        ))
        .expect("charging fixture");
        let discharging: SnapshotFixtureBundle = serde_json::from_str(include_str!(
            "../../../../shared-spec/fixtures/discharging.json"
        ))
        .expect("discharging fixture");

        storage.record_snapshot(&charging.snapshots[0]).unwrap();
        storage.record_snapshot(&discharging.snapshots[0]).unwrap();

        let samples = storage.recent_samples(10).unwrap();
        assert_eq!(samples.len(), 2);

        let sessions = storage.recent_sessions(10).unwrap();
        assert_eq!(sessions.len(), 2);
        assert!(sessions[0].is_open);
        assert!(!sessions[1].is_open);

        storage.clear_history().unwrap();
        assert!(storage.recent_samples(10).unwrap().is_empty());
        assert!(storage.recent_sessions(10).unwrap().is_empty());
    }
}
