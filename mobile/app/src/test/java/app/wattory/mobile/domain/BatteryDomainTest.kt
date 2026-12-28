package app.wattory.mobile.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryDomainTest {
    @Test
    fun unitConversionsMatchNormalizedUnits() {
        assertEquals(2.05, BatteryUnits.normalizeCurrentAmps(2_050_000.0, CurrentUnit.MicroAmps), 1e-9)
        assertEquals(-1.18, BatteryUnits.normalizeCurrentAmps(-1_180.0, CurrentUnit.MilliAmps), 1e-9)
        assertEquals(4.1, BatteryUnits.normalizeVoltageVolts(4_100.0, VoltageUnit.MilliVolts), 1e-9)
        assertEquals(32.0, BatteryUnits.normalizeTemperatureC(320.0, TemperatureUnit.DeciCelsius), 1e-9)
        assertEquals(4.7, BatteryUnits.normalizeChargeAh(4_700.0, ChargeUnit.MilliAmpHours), 1e-9)
    }

    @Test
    fun derivePowerReturnsUnsupportedNotZeroWhenCurrentMissing() {
        val voltage = MetricReading.supported(12.1, MetricSource.Measured, "V")
        val current =
            MetricReading.unavailable<Double>(
                status = FieldStatus.Unsupported,
                source = MetricSource.Measured,
                unit = "A",
            )
        val power = BatteryCalculations.derivePowerWatts(voltage, current)
        assertNull(power.value)
        assertEquals(FieldStatus.Unsupported, power.status)
    }

    @Test
    fun derivePowerComputesWattsWhenBothInputsValid() {
        val voltage = MetricReading.supported(4.1, MetricSource.Measured, "V")
        val current = MetricReading.supported(2.0, MetricSource.Measured, "A")
        val power = BatteryCalculations.derivePowerWatts(voltage, current)
        assertEquals(FieldStatus.Supported, power.status)
        assertEquals(MetricSource.Derived, power.source)
        assertEquals(8.2, power.value!!, 1e-9)
    }

    @Test
    fun healthCalculationHandlesValidAndZeroDenominators() {
        val full = MetricReading.supported(4.7, MetricSource.SystemReported, "Ah")
        val design = MetricReading.supported(5.0, MetricSource.SystemReported, "Ah")
        val valid = BatteryCalculations.computeHealthEstimate(full, design)
        assertTrue(valid is HealthCalculationResult.Valid)
        val estimate = (valid as HealthCalculationResult.Valid).estimate
        assertEquals(94.0, estimate.healthPercent, 1e-9)
        assertEquals(6.0, estimate.wearPercent, 1e-9)

        val zeroDesign = MetricReading.supported(0.0, MetricSource.SystemReported, "Ah")
        val invalid = BatteryCalculations.computeHealthEstimate(full, zeroDesign)
        assertTrue(invalid is HealthCalculationResult.Unavailable)
    }
}
