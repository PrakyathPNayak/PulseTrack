package com.pulsetrack.feature.tracking.model

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.PendingSessionDraft
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingLap
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.GpsSignalInfo
import com.pulsetrack.core.sensors.SensorCapabilities
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

@Immutable
enum class TrackingTab(val label: String) {
    LIVE("Record"),
    EXPLORE("Explore"),
    HISTORY("History"),
}

@Immutable
enum class RouteColorMode(val label: String) {
    SPEED("Speed"),
    GRADE("Grade"),
}

@Immutable
enum class ExploreTimeframe(val label: String) {
    TODAY("Today"),
    SEVEN_DAYS("7 Days"),
    THIRTY_DAYS("30 Days"),
    ALL_TIME("All Time"),
}

@Immutable
enum class SessionKindFilter(val label: String) {
    ALL("All"),
    ACTIVITY("Activities"),
    LOCATION_HISTORY("History"),
}

@Immutable
enum class ExploreOverlayMode(val label: String) {
    ALL_PATHS("All Paths"),
    HEATMAP("Heatmap"),
}

@Immutable
enum class ExplorePathColorMode(val label: String) {
    ACTIVITY("Activity"),
    SPEED("Speed"),
    GRADE("Grade"),
}

@Immutable
data class PermissionStatus(
    val hasLocationPermission: Boolean = true,
    val hasFineLocationPermission: Boolean = hasLocationPermission,
    val isSystemLocationEnabled: Boolean = true,
    val hasActivityRecognitionPermission: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val isPermanentlyDenied: Boolean = false,
) {
    val allGranted: Boolean
        get() = hasLocationPermission &&
            hasFineLocationPermission &&
            isSystemLocationEnabled &&
            hasActivityRecognitionPermission &&
            hasNotificationPermission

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
data class HistoricalRoutePath(
    val session: TrackingSession,
    val points: ImmutableList<LocationPoint>,
)

@Immutable
data class HeatmapCell(
    val latitude: Double,
    val longitude: Double,
    val hitCount: Int,
    val intensity: Float,
)

@Immutable
data class HistoryAggregateStats(
    val totalSessions: Int = 0,
    val totalDistanceMeters: Double = 0.0,
    val totalElevationGainMeters: Double = 0.0,
    val totalMovingDurationMs: Long = 0L,
    val exploredCellCount: Int = 0,
)

@Immutable
data class ExploreMapState(
    val timeframe: ExploreTimeframe = ExploreTimeframe.THIRTY_DAYS,
    val sessionKindFilter: SessionKindFilter = SessionKindFilter.ALL,
    val activityFilter: ActivityType? = null,
    val overlayMode: ExploreOverlayMode = ExploreOverlayMode.ALL_PATHS,
    val pathColorMode: ExplorePathColorMode = ExplorePathColorMode.ACTIVITY,
    val paths: ImmutableList<HistoricalRoutePath> = persistentListOf(),
    val heatmapCells: ImmutableList<HeatmapCell> = persistentListOf(),
    val selectedSessionId: Long? = null,
    val stats: HistoryAggregateStats = HistoryAggregateStats(),
)

@Immutable
data class TrackingLiveContent(
    val selectedTab: TrackingTab = TrackingTab.LIVE,
    val selectedActivityType: ActivityType = ActivityType.RUNNING,
    val selectedSessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
    val autoTagActivity: Boolean = true,
    val liveMetrics: LiveTrackingMetrics = LiveTrackingMetrics(),
    val maxSpeedMps: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val currentCadenceSpm: Double = 0.0,
    val currentGradePercent: Double = 0.0,
    val laps: ImmutableList<TrackingLap> = persistentListOf(),
    val routeColorMode: RouteColorMode = RouteColorMode.SPEED,
    val mapLayerStyle: MapLayerStyle = MapLayerStyle.STREETS,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val sensorCapabilities: SensorCapabilities = SensorCapabilities(
        hasBarometer = true,
        hasStepCounter = true,
        hasGps = true,
    ),
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val historyState: UiState<ImmutableList<TrackingSession>> = UiState.Loading,
    val historyKindFilter: SessionKindFilter = SessionKindFilter.ALL,
    val historyActivityFilter: ActivityType? = null,
    val routePointsBySession: ImmutableMap<Long, ImmutableList<LocationPoint>> = persistentMapOf(),
    val exploreState: ExploreMapState = ExploreMapState(),
    val pendingDraft: PendingSessionDraft? = null,
    val lastSavedSessionId: Long? = null,
    val previewLocation: LocationPoint? = null,
    val gpsSignal: GpsSignalInfo = GpsSignalInfo(),
)

@Immutable
data class SessionDetailData(
    val session: TrackingSession,
    val routePoints: ImmutableList<LocationPoint>,
    val elevationSamples: ImmutableList<ElevationSamplePoint>,
    val splits: ImmutableList<TrackingSplit>,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val routeColorMode: RouteColorMode = RouteColorMode.SPEED,
    val mapLayerStyle: MapLayerStyle = MapLayerStyle.STREETS,
    val replayProgress: Float = 0f,
    val isReplaying: Boolean = false,
    val replayMarker: ReplayMarkerState? = null,
    val minAltitudeMeters: Double = 0.0,
    val maxAltitudeMeters: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val privacyTrimmedCount: Int = 0,
    val isDeleted: Boolean = false,
)

@Immutable
sealed interface TrackingAction {
    data class SelectTab(val tab: TrackingTab) : TrackingAction
    data class SelectActivityType(val activityType: ActivityType) : TrackingAction
    data class SelectSessionKind(val sessionKind: SessionKind) : TrackingAction
    data class ToggleAutoTag(val enabled: Boolean) : TrackingAction
    data class ToggleAutoPause(val enabled: Boolean) : TrackingAction
    data class SelectRouteColorMode(val mode: RouteColorMode) : TrackingAction
    data class SelectMapLayerStyle(val style: MapLayerStyle) : TrackingAction
    data object StartTracking : TrackingAction
    data object PauseTracking : TrackingAction
    data object ResumeTracking : TrackingAction
    data object RecordLap : TrackingAction
    data object StopTracking : TrackingAction
    data object FinishForReview : TrackingAction
    data class SavePendingDraft(
        val title: String,
        val activityType: ActivityType,
        val notes: String,
        val perceivedEffort: Int?,
        val applyPrivacyTrimOnSave: Boolean = false,
    ) : TrackingAction

    data object DiscardPendingDraft : TrackingAction
    data object ConsumeSavedSessionNavigation : TrackingAction
    data class SelectExploreTimeframe(val timeframe: ExploreTimeframe) : TrackingAction
    data class SelectExploreKindFilter(val filter: SessionKindFilter) : TrackingAction
    data class SelectExploreActivityFilter(val activityType: ActivityType?) : TrackingAction
    data class SelectExploreOverlayMode(val mode: ExploreOverlayMode) : TrackingAction
    data class SelectExplorePathColorMode(val mode: ExplorePathColorMode) : TrackingAction
    data class SelectExploreSession(val sessionId: Long?) : TrackingAction
    data class SelectHistoryKindFilter(val filter: SessionKindFilter) : TrackingAction
    data class SelectHistoryActivityFilter(val activityType: ActivityType?) : TrackingAction
    data class DeleteSession(val sessionId: Long) : TrackingAction
    data class UpdatePermissions(val status: PermissionStatus) : TrackingAction
    data object RefreshLocation : TrackingAction
    data object RefreshLocationUpdates : TrackingAction
    data object RetryHistory : TrackingAction
}

@Immutable
sealed interface SessionDetailAction {
    data class SelectRouteColorMode(val mode: RouteColorMode) : SessionDetailAction
    data class SelectMapLayerStyle(val style: MapLayerStyle) : SessionDetailAction
    data class ScrubReplay(val progress: Float) : SessionDetailAction
    data object ToggleReplayPlayback : SessionDetailAction
    data object ResetReplay : SessionDetailAction
    data class UpdateSessionMetadata(
        val title: String,
        val activityType: ActivityType,
        val notes: String,
        val perceivedEffort: Int?,
    ) : SessionDetailAction

    data object DeleteSession : SessionDetailAction
    data object Retry : SessionDetailAction
}
