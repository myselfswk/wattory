package app.wattory.mobile.widgets

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wattory_widget_prefs",
)

enum class WidgetTapDestination(
    val route: String,
    val label: String,
) {
    Overview("overview", "Overview"),
    Health("health", "Battery Health"),
    Analytics("analytics", "Charging Analytics"),
    History("history", "Session History"),
}

data class WidgetConfig(
    val selectedBatteryId: String = "android-primary",
    val useFahrenheit: Boolean = false,
    val accentTeal: Boolean = true,
    val tapDestination: WidgetTapDestination = WidgetTapDestination.Overview,
)

class WidgetPreferences(
    private val context: Context,
) {
    private val keyBatteryId = stringPreferencesKey("widget_battery_id")
    private val keyFahrenheit = booleanPreferencesKey("widget_use_fahrenheit")
    private val keyAccentTeal = booleanPreferencesKey("widget_accent_teal")
    private val keyTapDest = stringPreferencesKey("widget_tap_dest")

    val config: Flow<WidgetConfig> =
        context.widgetDataStore.data.map { prefs ->
            val destName = prefs[keyTapDest]
            val dest =
                WidgetTapDestination.entries.firstOrNull { it.name == destName }
                    ?: WidgetTapDestination.Overview
            WidgetConfig(
                selectedBatteryId = prefs[keyBatteryId] ?: "android-primary",
                useFahrenheit = prefs[keyFahrenheit] ?: false,
                accentTeal = prefs[keyAccentTeal] ?: true,
                tapDestination = dest,
            )
        }

    suspend fun updateConfig(config: WidgetConfig) {
        context.widgetDataStore.edit { prefs ->
            prefs[keyBatteryId] = config.selectedBatteryId
            prefs[keyFahrenheit] = config.useFahrenheit
            prefs[keyAccentTeal] = config.accentTeal
            prefs[keyTapDest] = config.tapDestination.name
        }
    }
}
