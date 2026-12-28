package app.wattory.mobile.domain

data class HealthEstimate(
    val healthPercent: Double,
    val wearPercent: Double,
    val source: MetricSource,
    val confidence: Confidence,
    val formula: String,
)

sealed class HealthCalculationResult {
    data class Valid(
        val estimate: HealthEstimate,
    ) : HealthCalculationResult()

    data class Unavailable(
        val reason: String,
    ) : HealthCalculationResult()
}

object BatteryCalculations {
    fun derivePowerWatts(
        voltage: MetricReading<Double>,
        current: MetricReading<Double>,
    ): MetricReading<Double> {
        val v = voltage.value
        val i = current.value
        if (v == null || i == null) {
            val status =
                if (voltage.status == FieldStatus.NotPresent ||
                    current.status == FieldStatus.NotPresent
                ) {
                    FieldStatus.NotPresent
                } else {
                    FieldStatus.Unsupported
                }
            return MetricReading.unavailable(
                status = status,
                source = MetricSource.Derived,
                unit = "W",
                note = "Requires valid voltage and current",
            )
        }

        if (!voltage.status.hasValue() || !current.status.hasValue()) {
            return MetricReading.unavailable(
                status = FieldStatus.Unsupported,
                source = MetricSource.Derived,
                unit = "W",
                note = "Input field status is not usable",
            )
        }

        if (!v.isFinite() || !i.isFinite()) {
            return MetricReading.unavailable(
                status = FieldStatus.Error,
                source = MetricSource.Derived,
                unit = "W",
                note = "Non-finite input value",
            )
        }

        val status =
            if (voltage.status == FieldStatus.Stale ||
                current.status == FieldStatus.Stale
            ) {
                FieldStatus.Stale
            } else {
                FieldStatus.Supported
            }

        return MetricReading(
            value = v * i,
            status = status,
            source = MetricSource.Derived,
            unit = "W",
            note = "Derived from voltage * current",
        )
    }

    fun computeHealthEstimate(
        fullCapacity: MetricReading<Double>,
        designCapacity: MetricReading<Double>,
    ): HealthCalculationResult {
        val full = fullCapacity.value
        val design = designCapacity.value
        if (full == null || !fullCapacity.status.hasValue()) {
            return HealthCalculationResult.Unavailable(
                "Missing full-charge capacity (${fullCapacity.status})",
            )
        }
        if (design == null || !designCapacity.status.hasValue()) {
            return HealthCalculationResult.Unavailable(
                "Missing design capacity (${designCapacity.status})",
            )
        }
        if (!full.isFinite() || full < 0.0) {
            return HealthCalculationResult.Unavailable("Invalid full-charge capacity")
        }
        if (!design.isFinite() || design <= 0.0) {
            return HealthCalculationResult.Unavailable(
                "Invalid design capacity denominator (must be > 0)",
            )
        }

        val healthPercent = (full / design) * 100.0
        val wearPercent = (100.0 - healthPercent).coerceIn(0.0, 100.0)
        val confidence =
            if (fullCapacity.status == FieldStatus.Stale ||
                designCapacity.status == FieldStatus.Stale
            ) {
                Confidence.Low
            } else {
                Confidence.Medium
            }

        return HealthCalculationResult.Valid(
            HealthEstimate(
                healthPercent = healthPercent,
                wearPercent = wearPercent,
                source = MetricSource.Estimated,
                confidence = confidence,
                formula = "(full_charge_capacity / design_capacity) * 100",
            ),
        )
    }
}
