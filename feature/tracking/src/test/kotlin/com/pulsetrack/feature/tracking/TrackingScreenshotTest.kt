package com.pulsetrack.feature.tracking

import androidx.compose.material3.Surface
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
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.PendingSessionDraft
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingLap
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.GpsSignalInfo
import com.pulsetrack.core.sensors.GpsSignalState
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.feature.tracking.domain.LocationHistoryAnalyzer
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.model.ExploreMapState
import com.pulsetrack.feature.tracking.model.ExploreOverlayMode
import com.pulsetrack.feature.tracking.model.ExplorePathColorMode
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionDetailData
import com.pulsetrack.feature.tracking.model.SessionKindFilter
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.ui.SessionDetailScreen
import com.pulsetrack.feature.tracking.ui.TrackingScreen
import com.pulsetrack.feature.tracking.ui.components.SaveSessionSheetContent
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
    fun captureTrackingExploreLight() {
        val sampleState = sampleExploreTrackingState(overlayMode = ExploreOverlayMode.ALL_PATHS)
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
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_explore_light.png"))
    }

    @Test
    fun captureTrackingExploreOledDark() {
        val sampleState = sampleExploreTrackingState(overlayMode = ExploreOverlayMode.HEATMAP)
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
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_explore_oled_dark.png"))
    }

    @Test
    fun captureTrackingExploreFontScale150() {
        val sampleState = sampleExploreTrackingState(overlayMode = ExploreOverlayMode.ALL_PATHS)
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
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_explore_font_1_5x.png"))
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

    @Test
    fun captureTrackingSaveSheetOledDark() {
        val route = sampleRoutePoints(sessionId = 9L, latShift = 0.0, lonShift = 0.0)
        val draft = PendingSessionDraft(
            draftSessionId = 9L,
            suggestedTitle = "Morning Run",
            activityType = ActivityType.RUNNING,
            sessionKind = SessionKind.ACTIVITY_SESSION,
            startedAtEpochMs = 1_734_500_000_000L,
            endedAtEpochMs = 1_734_501_642_000L,
            activeDurationMs = 1_642_000L,
            movingDurationMs = 1_594_000L,
            distanceMeters = 5_420.0,
            steps = 4_912,
            elevationGainMeters = 138.0,
            elevationLossMeters = 62.0,
            activeCaloriesKcal = 418.0,
            averagePaceSecPerKm = 294.0,
            maxSpeedMps = 4.65,
            elevationSource = ElevationSource.BAROMETER,
            routePoints = route,
            laps = persistentListOf(
                TrackingLap(1, 306_000L, 306_000L, 1_000.0, 1_000.0, 306.0, 1_734_500_306_000L),
                TrackingLap(2, 292_000L, 598_000L, 1_000.0, 2_000.0, 292.0, 1_734_500_598_000L),
            ),
            notes = "Crisp park loop, strong negative split on final km.",
            perceivedEffort = 7,
        )
        composeRule.setContent {
            PulseTrackTheme(darkTheme = true, oledDark = true) {
                Surface {
                    SaveSessionSheetContent(
                        draft = draft,
                        unitSystem = UnitSystem.METRIC,
                        mapLayerStyle = MapLayerStyle.DARK_ROADS,
                        onMapLayerStyleChange = {},
                        onSave = { _, _, _, _, _ -> },
                        onDiscard = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_save_sheet_oled_dark.png"))
    }

    @Test
    fun captureTrackingLiveApproximateGpsOledDark() {
        val sampleState = TrackingLiveContent(
            selectedTab = TrackingTab.LIVE,
            selectedActivityType = ActivityType.WALKING,
            selectedSessionKind = SessionKind.ACTIVITY_SESSION,
            liveMetrics = LiveTrackingMetrics(
                status = TrackingStatus.ACTIVE,
                elapsedActiveMs = 12_000L,
                movingDurationMs = 12_000L,
                gpsAccuracyMeters = 1_200f,
                routePoints = persistentListOf(
                    LocationPoint(
                        id = 1L,
                        sessionId = 0L,
                        latitude = 12.9716,
                        longitude = 77.5946,
                        accuracyMeters = 1_200f,
                        recordedAtEpochMs = 1_734_500_000_000L,
                    ),
                ),
            ),
            previewLocation = LocationPoint(
                id = 0L,
                sessionId = 0L,
                latitude = 12.9716,
                longitude = 77.5946,
                accuracyMeters = 1_200f,
                recordedAtEpochMs = 1_734_500_000_000L,
            ),
            gpsSignal = GpsSignalInfo(
                state = GpsSignalState.APPROXIMATE_ONLY,
                lastFixAccuracyMeters = 1_200f,
                lastFixProvider = "Network",
                lastFixEpochMs = 1_734_500_000_000L,
            ),
            permissionStatus = PermissionStatus(
                hasLocationPermission = true,
                hasFineLocationPermission = false,
                isSystemLocationEnabled = true,
            ),
            mapLayerStyle = MapLayerStyle.DARK_ROADS,
            historyState = UiState.Success(persistentListOf()),
        )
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
        composeRule.onRoot().captureRoboImage(filePath = screenshotPath("tracking_live_approx_gps_oled_dark.png"))
    }

    private fun sampleRoutePoints(
        sessionId: Long = 7L,
        latShift: Double = 0.0,
        lonShift: Double = 0.0,
    ): ImmutableList<LocationPoint> {
        val baseTime = 1_734_500_000_000L
        val count = 36
        return (0 until count).map { i ->
            val t = i.toDouble() / (count - 1)
            val angle = t * Math.PI * 1.45
            val lat = 37.7680 + latShift + t * 0.022 + sin(angle) * 0.0042
            val lon = -122.4480 + lonShift + t * 0.018 + cos(angle) * 0.0055
            val altitude = 42.0 + sin(t * Math.PI * 1.8) * 58.0 + t * 44.0
            val speed = (3.1 + sin(t * Math.PI * 2.5) * 1.15).toFloat()
            LocationPoint(
                id = sessionId * 100L + i + 1L,
                sessionId = sessionId,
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

    private fun sampleExploreTrackingState(overlayMode: ExploreOverlayMode): TrackingLiveContent {
        val runSession = TrackingSession(
            id = 7L,
            title = "Morning Park Run",
            activityType = ActivityType.RUNNING,
            sessionKind = SessionKind.ACTIVITY_SESSION,
            startedAtEpochMs = 1_734_500_000_000L,
            endedAtEpochMs = 1_734_501_642_000L,
            activeDurationMs = 1_642_000L,
            movingDurationMs = 1_594_000L,
            distanceMeters = 5_420.0,
            elevationGainMeters = 138.0,
            isCompleted = true,
            perceivedEffort = 7,
        )
        val rideSession = TrackingSession(
            id = 8L,
            title = "Embarcadero Cruise",
            activityType = ActivityType.CYCLING,
            sessionKind = SessionKind.LOCATION_HISTORY,
            startedAtEpochMs = 1_734_400_000_000L,
            endedAtEpochMs = 1_734_402_800_000L,
            activeDurationMs = 2_800_000L,
            movingDurationMs = 2_610_000L,
            distanceMeters = 14_200.0,
            elevationGainMeters = 212.0,
            isCompleted = true,
        )
        val hikeSession = TrackingSession(
            id = 9L,
            title = "Twin Peaks Hike",
            activityType = ActivityType.HIKING,
            sessionKind = SessionKind.ACTIVITY_SESSION,
            startedAtEpochMs = 1_734_300_000_000L,
            endedAtEpochMs = 1_734_304_200_000L,
            activeDurationMs = 4_200_000L,
            movingDurationMs = 3_920_000L,
            distanceMeters = 7_850.0,
            elevationGainMeters = 390.0,
            isCompleted = true,
            perceivedEffort = 8,
        )
        val sessions = listOf(runSession, rideSession, hikeSession)
        val pointsMap = mapOf(
            7L to sampleRoutePoints(sessionId = 7L, latShift = 0.0, lonShift = 0.0),
            8L to sampleRoutePoints(sessionId = 8L, latShift = 0.002, lonShift = 0.005),
            9L to sampleRoutePoints(sessionId = 9L, latShift = -0.004, lonShift = 0.002),
        )
        val paths = LocationHistoryAnalyzer.buildExplorePaths(sessions, pointsMap)
        val heatmapCells = LocationHistoryAnalyzer.computeHeatmapCells(paths)
        val stats = LocationHistoryAnalyzer.computeAggregateStats(sessions, heatmapCells.size)

        return TrackingLiveContent(
            selectedTab = TrackingTab.EXPLORE,
            mapLayerStyle = if (overlayMode == ExploreOverlayMode.HEATMAP) {
                MapLayerStyle.DARK_ROADS
            } else {
                MapLayerStyle.STREETS
            },
            unitSystem = UnitSystem.METRIC,
            exploreState = ExploreMapState(
                timeframe = ExploreTimeframe.THIRTY_DAYS,
                sessionKindFilter = SessionKindFilter.ALL,
                overlayMode = overlayMode,
                pathColorMode = ExplorePathColorMode.ACTIVITY,
                paths = paths,
                heatmapCells = heatmapCells,
                selectedSessionId = if (overlayMode == ExploreOverlayMode.ALL_PATHS) 7L else null,
                stats = stats,
            ),
            historyState = UiState.Success(sessions.toImmutableList()),
        )
    }

    private fun sampleLiveTrackingState(): TrackingLiveContent {
        val route = sampleRoutePoints()
        return TrackingLiveContent(
            selectedTab = TrackingTab.LIVE,
            selectedActivityType = ActivityType.RUNNING,
            selectedSessionKind = SessionKind.ACTIVITY_SESSION,
            autoTagActivity = true,
            liveMetrics = LiveTrackingMetrics(
                sessionId = 7L,
                activityType = ActivityType.RUNNING,
                sessionKind = SessionKind.ACTIVITY_SESSION,
                status = TrackingStatus.ACTIVE,
                elapsedActiveMs = 1_642_000L, // 27:22
                movingDurationMs = 1_594_000L, // 26:34
                autoPauseEnabled = true,
                isAutoPaused = false,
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
            mapLayerStyle = MapLayerStyle.DARK_ROADS,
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
                title = "Golden Gate Tempo Run",
                activityType = ActivityType.RUNNING,
                sessionKind = SessionKind.ACTIVITY_SESSION,
                startedAtEpochMs = 1_734_500_000_000L,
                endedAtEpochMs = 1_734_501_120_000L,
                activeDurationMs = 1_120_000L,
                movingDurationMs = 1_082_000L,
                distanceMeters = samples.last().distanceMeters,
                steps = 4_120,
                elevationGainMeters = 128.0,
                elevationLossMeters = 54.0,
                activeCaloriesKcal = 342.0,
                averagePaceSecPerKm = 298.0,
                maxSpeedMps = 4.25,
                elevationSource = ElevationSource.BAROMETER,
                isCompleted = true,
                notes = "Steady climb through the park, fast descent on return.",
                perceivedEffort = 7,
            ),
            routePoints = route,
            elevationSamples = samples,
            splits = splits,
            unitSystem = UnitSystem.METRIC,
            routeColorMode = RouteColorMode.GRADE,
            mapLayerStyle = MapLayerStyle.TOPO,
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
