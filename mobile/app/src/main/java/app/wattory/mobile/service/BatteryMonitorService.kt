package app.wattory.mobile.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import app.wattory.mobile.MainActivity
import app.wattory.mobile.R
import app.wattory.mobile.collector.AndroidBatteryCollector
import app.wattory.mobile.data.LocalBatteryRepository
import app.wattory.mobile.data.WattoryDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * User-controlled foreground service for continuous battery monitoring.
 * Only runs when explicitly enabled by the user and displays a persistent notification.
 */
class BatteryMonitorService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                MonitoringPreferences(applicationContext).setContinuousMonitoringEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        val notification = buildNotification(statusLine = "Continuous battery monitoring active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startObserving()
        return START_STICKY
    }

    private fun startObserving() {
        if (monitorJob?.isActive == true) return
        val collector = AndroidBatteryCollector(applicationContext)
        val repository = LocalBatteryRepository(WattoryDatabase.getInstance(applicationContext).batteryDao())
        val manager = getSystemService(NotificationManager::class.java)

        monitorJob =
            serviceScope.launch {
                collector.observeSnapshots(sampleIntervalMs = 15_000L).collectLatest { snapshot ->
                    repository.recordSnapshot(snapshot)
                    val summary =
                        if (snapshot.isPresent) {
                            val pct =
                                snapshot.percent.value
                                    ?.toInt()
                                    ?.toString() ?: "--"
                            "$pct% • ${snapshot.state.name}"
                        } else {
                            "No battery detected"
                        }
                    manager?.notify(NOTIFICATION_ID, buildNotification(summary))
                }
            }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.monitor_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.monitor_channel_description)
                    setShowBadge(false)
                }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusLine: String): Notification {
        val openIntent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stopIntent =
            PendingIntent.getService(
                this,
                1,
                Intent(this, BatteryMonitorService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_wattory)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusLine)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.stop_monitoring), stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "wattory_monitoring"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "app.wattory.mobile.action.STOP_MONITORING"

        fun start(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryMonitorService::class.java))
        }
    }
}
