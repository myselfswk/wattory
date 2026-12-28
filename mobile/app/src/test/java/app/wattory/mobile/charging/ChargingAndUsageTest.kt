package app.wattory.mobile.charging

import app.wattory.mobile.usage.UsageStatsReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ChargingAndUsageTest {
    @Test
    fun dimTimeoutClampsAndBurnInRespectsReducedMotion() {
        val low = ChargingScreenConfig(dimTimeoutSeconds = 1)
        assertEquals(5, low.clampedDimTimeoutSeconds())

        val high = ChargingScreenConfig(dimTimeoutSeconds = 999)
        assertEquals(120, high.clampedDimTimeoutSeconds())

        assertEquals(0 to 0, BurnInMitigation.offsetForTick(1L, enabled = true, reducedMotion = true))
        assertNotEquals(0 to 0, BurnInMitigation.offsetForTick(1L, enabled = true, reducedMotion = false))
    }

    @Test
    fun usageAggregationFiltersZeroEntriesAndSortsDescending() {
        val aggregated =
            UsageStatsReader.aggregateTopApps(
                listOf(
                    "com.example.a" to 10L,
                    "com.example.b" to 0L,
                    "com.example.a" to 15L,
                    "com.example.c" to 40L,
                ),
            )
        assertEquals(2, aggregated.size)
        assertEquals("com.example.c", aggregated[0].packageName)
        assertEquals(40L, aggregated[0].foregroundMinutes)
        assertEquals("com.example.a", aggregated[1].packageName)
        assertEquals(25L, aggregated[1].foregroundMinutes)
    }
}
