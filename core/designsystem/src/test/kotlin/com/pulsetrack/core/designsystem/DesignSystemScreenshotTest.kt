package com.pulsetrack.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.component.TelemetryRing
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class DesignSystemScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureShowcaseLight() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                DesignSystemShowcase()
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("designsystem_showcase_light.png"))
    }

    @Test
    fun captureShowcaseOledDark() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                DesignSystemShowcase()
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("designsystem_showcase_oled_dark.png"))
    }

    @Test
    fun captureShowcaseFontScale150() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    DesignSystemShowcase()
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("designsystem_showcase_font_1_5x.png"))
    }
}

@Composable
private fun DesignSystemShowcase() {
    val colors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(PulseSpacing.md),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.md),
    ) {
        SectionHeader(
            title = "Daily Telemetry",
            subtitle = "Semantic OLED Dark & Tabular Numerals",
            actionLabel = "Details",
            onActionClick = {},
        )

        PulseCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricReadout(
                    label = "ACTIVE CALORIES",
                    value = "642",
                    unit = "kcal",
                    accentColor = colors.calories,
                    supportingText = "Goal: 500 kcal",
                    modifier = Modifier.weight(1f),
                )
                TelemetryRing(
                    progress = 0.84f,
                    color = colors.hydration,
                    centerValue = "2.1L",
                    centerLabel = "Hydration",
                    size = 96.dp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "STEPS",
                    value = "9,420",
                    accentColor = colors.steps,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                )
            }
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "ELEVATION",
                    value = "+184",
                    unit = "m",
                    accentColor = colors.elevation,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                )
            }
        }

        PulseEmptyState(
            title = "No Active Intervals",
            description = "Start a stopwatch, HIIT timer, or counter from Utility.",
            actionLabel = "Open Utility",
            onAction = {},
        )
    }
}
