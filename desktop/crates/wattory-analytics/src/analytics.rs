use wattory_domain::Confidence;

/// Smoothed chart series computed from raw samples without mutating raw values.
pub fn smooth_moving_average(raw: &[f64], window: usize) -> Vec<f64> {
    if raw.is_empty() || window <= 1 {
        return raw.to_vec();
    }
    raw.iter()
        .enumerate()
        .map(|(i, _)| {
            let start = i.saturating_sub(window - 1);
            let slice = &raw[start..=i];
            slice.iter().sum::<f64>() / slice.len() as f64
        })
        .collect()
}

/// Summary statistics for a session or sample slice.
#[derive(Debug, Clone, PartialEq)]
pub struct RateSummary {
    pub average_watts: Option<f64>,
    pub peak_watts: Option<f64>,
    pub sample_count: usize,
}

pub fn summarize_power_samples(watts: &[f64]) -> RateSummary {
    let valid: Vec<f64> = watts.iter().copied().filter(|w| w.is_finite()).collect();
    if valid.is_empty() {
        return RateSummary {
            average_watts: None,
            peak_watts: None,
            sample_count: 0,
        };
    }
    let avg = valid.iter().sum::<f64>() / valid.len() as f64;
    let peak = valid
        .iter()
        .copied()
        .max_by(|a, b| a.abs().total_cmp(&b.abs()));
    RateSummary {
        average_watts: Some(avg),
        peak_watts: peak,
        sample_count: valid.len(),
    }
}

/// Time-to-empty or time-to-full estimate with explicit confidence range.
#[derive(Debug, Clone, PartialEq)]
pub struct TimeEstimate {
    pub min_minutes: u64,
    pub max_minutes: u64,
    pub confidence: Confidence,
    pub sample_count: usize,
}

/// Estimates remaining minutes only after `min_samples` stable readings exist.
pub fn estimate_remaining_minutes(
    remaining_percent: f64,
    recent_rates_pct_per_min: &[f64],
    min_samples: usize,
) -> Option<TimeEstimate> {
    let valid: Vec<f64> = recent_rates_pct_per_min
        .iter()
        .copied()
        .filter(|r| r.is_finite() && *r > 0.01)
        .collect();
    if valid.len() < min_samples || remaining_percent <= 0.0 {
        return None;
    }

    let avg_rate = valid.iter().sum::<f64>() / valid.len() as f64;
    let min_rate = valid.iter().copied().fold(f64::INFINITY, f64::min);
    let max_rate = valid.iter().copied().fold(0.0_f64, f64::max);

    let est_mid = remaining_percent / avg_rate;
    let min_minutes = ((remaining_percent / max_rate).min(est_mid))
        .round()
        .max(1.0) as u64;
    let max_minutes = ((remaining_percent / min_rate).max(est_mid))
        .round()
        .max(min_minutes as f64) as u64;

    let spread_ratio = (max_rate - min_rate) / avg_rate;
    let confidence = if valid.len() >= 10 && spread_ratio < 0.25 {
        Confidence::High
    } else if spread_ratio < 0.6 {
        Confidence::Medium
    } else {
        Confidence::Low
    };

    Some(TimeEstimate {
        min_minutes,
        max_minutes,
        confidence,
        sample_count: valid.len(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn smoothing_preserves_length_and_smooths_spikes() {
        let raw = [10.0, 20.0, 10.0, 10.0];
        let smoothed = smooth_moving_average(&raw, 2);
        assert_eq!(smoothed.len(), raw.len());
        assert!((smoothed[1] - 15.0).abs() < 1e-9);
    }

    #[test]
    fn time_estimate_requires_minimum_sample_window() {
        assert!(estimate_remaining_minutes(20.0, &[0.5, 0.6], 5).is_none());
        let est = estimate_remaining_minutes(20.0, &[0.5, 0.55, 0.45, 0.52, 0.48], 5)
            .expect("enough samples");
        assert!(est.min_minutes <= est.max_minutes);
        assert_eq!(est.sample_count, 5);
    }
}
