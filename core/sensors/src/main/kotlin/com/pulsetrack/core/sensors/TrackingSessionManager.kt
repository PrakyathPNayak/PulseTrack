package com.pulsetrack.core.sensors

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.LiveTrackingMetrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped singleton coordinating live workout sensor fusion,
 * Room session/route persistence, and automatic stride-length calibration.
 */
@Singleton
class TrackingSessionManager @Inject constructor(
    private val clock: Clock,
    private val capabilitiesProvider: SensorCapabilitiesProvider,
    private val trackingDao: TrackingDao,
    private val userProfileDao: UserProfileDao,
    private val preferencesDataStore: DataStore<Preferences>,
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

    suspend fun startSession(
        activityType: ActivityType,
        autoTagActivity: Boolean = true,
    ): Long {
        val capabilities = refreshCapabilities()
        val profile = userProfileDao.getProfile()?.toModel()
        val storedStrideCm = runCatching {
            preferencesDataStore.data.map { it[KEY_CALIBRATED_STRIDE_CM] }.firstOrNull()
        }.getOrNull()

        val initialEntity = TrackingSessionEntity(
            activityType = activityType.name,
            startedAtEpochMs = clock.currentTimeMs(),
            endedAtEpochMs = null,
            activeDurationMs = 0L,
            distanceMeters = 0.0,
            steps = 0,
            elevationGainMeters = 0.0,
            elevationLossMeters = 0.0,
            activeCaloriesKcal = 0.0,
            averagePaceSecPerKm = 0.0,
            maxSpeedMps = 0.0,
            elevationSource = ElevationSource.NONE.name,
            isCompleted = false,
            notes = "",
        )
        val sessionId = trackingDao.insertSession(initialEntity)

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
                sessionId = sessionId,
                autoTagActivity = autoTagActivity,
            )
            publishLockedState()
        }
        return sessionId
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

    suspend fun stopAndPersistSession(notes: String = ""): CompletedTrackingResult? {
        val result = synchronized(lock) {
            val completed = stateMachine.stop(notes = notes)
            publishLockedState()
            completed
        } ?: return null

        val persistedSessionId = if (result.session.id > 0L) {
            trackingDao.updateSession(result.session.toEntity())
            result.session.id
        } else {
            trackingDao.insertSession(result.session.toEntity())
        }

        if (result.routePoints.isNotEmpty()) {
            val entities = result.routePoints.map { point ->
                point.copy(sessionId = persistedSessionId).toEntity()
            }
            trackingDao.insertLocationPoints(entities)
        }

        if (result.calibratedStrideCm in 35.0..150.0) {
            runCatching {
                preferencesDataStore.edit { prefs ->
                    prefs[KEY_CALIBRATED_STRIDE_CM] = result.calibratedStrideCm
                }
            }
        }

        return result.copy(session = result.session.copy(id = persistedSessionId))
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
    }
}
