package app.wattory.mobile.ui.components

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormatters {
    private val clockFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val dateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

    fun formatClock(utcIso: String): String =
        runCatching {
            Instant
                .parse(utcIso)
                .atZone(ZoneId.systemDefault())
                .format(clockFormatter)
        }.getOrElse { utcIso.take(16) }

    fun formatShortDateTime(utcIso: String): String =
        runCatching {
            Instant
                .parse(utcIso)
                .atZone(ZoneId.systemDefault())
                .format(dateTimeFormatter)
        }.getOrElse { utcIso.take(19) }

    fun formatDurationSeconds(seconds: Long): String {
        if (seconds <= 0L) return "0m"
        val hours = seconds / 3600L
        val minutes = (seconds % 3600L) / 60L
        return if (hours > 0L) {
            "${hours}h ${minutes}m"
        } else {
            "${minutes.coerceAtLeast(1L)}m"
        }
    }
}
