package com.pulsetrack.feature.hydration

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.VesselPreset
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class HydrationScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    private fun sampleState(): UiState<HydrationContentState> {
        val zone = ZoneId.systemDefault()
        val baseTime = LocalDate.of(2026, 6, 15).atTime(9, 15).atZone(zone).toInstant().toEpochMilli()
        return UiState.Success(
            HydrationContentState(
                breakdown = HydrationGoalBreakdown(
                    baseGoalMl = 2450,
                    activityBonusMl = 480,
                    altitudeBonusMl = 220,
                    consumedEffectiveMl = 1985,
                    consumedRawMl = 1950,
                ),
                unitSystem = UnitSystem.METRIC,
                activeCaloriesKcal = 480.0,
                elevationGainMeters = 110.0,
                overrideDrinkType = null,
                vessels = persistentListOf(
                    VesselPreset(
                        id = 1L,
                        name = "Glass",
                        volumeMl = 250,
                        defaultDrinkType = DrinkType.WATER,
                        iconKey = "local_drink",
                        sortOrder = 0,
                    ),
                    VesselPreset(
                        id = 2L,
                        name = "Bottle",
                        volumeMl = 500,
                        defaultDrinkType = DrinkType.WATER,
                        iconKey = "water_bottle",
                        sortOrder = 1,
                    ),
                    VesselPreset(
                        id = 3L,
                        name = "Gym Bottle",
                        volumeMl = 750,
                        defaultDrinkType = DrinkType.ELECTROLYTES,
                        iconKey = "sports_bar",
                        sortOrder = 2,
                    ),
                    VesselPreset(
                        id = 4L,
                        name = "Coffee",
                        volumeMl = 200,
                        defaultDrinkType = DrinkType.TEA_COFFEE,
                        iconKey = "coffee",
                        sortOrder = 3,
                    ),
                ),
                todayLogs = persistentListOf(
                    HydrationLog(
                        id = 103L,
                        amountMl = 750,
                        effectiveMl = 825,
                        drinkType = DrinkType.ELECTROLYTES,
                        vesselName = "Gym Bottle",
                        loggedAtEpochMs = baseTime + 3 * 3_600_000L,
                    ),
                    HydrationLog(
                        id = 102L,
                        amountMl = 500,
                        effectiveMl = 500,
                        drinkType = DrinkType.WATER,
                        vesselName = "Bottle",
                        loggedAtEpochMs = baseTime + 2 * 3_600_000L,
                    ),
                    HydrationLog(
                        id = 101L,
                        amountMl = 200,
                        effectiveMl = 160,
                        drinkType = DrinkType.TEA_COFFEE,
                        vesselName = "Coffee",
                        loggedAtEpochMs = baseTime,
                    ),
                ),
                reminderEnabled = true,
                reminderIntervalMinutes = 90,
            ),
        )
    }

    @Test
    fun captureHydrationLight() {
        val state = sampleState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                HydrationScreen(uiState = state, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("hydration_light.png"))
    }

    @Test
    fun captureHydrationOledDark() {
        val state = sampleState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                HydrationScreen(uiState = state, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("hydration_oled_dark.png"))
    }

    @Test
    fun captureHydrationFontScale150() {
        val state = sampleState()
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    HydrationScreen(uiState = state, onAction = {})
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("hydration_font_1_5x.png"))
    }
}
