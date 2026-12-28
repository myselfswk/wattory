package app.wattory.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode {
    System,
    Light,
    Dark,
}

@Immutable
data class WattoryExtendedColors(
    val cardBorder: Color,
    val gaugeTrack: Color,
    val gaugeStart: Color,
    val gaugeMid: Color,
    val gaugeEnd: Color,
    val chartAreaTop: Color,
    val chartSecondary: Color,
    val healthyBg: Color,
    val healthyFg: Color,
    val cautionBg: Color,
    val cautionFg: Color,
    val iconTileBg: Color,
    val switchUncheckedTrack: Color,
    val switchUncheckedThumb: Color,
    val switchUncheckedBorder: Color,
)

val LocalWattoryColors =
    staticCompositionLocalOf {
        WattoryExtendedColors(
            cardBorder = Color(0xFFDCE4E1),
            gaugeTrack = Color(0xFFDCE5E2),
            gaugeStart = Color(0xFF0D9488),
            gaugeMid = Color(0xFF10B981),
            gaugeEnd = Color(0xFF22C55E),
            chartAreaTop = Color(0x470D9488),
            chartSecondary = Color(0xFF38BDF8),
            healthyBg = Color(0xFFDCFCE7),
            healthyFg = Color(0xFF15803D),
            cautionBg = Color(0xFFFEF3C7),
            cautionFg = Color(0xFFB45309),
            iconTileBg = Color(0xFFE8F5F3),
            switchUncheckedTrack = Color(0xFFD8E2DF),
            switchUncheckedThumb = Color(0xFF475569),
            switchUncheckedBorder = Color(0xFF64748B),
        )
    }

object WattoryColors {
    val TealPrimaryLight = Color(0xFF0D9488)
    val TealPrimaryDark = Color(0xFF14B8A6)
    val BlueSecondaryLight = Color(0xFF2563EB)
    val BlueSecondaryDark = Color(0xFF3B82F6)
    val HealthyGreen = Color(0xFF16A34A)
    val HealthyGreenDark = Color(0xFF22C55E)
    val CautionAmber = Color(0xFFD97706)
    val CriticalRed = Color(0xFFDC2626)
}

private val LightColors =
    lightColorScheme(
        primary = WattoryColors.TealPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCCFBF1),
        onPrimaryContainer = Color(0xFF0F3F3C),
        secondary = WattoryColors.BlueSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDBEAFE),
        onSecondaryContainer = Color(0xFF1E3A8A),
        tertiary = WattoryColors.HealthyGreen,
        background = Color(0xFFF3F6F5),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE4ECEA),
        onSurfaceVariant = Color(0xFF4E5E6F),
        surfaceContainerHighest = Color(0xFFD8E2DF),
        outline = Color(0xFF64748B),
        outlineVariant = Color(0xFFCBD5E1),
    )

private val DarkColors =
    darkColorScheme(
        primary = WattoryColors.TealPrimaryDark,
        onPrimary = Color.White,
        primaryContainer = Color(0xFF113A3B),
        onPrimaryContainer = Color(0xFF99F6E4),
        secondary = WattoryColors.BlueSecondaryDark,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFF172B4D),
        onSecondaryContainer = Color(0xFFBFDBFE),
        tertiary = WattoryColors.HealthyGreenDark,
        background = Color(0xFF0A101D),
        onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF131E30),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF1E2E47),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerHighest = Color(0xFF263957),
        outline = Color(0xFF8496B0),
        outlineVariant = Color(0xFF334766),
    )

private val LightExtended =
    WattoryExtendedColors(
        cardBorder = Color(0xFFDCE4E1),
        gaugeTrack = Color(0xFFDCE5E2),
        gaugeStart = Color(0xFF0F766E),
        gaugeMid = Color(0xFF10B981),
        gaugeEnd = Color(0xFF22C55E),
        chartAreaTop = Color(0x3D0D9488),
        chartSecondary = Color(0xFF0284C7),
        healthyBg = Color(0xFFDCFCE7),
        healthyFg = Color(0xFF15803D),
        cautionBg = Color(0xFFFEF3C7),
        cautionFg = Color(0xFFB45309),
        iconTileBg = Color(0xFFEAF6F4),
        switchUncheckedTrack = Color(0xFFD8E2DF),
        switchUncheckedThumb = Color(0xFF334155),
        switchUncheckedBorder = Color(0xFF64748B),
    )

private val DarkExtended =
    WattoryExtendedColors(
        cardBorder = Color(0xFF22334E),
        gaugeTrack = Color(0xFF1E2D45),
        gaugeStart = Color(0xFF2563EB),
        gaugeMid = Color(0xFF14B8A6),
        gaugeEnd = Color(0xFF22C55E),
        chartAreaTop = Color(0x452563EB),
        chartSecondary = Color(0xFF38BDF8),
        healthyBg = Color(0xFF0A362B),
        healthyFg = Color(0xFF6EE7B7),
        cautionBg = Color(0xFF3B2A0A),
        cautionFg = Color(0xFFFCD34D),
        iconTileBg = Color(0xFF1A2940),
        switchUncheckedTrack = Color(0xFF253752),
        switchUncheckedThumb = Color(0xFFE2E8F0),
        switchUncheckedBorder = Color(0xFF7C91B0),
    )

private val WattoryShapes =
    Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
    )

private val WattoryTypography =
    Typography(
        displaySmall =
            TextStyle(
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        headlineMedium =
            TextStyle(
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
        headlineSmall =
            TextStyle(
                fontSize = 21.sp,
                lineHeight = 27.sp,
                fontWeight = FontWeight.Bold,
            ),
        titleMedium =
            TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        titleSmall =
            TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        bodyMedium =
            TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
            ),
        bodySmall =
            TextStyle(
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
            ),
        labelLarge =
            TextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        labelMedium =
            TextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
        labelSmall =
            TextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
    )

@Composable
fun WattoryTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val darkTheme =
        when (themeMode) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }

    CompositionLocalProvider(
        LocalWattoryColors provides if (darkTheme) DarkExtended else LightExtended,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            shapes = WattoryShapes,
            typography = WattoryTypography,
            content = content,
        )
    }
}
