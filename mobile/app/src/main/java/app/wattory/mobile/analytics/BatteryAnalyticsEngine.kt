package app.wattory.mobile.analytics

import app.wattory.mobile.domain.Confidence

data class RateSummary(
    val averageWatts: Double?,
    val peakWatts: Double?,
    val sampleCount: Int,
)

data class TimeEstimate(
    val minMinutes: Long,
    val maxMinutes: Long,
    val confidence: Confidence,
    val sampleCount: Int,
)

object BatteryAnalyticsEngine {
    /**
     * Computes a moving-average smoothed series while leaving raw samples untouched.
     */
    fun smoothMovingAverage(
        raw: List<Double>,
        window: Int = 3,
    ): List<Double> {
        if (raw.isEmpty() || window <= 1) return raw
        return raw.indices.map { i ->
            val start = (i - (window - 1)).coerceAtLeast(0)
            val slice = raw.subList(start, i + 1)
            slice.average()
        }
    }

    fun summarizePower(watts: List<Double>): RateSummary {
        val valid = watts.filter { it.isFinite() }
        if (valid.isEmpty()) return RateSummary(null, null, 0)
        return RateSummary(
            averageWatts = valid.average(),
            peakWatts = valid.maxByOrNull { kotlin.math.abs(it) },
            sampleCount = valid.size,
        )
    }

    /**
     * Estimates remaining minutes only after [minSamples] stable rate readings exist.
     */
    fun estimateRemainingMinutes(
        remainingPercent: Double,
        recentRatesPctPerMin: List<Double>,
        minSamples: Int = 5,
    ): TimeEstimate? {
        val valid = recentRatesPctPerMin.filter { it.isFinite() && it > 0.01 }
        if (valid.size < minSamples || remainingPercent <= 0.0) return null

        val avgRate = valid.average()
        val minRate = valid.min()
        val maxRate = valid.max()

        val mid = remainingPercent / avgRate
        val minMin =
            kotlin.math
                .min(remainingPercent / maxRate, mid)
                .toLong()
                .coerceAtLeast(1L)
        val maxMin =
            kotlin.math
                .max(remainingPercent / minRate, mid)
                .toLong()
                .coerceAtLeast(minMin)

        val spreadRatio = (maxRate - minRate) / avgRate
        val confidence =
            when {
                valid.size >= 10 && spreadRatio < 0.25 -> Confidence.High
                spreadRatio < 0.6 -> Confidence.Medium
                else -> Confidence.Low
            }

        return TimeEstimate(
            minMinutes = minMin,
            maxMinutes = maxMin,
            confidence = confidence,
            sampleCount = valid.size,
        )
    }
}
