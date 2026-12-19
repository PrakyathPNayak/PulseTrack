package com.pulsetrack.feature.tracking.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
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
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.TrackingSessionManager
import com.pulsetrack.feature.tracking.domain.LocationHistoryAnalyzer
import com.pulsetrack.feature.tracking.model.ExploreMapState
import com.pulsetrack.feature.tracking.model.ExploreOverlayMode
import com.pulsetrack.feature.tracking.model.ExplorePathColorMode
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionKindFilter
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.service.TrackingServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrackingViewModel @Inject constructor(
    private val trackingSessionManager: TrackingSessionManager,
    private val trackingDao: TrackingDao,
    private val userProfileDao: UserProfileDao,
    private val serviceController: TrackingServiceController,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(TrackingTab.LIVE)
    private val selectedActivityType = MutableStateFlow(ActivityType.RUNNING)
    private val selectedSessionKind = MutableStateFlow(SessionKind.ACTIVITY_SESSION)
    private val autoTagActivity = MutableStateFlow(true)
    private val routeColorMode = MutableStateFlow(RouteColorMode.SPEED)
    private val mapLayerStyle = MutableStateFlow(MapLayerStyle.STREETS)
    private val permissionStatus = MutableStateFlow(PermissionStatus())
    private val historyRetryTrigger = MutableStateFlow(0)
    private val historyKindFilter = MutableStateFlow(SessionKindFilter.ALL)
    private val historyActivityFilter = MutableStateFlow<ActivityType?>(null)
    private val lastSavedSessionId = MutableStateFlow<Long?>(null)

    private val exploreTimeframe = MutableStateFlow(ExploreTimeframe.THIRTY_DAYS)
    private val exploreKindFilter = MutableStateFlow(SessionKindFilter.ALL)
    private val exploreActivityFilter = MutableStateFlow<ActivityType?>(null)
    private val exploreOverlayMode = MutableStateFlow(ExploreOverlayMode.ALL_PATHS)
    private val explorePathColorMode = MutableStateFlow(ExplorePathColorMode.ACTIVITY)
    private val exploreSelectedSessionId = MutableStateFlow<Long?>(null)

    private val historyStateFlow: Flow<UiState<ImmutableList<TrackingSession>>> =
        historyRetryTrigger.flatMapLatest {
            trackingDao.observeAllSessions()
                .map<List<TrackingSessionEntity>, UiState<ImmutableList<TrackingSession>>> { entities ->
                    UiState.Success(
                        entities
                            .filter { it.isCompleted }
                            .map { it.toModel() }
                            .toImmutableList(),
                    )
                }
                .onStart { emit(UiState.Loading) }
                .catch { throwable ->
                    emit(
                        UiState.Error(
                            message = throwable.message ?: "Unable to load tracking history.",
                            retryable = true,
                        ),
                    )
                }
        }

    private val allRoutePointsFlow: Flow<ImmutableMap<Long, ImmutableList<LocationPoint>>> =
        trackingDao.observeAllLocationPoints()
            .map { entities -> groupPointsBySession(entities) }
            .catch { emit(persistentMapOf()) }

    private val exploreRawDataFlow: Flow<Pair<List<TrackingSession>, Map<Long, List<LocationPoint>>>> =
        exploreTimeframe.flatMapLatest { timeframe ->
            val nowMs = System.currentTimeMillis()
            if (timeframe == ExploreTimeframe.ALL_TIME) {
                combine(
                    trackingDao.observeAllSessions(),
                    trackingDao.observeAllLocationPoints(),
                ) { sessions, points ->
                    sessions.filter { it.isCompleted }.map { it.toModel() } to
                        points.map { it.toModel() }.groupBy { it.sessionId }
                }
            } else {
                val (startMs, endMs) = LocationHistoryAnalyzer.timeframeRangeEpochMs(timeframe, nowMs)
                combine(
                    trackingDao.observeSessionsInRange(startMs, endMs),
                    trackingDao.observeLocationPointsInRange(startMs, endMs),
                ) { sessions, points ->
                    sessions.filter { it.isCompleted }.map { it.toModel() } to
                        points.map { it.toModel() }.groupBy { it.sessionId }
                }
            }.catch { emit(emptyList<TrackingSession>() to emptyMap()) }
        }

    private val exploreFilterFlow: Flow<ExploreFilterSnapshot> = combine(
        exploreTimeframe,
        exploreKindFilter,
        exploreActivityFilter,
        combine(
            exploreOverlayMode,
            explorePathColorMode,
            exploreSelectedSessionId,
            ::Triple,
        ),
    ) { timeframe, kindFilter, activityFilter, (overlayMode, pathColorMode, selectedId) ->
        ExploreFilterSnapshot(
            timeframe = timeframe,
            sessionKindFilter = kindFilter,
            activityFilter = activityFilter,
            overlayMode = overlayMode,
            pathColorMode = pathColorMode,
            selectedSessionId = selectedId,
        )
    }

    private val exploreStateFlow: Flow<ExploreMapState> = combine(
        exploreRawDataFlow,
        exploreFilterFlow,
    ) { (sessions, pointsBySession), filters ->
        val filteredSessions = LocationHistoryAnalyzer.filterSessions(
            sessions = sessions,
            timeframe = filters.timeframe,
            sessionKindFilter = filters.sessionKindFilter,
            activityFilter = filters.activityFilter,
        )
        val paths = LocationHistoryAnalyzer.buildExplorePaths(filteredSessions, pointsBySession)
        val heatmapCells = LocationHistoryAnalyzer.computeHeatmapCells(paths)
        val stats = LocationHistoryAnalyzer.computeAggregateStats(
            sessions = filteredSessions,
            exploredCellCount = heatmapCells.size,
        )
        val effectiveSelectedId = filters.selectedSessionId?.takeIf { sel ->
            filteredSessions.any { it.id == sel }
        }
        ExploreMapState(
            timeframe = filters.timeframe,
            sessionKindFilter = filters.sessionKindFilter,
            activityFilter = filters.activityFilter,
            overlayMode = filters.overlayMode,
            pathColorMode = filters.pathColorMode,
            paths = paths,
            heatmapCells = heatmapCells,
            selectedSessionId = effectiveSelectedId,
            stats = stats,
        )
    }

    private val unitSystemFlow: Flow<UnitSystem> = userProfileDao.observeProfile()
        .map { entity -> entity?.toModel()?.unitSystem ?: UnitSystem.METRIC }
        .catch { emit(UnitSystem.METRIC) }

    private val liveTelemetryFlow: Flow<LiveTelemetrySnapshot> = combine(
        trackingSessionManager.liveMetrics,
        trackingSessionManager.laps,
        trackingSessionManager.sensorCapabilities,
        trackingSessionManager.currentCadenceSpm,
        combine(
            combine(
                trackingSessionManager.currentGradePercent,
                trackingSessionManager.maxSpeedMps,
                trackingSessionManager.pendingDraft,
                ::Triple,
            ),
            trackingSessionManager.previewLocation,
            trackingSessionManager.gpsSignal,
            ::Triple,
        ),
    ) { metrics, laps, capabilities, cadence, (extra, previewLoc, gpsSignal) ->
        val (grade, maxSpeed, draft) = extra
        LiveTelemetrySnapshot(
            metrics = metrics,
            laps = laps.toImmutableList(),
            capabilities = capabilities,
            cadenceSpm = cadence,
            gradePercent = grade,
            maxSpeedMps = maxSpeed,
            pendingDraft = draft,
            previewLocation = previewLoc,
            gpsSignal = gpsSignal,
        )
    }

    private val uiControlsFlow: Flow<UiControlSnapshot> = combine(
        combine(selectedTab, selectedActivityType, selectedSessionKind, ::Triple),
        combine(autoTagActivity, routeColorMode, mapLayerStyle, ::Triple),
        combine(historyKindFilter, historyActivityFilter, lastSavedSessionId, ::Triple),
        permissionStatus,
    ) { (tab, activity, kind), (autoTag, colorMode, layerStyle), (histKind, histAct, savedId), permissions ->
        UiControlSnapshot(
            tab = tab,
            activityType = activity,
            sessionKind = kind,
            autoTag = autoTag,
            colorMode = colorMode,
            mapLayerStyle = layerStyle,
            historyKindFilter = histKind,
            historyActivityFilter = histAct,
            lastSavedSessionId = savedId,
            permissions = permissions,
        )
    }

    val uiState: StateFlow<TrackingLiveContent> = combine(
        uiControlsFlow,
        liveTelemetryFlow,
        unitSystemFlow,
        combine(historyStateFlow, allRoutePointsFlow, exploreStateFlow, ::Triple),
    ) { controls, telemetry, unitSystem, (historyState, routePointsBySession, exploreState) ->
        val metrics = telemetry.metrics
        val activeSeconds = metrics.elapsedActiveMs / 1000.0
        val avgSpeedMps = if (activeSeconds > 0.0 && metrics.distanceMeters > 0.0) {
            metrics.distanceMeters / activeSeconds
        } else {
            0.0
        }
        val effectiveActivity = if (metrics.status == TrackingStatus.IDLE) {
            controls.activityType
        } else {
            metrics.activityType
        }
        val effectiveKind = if (metrics.status == TrackingStatus.IDLE) {
            controls.sessionKind
        } else {
            metrics.sessionKind
        }

        TrackingLiveContent(
            selectedTab = controls.tab,
            selectedActivityType = effectiveActivity,
            selectedSessionKind = effectiveKind,
            autoTagActivity = controls.autoTag,
            liveMetrics = metrics,
            maxSpeedMps = telemetry.maxSpeedMps,
            averageSpeedMps = avgSpeedMps,
            currentCadenceSpm = telemetry.cadenceSpm,
            currentGradePercent = telemetry.gradePercent,
            laps = telemetry.laps,
            routeColorMode = controls.colorMode,
            mapLayerStyle = controls.mapLayerStyle,
            unitSystem = unitSystem,
            sensorCapabilities = telemetry.capabilities,
            permissionStatus = controls.permissions,
            historyState = historyState,
            historyKindFilter = controls.historyKindFilter,
            historyActivityFilter = controls.historyActivityFilter,
            routePointsBySession = routePointsBySession,
            exploreState = exploreState,
            pendingDraft = telemetry.pendingDraft,
            lastSavedSessionId = controls.lastSavedSessionId,
            previewLocation = telemetry.previewLocation,
            gpsSignal = telemetry.gpsSignal,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TrackingLiveContent(
            sensorCapabilities = trackingSessionManager.sensorCapabilities.value,
        ),
    )

    fun onAction(action: TrackingAction) {
        when (action) {
            is TrackingAction.SelectTab -> {
                selectedTab.value = action.tab
            }

            is TrackingAction.SelectActivityType -> {
                selectedActivityType.value = action.activityType
            }

            is TrackingAction.SelectSessionKind -> {
                selectedSessionKind.value = action.sessionKind
            }

            is TrackingAction.ToggleAutoTag -> {
                autoTagActivity.value = action.enabled
            }

            is TrackingAction.ToggleAutoPause -> {
                trackingSessionManager.setAutoPauseEnabled(action.enabled)
            }

            is TrackingAction.SelectRouteColorMode -> {
                routeColorMode.value = action.mode
            }

            is TrackingAction.SelectMapLayerStyle -> {
                mapLayerStyle.value = action.style
            }

            TrackingAction.StartTracking -> {
                trackingSessionManager.refreshCapabilities()
                serviceController.start(
                    activityType = selectedActivityType.value,
                    autoTagActivity = autoTagActivity.value,
                    sessionKind = selectedSessionKind.value,
                )
            }

            TrackingAction.PauseTracking -> {
                serviceController.pause()
            }

            TrackingAction.ResumeTracking -> {
                serviceController.resume()
            }

            TrackingAction.RecordLap -> {
                serviceController.lap()
            }

            TrackingAction.StopTracking -> {
                serviceController.stop()
            }

            TrackingAction.FinishForReview -> {
                serviceController.finishForReview()
            }

            is TrackingAction.SavePendingDraft -> {
                viewModelScope.launch {
                    val savedId = trackingSessionManager.commitPendingDraft(
                        title = action.title,
                        activityType = action.activityType,
                        notes = action.notes,
                        perceivedEffort = action.perceivedEffort,
                        applyPrivacyTrimOnSave = action.applyPrivacyTrimOnSave,
                    )
                    if (savedId != null && savedId > 0L) {
                        lastSavedSessionId.value = savedId
                    }
                }
            }

            TrackingAction.DiscardPendingDraft -> {
                trackingSessionManager.discardPendingDraft()
            }

            TrackingAction.ConsumeSavedSessionNavigation -> {
                lastSavedSessionId.value = null
            }

            is TrackingAction.SelectExploreTimeframe -> {
                exploreTimeframe.value = action.timeframe
            }

            is TrackingAction.SelectExploreKindFilter -> {
                exploreKindFilter.value = action.filter
            }

            is TrackingAction.SelectExploreActivityFilter -> {
                exploreActivityFilter.value = action.activityType
            }

            is TrackingAction.SelectExploreOverlayMode -> {
                exploreOverlayMode.value = action.mode
            }

            is TrackingAction.SelectExplorePathColorMode -> {
                explorePathColorMode.value = action.mode
            }

            is TrackingAction.SelectExploreSession -> {
                exploreSelectedSessionId.value = action.sessionId
            }

            is TrackingAction.SelectHistoryKindFilter -> {
                historyKindFilter.value = action.filter
            }

            is TrackingAction.SelectHistoryActivityFilter -> {
                historyActivityFilter.value = action.activityType
            }

            is TrackingAction.DeleteSession -> {
                viewModelScope.launch {
                    runCatching {
                        trackingDao.deleteLocationPointsForSession(action.sessionId)
                        trackingDao.deleteSession(action.sessionId)
                    }
                }
            }

            is TrackingAction.UpdatePermissions -> {
                val prev = permissionStatus.value
                permissionStatus.value = action.status
                trackingSessionManager.refreshCapabilities()
                trackingSessionManager.setLocationContext(
                    hasLocationPermission = action.status.hasLocationPermission,
                    hasFineLocationPermission = action.status.hasFineLocationPermission,
                    isSystemLocationEnabled = action.status.isSystemLocationEnabled,
                )
                val status = trackingSessionManager.liveMetrics.value.status
                val upgradedLocation = (!prev.hasLocationPermission && action.status.hasLocationPermission) ||
                    (!prev.hasFineLocationPermission && action.status.hasFineLocationPermission) ||
                    (!prev.isSystemLocationEnabled && action.status.isSystemLocationEnabled)
                if (action.status.hasLocationPermission && action.status.isSystemLocationEnabled) {
                    if (status == TrackingStatus.ACTIVE || status == TrackingStatus.PAUSED) {
                        if (upgradedLocation) {
                            serviceController.refreshLocationUpdates()
                        }
                    } else {
                        serviceController.refreshCurrentLocation()
                    }
                }
            }

            TrackingAction.RefreshLocation -> {
                serviceController.refreshCurrentLocation()
            }

            TrackingAction.RefreshLocationUpdates -> {
                serviceController.refreshLocationUpdates()
            }

            TrackingAction.RetryHistory -> {
                historyRetryTrigger.value += 1
            }
        }
    }

    private fun groupPointsBySession(
        entities: List<LocationPointEntity>,
    ): ImmutableMap<Long, ImmutableList<LocationPoint>> {
        if (entities.isEmpty()) return persistentMapOf()
        return entities
            .map { it.toModel() }
            .groupBy { it.sessionId }
            .mapValues { (_, list) -> list.toImmutableList() }
            .toImmutableMap()
    }

    private data class ExploreFilterSnapshot(
        val timeframe: ExploreTimeframe,
        val sessionKindFilter: SessionKindFilter,
        val activityFilter: ActivityType?,
        val overlayMode: ExploreOverlayMode,
        val pathColorMode: ExplorePathColorMode,
        val selectedSessionId: Long?,
    )

    private data class LiveTelemetrySnapshot(
        val metrics: LiveTrackingMetrics,
        val laps: ImmutableList<TrackingLap>,
        val capabilities: SensorCapabilities,
        val cadenceSpm: Double,
        val gradePercent: Double,
        val maxSpeedMps: Double,
        val pendingDraft: PendingSessionDraft?,
        val previewLocation: LocationPoint?,
        val gpsSignal: GpsSignalInfo,
    )

    private data class UiControlSnapshot(
        val tab: TrackingTab,
        val activityType: ActivityType,
        val sessionKind: SessionKind,
        val autoTag: Boolean,
        val colorMode: RouteColorMode,
        val mapLayerStyle: MapLayerStyle,
        val historyKindFilter: SessionKindFilter,
        val historyActivityFilter: ActivityType?,
        val lastSavedSessionId: Long?,
        val permissions: PermissionStatus,
    )
}
