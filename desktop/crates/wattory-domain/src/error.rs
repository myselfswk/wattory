use thiserror::Error;

/// Domain-level validation and calculation errors.
#[derive(Debug, Error, PartialEq, Eq)]
pub enum DomainError {
    #[error("missing required input for {field}: {reason}")]
    MissingInput { field: &'static str, reason: String },

    #[error("invalid non-finite numeric input for {field}")]
    NonFiniteInput { field: &'static str },

    #[error("invalid denominator for {field}: design capacity must be greater than zero")]
    InvalidDenominator { field: &'static str },
}
