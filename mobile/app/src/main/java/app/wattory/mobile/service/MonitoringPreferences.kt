package app.wattory.mobile.service

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.monitoringDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wattory_monitoring_prefs",
)

class MonitoringPreferences(
    private val context: Context,
) {
    private val keyContinuousMonitoring = booleanPreferencesKey("continuous_monitoring_enabled")
    private val keyRetentionDays = intPreferencesKey("retention_days")

    val continuousMonitoringEnabled: Flow<Boolean> =
        context.monitoringDataStore.data
            .map { prefs -> prefs[keyContinuousMonitoring] ?: false }

    val retentionDays: Flow<Int> =
        context.monitoringDataStore.data
            .map { prefs -> prefs[keyRetentionDays] ?: 30 }

    suspend fun setContinuousMonitoringEnabled(enabled: Boolean) {
        context.monitoringDataStore.edit { prefs ->
            prefs[keyContinuousMonitoring] = enabled
        }
    }
}
