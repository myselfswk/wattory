use crate::error::DomainError;
use crate::model::{Confidence, FieldStatus, MetricReading, MetricSource};

/// Derived battery health and wear estimate.
#[derive(Debug, Clone, PartialEq)]
pub struct HealthEstimate {
    pub health_percent: f64,
    pub wear_percent: f64,
    pub source: MetricSource,
    pub confidence: Confidence,
    pub formula: &'static str,
}

/// Computes `power_watts = voltage_volts * current_amps` only when both inputs are valid.
/// Returns `Ok(MetricReading)` with `Unsupported` / `Stale` status if inputs are missing or invalid.
pub fn derive_power_watts(
    voltage: &MetricReading<f64>,
    current: &MetricReading<f64>,
) -> Result<MetricReading<f64>, DomainError> {
    let (Some(v), Some(i)) = (voltage.value, current.value) else {
        let status = if voltage.status == FieldStatus::NotPresent
            || current.status == FieldStatus::NotPresent
        {
            FieldStatus::NotPresent
        } else {
            FieldStatus::Unsupported
        };
        return Ok(MetricReading::unavailable(
            status,
            MetricSource::Derived,
            "W",
            Some("Requires valid voltage and current".to_owned()),
        ));
    };

    if !voltage.status.has_value() || !current.status.has_value() {
        return Ok(MetricReading::unavailable(
            FieldStatus::Unsupported,
            MetricSource::Derived,
            "W",
            Some("Input field status is not usable".to_owned()),
        ));
    }

    if !v.is_finite() {
        return Err(DomainError::NonFiniteInput {
            field: "voltage_volts",
        });
    }
    if !i.is_finite() {
        return Err(DomainError::NonFiniteInput {
            field: "current_amps",
        });
    }

    let watts = v * i;
    let status = if voltage.status == FieldStatus::Stale || current.status == FieldStatus::Stale {
        FieldStatus::Stale
    } else {
        FieldStatus::Supported
    };

    Ok(MetricReading {
        value: Some(watts),
        status,
        source: MetricSource::Derived,
        unit: "W".to_owned(),
        note: Some("Derived from voltage * current".to_owned()),
    })
}

/// Computes battery health and wear percentages from full-charge and design capacities.
/// Handles zero or negative denominators safely without panicking or producing NaN/Inf.
pub fn compute_health_estimate(
    full_capacity: &MetricReading<f64>,
    design_capacity: &MetricReading<f64>,
) -> Result<HealthEstimate, DomainError> {
    let full = match (full_capacity.value, full_capacity.status.has_value()) {
        (Some(v), true) => v,
        _ => {
            return Err(DomainError::MissingInput {
                field: "full_capacity",
                reason: format!("{:?}", full_capacity.status),
            });
        }
    };

    let design = match (design_capacity.value, design_capacity.status.has_value()) {
        (Some(v), true) => v,
        _ => {
            return Err(DomainError::MissingInput {
                field: "design_capacity",
                reason: format!("{:?}", design_capacity.status),
            });
        }
    };

    if !full.is_finite() || full < 0.0 {
        return Err(DomainError::NonFiniteInput {
            field: "full_capacity",
        });
    }
    if !design.is_finite() || design <= 0.0 {
        return Err(DomainError::InvalidDenominator {
            field: "design_capacity",
        });
    }

    let health_percent = (full / design) * 100.0;
    let wear_percent = (100.0 - health_percent).clamp(0.0, 100.0);
    let confidence = if full_capacity.status == FieldStatus::Stale
        || design_capacity.status == FieldStatus::Stale
    {
        Confidence::Low
    } else {
        Confidence::Medium
    };

    Ok(HealthEstimate {
        health_percent,
        wear_percent,
        source: MetricSource::Estimated,
        confidence,
        formula: "(full_charge_capacity / design_capacity) * 100",
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn derives_power_when_both_inputs_valid() {
        let v = MetricReading::supported(4.1, MetricSource::Measured, "V");
        let i = MetricReading::supported(2.0, MetricSource::Measured, "A");
        let p = derive_power_watts(&v, &i).expect("power should derive");
        assert_eq!(p.status, FieldStatus::Supported);
        assert_eq!(p.source, MetricSource::Derived);
        assert!((p.value.unwrap() - 8.2).abs() < 1e-9);
    }

    #[test]
    fn power_is_missing_not_zero_when_current_unsupported() {
        let v = MetricReading::supported(12.1, MetricSource::Measured, "V");
        let i =
            MetricReading::unavailable(FieldStatus::Unsupported, MetricSource::Measured, "A", None);
        let p = derive_power_watts(&v, &i).expect("should return unavailable reading");
        assert_eq!(p.value, None);
        assert_eq!(p.status, FieldStatus::Unsupported);
    }

    #[test]
    fn health_and_wear_handle_valid_and_zero_denominators() {
        let full = MetricReading::supported(4.7, MetricSource::SystemReported, "Ah");
        let design = MetricReading::supported(5.0, MetricSource::SystemReported, "Ah");
        let est = compute_health_estimate(&full, &design).expect("valid health");
        assert!((est.health_percent - 94.0).abs() < 1e-9);
        assert!((est.wear_percent - 6.0).abs() < 1e-9);
        assert_eq!(est.source, MetricSource::Estimated);

        let zero_design = MetricReading::supported(0.0, MetricSource::SystemReported, "Ah");
        let err = compute_health_estimate(&full, &zero_design).unwrap_err();
        assert_eq!(
            err,
            DomainError::InvalidDenominator {
                field: "design_capacity"
            }
        );
    }
}
