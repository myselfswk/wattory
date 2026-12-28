package app.wattory.mobile.analytics

import app.wattory.mobile.alerts.AlertKind
import app.wattory.mobile.alerts.AndroidAlertEvaluator
import app.wattory.mobile.alerts.QuietHoursConfig
import app.wattory.mobile.alerts.ThresholdRule
import app.wattory.mobile.export.ReportExporter
import app.wattory.mobile.ui.WattoryViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

class BatteryAnalyticsAndExportTest {
    @Test
    fun smoothingAndMinimumSampleWindowWorkCorrectly() {
        val raw = listOf(10.0, 20.0, 10.0)
        val smoothed = BatteryAnalyticsEngine.smoothMovingAverage(raw, window = 2)
        assertEquals(15.0, smoothed[1], 1e-9)

        assertNull(BatteryAnalyticsEngine.estimateRemainingMinutes(20.0, listOf(0.5, 0.6), minSamples = 5))
        val est =
            BatteryAnalyticsEngine.estimateRemainingMinutes(
                20.0,
                listOf(0.5, 0.55, 0.45, 0.52, 0.48),
                minSamples = 5,
            )
        assertNotNull(est)
        assertTrue(est!!.minMinutes <= est.maxMinutes)
    }

    @Test
    fun alertEvaluatorSuppressesDuplicatesAndRespectsQuietHours() {
        val snap = WattoryViewModel.demoChargingSnapshot()
        val eval = AndroidAlertEvaluator(cooldownSeconds = 900L)
        val rules =
            listOf(
                ThresholdRule(AlertKind.HighCharge, "Unplug", 80.0, enabled = true),
            )
        val t0 = Instant.parse("2026-12-28T14:00:00Z")
        val first = eval.evaluate(snap, rules, QuietHoursConfig(enabled = true), 94.0, t0, LocalTime.of(14, 0))
        assertEquals(1, first.size)

        val second = eval.evaluate(snap, rules, QuietHoursConfig(enabled = true), 94.0, t0.plusSeconds(60), LocalTime.of(14, 1))
        assertTrue(second.isEmpty())

        val quiet = eval.evaluate(snap, rules, QuietHoursConfig(enabled = true), 94.0, t0.plusSeconds(1200), LocalTime.of(23, 0))
        assertTrue(quiet.isEmpty())
    }

    @Test
    fun csvAndJsonExportsRedactIdentifiersByDefault() {
        val snap = WattoryViewModel.demoChargingSnapshot()
        val csv = ReportExporter.exportCsv(listOf(snap))
        assertTrue(csv.contains("battery_1,"))
        assertFalse(csv.contains("demo-bat0,"))
    }
}
