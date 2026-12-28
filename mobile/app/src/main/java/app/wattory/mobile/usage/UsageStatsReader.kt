package app.wattory.mobile.usage

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.time.Instant
import java.time.temporal.ChronoUnit

data class AppUsageEntry(
    val packageName: String,
    val foregroundMinutes: Long,
    val displayName: String = packageName,
)

sealed class UsageStatsResult {
    data object PermissionRequired : UsageStatsResult()

    data class Available(
        val todayTopApps: List<AppUsageEntry>,
        val sevenDayTopApps: List<AppUsageEntry>,
    ) : UsageStatsResult()
}

object UsageStatsReader {
    fun hasUsageAccess(context: Context): Boolean {
        val appOps =
            context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return false
        val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent =
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(intent)
    }

    fun loadSummaries(
        context: Context,
        now: Instant = Instant.now(),
    ): UsageStatsResult {
        if (!hasUsageAccess(context)) {
            return UsageStatsResult.PermissionRequired
        }
        val manager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return UsageStatsResult.Available(emptyList(), emptyList())

        val endMs = now.toEpochMilli()
        val todayStartMs = now.minus(1, ChronoUnit.DAYS).toEpochMilli()
        val weekStartMs = now.minus(7, ChronoUnit.DAYS).toEpochMilli()

        val today = queryTopApps(context, manager, todayStartMs, endMs)
        val week = queryTopApps(context, manager, weekStartMs, endMs)
        return UsageStatsResult.Available(today, week)
    }

    private fun queryTopApps(
        context: Context,
        manager: UsageStatsManager,
        startMs: Long,
        endMs: Long,
    ): List<AppUsageEntry> {
        val stats =
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs)
                ?: return emptyList()
        val pm = context.packageManager
        return aggregateTopApps(
            stats.map { it.packageName to (it.totalTimeInForeground / 60_000L) },
        ).map { entry ->
            val label =
                runCatching {
                    val info = pm.getApplicationInfo(entry.packageName, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(entry.packageName.substringAfterLast('.'))
            entry.copy(displayName = label)
        }
    }

    internal fun aggregateTopApps(rawEntries: List<Pair<String, Long>>): List<AppUsageEntry> =
        rawEntries
            .filter { (_, mins) -> mins > 0L }
            .groupBy({ it.first }, { it.second })
            .map { (pkg, minsList) -> AppUsageEntry(pkg, minsList.sum()) }
            .sortedByDescending { it.foregroundMinutes }
            .take(10)
}
