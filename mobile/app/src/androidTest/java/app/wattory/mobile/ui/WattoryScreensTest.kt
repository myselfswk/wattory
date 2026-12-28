package app.wattory.mobile.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.wattory.mobile.collector.AndroidBatteryCollector
import app.wattory.mobile.ui.screens.AnalyticsScreen
import app.wattory.mobile.ui.screens.HealthScreen
import app.wattory.mobile.ui.screens.OverviewScreen
import app.wattory.mobile.ui.theme.WattoryTheme
import org.junit.Rule
import org.junit.Test

class WattoryScreensTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun overviewShowsLoadingStateWhenSnapshotNull() {
        composeRule.setContent {
            WattoryTheme {
                OverviewScreen(
                    state = WattoryUiState(isLoading = true, snapshot = null),
                    onRefresh = {},
                    onOpenDiagnostics = {},
                )
            }
        }
        composeRule.onNodeWithText("Reading Battery Telemetry").assertIsDisplayed()
    }

    @Test
    fun overviewShowsNoBatteryStateWhenNotPresent() {
        val noBat = AndroidBatteryCollector.noBatterySnapshot("2026-12-28T16:00:00Z", "No battery")
        composeRule.setContent {
            WattoryTheme {
                OverviewScreen(
                    state = WattoryUiState(isLoading = false, snapshot = noBat),
                    onRefresh = {},
                    onOpenDiagnostics = {},
                )
            }
        }
        composeRule.onNodeWithText("No Battery Detected").assertIsDisplayed()
    }

    @Test
    fun overviewShowsDemoBannerAndMetricsInDemoMode() {
        composeRule.setContent {
            WattoryTheme {
                OverviewScreen(
                    state =
                        WattoryUiState(
                            isLoading = false,
                            snapshot = WattoryViewModel.demoChargingSnapshot(),
                            demoModeEnabled = true,
                        ),
                    onRefresh = {},
                    onOpenDiagnostics = {},
                )
            }
        }
        composeRule.onNodeWithText("Sample Data Preview Active").assertIsDisplayed()
        composeRule.onNodeWithText("82%").assertIsDisplayed()
        composeRule.onNodeWithText("5,000 mAh", substring = true).assertIsDisplayed()
    }

    @Test
    fun healthShowsEstimatedCapacityInMah() {
        composeRule.setContent {
            WattoryTheme {
                HealthScreen(
                    state =
                        WattoryUiState(
                            isLoading = false,
                            snapshot = WattoryViewModel.demoChargingSnapshot(),
                            demoModeEnabled = true,
                        ),
                )
            }
        }
        composeRule.onNodeWithText("Estimated Health: 94.0%", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("5,000 mAh").assertIsDisplayed()
        composeRule.onNodeWithText("4,700 mAh").assertIsDisplayed()
    }

    @Test
    fun analyticsShowsInsufficientDataStateWhenEmpty() {
        composeRule.setContent {
            WattoryTheme {
                AnalyticsScreen(
                    state = WattoryUiState(isLoading = false, recentSamples = emptyList()),
                    onSelectRange = {},
                )
            }
        }
        composeRule.onNodeWithText("Not Enough Samples for Session View").assertIsDisplayed()
    }
}
