package com.pulsetrack.core.sensors

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import com.pulsetrack.core.biometrics.StrideCalculator
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.PendingSessionDraft
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingSession
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

/**
 * Application-scoped singleton coordinating live workout sensor fusion,
 * Strava-style pending review drafts, passive overall location history,
 * Room session/route persistence, and automatic stride-length calibration.
 */
@Singleton
class TrackingSessionManager @Inject constructor(
    private val clock: Clock,
    private val capabilitiesProvider: SensorCapabilitiesProvider,
    private val trackingDao: TrackingDao,
    private val userProfileDao: UserProfileDao,
    private val preferencesDataStore: DataStore<Preferences>,
    private val privacyZoneDao: PrivacyZoneDao,
) {
    private val lock = Any()
    private val stateMachine = TrackingStateMachine(clock = clock)

    private val _liveMetrics = MutableStateFlow(LiveTrackingMetrics())
    val liveMetrics: StateFlow<LiveTrackingMetrics> = _liveMetrics.asStateFlow()

    private val _laps = MutableStateFlow<List<TrackingLap>>(emptyList())
    val laps: StateFlow<List<TrackingLap>> = _laps.asStateFlow()

    private val _sensorCapabilities = MutableStateFlow(capabilitiesProvider.getCapabilities())
    val sensorCapabilities: StateFlow<SensorCapabilities> = _sensorCapabilities.asStateFlow()

    private val _currentCadenceSpm = MutableStateFlow(0.0)
    val currentCadenceSpm: StateFlow<Double> = _currentCadenceSpm.asStateFlow()

    private val _currentGradePercent = MutableStateFlow(0.0)
    val currentGradePercent: StateFlow<Double> = _currentGradePercent.asStateFlow()

    private val _maxSpeedMps = MutableStateFlow(0.0)
    val maxSpeedMps: StateFlow<Double> = _maxSpeedMps.asStateFlow()

    private val _pendingDraft = MutableStateFlow<PendingSessionDraft?>(null)
    val pendingDraft: StateFlow<PendingSessionDraft?> = _pendingDraft.asStateFlow()

    private val _isPassiveHistoryEnabled = MutableStateFlow(false)
    val isPassiveHistoryEnabled: StateFlow<Boolean> = _isPassiveHistoryEnabled.asStateFlow()

    private val _previewLocation = MutableStateFlow<LocationPoint?>(null)
    val previewLocation: StateFlow<LocationPoint?> = _previewLocation.asStateFlow()

    private val _gpsSignal = MutableStateFlow(GpsSignalInfo())
    val gpsSignal: StateFlow<GpsSignalInfo> = _gpsSignal.asStateFlow()

    @Volatile
    private var lastHasLocationPermission: Boolean = true

    @Volatile
    private var lastHasFineLocationPermission: Boolean = true

    @Volatile
    private var lastIsSystemLocationEnabled: Boolean = true

    fun refreshCapabilities(): SensorCapabilities {
        val capabilities = capabilitiesProvider.getCapabilities()
        _sensorCapabilities.value = capabilities
        synchronized(lock) {
            stateMachine.onBarometerAvailabilityChanged(capabilities.hasBarometer)
        }
        return capabilities
    }

    fun observeCalibratedStrideCm(): Flow<Double?> =
        preferencesDataStore.data.map { prefs -> prefs[KEY_CALIBRATED_STRIDE_CM] }

    fun setAutoPauseEnabled(enabled: Boolean) {
        synchronized(lock) {
            stateMachine.setAutoPauseEnabled(enabled)
            publishLockedState()
        }
    }

    fun setPassiveHistoryEnabled(enabled: Boolean) {
        _isPassiveHistoryEnabled.value = enabled
    }

    fun setLocationContext(
        hasLocationPermission: Boolean,
        hasFineLocationPermission: Boolean,
        isSystemLocationEnabled: Boolean,
    ) {
        lastHasLocationPermission = hasLocationPermission
        lastHasFineLocationPermission = hasFineLocationPermission
        lastIsSystemLocationEnabled = isSystemLocationEnabled
        synchronized(lock) {
            stateMachine.setLocationPermissionMode(hasFineLocationPermission)
        }
        val current = _gpsSignal.value
        when {
            !hasLocationPermission -> {
                _gpsSignal.value = classifyGpsSignal(
                    accuracyMeters = null,
                    provider = null,
                    timestampEpochMs = null,
                    hasLocationPermission = false,
                    hasFineLocationPermission = false,
                    isSystemLocationEnabled = isSystemLocationEnabled,
                )
            }
            !isSystemLocationEnabled -> {
                _gpsSignal.value = classifyGpsSignal(
                    accuracyMeters = null,
                    provider = null,
                    timestampEpochMs = null,
                    hasLocationPermission = true,
                    hasFineLocationPermission = hasFineLocationPermission,
                    isSystemLocationEnabled = false,
                    errorMessage = "Location services are turned off in system settings",
                )
            }
            current.state == GpsSignalState.UNKNOWN ||
                current.state == GpsSignalState.DISABLED ||
                current.state == GpsSignalState.PERMISSION_DENIED -> {
                _gpsSignal.value = classifyGpsSignal(
                    accuracyMeters = null,
                    provider = null,
                    timestampEpochMs = null,
                    hasLocationPermission = true,
                    hasFineLocationPermission = hasFineLocationPermission,
                    isSystemLocationEnabled = true,
                )
            }
            current.lastFixAccuracyMeters != null -> {
                _gpsSignal.value = classifyGpsSignal(
                    accuracyMeters = current.lastFixAccuracyMeters,
                    provider = current.lastFixProvider,
                    timestampEpochMs = current.lastFixEpochMs,
                    hasLocationPermission = true,
                    hasFineLocationPermission = hasFineLocationPermission,
                    isSystemLocationEnabled = true,
                )
            }
        }
    }

    fun updateGpsSignal(info: GpsSignalInfo) {
        _gpsSignal.value = info
    }

    /**
     * Seeds or updates the map preview marker (used before Start, on Explore tab,
     * and in Approximate-only mode) accepting fixes up to 5000m accuracy so the
     * user immediately sees their real location instead of a hardcoded default.
     */
    fun onPreviewLocation(sample: GpsSample, provider: String = sample.provider ?: "GPS") {
        if (sample.accuracyMeters > TrackingStateMachine.DEFAULT_PREVIEW_MAX_ACCURACY_METERS) {
            return
        }
        val recordedAt = sample.timestampEpochMs?.takeIf { it > 0L } ?: clock.currentTimeMs()
        _previewLocation.value = LocationPoint(
            sessionId = 0L,
            latitude = sample.latitude,
            longitude = sample.longitude,
            altitudeMeters = sample.altitudeMeters,
            accuracyMeters = sample.accuracyMeters,
            speedMps = (sample.speedMps ?: 0f).coerceAtLeast(0f),
            recordedAtEpochMs = recordedAt,
            isMaskedByPrivacyZone = false,
        )
        _gpsSignal.value = classifyGpsSignal(
            accuracyMeters = sample.accuracyMeters,
            provider = provider,
            timestampEpochMs = recordedAt,
            hasLocationPermission = lastHasLocationPermission,
            hasFineLocationPermission = lastHasFineLocationPermission,
            isSystemLocationEnabled = lastIsSystemLocationEnabled,
        )
    }

    suspend fun startSession(
        activityType: ActivityType,
        autoTagActivity: Boolean = true,
        sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
    ): Long {
        val capabilities = refreshCapabilities()
        val profile = userProfileDao.getProfile()?.toModel()
        val storedStrideCm = runCatching {
            preferencesDataStore.data.map { it[KEY_CALIBRATED_STRIDE_CM] }.firstOrNull()
        }.getOrNull()

        synchronized(lock) {
            stateMachine.configureUser(
                weightKg = profile?.weightKg ?: 70.0,
                heightCm = profile?.heightCm ?: 175.0,
                gender = profile?.gender ?: Gender.UNSPECIFIED,
                calibratedStrideCm = storedStrideCm,
            )
            stateMachine.onBarometerAvailabilityChanged(capabilities.hasBarometer)
            stateMachine.start(
                activityType = activityType,
                sessionId = null,
                autoTagActivity = autoTagActivity,
                sessionKind = sessionKind,
            )
            if (sessionKind == SessionKind.LOCATION_HISTORY) {
                _isPassiveHistoryEnabled.value = true
            }
            publishLockedState()
        }
        return 0L
    }

    fun pauseSession() {
        synchronized(lock) {
            stateMachine.pause()
            publishLockedState()
        }
    }

    fun resumeSession() {
        synchronized(lock) {
            stateMachine.resume()
            publishLockedState()
        }
    }

    fun recordLap(): TrackingLap? = synchronized(lock) {
        val lap = stateMachine.recordLap()
        publishLockedState()
        lap
    }

    fun tick() {
        synchronized(lock) {
            stateMachine.tick()
            publishLockedState()
        }
    }

    fun onGpsFix(sample: GpsSample) {
        val provider = sample.provider ?: "GPS"
        val recordedAt = sample.timestampEpochMs?.takeIf { it > 0L } ?: clock.currentTimeMs()
        if (sample.accuracyMeters <= TrackingStateMachine.DEFAULT_PREVIEW_MAX_ACCURACY_METERS) {
            _previewLocation.value = LocationPoint(
                sessionId = 0L,
                latitude = sample.latitude,
                longitude = sample.longitude,
                altitudeMeters = sample.altitudeMeters,
                accuracyMeters = sample.accuracyMeters,
                speedMps = (sample.speedMps ?: 0f).coerceAtLeast(0f),
                recordedAtEpochMs = recordedAt,
                isMaskedByPrivacyZone = false,
            )
        }
        _gpsSignal.value = classifyGpsSignal(
            accuracyMeters = sample.accuracyMeters,
            provider = provider,
            timestampEpochMs = recordedAt,
            hasLocationPermission = lastHasLocationPermission,
            hasFineLocationPermission = lastHasFineLocationPermission,
            isSystemLocationEnabled = lastIsSystemLocationEnabled,
        )
        synchronized(lock) {
            stateMachine.onGpsFix(sample)
            publishLockedState()
        }
    }

    fun onPressureSample(pressureHpa: Double) {
        synchronized(lock) {
            stateMachine.onPressureSample(pressureHpa)
            publishLockedState()
        }
    }

    fun onStepCounterReading(cumulativeSteps: Float) {
        synchronized(lock) {
            stateMachine.onStepCounterReading(cumulativeSteps)
            publishLockedState()
        }
    }

    fun onBarometerAvailabilityChanged(available: Boolean) {
        synchronized(lock) {
            stateMachine.onBarometerAvailabilityChanged(available)
            publishLockedState()
        }
    }

    /**
     * Stops live recording and produces a Strava-style [PendingSessionDraft] so the user can
     * review metrics, edit title/activity/RPE/notes, and explicitly Save or Discard without
     * forcing an untitled database write.
     */
    fun finishSessionForReview(zoneId: ZoneId = ZoneId.systemDefault()): PendingSessionDraft? {
        val completed = synchronized(lock) {
            val result = stateMachine.stop()
            publishLockedState()
            result
        } ?: return null

        val session = completed.session
        if (session.sessionKind == SessionKind.LOCATION_HISTORY) {
            _isPassiveHistoryEnabled.value = false
        }

        val suggestedTitle = suggestSessionTitle(
            activityType = session.activityType,
            sessionKind = session.sessionKind,
            startedAtEpochMs = session.startedAtEpochMs,
            zoneId = zoneId,
        )

        val draft = PendingSessionDraft(
            draftSessionId = session.id,
            suggestedTitle = suggestedTitle,
            activityType = session.activityType,
            sessionKind = session.sessionKind,
            startedAtEpochMs = session.startedAtEpochMs,
            endedAtEpochMs = session.endedAtEpochMs ?: clock.currentTimeMs(),
            activeDurationMs = session.activeDurationMs,
            movingDurationMs = session.movingDurationMs,
            distanceMeters = session.distanceMeters,
            steps = session.steps,
            elevationGainMeters = session.elevationGainMeters,
            elevationLossMeters = session.elevationLossMeters,
            activeCaloriesKcal = session.activeCaloriesKcal,
            averagePaceSecPerKm = session.averagePaceSecPerKm,
            maxSpeedMps = session.maxSpeedMps,
            elevationSource = session.elevationSource,
            routePoints = completed.routePoints.toImmutableList(),
            laps = completed.laps.toImmutableList(),
            calibratedStrideCm = completed.calibratedStrideCm,
            notes = session.notes,
            perceivedEffort = session.perceivedEffort,
        )
        _pendingDraft.value = draft
        return draft
    }

    /**
     * Persists the active [PendingSessionDraft] to Room, optionally applying enabled privacy
     * zone endpoint trimming, updates calibrated stride via [StrideCalculator], and clears the draft.
     */
    suspend fun commitPendingDraft(
        title: String,
        activityType: ActivityType,
        notes: String,
        perceivedEffort: Int?,
        applyPrivacyTrimOnSave: Boolean = false,
    ): Long? {
        val draft = _pendingDraft.value ?: return null
        val resolvedTitle = title.trim().ifBlank { draft.suggestedTitle }
        val clampedEffort = perceivedEffort?.coerceIn(1, 10)

        val pointsToPersist = if (applyPrivacyTrimOnSave && draft.routePoints.isNotEmpty()) {
            val enabledZones = runCatching {
                privacyZoneDao.getEnabledZones().map { it.toModel() }
            }.getOrDefault(emptyList())
            TelemetryMath.trimRouteForPrivacyZones(draft.routePoints, enabledZones)
        } else {
            draft.routePoints
        }

        val sessionToSave = TrackingSession(
            id = 0L,
            activityType = activityType,
            startedAtEpochMs = draft.startedAtEpochMs,
            endedAtEpochMs = draft.endedAtEpochMs,
            activeDurationMs = draft.activeDurationMs,
            distanceMeters = draft.distanceMeters,
            steps = draft.steps,
            elevationGainMeters = draft.elevationGainMeters,
            elevationLossMeters = draft.elevationLossMeters,
            activeCaloriesKcal = draft.activeCaloriesKcal,
            averagePaceSecPerKm = draft.averagePaceSecPerKm,
            maxSpeedMps = draft.maxSpeedMps,
            elevationSource = draft.elevationSource,
            isCompleted = true,
            notes = notes.trim(),
            title = resolvedTitle,
            sessionKind = draft.sessionKind,
            movingDurationMs = draft.movingDurationMs,
            perceivedEffort = clampedEffort,
        )

        val persistedSessionId = trackingDao.insertSession(sessionToSave.toEntity())

        if (pointsToPersist.isNotEmpty()) {
            val entities = pointsToPersist.map { point ->
                point.copy(id = 0L, sessionId = persistedSessionId).toEntity()
            }
            trackingDao.insertLocationPoints(entities)
        }

        val currentStoredStride = runCatching {
            preferencesDataStore.data.map { it[KEY_CALIBRATED_STRIDE_CM] }.firstOrNull()
        }.getOrNull() ?: synchronized(lock) { stateMachine.strideLengthCm }

        val strideToPersist = if (draft.calibratedStrideCm in 35.0..150.0) {
            draft.calibratedStrideCm
        } else {
            StrideCalculator.calibrateStrideCm(
                currentStrideCm = currentStoredStride,
                gpsDistanceMeters = draft.distanceMeters,
                steps = draft.steps,
            )
        }
        persistCalibratedStride(strideToPersist)

        _pendingDraft.value = null
        return persistedSessionId
    }

    /** Discards the pending draft without writing anything to Room. */
    fun discardPendingDraft() {
        _pendingDraft.value = null
    }

    /**
     * Convenience alias for direct stop & persist (used by notification Stop action and
     * passive location history auto-save so background stops never lose recorded data).
     */
    suspend fun stop(
        notes: String = "",
        title: String = "",
        perceivedEffort: Int? = null,
    ): CompletedTrackingResult? = stopAndPersistSession(
        notes = notes,
        title = title,
        perceivedEffort = perceivedEffort,
    )

    suspend fun stopAndPersistSession(
        notes: String = "",
        title: String = "",
        perceivedEffort: Int? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CompletedTrackingResult? {
        val result = synchronized(lock) {
            val completed = stateMachine.stop(
                notes = notes,
                title = title,
                perceivedEffort = perceivedEffort,
            )
            publishLockedState()
            completed
        } ?: return null

        if (result.session.sessionKind == SessionKind.LOCATION_HISTORY) {
            _isPassiveHistoryEnabled.value = false
        }

        val resolvedTitle = result.session.title.trim().ifBlank {
            suggestSessionTitle(
                activityType = result.session.activityType,
                sessionKind = result.session.sessionKind,
                startedAtEpochMs = result.session.startedAtEpochMs,
                zoneId = zoneId,
            )
        }
        val finalizedSession = result.session.copy(title = resolvedTitle)

        val persistedSessionId = if (finalizedSession.id > 0L) {
            trackingDao.updateSession(finalizedSession.toEntity())
            finalizedSession.id
        } else {
            trackingDao.insertSession(finalizedSession.toEntity())
        }

        if (result.routePoints.isNotEmpty()) {
            val entities = result.routePoints.map { point ->
                point.copy(id = 0L, sessionId = persistedSessionId).toEntity()
            }
            trackingDao.insertLocationPoints(entities)
        }

        persistCalibratedStride(result.calibratedStrideCm)

        return result.copy(session = finalizedSession.copy(id = persistedSessionId))
    }

    private suspend fun persistCalibratedStride(calibratedStrideCm: Double) {
        if (calibratedStrideCm in 35.0..150.0) {
            runCatching {
                preferencesDataStore.edit { prefs ->
                    prefs[KEY_CALIBRATED_STRIDE_CM] = calibratedStrideCm
                }
            }
        }
    }

    private fun publishLockedState() {
        _liveMetrics.value = stateMachine.currentMetrics
        _laps.value = stateMachine.laps
        _currentCadenceSpm.value = stateMachine.currentCadenceSpm
        _currentGradePercent.value = stateMachine.currentGradePercent
        _maxSpeedMps.value = stateMachine.maxSpeedMps
    }

    companion object {
        val KEY_CALIBRATED_STRIDE_CM = doublePreferencesKey("calibrated_stride_cm")

        fun suggestSessionTitle(
            activityType: ActivityType,
            sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
            startedAtEpochMs: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): String {
            val hour = Instant.ofEpochMilli(startedAtEpochMs).atZone(zoneId).hour
            val period = when (hour) {
                in 5..11 -> "Morning"
                in 12..16 -> "Afternoon"
                in 17..20 -> "Evening"
                else -> "Night"
            }
            if (sessionKind == SessionKind.LOCATION_HISTORY) {
                return "$period Location History"
            }
            val noun = when (activityType) {
                ActivityType.WALKING -> "Walk"
                ActivityType.RUNNING -> "Run"
                ActivityType.HIKING -> "Hike"
                ActivityType.CYCLING -> "Ride"
            }
            return "$period $noun"
        }
    }
}
