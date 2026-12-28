package app.wattory.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.wattory.mobile.charging.ChargingScreenSettingsScreen
import app.wattory.mobile.ui.WattoryViewModel
import app.wattory.mobile.ui.diagnostics.DiagnosticsUiState
import app.wattory.mobile.ui.diagnostics.SensorDiagnosticsScreen
import app.wattory.mobile.ui.screens.AlertsScreen
import app.wattory.mobile.ui.screens.AnalyticsScreen
import app.wattory.mobile.ui.screens.HealthScreen
import app.wattory.mobile.ui.screens.HistoryScreen
import app.wattory.mobile.ui.screens.OverviewScreen
import app.wattory.mobile.ui.screens.SettingsScreen
import app.wattory.mobile.ui.screens.WidgetsScreen
import app.wattory.mobile.ui.theme.LocalWattoryColors
import app.wattory.mobile.ui.theme.WattoryTheme
import app.wattory.mobile.usage.UsageScreen

private enum class TopDestination(
    val route: String,
    val label: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
) {
    Overview("overview", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Health("health", "Health", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    Analytics("analytics", "Analytics", Icons.Outlined.Analytics, Icons.Filled.Analytics),
    History("history", "History", Icons.Outlined.History, Icons.Filled.History),
    Settings("settings", "More", Icons.Outlined.MoreHoriz, Icons.Filled.MoreHoriz),
}

private const val ROUTE_ALERTS = "alerts"
private const val ROUTE_DIAGNOSTICS = "diagnostics"
private const val ROUTE_CHARGING_SCREEN = "charging_screen"
private const val ROUTE_USAGE = "usage"
private const val ROUTE_WIDGETS = "widgets"

class MainActivity : ComponentActivity() {
    private val viewModel: WattoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            WattoryTheme(themeMode = state.themeMode) {
                WattoryAppShell(
                    viewModel = viewModel,
                    state = state,
                )
            }
        }
    }
}

@Composable
private fun WattoryAppShell(
    viewModel: WattoryViewModel,
    state: app.wattory.mobile.ui.WattoryUiState,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: TopDestination.Overview.route
    val ext = LocalWattoryColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(color = ext.cardBorder, thickness = 1.dp)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    TopDestination.entries.forEach { dest ->
                        val isSelected =
                            currentRoute == dest.route ||
                                (
                                    dest == TopDestination.Settings &&
                                        currentRoute in
                                        listOf(
                                            ROUTE_ALERTS,
                                            ROUTE_DIAGNOSTICS,
                                            ROUTE_CHARGING_SCREEN,
                                            ROUTE_USAGE,
                                            ROUTE_WIDGETS,
                                        )
                                )
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(TopDestination.Overview.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) dest.filledIcon else dest.outlinedIcon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = {
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors =
                                NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = ext.iconTileBg,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopDestination.Overview.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(TopDestination.Overview.route) {
                OverviewScreen(
                    state = state,
                    onRefresh = viewModel::refreshNow,
                    onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) },
                )
            }
            composable(TopDestination.Health.route) {
                HealthScreen(
                    state = state,
                    onSetCustomCapacityMah = viewModel::setCustomDesignMah,
                )
            }
            composable(TopDestination.Analytics.route) {
                AnalyticsScreen(
                    state = state,
                    onSelectRange = viewModel::selectAnalyticsRange,
                )
            }
            composable(TopDestination.History.route) {
                HistoryScreen(
                    state = state,
                    onTagSession = viewModel::tagSession,
                )
            }
            composable(TopDestination.Settings.route) {
                SettingsScreen(
                    state = state,
                    onThemeChange = viewModel::setThemeMode,
                    onToggleMonitoring = viewModel::setContinuousMonitoring,
                    onToggleDemoMode = viewModel::setDemoMode,
                    onOpenAlerts = { navController.navigate(ROUTE_ALERTS) },
                    onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) },
                    onOpenChargingScreen = { navController.navigate(ROUTE_CHARGING_SCREEN) },
                    onOpenUsage = { navController.navigate(ROUTE_USAGE) },
                    onOpenWidgets = { navController.navigate(ROUTE_WIDGETS) },
                    onClearHistory = viewModel::clearHistory,
                )
            }
            composable(ROUTE_ALERTS) {
                AlertsScreen(
                    state = state,
                    onToggleQuietHours = viewModel::toggleQuietHours,
                    onToggleRule = viewModel::toggleAlertRule,
                    onUpdateThreshold = viewModel::updateAlertThreshold,
                )
            }
            composable(ROUTE_DIAGNOSTICS) {
                SensorDiagnosticsScreen(
                    state =
                        DiagnosticsUiState(
                            snapshot = state.snapshot,
                            isLoading = state.isLoading,
                            continuousMonitoringEnabled = state.continuousMonitoringEnabled,
                            storedSampleCount = state.recentSamples.size,
                            storedSessionCount = state.sessions.size,
                        ),
                    onRefresh = viewModel::refreshNow,
                    onToggleMonitoring = viewModel::setContinuousMonitoring,
                )
            }
            composable(ROUTE_CHARGING_SCREEN) {
                ChargingScreenSettingsScreen(snapshot = state.snapshot)
            }
            composable(ROUTE_USAGE) {
                UsageScreen()
            }
            composable(ROUTE_WIDGETS) {
                WidgetsScreen(state = state)
            }
        }
    }
}
