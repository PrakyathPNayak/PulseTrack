package com.pulsetrack.feature.tracking.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.SessionDetailRoute
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionDetailAction
import com.pulsetrack.feature.tracking.model.SessionDetailData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val trackingDao: TrackingDao,
    private val privacyZoneDao: PrivacyZoneDao,
    private val userProfileDao: UserProfileDao,
) : ViewModel() {

    val sessionId: Long = runCatching {
        savedStateHandle.toRoute<SessionDetailRoute>().sessionId
    }.getOrElse {
        savedStateHandle.get<Long>("sessionId") ?: 0L
    }

    private val routeColorMode = MutableStateFlow(RouteColorMode.SPEED)
    private val mapLayerStyle = MutableStateFlow(MapLayerStyle.STREETS)
    private val replayProgress = MutableStateFlow(0f)
    private val isReplaying = MutableStateFlow(false)
    private val isDeleted = MutableStateFlow(false)
    private val retryTrigger = MutableStateFlow(0)

    private var replayJob: Job? = null

    private val replayControlFlow = combine(
        routeColorMode,
        mapLayerStyle,
        replayProgress,
        isReplaying,
        isDeleted,
    ) { colorMode, layerStyle, progress, playing, deleted ->
        ReplayControlSnapshot(
            routeColorMode = colorMode,
            mapLayerStyle = layerStyle,
            replayProgress = progress,
            isReplaying = playing,
            isDeleted = deleted,
        )
    }

    private val unitSystemFlow = userProfileDao.observeProfile()
        .map { it?.toModel()?.unitSystem ?: UnitSystem.METRIC }
        .catch { emit(UnitSystem.METRIC) }

    val uiState: StateFlow<UiState<SessionDetailData>> = retryTrigger.flatMapLatest {
        combine(
            trackingDao.observeSessionById(sessionId),
            trackingDao.observeLocationPoints(sessionId),
            privacyZoneDao.observeEnabledZones(),
            unitSystemFlow,
            replayControlFlow,
        ) { sessionEntity, pointEntities, zoneEntities, unitSystem, replay ->
            if (sessionEntity == null) {
                return@combine if (replay.isDeleted) {
                    UiState.Loading
                } else {
                    UiState.Error(
                        message = "Workout session #$sessionId could not be found.",
                        retryable = false,
                    )
                }
            }

            val session = sessionEntity.toModel()
            val rawPoints = pointEntities.map { it.toModel() }
            val enabledZones = zoneEntities.map { it.toModel() }
            val visiblePoints = TelemetryMath.trimRouteForPrivacyZones(rawPoints, enabledZones)
            val trimmedCount = (rawPoints.size - visiblePoints.size).coerceAtLeast(0)

            val elevationSamples = SplitAndReplayCalculator.buildElevationProfile(visiblePoints)
            val splits = SplitAndReplayCalculator.computeSplits(visiblePoints, unitSystem)
            val replayMarker = SplitAndReplayCalculator.resolveReplayMarker(
                samples = elevationSamples,
                progress = replay.replayProgress,
                isPlaying = replay.isReplaying,
            )

            val minAlt = elevationSamples.minOfOrNull { it.altitudeMeters } ?: 0.0
            val maxAlt = elevationSamples.maxOfOrNull { it.altitudeMeters } ?: 0.0
            val activeSeconds = session.activeDurationMs / 1000.0
            val avgSpeedMps = if (activeSeconds > 0.0 && session.distanceMeters > 0.0) {
                session.distanceMeters / activeSeconds
            } else {
                0.0
            }

            UiState.Success(
                SessionDetailData(
                    session = session,
                    routePoints = visiblePoints.toImmutableList(),
                    elevationSamples = elevationSamples,
                    splits = splits,
                    unitSystem = unitSystem,
                    routeColorMode = replay.routeColorMode,
                    mapLayerStyle = replay.mapLayerStyle,
                    replayProgress = replay.replayProgress,
                    isReplaying = replay.isReplaying,
                    replayMarker = replayMarker,
                    minAltitudeMeters = minAlt,
                    maxAltitudeMeters = maxAlt,
                    averageSpeedMps = avgSpeedMps,
                    privacyTrimmedCount = trimmedCount,
                    isDeleted = replay.isDeleted,
                ),
            )
        }
            .onStart { emit(UiState.Loading) }
            .catch { throwable ->
                emit(
                    UiState.Error(
                        message = throwable.message ?: "Unable to load workout details.",
                        retryable = true,
                    ),
                )
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UiState.Loading,
    )

    fun onAction(action: SessionDetailAction) {
        when (action) {
            is SessionDetailAction.SelectRouteColorMode -> {
                routeColorMode.value = action.mode
            }

            is SessionDetailAction.SelectMapLayerStyle -> {
                mapLayerStyle.value = action.style
            }

            is SessionDetailAction.ScrubReplay -> {
                pauseReplay()
                replayProgress.value = action.progress.coerceIn(0f, 1f)
            }

            SessionDetailAction.ToggleReplayPlayback -> {
                if (isReplaying.value) {
                    pauseReplay()
                } else {
                    startReplay()
                }
            }

            SessionDetailAction.ResetReplay -> {
                pauseReplay()
                replayProgress.value = 0f
            }

            is SessionDetailAction.UpdateSessionMetadata -> {
                val cleanTitle = action.title.trim()
                val cleanNotes = action.notes.trim()
                val clampedRpe = action.perceivedEffort?.coerceIn(1, 10)
                viewModelScope.launch {
                    runCatching {
                        trackingDao.updateSessionMetadata(
                            sessionId = sessionId,
                            title = cleanTitle,
                            activityType = action.activityType.name,
                            notes = cleanNotes,
                            perceivedEffort = clampedRpe,
                        )
                    }
                }
            }

            SessionDetailAction.DeleteSession -> {
                pauseReplay()
                isDeleted.value = true
                viewModelScope.launch {
                    val result = runCatching {
                        trackingDao.deleteSession(sessionId)
                    }
                    if (result.isFailure) {
                        isDeleted.value = false
                    }
                }
            }

            SessionDetailAction.Retry -> {
                retryTrigger.value += 1
            }
        }
    }

    private fun startReplay() {
        val currentState = uiState.value as? UiState.Success ?: return
        if (currentState.data.elevationSamples.size < 2) return

        if (replayProgress.value >= 0.995f) {
            replayProgress.value = 0f
        }

        isReplaying.value = true
        replayJob?.cancel()
        replayJob = viewModelScope.launch {
            while (isActive && isReplaying.value) {
                delay(REPLAY_FRAME_DELAY_MS)
                val next = (replayProgress.value + REPLAY_STEP).coerceAtMost(1f)
                replayProgress.value = next
                if (next >= 1f) {
                    isReplaying.value = false
                    break
                }
            }
        }
    }

    private fun pauseReplay() {
        isReplaying.value = false
        replayJob?.cancel()
        replayJob = null
    }

    override fun onCleared() {
        pauseReplay()
        super.onCleared()
    }

    private data class ReplayControlSnapshot(
        val routeColorMode: RouteColorMode,
        val mapLayerStyle: MapLayerStyle,
        val replayProgress: Float,
        val isReplaying: Boolean,
        val isDeleted: Boolean,
    )

    companion object {
        const val REPLAY_FRAME_DELAY_MS = 50L
        const val REPLAY_STEP = 0.01f
    }
}
