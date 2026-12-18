package com.pulsetrack.feature.utility

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.StopwatchLap
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UtilityProfile
import com.pulsetrack.feature.utility.model.CounterCardUiModel
import com.pulsetrack.feature.utility.model.StopwatchCardUiModel
import com.pulsetrack.feature.utility.model.TimerCardUiModel
import com.pulsetrack.feature.utility.model.UtilityAccentColor
import com.pulsetrack.feature.utility.model.UtilityStudioUiState
import com.pulsetrack.feature.utility.ui.UtilityStudioScreen
import java.io.File
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1160dp-xxhdpi")
class UtilityStudioScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureUtilityStudioLight() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                UtilityStudioScreen(
                    uiState = UiState.Success(sampleBoardState()),
                    onAction = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("utility_studio_light.png"))
    }

    @Test
    fun captureUtilityStudioOledDark() {
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                UtilityStudioScreen(
                    uiState = UiState.Success(sampleBoardState()),
                    onAction = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("utility_studio_oled_dark.png"))
    }

    @Test
    fun captureUtilityStudioFontScale150() {
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    UtilityStudioScreen(
                        uiState = UiState.Success(sampleBoardState()),
                        onAction = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("utility_studio_font_1_5x.png"))
    }

    private fun sampleBoardState(): UtilityStudioUiState = UtilityStudioUiState(
        profiles = persistentListOf(
            UtilityProfile(id = 1L, name = "Gym", iconKey = "fitness_center", sortOrder = 0, isDefault = true),
            UtilityProfile(id = 2L, name = "HIIT", iconKey = "bolt", sortOrder = 1),
            UtilityProfile(id = 3L, name = "Daily Habits", iconKey = "check_circle", sortOrder = 2),
        ),
        activeProfileId = 1L,
        activeProfileName = "Gym",
        runningToolCount = 2,
        items = persistentListOf(
            TimerCardUiModel(
                id = 101L,
                profileId = 1L,
                name = "Tabata 40/20",
                sortOrder = 0,
                accentColor = UtilityAccentColor.AMBER,
                mode = TimerMode.HIIT,
                durationSeconds = 40,
                workSeconds = 40,
                restSeconds = 20,
                rounds = 4,
                warmupSeconds = 30,
                cooldownSeconds = 30,
                stages = persistentListOf(
                    TimerStage("Warmup", 30, isRest = true),
                    TimerStage("Work 1/4", 40, isRest = false),
                    TimerStage("Rest 1/4", 20, isRest = true),
                    TimerStage("Work 2/4", 40, isRest = false),
                    TimerStage("Rest 2/4", 20, isRest = true),
                    TimerStage("Work 3/4", 40, isRest = false),
                    TimerStage("Rest 3/4", 20, isRest = true),
                    TimerStage("Work 4/4", 40, isRest = false),
                    TimerStage("Cooldown", 30, isRest = true),
                ),
                soundEnabled = true,
                vibrationEnabled = true,
                remainingMs = 24_000L,
                totalStageMs = 40_000L,
                currentStageIndex = 3,
                totalStages = 9,
                currentStageLabel = "Work 2/4",
                isRestStage = false,
                isRunning = true,
                isCompleted = false,
                isActiveInService = true,
            ),
            StopwatchCardUiModel(
                id = 102L,
                profileId = 1L,
                name = "Sprint Splits",
                sortOrder = 1,
                accentColor = UtilityAccentColor.VIOLET,
                elapsedMs = 154_820L,
                isRunning = true,
                laps = persistentListOf(
                    StopwatchLap(3, 41_900L, 141_280L, 1_735_000_141_000L),
                    StopwatchLap(2, 53_200L, 99_380L, 1_735_000_099_000L),
                    StopwatchLap(1, 46_180L, 46_180L, 1_735_000_046_000L),
                ),
                fastestLapNumber = 3,
                slowestLapNumber = 2,
            ),
            CounterCardUiModel(
                id = 103L,
                profileId = 1L,
                name = "Push-ups",
                sortOrder = 2,
                accentColor = UtilityAccentColor.CYAN,
                count = 70,
                stepSize = 10,
                targetCount = 100,
                allowNegative = false,
                resetDaily = true,
                unitLabel = "reps",
                quickSteps = persistentListOf(1, 5, 10),
                tapHistory = persistentListOf(
                    CounterTapLog(2L, 103L, +10, 70, 1_735_000_120_000L),
                    CounterTapLog(1L, 103L, +10, 60, 1_735_000_060_000L),
                ),
            ),
        ),
    )
}
