package com.pulsetrack.feature.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.CrossMetricInsight
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.InsightSeverity
import com.pulsetrack.core.model.PersonalRecords
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.WeightLog
import com.pulsetrack.feature.dashboard.domain.PersonalRecordsSummary
import com.pulsetrack.feature.dashboard.model.DashboardContent
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.HealthConnectUiState
import com.pulsetrack.feature.dashboard.model.PERMISSIONS_PAGE_INDEX
import com.pulsetrack.feature.dashboard.model.PermissionStatus
import com.pulsetrack.feature.dashboard.model.ProfileEditorForm
import com.pulsetrack.feature.dashboard.model.ProfileSettingsContent
import com.pulsetrack.feature.dashboard.model.RuntimePermissionSnapshot
import com.pulsetrack.feature.dashboard.model.TutorialPermissionsUiState
import com.pulsetrack.feature.dashboard.ui.DashboardScreen
import com.pulsetrack.feature.dashboard.ui.ProfileSettingsScreen
import com.pulsetrack.feature.dashboard.ui.TutorialPermissionsScreen
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class DashboardScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureDashboardLight() {
        val state = UiState.Success(sampleDashboardContent())
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                DashboardScreen(
                    state = state,
                    onAction = {},
                    onNavigateToTracking = {},
                    onNavigateToHydration = {},
                    onNavigateToUtility = {},
                    onNavigateToProfile = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("dashboard_light.png"))
    }

    @Test
    fun captureDashboardOledDark() {
        val state = UiState.Success(sampleDashboardContent())
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                DashboardScreen(
                    state = state,
                    onAction = {},
                    onNavigateToTracking = {},
                    onNavigateToHydration = {},
                    onNavigateToUtility = {},
                    onNavigateToProfile = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("dashboard_oled_dark.png"))
    }

    @Test
    fun captureDashboardFontScale150() {
        val state = UiState.Success(sampleDashboardContent())
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    DashboardScreen(
                        state = state,
                        onAction = {},
                        onNavigateToTracking = {},
                        onNavigateToHydration = {},
                        onNavigateToUtility = {},
                        onNavigateToProfile = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("dashboard_font_1_5x.png"))
    }

    @Test
    fun captureProfileLight() {
        val state = UiState.Success(sampleProfileSettingsContent())
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                ProfileSettingsScreen(
                    state = state,
                    onAction = {},
                    onRequestHealthConnectPermissions = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("profile_light.png"))
    }

    @Test
    fun captureProfileOledDark() {
        val state = UiState.Success(sampleProfileSettingsContent())
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                ProfileSettingsScreen(
                    state = state,
                    onAction = {},
                    onRequestHealthConnectPermissions = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("profile_oled_dark.png"))
    }

    @Test
    fun captureProfileFontScale150() {
        val state = UiState.Success(sampleProfileSettingsContent())
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    ProfileSettingsScreen(
                        state = state,
                        onAction = {},
                        onRequestHealthConnectPermissions = {},
                        onNavigateBack = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("profile_font_1_5x.png"))
    }

    @Test
    fun captureProfileAboutOledDark() {
        val state = UiState.Success(sampleProfileSettingsContent())
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                ProfileSettingsScreen(
                    state = state,
                    onAction = {},
                    onRequestHealthConnectPermissions = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onNodeWithTag("profile_settings_list").performScrollToKey("about_pulsetrack")
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("profile_about_oled_dark.png"))
    }

    @Test
    fun captureProfileAboutFontScale150() {
        val state = UiState.Success(sampleProfileSettingsContent())
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    ProfileSettingsScreen(
                        state = state,
                        onAction = {},
                        onRequestHealthConnectPermissions = {},
                        onNavigateBack = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("profile_settings_list").performScrollToKey("about_pulsetrack")
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("profile_about_font_1_5x.png"))
    }

    @Test
    fun captureTutorialGuideOledDark() {
        val state = TutorialPermissionsUiState(currentPage = 0)
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                TutorialPermissionsScreen(
                    state = state,
                    onSelectPage = {},
                    onRequestLocation = {},
                    onRequestActivityRecognition = {},
                    onRequestNotifications = {},
                    onRequestHealthConnect = {},
                    onRequestAllRuntime = {},
                    onDismissStatusMessage = {},
                    onSkipOrFinish = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tutorial_guide_oled_dark.png"))
    }

    @Test
    fun captureTutorialPermissionsOledDark() {
        val state = samplePermissionsState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                TutorialPermissionsScreen(
                    state = state,
                    onSelectPage = {},
                    onRequestLocation = {},
                    onRequestActivityRecognition = {},
                    onRequestNotifications = {},
                    onRequestHealthConnect = {},
                    onRequestAllRuntime = {},
                    onDismissStatusMessage = {},
                    onSkipOrFinish = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tutorial_permissions_oled_dark.png"))
    }

    @Test
    fun captureTutorialPermissionsLight() {
        val state = samplePermissionsState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                TutorialPermissionsScreen(
                    state = state,
                    onSelectPage = {},
                    onRequestLocation = {},
                    onRequestActivityRecognition = {},
                    onRequestNotifications = {},
                    onRequestHealthConnect = {},
                    onRequestAllRuntime = {},
                    onDismissStatusMessage = {},
                    onSkipOrFinish = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tutorial_permissions_light.png"))
    }

    @Test
    fun captureTutorialPermissionsFontScale150() {
        val state = samplePermissionsState()
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    TutorialPermissionsScreen(
                        state = state,
                        onSelectPage = {},
                        onRequestLocation = {},
                        onRequestActivityRecognition = {},
                        onRequestNotifications = {},
                        onRequestHealthConnect = {},
                        onRequestAllRuntime = {},
                        onDismissStatusMessage = {},
                        onSkipOrFinish = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tutorial_permissions_font_1_5x.png"))
    }

    private fun samplePermissionsState(): TutorialPermissionsUiState = TutorialPermissionsUiState(
        currentPage = PERMISSIONS_PAGE_INDEX,
        permissions = RuntimePermissionSnapshot(
            locationGranted = true,
            activityRecognitionStatus = PermissionStatus.NOT_GRANTED,
            notificationsStatus = PermissionStatus.GRANTED,
            healthConnectAvailability = HealthConnectAvailabilityUi.AVAILABLE,
            healthConnectGrantedCount = 4,
            healthConnectRequiredCount = 8,
        ),
    )

    private fun sampleDashboardContent(): DashboardContent {
        val profile = UserProfile(
            id = 1L,
            name = "Jordan",
            ageYears = 29,
            gender = Gender.MALE,
            heightCm = 179.0,
            weightKg = 73.4,
            dailyStepGoal = 10_000,
            dailyActiveCalorieGoal = 600,
            unitSystem = UnitSystem.METRIC,
        )
        val recentSession = TrackingSession(
            id = 7L,
            activityType = ActivityType.RUNNING,
            startedAtEpochMs = 1_766_050_000_000L,
            endedAtEpochMs = 1_766_052_100_000L,
            activeDurationMs = 2_100_000L,
            distanceMeters = 7_240.0,
            steps = 7_840,
            elevationGainMeters = 148.0,
            elevationLossMeters = 132.0,
            activeCaloriesKcal = 486.0,
            averagePaceSecPerKm = 290.0,
            maxSpeedMps = 4.4,
            elevationSource = ElevationSource.BAROMETER,
            isCompleted = true,
        )
        return DashboardContent(
            profile = profile,
            unitSystem = UnitSystem.METRIC,
            todayActiveCaloriesKcal = 486.0,
            dailyBmrKcal = 1_713.0,
            dailyTdeeKcal = 2_355.0,
            todaySteps = 7_840,
            todayDistanceMeters = 7_240.0,
            todayElevationGainMeters = 148.0,
            weekElevationGainMeters = 620.0,
            adaptiveStrideCm = 74.8,
            hydrationBreakdown = HydrationGoalBreakdown(
                baseGoalMl = 2_569,
                activityBonusMl = 486,
                altitudeBonusMl = 296,
                consumedEffectiveMl = 2_450,
                consumedRawMl = 2_500,
            ),
            calorieBreakdown = CalorieGoalBreakdown(
                bmrKcal = 1_713.0,
                tdeeKcal = 2_355.0,
                goalMode = CalorieGoalMode.LOSE,
                targetAdjustmentKcal = CalorieGoalMode.LOSE.adjustmentKcal,
                activeCaloriesBurned = 486.0,
                consumedKcal = 1_640.0,
                proteinGoalGrams = 176.0,
                carbsGoalGrams = 234.0,
                fatGoalGrams = 78.0,
                consumedProteinGrams = 128.0,
                consumedCarbsGrams = 172.0,
                consumedFatGrams = 49.0,
            ),
            recentSession = recentSession,
            pinnedUtilityCount = 3,
            personalRecords = PersonalRecordsSummary(
                records = PersonalRecords(
                    longestDistanceMeters = 14_820.0,
                    fastestPaceSecPerKm = 268.0,
                    highestElevationGainMeters = 512.0,
                    mostStepsInSession = 14_230,
                    highestCaloriesInSession = 890.0,
                    longestHydrationStreakDays = 9,
                ),
                longestStepStreakDays = 11,
                currentStepStreakDays = 5,
                currentHydrationStreakDays = 4,
                totalSessionsCompleted = 18,
            ),
            insights = persistentListOf(
                CrossMetricInsight(
                    id = "hydration_speed_boost",
                    title = "Hydration boosts your pace",
                    description = "You averaged 12% faster on hydrated days (12.4 km/h vs 11.1 km/h).",
                    metricTag = "HYDRATION x PACE",
                    severity = InsightSeverity.POSITIVE,
                ),
                CrossMetricInsight(
                    id = "elevation_streak",
                    title = "4-day elevation streak",
                    description = "Climbed 620 m over the last 7 days with sustained uphill momentum.",
                    metricTag = "ELEVATION",
                    severity = InsightSeverity.POSITIVE,
                ),
            ),
            cardConfigs = persistentListOf(
                DashboardCardConfig(DashboardCardType.INSIGHTS, visible = true, sortOrder = 0),
                DashboardCardConfig(DashboardCardType.NUTRITION, visible = true, sortOrder = 1),
                DashboardCardConfig(DashboardCardType.CALORIES, visible = true, sortOrder = 2),
                DashboardCardConfig(DashboardCardType.STEPS, visible = true, sortOrder = 3),
                DashboardCardConfig(DashboardCardType.HYDRATION, visible = true, sortOrder = 4),
                DashboardCardConfig(DashboardCardType.PERSONAL_RECORDS, visible = true, sortOrder = 5),
                DashboardCardConfig(DashboardCardType.ELEVATION, visible = true, sortOrder = 6),
                DashboardCardConfig(DashboardCardType.RECENT_WORKOUT, visible = true, sortOrder = 7),
                DashboardCardConfig(DashboardCardType.QUICK_UTILITY, visible = true, sortOrder = 8),
            ),
        )
    }

    private fun sampleProfileSettingsContent(): ProfileSettingsContent {
        val baseTime = 1_766_050_000_000L
        val profile = UserProfile(
            id = 1L,
            name = "Jordan",
            ageYears = 29,
            gender = Gender.MALE,
            heightCm = 179.0,
            weightKg = 73.4,
            dailyStepGoal = 10_000,
            dailyActiveCalorieGoal = 600,
            unitSystem = UnitSystem.METRIC,
        )
        return ProfileSettingsContent(
            profile = profile,
            form = ProfileEditorForm(
                name = "Jordan",
                ageInput = "29",
                heightInput = "179",
                weightInput = "73.4",
                gender = Gender.MALE,
                unitSystem = UnitSystem.METRIC,
                dailyStepGoalInput = "10000",
                dailyActiveCalorieGoalInput = "600",
            ),
            themeMode = ThemeMode.OLED_DARK,
            dynamicColor = false,
            bmrKcal = 1_713.0,
            tdeeKcal = 2_355.0,
            adaptiveStrideCm = 74.8,
            isStrideGpsCalibrated = true,
            baseHydrationTargetMl = 2_569,
            weightLogs = persistentListOf(
                WeightLog(5L, 73.4, baseTime, "Morning"),
                WeightLog(4L, 73.8, baseTime - 3 * 86_400_000L, "After run"),
                WeightLog(3L, 74.1, baseTime - 6 * 86_400_000L, ""),
                WeightLog(2L, 74.5, baseTime - 10 * 86_400_000L, "Baseline"),
                WeightLog(1L, 74.9, baseTime - 14 * 86_400_000L, "Start"),
            ),
            privacyZones = persistentListOf(
                PrivacyZone(
                    id = 1L,
                    label = "Home",
                    centerLatitude = 37.7749,
                    centerLongitude = -122.4194,
                    radiusMeters = 300.0,
                    isEnabled = true,
                ),
            ),
            exportableSessions = persistentListOf(
                TrackingSession(
                    id = 7L,
                    activityType = ActivityType.RUNNING,
                    startedAtEpochMs = baseTime,
                    activeDurationMs = 2_100_000L,
                    distanceMeters = 7_240.0,
                    isCompleted = true,
                ),
            ),
            selectedExportSessionId = 7L,
            healthConnect = HealthConnectUiState(
                availability = HealthConnectAvailabilityUi.AVAILABLE,
                grantedPermissionsCount = 8,
                requiredPermissionsCount = 8,
                lastSyncSummary = "Read: 7,840 steps · 486 kcal · 2 local syncs pushed",
            ),
        )
    }
}
