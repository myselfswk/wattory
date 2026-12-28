package app.wattory.mobile.widgets

import app.wattory.mobile.data.BatterySampleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WidgetSummaryFormatterTest {
    @Test
    fun formatsNoDataAndNoBatteryGracefully() {
        val empty = WidgetSummaryFormatter.format(null, null, WidgetConfig())
        assertEquals("--", empty.percentText)
        assertTrue(empty.isStale)

        val noBat = sample(isPresent = false, collectedAt = "2026-12-28T16:00:00Z")
        val noBatModel = WidgetSummaryFormatter.format(noBat, null, WidgetConfig())
        assertEquals("No Battery", noBatModel.stateText)
        assertFalse(noBatModel.isStale)
    }

    @Test
    fun marksOldSnapshotAsStale() {
        val old = sample(isPresent = true, collectedAt = "2026-12-28T14:00:00Z")
        val now = Instant.parse("2026-12-28T16:00:00Z")
        val model = WidgetSummaryFormatter.format(old, null, WidgetConfig(), now = now)
        assertTrue(model.isStale)
        assertTrue(model.staleNotice!!.contains("Stale"))
    }

    private fun sample(
        isPresent: Boolean,
        collectedAt: String,
    ) = BatterySampleEntity(
        batteryId = "android-primary",
        collectedAtUtcIso = collectedAt,
        isPresent = isPresent,
        state = "Discharging",
        sourceKind = "Battery",
        percent = if (isPresent) 75.0 else null,
        percentStatus = if (isPresent) "Supported" else "NotPresent",
        voltageVolts = null,
        voltageStatus = "Unsupported",
        currentAmps = null,
        currentStatus = "Unsupported",
        powerWatts = if (isPresent) 6.5 else null,
        powerStatus = if (isPresent) "Supported" else "NotPresent",
        temperatureC = if (isPresent) 30.0 else null,
        temperatureStatus = if (isPresent) "Supported" else "NotPresent",
        chargeAh = null,
        energyWh = null,
        cycleCount = null,
        sourceApi = "BatteryManager",
        freshness = "Live",
    )
}
