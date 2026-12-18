package com.pulsetrack.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

object PulsePalette {
    // Semantic Telemetry Colors
    val CaloriesCoral = Color(0xFFFF6B4A)
    val StepsLime = Color(0xFFA3E635)
    val StepsLimeDarkText = Color(0xFF4D7C0F)
    val ElevationEmerald = Color(0xFF10B981)
    val HydrationCyan = Color(0xFF06B6D4)
    val UtilityViolet = Color(0xFF8B5CF6)
    val UtilityAmber = Color(0xFFF59E0B)

    // True OLED Dark Surfaces
    val OledBackground = Color(0xFF000000)
    val OledSurface = Color(0xFF111315)
    val OledSurfaceElevated = Color(0xFF191D21)
    val OledBorder = Color(0xFF1F2429)
    val OledOnBackground = Color(0xFFF4F6F8)
    val OledOnSurfaceVariant = Color(0xFF9BA4B0)

    // Non-OLED Dark Surfaces
    val DarkBackground = Color(0xFF0D1014)
    val DarkSurface = Color(0xFF161B22)
    val DarkSurfaceElevated = Color(0xFF1F2630)
    val DarkBorder = Color(0xFF28313D)

    // Light Surfaces
    val LightBackground = Color(0xFFF5F7FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFEEF2F6)
    val LightBorder = Color(0xFFDCE2EA)
    val LightOnBackground = Color(0xFF0F172A)
    val LightOnSurfaceVariant = Color(0xFF475569)

    // Status Colors
    val ErrorRed = Color(0xFFEF4444)
    val ErrorRedLight = Color(0xFFDC2626)
}

@Immutable
data class PulseColors(
    val calories: Color,
    val steps: Color,
    val elevation: Color,
    val hydration: Color,
    val utilityViolet: Color,
    val utilityAmber: Color,
    val cardBorder: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val mutedText: Color,
    val isOledDark: Boolean,
)

val DarkPulseColors = PulseColors(
    calories = PulsePalette.CaloriesCoral,
    steps = PulsePalette.StepsLime,
    elevation = PulsePalette.ElevationEmerald,
    hydration = PulsePalette.HydrationCyan,
    utilityViolet = PulsePalette.UtilityViolet,
    utilityAmber = PulsePalette.UtilityAmber,
    cardBorder = PulsePalette.OledBorder,
    cardSurface = PulsePalette.OledSurface,
    elevatedSurface = PulsePalette.OledSurfaceElevated,
    mutedText = PulsePalette.OledOnSurfaceVariant,
    isOledDark = true,
)

val LightPulseColors = PulseColors(
    calories = Color(0xFFE04F2E),
    steps = Color(0xFF4D7C0F),
    elevation = Color(0xFF059669),
    hydration = Color(0xFF0891B2),
    utilityViolet = Color(0xFF7C3AED),
    utilityAmber = Color(0xFFD97706),
    cardBorder = PulsePalette.LightBorder,
    cardSurface = PulsePalette.LightSurface,
    elevatedSurface = PulsePalette.LightSurfaceElevated,
    mutedText = PulsePalette.LightOnSurfaceVariant,
    isOledDark = false,
)

val LocalPulseColors = staticCompositionLocalOf { DarkPulseColors }
