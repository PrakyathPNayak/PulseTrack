package com.pulsetrack.feature.widgets.theme

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider

/**
 * Self-contained PulseTrack semantic color tokens for Jetpack Glance widgets,
 * matching the OLED Dark and Light surfaces from the PulseTrack design system.
 */
object WidgetHexColors {
    // True OLED Dark Surfaces
    val OledBackground = Color(0xFF000000)
    val OledSurface = Color(0xFF111315)
    val OledSurfaceElevated = Color(0xFF191D21)
    val OledBorder = Color(0xFF1F2429)
    val OledOnSurface = Color(0xFFF4F6F8)
    val OledMutedText = Color(0xFF9BA4B0)

    // Light Surfaces
    val LightBackground = Color(0xFFF5F7FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFEEF2F6)
    val LightBorder = Color(0xFFDCE2EA)
    val LightOnSurface = Color(0xFF0F172A)
    val LightMutedText = Color(0xFF475569)

    // Semantic Telemetry Colors (OLED Dark)
    val CaloriesCoral = Color(0xFFFF6B4A)
    val StepsLime = Color(0xFFA3E635)
    val ElevationEmerald = Color(0xFF10B981)
    val HydrationCyan = Color(0xFF06B6D4)
    val UtilityViolet = Color(0xFF8B5CF6)
    val UtilityAmber = Color(0xFFF59E0B)

    // Semantic Telemetry Colors (Light-mode accessible contrast)
    val CaloriesCoralLight = Color(0xFFE04F2E)
    val StepsLimeLight = Color(0xFF4D7C0F)
    val ElevationEmeraldLight = Color(0xFF059669)
    val HydrationCyanLight = Color(0xFF0891B2)
    val UtilityVioletLight = Color(0xFF7C3AED)
    val UtilityAmberLight = Color(0xFFD97706)

    // Subtle tinted track / pill containers
    val HydrationTrackDark = Color(0xFF112930)
    val HydrationTrackLight = Color(0xFFE0F4F8)
    val HydrationButtonDark = Color(0xFF0F2D35)
    val HydrationButtonLight = Color(0xFFD6F1F6)

    val StepsTrackDark = Color(0xFF212C14)
    val StepsTrackLight = Color(0xFFECF6DA)
    val CaloriesTrackDark = Color(0xFF331B16)
    val CaloriesTrackLight = Color(0xFFFDE8E2)
    val ElevationTrackDark = Color(0xFF0F2B22)
    val ElevationTrackLight = Color(0xFFDFF5EC)

    val UtilityRunningBgDark = Color(0xFF261D3D)
    val UtilityRunningBgLight = Color(0xFFEDE7FE)
    val UtilityPausedBgDark = Color(0xFF312410)
    val UtilityPausedBgLight = Color(0xFFFEF3DC)
}

/**
 * Day/Night adaptive Glance [ColorProvider] tokens.
 */
object WidgetGlanceColors {
    val CardBackground = ColorProvider(
        day = WidgetHexColors.LightSurface,
        night = WidgetHexColors.OledSurface,
    )
    val TileBackground = ColorProvider(
        day = WidgetHexColors.LightSurfaceElevated,
        night = WidgetHexColors.OledSurfaceElevated,
    )
    val PrimaryText = ColorProvider(
        day = WidgetHexColors.LightOnSurface,
        night = WidgetHexColors.OledOnSurface,
    )
    val MutedText = ColorProvider(
        day = WidgetHexColors.LightMutedText,
        night = WidgetHexColors.OledMutedText,
    )
    val HydrationAccent = ColorProvider(
        day = WidgetHexColors.HydrationCyanLight,
        night = WidgetHexColors.HydrationCyan,
    )
    val HydrationTrack = ColorProvider(
        day = WidgetHexColors.HydrationTrackLight,
        night = WidgetHexColors.HydrationTrackDark,
    )
    val HydrationButton = ColorProvider(
        day = WidgetHexColors.HydrationButtonLight,
        night = WidgetHexColors.HydrationButtonDark,
    )
    val StepsAccent = ColorProvider(
        day = WidgetHexColors.StepsLimeLight,
        night = WidgetHexColors.StepsLime,
    )
    val StepsTrack = ColorProvider(
        day = WidgetHexColors.StepsTrackLight,
        night = WidgetHexColors.StepsTrackDark,
    )
    val CaloriesAccent = ColorProvider(
        day = WidgetHexColors.CaloriesCoralLight,
        night = WidgetHexColors.CaloriesCoral,
    )
    val CaloriesTrack = ColorProvider(
        day = WidgetHexColors.CaloriesTrackLight,
        night = WidgetHexColors.CaloriesTrackDark,
    )
    val ElevationAccent = ColorProvider(
        day = WidgetHexColors.ElevationEmeraldLight,
        night = WidgetHexColors.ElevationEmerald,
    )
    val ElevationTrack = ColorProvider(
        day = WidgetHexColors.ElevationTrackLight,
        night = WidgetHexColors.ElevationTrackDark,
    )
    val UtilityVioletAccent = ColorProvider(
        day = WidgetHexColors.UtilityVioletLight,
        night = WidgetHexColors.UtilityViolet,
    )
    val UtilityAmberAccent = ColorProvider(
        day = WidgetHexColors.UtilityAmberLight,
        night = WidgetHexColors.UtilityAmber,
    )
    val UtilityRunningBadgeBg = ColorProvider(
        day = WidgetHexColors.UtilityRunningBgLight,
        night = WidgetHexColors.UtilityRunningBgDark,
    )
    val UtilityPausedBadgeBg = ColorProvider(
        day = WidgetHexColors.UtilityPausedBgLight,
        night = WidgetHexColors.UtilityPausedBgDark,
    )
    val OnAccentButton = ColorProvider(
        day = Color.White,
        night = WidgetHexColors.OledBackground,
    )
}
