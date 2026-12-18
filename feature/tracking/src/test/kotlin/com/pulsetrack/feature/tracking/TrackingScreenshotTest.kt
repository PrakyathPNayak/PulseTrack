package com.pulsetrack.feature.tracking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pulsetrack.core.designsystem.theme.PulseTrackTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.TrackingLap
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionDetailData
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.ui.SessionDetailScreen
import com.pulsetrack.feature.tracking.ui.TrackingScreen
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TrackingScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun screenshotPath(name: String): String {
        val outputDir = File(System.getProperty("roborazzi.output.dir") ?: "../../artifacts/screenshots")
        outputDir.mkdirs()
        return File(outputDir, name).path
    }

    @Test
    fun captureTrackingLiveLight() {
        val sampleState = sampleLiveTrackingState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                TrackingScreen(
                    state = sampleState,
                    onAction = {},
                    onNavigateToSessionDetail = {},
                    onRequestPermissions = {},
                    onOpenAppSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_live_light.png"))
    }

    @Test
    fun captureTrackingLiveOledDark() {
        val sampleState = sampleLiveTrackingState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                TrackingScreen(
                    state = sampleState,
                    onAction = {},
                    onNavigateToSessionDetail = {},
                    onRequestPermissions = {},
                    onOpenAppSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_live_oled_dark.png"))
    }

    @Test
    fun captureTrackingLiveFontScale150() {
        val sampleState = sampleLiveTrackingState()
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    TrackingScreen(
                        state = sampleState,
                        onAction = {},
                        onNavigateToSessionDetail = {},
                        onRequestPermissions = {},
                        onOpenAppSettings = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_live_font_1_5x.png"))
    }

    @Test
    fun captureTrackingDetailLight() {
        val detailState = sampleSessionDetailState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = false, oledDark = false) {
                SessionDetailScreen(
                    state = UiState.Success(detailState),
                    onAction = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_detail_light.png"))
    }

    @Test
    fun captureTrackingDetailOledDark() {
        val detailState = sampleSessionDetailState()
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                SessionDetailScreen(
                    state = UiState.Success(detailState),
                    onAction = {},
                    onNavigateBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_detail_oled_dark.png"))
    }

    @Test
    fun captureTrackingDetailFontScale150() {
        val detailState = sampleSessionDetailState()
        composeRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = currentDensity.density,
                    fontScale = 1.5f,
                ),
            ) {
                PulseTrackTheme(darkTheme = true, oledDark = true) {
                    SessionDetailScreen(
                        state = UiState.Success(detailState),
                        onAction = {},
                        onNavigateBack = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_detail_font_1_5x.png"))
    }

    private fun sampleRoutePoints(): ImmutableList<LocationPoint> {
        val baseTime = 1_734_500_000_000L
        val count = 36
        return (0 until count).map { i ->
            val t = i.toDouble() / (count - 1)
            val angle = t * Math.PI * 1.45
            val lat = 37.7680 + t * 0.022 + sin(angle) * 0.0042
            val lon = -122.4480 + t * 0.018 + cos(angle) * 0.0055
            val altitude = 42.0 + sin(t * Math.PI * 1.8) * 58.0 + t * 44.0
            val speed = (3.1 + sin(t * Math.PI * 2.5) * 1.15).toFloat()
            LocationPoint(
                id = i.toLong() + 1L,
                sessionId = 7L,
                latitude = lat,
                longitude = lon,
                altitudeMeters = altitude,
                barometricAltitudeMeters = altitude,
                accuracyMeters = 4.0f,
                speedMps = speed,
                recordedAtEpochMs = baseTime + i * 32_000L,
            )
        }.toImmutableList()
    }

    private fun sampleLiveTrackingState(): TrackingLiveContent {
        val route = sampleRoutePoints()
        return TrackingLiveContent(
            selectedTab = TrackingTab.LIVE,
            selectedActivityType = ActivityType.RUNNING,
            autoTagActivity = true,
            liveMetrics = LiveTrackingMetrics(
                sessionId = 7L,
                activityType = ActivityType.RUNNING,
                status = TrackingStatus.ACTIVE,
                elapsedActiveMs = 1_642_000L, // 27:22
                distanceMeters = 5_420.0,
                steps = 4_912,
                currentPaceSecPerKm = 294.0, // 4:54 /km
                averagePaceSecPerKm = 303.0, // 5:03 /km
                currentSpeedMps = 3.40,
                elevationGainMeters = 138.0,
                elevationLossMeters = 62.0,
                currentAltitudeMeters = 114.0,
                activeCaloriesKcal = 418.0,
                elevationSource = ElevationSource.BAROMETER,
                gpsAccuracyMeters = 4.0f,
                routePoints = route,
            ),
            maxSpeedMps = 4.65,
            averageSpeedMps = 3.30,
            currentCadenceSpm = 172.0,
            currentGradePercent = 3.8,
            laps = persistentListOf(
                TrackingLap(
                    lapNumber = 1,
                    lapDurationMs = 306_000L,
                    totalElapsedMs = 306_000L,
                    lapDistanceMeters = 1_000.0,
                    totalDistanceMeters = 1_000.0,
                    lapPaceSecPerKm = 306.0,
                    recordedAtEpochMs = 1_734_500_306_000L,
                ),
                TrackingLap(
                    lapNumber = 2,
                    lapDurationMs = 292_000L,
                    totalElapsedMs = 598_000L,
                    lapDistanceMeters = 1_000.0,
                    totalDistanceMeters = 2_000.0,
                    lapPaceSecPerKm = 292.0,
                    recordedAtEpochMs = 1_734_500_598_000L,
                ),
            ),
            routeColorMode = RouteColorMode.SPEED,
            unitSystem = UnitSystem.METRIC,
            sensorCapabilities = SensorCapabilities(
                hasBarometer = true,
                hasStepCounter = true,
                hasGps = true,
            ),
            permissionStatus = PermissionStatus(),
            historyState = UiState.Success(persistentListOf()),
        )
    }

    private fun sampleSessionDetailState(): SessionDetailData {
        val route = sampleRoutePoints()
        val samples = SplitAndReplayCalculator.buildElevationProfile(route)
        val splits = SplitAndReplayCalculator.computeSplits(route, UnitSystem.METRIC)
        val replayProgress = 0.56f
        val marker = SplitAndReplayCalculator.resolveReplayMarker(
            samples = samples,
            progress = replayProgress,
            isPlaying = false,
        )
        return SessionDetailData(
            session = TrackingSession(
                id = 7L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = 1_734_500_000_000L,
                endedAtEpochMs = 1_734_501_120_000L,
                activeDurationMs = 1_120_000L,
                distanceMeters = samples.last().distanceMeters,
                steps = 4_120,
                elevationGainMeters = 128.0,
                elevationLossMeters = 54.0,
                activeCaloriesKcal = 342.0,
                averagePaceSecPerKm = 298.0,
                maxSpeedMps = 4.25,
                elevationSource = ElevationSource.BAROMETER,
                isCompleted = true,
            ),
            routePoints = route,
            elevationSamples = samples,
            splits = splits,
            unitSystem = UnitSystem.METRIC,
            routeColorMode = RouteColorMode.GRADE,
            replayProgress = replayProgress,
            isReplaying = false,
            replayMarker = marker,
            minAltitudeMeters = samples.minOf { it.altitudeMeters },
            maxAltitudeMeters = samples.maxOf { it.altitudeMeters },
            averageSpeedMps = samples.last().distanceMeters / 1120.0,
            privacyTrimmedCount = 0,
        )
    }
}
