package com.pulsetrack.feature.tracking.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.TrackingLap
import com.pulsetrack.core.sensors.TrackingSessionManager
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.service.TrackingServiceController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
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
    private val autoTagActivity = MutableStateFlow(true)
    private val routeColorMode = MutableStateFlow(RouteColorMode.SPEED)
    private val permissionStatus = MutableStateFlow(PermissionStatus())
    private val historyRetryTrigger = MutableStateFlow(0)

    private val historyStateFlow: Flow<UiState<ImmutableList<TrackingSession>>> =
        historyRetryTrigger.flatMapLatest {
            trackingDao.observeAllSessions()
                .map<List<com.pulsetrack.core.database.entity.TrackingSessionEntity>, UiState<ImmutableList<TrackingSession>>> { entities ->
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

    private val unitSystemFlow: Flow<UnitSystem> = userProfileDao.observeProfile()
        .map { entity -> entity?.toModel()?.unitSystem ?: UnitSystem.METRIC }
        .catch { emit(UnitSystem.METRIC) }

    private val liveTelemetryFlow: Flow<LiveTelemetrySnapshot> = combine(
        trackingSessionManager.liveMetrics,
        trackingSessionManager.laps,
        trackingSessionManager.sensorCapabilities,
        trackingSessionManager.currentCadenceSpm,
        combine(
            trackingSessionManager.currentGradePercent,
            trackingSessionManager.maxSpeedMps,
            ::Pair,
        ),
    ) { metrics, laps, capabilities, cadence, (grade, maxSpeed) ->
        LiveTelemetrySnapshot(
            metrics = metrics,
            laps = laps.toImmutableList(),
            capabilities = capabilities,
            cadenceSpm = cadence,
            gradePercent = grade,
            maxSpeedMps = maxSpeed,
        )
    }

    private val uiControlsFlow: Flow<UiControlSnapshot> = combine(
        selectedTab,
        selectedActivityType,
        autoTagActivity,
        routeColorMode,
        permissionStatus,
    ) { tab, activity, autoTag, colorMode, permissions ->
        UiControlSnapshot(
            tab = tab,
            activityType = activity,
            autoTag = autoTag,
            colorMode = colorMode,
            permissions = permissions,
        )
    }

    val uiState: StateFlow<TrackingLiveContent> = combine(
        uiControlsFlow,
        liveTelemetryFlow,
        unitSystemFlow,
        historyStateFlow,
    ) { controls, telemetry, unitSystem, historyState ->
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

        TrackingLiveContent(
            selectedTab = controls.tab,
            selectedActivityType = effectiveActivity,
            autoTagActivity = controls.autoTag,
            liveMetrics = metrics,
            maxSpeedMps = telemetry.maxSpeedMps,
            averageSpeedMps = avgSpeedMps,
            currentCadenceSpm = telemetry.cadenceSpm,
            currentGradePercent = telemetry.gradePercent,
            laps = telemetry.laps,
            routeColorMode = controls.colorMode,
            unitSystem = unitSystem,
            sensorCapabilities = telemetry.capabilities,
            permissionStatus = controls.permissions,
            historyState = historyState,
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

            is TrackingAction.ToggleAutoTag -> {
                autoTagActivity.value = action.enabled
            }

            is TrackingAction.SelectRouteColorMode -> {
                routeColorMode.value = action.mode
            }

            TrackingAction.StartTracking -> {
                trackingSessionManager.refreshCapabilities()
                serviceController.start(
                    activityType = selectedActivityType.value,
                    autoTagActivity = autoTagActivity.value,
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

            is TrackingAction.DeleteSession -> {
                viewModelScope.launch {
                    runCatching {
                        trackingDao.deleteLocationPointsForSession(action.sessionId)
                        trackingDao.deleteSession(action.sessionId)
                    }
                }
            }

            is TrackingAction.UpdatePermissions -> {
                permissionStatus.value = action.status
                trackingSessionManager.refreshCapabilities()
            }

            TrackingAction.RetryHistory -> {
                historyRetryTrigger.value += 1
            }
        }
    }

    private data class LiveTelemetrySnapshot(
        val metrics: LiveTrackingMetrics,
        val laps: ImmutableList<TrackingLap>,
        val capabilities: SensorCapabilities,
        val cadenceSpm: Double,
        val gradePercent: Double,
        val maxSpeedMps: Double,
    )

    private data class UiControlSnapshot(
        val tab: TrackingTab,
        val activityType: ActivityType,
        val autoTag: Boolean,
        val colorMode: RouteColorMode,
        val permissions: PermissionStatus,
    )
}
