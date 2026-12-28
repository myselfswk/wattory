package app.wattory.mobile.charging

enum class MeterLayout(
    val label: String,
) {
    Ring("Ring"),
    Speedometer("Speedometer"),
    CompactBar("Bar"),
    Minimal("Minimal"),
}

enum class AodAccentTheme(
    val label: String,
    val colorHex: Long,
) {
    Teal("Teal", 0xFF2DD4BF),
    Emerald("Emerald", 0xFF22C55E),
    OceanBlue("Blue", 0xFF38BDF8),
    Amber("Amber", 0xFFFBBF24),
}

data class ChargingScreenConfig(
    val enabled: Boolean = false,
    val onlyWhenCharging: Boolean = true,
    val meterLayout: MeterLayout = MeterLayout.Ring,
    val accentTheme: AodAccentTheme = AodAccentTheme.Teal,
    val dimTimeoutSeconds: Int = 30,
    val dimmedAlpha: Float = 0.40f,
    val reducedMotion: Boolean = false,
    val burnInShiftEnabled: Boolean = true,
) {
    fun clampedDimTimeoutSeconds(): Int = dimTimeoutSeconds.coerceIn(5, 120)
}

object BurnInMitigation {
    private val offsets =
        listOf(
            0 to 0,
            6 to 4,
            -6 to 4,
            -4 to -6,
            4 to -6,
        )

    fun offsetForTick(
        tick: Long,
        enabled: Boolean,
        reducedMotion: Boolean,
    ): Pair<Int, Int> {
        if (!enabled || reducedMotion) return 0 to 0
        val idx = ((tick % offsets.size) + offsets.size) % offsets.size
        return offsets[idx.toInt()]
    }
}
