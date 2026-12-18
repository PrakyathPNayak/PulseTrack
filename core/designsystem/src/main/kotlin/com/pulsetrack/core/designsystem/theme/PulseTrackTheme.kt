package com.pulsetrack.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val OledDarkColorScheme = darkColorScheme(
    primary = PulsePalette.CaloriesCoral,
    onPrimary = Color(0xFF1A0905),
    primaryContainer = Color(0xFF3A160E),
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = PulsePalette.HydrationCyan,
    onSecondary = Color(0xFF001F26),
    secondaryContainer = Color(0xFF0A2E38),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = PulsePalette.ElevationEmerald,
    onTertiary = Color(0xFF002116),
    tertiaryContainer = Color(0xFF092E22),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = PulsePalette.OledBackground,
    onBackground = PulsePalette.OledOnBackground,
    surface = PulsePalette.OledSurface,
    onSurface = PulsePalette.OledOnBackground,
    surfaceVariant = PulsePalette.OledSurfaceElevated,
    onSurfaceVariant = PulsePalette.OledOnSurfaceVariant,
    outline = PulsePalette.OledBorder,
    outlineVariant = PulsePalette.OledBorder,
    error = PulsePalette.ErrorRed,
    onError = Color.White,
)

private val StandardDarkColorScheme = OledDarkColorScheme.copy(
    background = PulsePalette.DarkBackground,
    surface = PulsePalette.DarkSurface,
    surfaceVariant = PulsePalette.DarkSurfaceElevated,
    outline = PulsePalette.DarkBorder,
    outlineVariant = PulsePalette.DarkBorder,
)

private val PulseLightColorScheme = lightColorScheme(
    primary = Color(0xFFE04F2E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4DD),
    onPrimaryContainer = Color(0xFF421105),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF5FA),
    onSecondaryContainer = Color(0xFF06313E),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F7EA),
    onTertiaryContainer = Color(0xFF033524),
    background = PulsePalette.LightBackground,
    onBackground = PulsePalette.LightOnBackground,
    surface = PulsePalette.LightSurface,
    onSurface = PulsePalette.LightOnBackground,
    surfaceVariant = PulsePalette.LightSurfaceElevated,
    onSurfaceVariant = PulsePalette.LightOnSurfaceVariant,
    outline = PulsePalette.LightBorder,
    outlineVariant = PulsePalette.LightBorder,
    error = PulsePalette.ErrorRedLight,
    onError = Color.White,
)

@Composable
fun PulseTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    oledDark: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamicScheme = if (darkTheme) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
            if (darkTheme && oledDark) {
                dynamicScheme.copy(
                    background = PulsePalette.OledBackground,
                    surface = PulsePalette.OledSurface,
                    surfaceVariant = PulsePalette.OledSurfaceElevated,
                    outline = PulsePalette.OledBorder,
                    outlineVariant = PulsePalette.OledBorder,
                )
            } else {
                dynamicScheme
            }
        }
        darkTheme && oledDark -> OledDarkColorScheme
        darkTheme -> StandardDarkColorScheme
        else -> PulseLightColorScheme
    }

    val pulseColors = if (darkTheme) {
        if (oledDark) DarkPulseColors else DarkPulseColors.copy(
            cardSurface = PulsePalette.DarkSurface,
            elevatedSurface = PulsePalette.DarkSurfaceElevated,
            cardBorder = PulsePalette.DarkBorder,
            isOledDark = false,
        )
    } else {
        LightPulseColors
    }

    CompositionLocalProvider(
        LocalPulseColors provides pulseColors,
        LocalPulseSpacing provides PulseSpacingTokens(),
        LocalPulseTypography provides PulseMetricTypography(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseTypography.MaterialTypography,
            content = content,
        )
    }
}

object PulseTheme {
    val colors: PulseColors
        @Composable
        get() = LocalPulseColors.current

    val spacing: PulseSpacingTokens
        @Composable
        get() = LocalPulseSpacing.current

    val metricTypography: PulseMetricTypography
        @Composable
        get() = LocalPulseTypography.current
}
