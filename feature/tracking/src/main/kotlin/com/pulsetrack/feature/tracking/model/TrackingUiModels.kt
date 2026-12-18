package com.pulsetrack.feature.tracking.model

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.TrackingLap
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
enum class TrackingTab(val label: String) {
    LIVE("Live Track"),
    HISTORY("History"),
}

@Immutable
enum class RouteColorMode(val label: String) {
    SPEED("Speed"),
    GRADE("Grade"),
}

@Immutable
data class PermissionStatus(
    val hasLocationPermission: Boolean = true,
    val hasActivityRecognitionPermission: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val isPermanentlyDenied: Boolean = false,
) {
    val allGranted: Boolean
        get() = hasLocationPermission && hasActivityRecognitionPermission && hasNotificationPermission

    val missingCoreTrackingPermissions: Boolean
        get() = !hasLocationPermission || !hasActivityRecognitionPermission
}

@Immutable
data class TrackingSplit(
    val splitIndex: Int,
    val distanceMeters: Double,
    val isPartial: Boolean,
    val durationMs: Long,
    val paceSecPerUnit: Double,
    val avgSpeedMps: Double,
    val elevationDeltaMeters: Double,
    val isFastest: Boolean = false,
)

@Immutable
data class ElevationSamplePoint(
    val distanceMeters: Double,
    val altitudeMeters: Double,
    val speedMps: Double,
    val gradePercent: Double,
    val elapsedMs: Long,
    val latitude: Double,
    val longitude: Double,
)

@Immutable
data class ReplayMarkerState(
    val progress: Float,
    val isPlaying: Boolean,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double,
    val altitudeMeters: Double,
    val speedMps: Double,
    val gradePercent: Double,
    val elapsedMs: Long,
    val pointIndex: Int,
)

@Immutable
data class TrackingLiveContent(
    val selectedTab: TrackingTab = TrackingTab.LIVE,
    val selectedActivityType: ActivityType = ActivityType.RUNNING,
    val autoTagActivity: Boolean = true,
    val liveMetrics: LiveTrackingMetrics = LiveTrackingMetrics(),
    val maxSpeedMps: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val currentCadenceSpm: Double = 0.0,
    val currentGradePercent: Double = 0.0,
    val laps: ImmutableList<TrackingLap> = persistentListOf(),
    val routeColorMode: RouteColorMode = RouteColorMode.SPEED,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val sensorCapabilities: SensorCapabilities = SensorCapabilities(
        hasBarometer = true,
        hasStepCounter = true,
        hasGps = true,
    ),
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val historyState: UiState<ImmutableList<TrackingSession>> = UiState.Loading,
)

@Immutable
data class SessionDetailData(
    val session: TrackingSession,
    val routePoints: ImmutableList<LocationPoint>,
    val elevationSamples: ImmutableList<ElevationSamplePoint>,
    val splits: ImmutableList<TrackingSplit>,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val routeColorMode: RouteColorMode = RouteColorMode.SPEED,
    val replayProgress: Float = 0f,
    val isReplaying: Boolean = false,
    val replayMarker: ReplayMarkerState? = null,
    val minAltitudeMeters: Double = 0.0,
    val maxAltitudeMeters: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val privacyTrimmedCount: Int = 0,
)

@Immutable
sealed interface TrackingAction {
    data class SelectTab(val tab: TrackingTab) : TrackingAction
    data class SelectActivityType(val activityType: ActivityType) : TrackingAction
    data class ToggleAutoTag(val enabled: Boolean) : TrackingAction
    data class SelectRouteColorMode(val mode: RouteColorMode) : TrackingAction
    data object StartTracking : TrackingAction
    data object PauseTracking : TrackingAction
    data object ResumeTracking : TrackingAction
    data object RecordLap : TrackingAction
    data object StopTracking : TrackingAction
    data class DeleteSession(val sessionId: Long) : TrackingAction
    data class UpdatePermissions(val status: PermissionStatus) : TrackingAction
    data object RetryHistory : TrackingAction
}

@Immutable
sealed interface SessionDetailAction {
    data class SelectRouteColorMode(val mode: RouteColorMode) : SessionDetailAction
    data class ScrubReplay(val progress: Float) : SessionDetailAction
    data object ToggleReplayPlayback : SessionDetailAction
    data object ResetReplay : SessionDetailAction
    data object Retry : SessionDetailAction
}
