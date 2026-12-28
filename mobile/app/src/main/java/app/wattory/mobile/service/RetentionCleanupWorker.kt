package app.wattory.mobile.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.wattory.mobile.data.LocalBatteryRepository
import app.wattory.mobile.data.WattoryDatabase
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * Deferrable maintenance worker for pruning old battery samples according to
 * user retention preferences. Never used for high-frequency sensor polling.
 */
class RetentionCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = MonitoringPreferences(applicationContext)
        val retentionDays = prefs.retentionDays.first().coerceAtLeast(1)
        val cutoff = Instant.now().minus(retentionDays.toLong(), ChronoUnit.DAYS).toString()

        val repository =
            LocalBatteryRepository(
                WattoryDatabase.getInstance(applicationContext).batteryDao(),
            )
        repository.pruneSamplesBefore(cutoff)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "wattory_retention_cleanup"

        fun scheduleDaily(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<RetentionCleanupWorker>(1, TimeUnit.DAYS)
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
