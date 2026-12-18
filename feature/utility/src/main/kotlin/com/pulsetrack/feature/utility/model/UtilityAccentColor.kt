package com.pulsetrack.feature.utility.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.pulsetrack.core.designsystem.theme.PulseTheme

@Immutable
enum class UtilityAccentColor(
    val displayName: String,
    val darkHex: Long,
    val lightHex: Long,
) {
    VIOLET("Violet", 0xFF8B5CF6, 0xFF7C3AED),
    AMBER("Amber", 0xFFF59E0B, 0xFFD97706),
    CORAL("Coral", 0xFFFF6B4A, 0xFFE04F2E),
    LIME("Lime", 0xFFA3E635, 0xFF4D7C0F),
    TEAL("Teal", 0xFF10B981, 0xFF059669),
    CYAN("Cyan", 0xFF06B6D4, 0xFF0891B2),
    ;

    @Composable
    fun resolveColor(): Color {
        val pulseColors = PulseTheme.colors
        return when (this) {
            VIOLET -> pulseColors.utilityViolet
            AMBER -> pulseColors.utilityAmber
            CORAL -> pulseColors.calories
            LIME -> pulseColors.steps
            TEAL -> pulseColors.elevation
            CYAN -> pulseColors.hydration
        }
    }

    fun previewColor(isDark: Boolean): Color = Color(if (isDark) darkHex else lightHex)

    companion object {
        fun fromKey(raw: String?, fallback: UtilityAccentColor = VIOLET): UtilityAccentColor =
            raw?.let { key -> entries.firstOrNull { it.name.equals(key, ignoreCase = true) } }
                ?: fallback
    }
}
