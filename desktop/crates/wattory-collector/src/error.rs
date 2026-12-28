use thiserror::Error;

/// Typed errors produced by desktop battery collectors.
#[derive(Debug, Error)]
pub enum CollectorError {
    #[error("platform power API unavailable: {0}")]
    PlatformUnavailable(String),

    #[error("permission denied accessing {0}")]
    PermissionDenied(String),

    #[error("failed to parse battery report: {0}")]
    ReportParse(String),

    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
}
