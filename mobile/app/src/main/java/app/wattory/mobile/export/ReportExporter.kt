package app.wattory.mobile.export

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import app.wattory.mobile.domain.BatteryCalculations
import app.wattory.mobile.domain.BatterySnapshot
import app.wattory.mobile.domain.Confidence
import app.wattory.mobile.domain.HealthCalculationResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.util.Locale

data class ReportExportOptions(
    val redactIdentifiers: Boolean = true,
)

object ReportExporter {
    fun exportCsv(
        snapshots: List<BatterySnapshot>,
        options: ReportExportOptions = ReportExportOptions(),
    ): String {
        val sb =
            StringBuilder(
                "battery_id,collected_at_utc,source_api,state,percent_pct,voltage_v,current_a," +
                    "battery_side_power_w,temperature_c,estimated_health_pct,health_confidence,unavailable_fields\n",
            )
        snapshots.forEachIndexed { idx, snap ->
            val id = if (options.redactIdentifiers) "battery_${idx + 1}" else snap.batteryId
            val health = BatteryCalculations.computeHealthEstimate(snap.chargeFullAh, snap.chargeDesignAh)
            val healthPct = (health as? HealthCalculationResult.Valid)?.estimate?.healthPercent
            val confidence = (health as? HealthCalculationResult.Valid)?.estimate?.confidence ?: Confidence.Unavailable
            val unavailable = unavailableFields(snap).joinToString(";")

            sb
                .append(
                    listOf(
                        id,
                        snap.collectedAtUtcIso,
                        snap.sourceApi,
                        snap.state.name,
                        fmt(snap.percent.value),
                        fmt(snap.voltageVolts.value),
                        fmt(snap.currentAmps.value),
                        fmt(snap.powerWatts.value),
                        fmt(snap.temperatureC.value),
                        fmt(healthPct),
                        confidence.name,
                        unavailable,
                    ).joinToString(","),
                ).append('\n')
        }
        return sb.toString()
    }

    fun exportJson(
        snapshots: List<BatterySnapshot>,
        options: ReportExportOptions = ReportExportOptions(),
    ): String {
        val root = JSONObject()
        root.put("schema_version", 1)
        root.put("redacted_identifiers", options.redactIdentifiers)
        root.put("health_formula", "(full_charge_capacity / design_capacity) * 100")
        root.put("notes", "Power values are battery-side/system-reported estimates, not USB-C adapter output.")

        val arr = JSONArray()
        snapshots.forEachIndexed { idx, snap ->
            val id = if (options.redactIdentifiers) "battery_${idx + 1}" else snap.batteryId
            val health = BatteryCalculations.computeHealthEstimate(snap.chargeFullAh, snap.chargeDesignAh)
            val obj = JSONObject()
            obj.put("battery_id", id)
            obj.put("collected_at_utc", snap.collectedAtUtcIso)
            obj.put("source_api", snap.sourceApi)
            obj.put("state", snap.state.name)
            obj.put("percent_pct", snap.percent.value ?: JSONObject.NULL)
            obj.put("voltage_v", snap.voltageVolts.value ?: JSONObject.NULL)
            obj.put("current_a", snap.currentAmps.value ?: JSONObject.NULL)
            obj.put("battery_side_power_w", snap.powerWatts.value ?: JSONObject.NULL)
            obj.put("temperature_c", snap.temperatureC.value ?: JSONObject.NULL)
            obj.put(
                "estimated_health_pct",
                (health as? HealthCalculationResult.Valid)?.estimate?.healthPercent ?: JSONObject.NULL,
            )
            obj.put("unavailable_fields", JSONArray(unavailableFields(snap)))
            arr.put(obj)
        }
        root.put("snapshots", arr)
        return root.toString(2)
    }

    fun writePdfReport(
        snapshots: List<BatterySnapshot>,
        output: OutputStream,
        options: ReportExportOptions = ReportExportOptions(),
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas
        val paint = Paint().apply { textSize = 11f }

        var y = 40f
        canvas.drawText("Wattory Battery Health & Telemetry Report", 32f, y, paint)
        y += 20f
        canvas.drawText("Identifiers redacted: ${options.redactIdentifiers} • Formula: (full / design) * 100", 32f, y, paint)
        y += 24f

        snapshots.take(20).forEachIndexed { idx, snap ->
            val id = if (options.redactIdentifiers) "battery_${idx + 1}" else snap.batteryId
            val line = "$id | ${snap.collectedAtUtcIso} | ${snap.state.name} | ${fmt(
                snap.percent.value,
            )}% | ${fmt(snap.powerWatts.value)} W"
            canvas.drawText(line, 32f, y, paint)
            y += 18f
        }

        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
    }

    private fun unavailableFields(snap: BatterySnapshot): List<String> =
        buildList {
            if (!snap.voltageVolts.isValid) add("voltage_v")
            if (!snap.currentAmps.isValid) add("current_a")
            if (!snap.powerWatts.isValid) add("power_w")
            if (!snap.temperatureC.isValid) add("temperature_c")
            if (!snap.cycleCount.isValid) add("cycle_count")
        }

    private fun fmt(v: Double?): String = v?.let { String.format(Locale.US, "%.3f", it) } ?: ""
}
