package com.pulsetrack.core.sensors

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UserProfile
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TrackingSessionManagerTest {

    private lateinit var clock: FakeClock
    private lateinit var trackingDao: InMemoryTrackingDao
    private lateinit var userProfileDao: InMemoryUserProfileDao
    private lateinit var privacyZoneDao: InMemoryPrivacyZoneDao
    private lateinit var dataStore: InMemoryPreferencesDataStore
    private lateinit var manager: TrackingSessionManager

    @Before
    fun setUp() {
        // 2025-05-01T08:30:00Z -> Morning in UTC
        val morningEpochMs = ZonedDateTime.of(2025, 5, 1, 8, 30, 0, 0, ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        clock = FakeClock(initialElapsedRealtimeMs = 10_000L, initialCurrentTimeMs = morningEpochMs)
        trackingDao = InMemoryTrackingDao()
        userProfileDao = InMemoryUserProfileDao()
        privacyZoneDao = InMemoryPrivacyZoneDao()
        dataStore = InMemoryPreferencesDataStore()
        manager = TrackingSessionManager(
            clock = clock,
            capabilitiesProvider = object : SensorCapabilitiesProvider {
                override fun getCapabilities(): SensorCapabilities =
                    SensorCapabilities(hasBarometer = false, hasStepCounter = true, hasGps = true)
            },
            trackingDao = trackingDao,
            userProfileDao = userProfileDao,
            preferencesDataStore = dataStore,
            privacyZoneDao = privacyZoneDao,
        )
    }

    @Test
    fun finishSessionForReview_thenCommitPendingDraft_savesToRoomAndCalibratesStride() = runTest {
        manager.startSession(activityType = ActivityType.RUNNING, autoTagActivity = false)
        manager.onStepCounterReading(1_000f)
        manager.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f, speedMps = 3.0f))

        clock.advanceBy(40_000L)
        manager.onGpsFix(GpsSample(latitude = 37.7759, longitude = -122.4194, accuracyMeters = 5f, speedMps = 3.0f))
        manager.onStepCounterReading(1_120f)
        manager.recordLap()

        // Stopping for review creates a draft WITHOUT writing anything to Room
        val draft = manager.finishSessionForReview(zoneId = ZoneOffset.UTC)
        assertNotNull(draft)
        assertEquals("Morning Run", draft!!.suggestedTitle)
        assertEquals(ActivityType.RUNNING, draft.activityType)
        assertEquals(SessionKind.ACTIVITY_SESSION, draft.sessionKind)
        assertEquals(2, draft.routePoints.size)
        assertEquals(1, draft.laps.size)
        assertEquals(TrackingStatus.IDLE, manager.liveMetrics.value.status)
        assertEquals(draft, manager.pendingDraft.value)
        assertTrue("Room must stay empty until commitPendingDraft", trackingDao.sessionsFlow.value.isEmpty())

        // Commit draft with custom Strava metadata
        val savedId = manager.commitPendingDraft(
            title = "Sunrise Tempo 5K",
            activityType = ActivityType.HIKING,
            notes = "Felt snappy on hills",
            perceivedEffort = 8,
            applyPrivacyTrimOnSave = false,
        )
        assertNotNull(savedId)
        assertNull(manager.pendingDraft.value)

        val persisted = trackingDao.getSessionById(savedId!!)
        assertNotNull(persisted)
        assertEquals("Sunrise Tempo 5K", persisted!!.title)
        assertEquals(ActivityType.HIKING.name, persisted.activityType)
        assertEquals("Felt snappy on hills", persisted.notes)
        assertEquals(8, persisted.perceivedEffort)
        assertEquals(SessionKind.ACTIVITY_SESSION.name, persisted.sessionKind)
        assertEquals(40_000L, persisted.movingDurationMs)
        assertTrue(persisted.isCompleted)

        val savedPoints = trackingDao.getLocationPoints(savedId)
        assertEquals(2, savedPoints.size)
        assertTrue(savedPoints.all { it.sessionId == savedId })

        val calibratedStride = manager.observeCalibratedStrideCm().first()
        assertNotNull(calibratedStride)
        assertTrue(calibratedStride!! in 35.0..150.0)
    }

    @Test
    fun commitPendingDraft_withPrivacyTrimOnSave_trimsEndpointsInsideEnabledZones() = runTest {
        privacyZoneDao.zonesFlow.value = listOf(
            PrivacyZoneEntity(
                id = 1L,
                label = "Home",
                centerLatitude = 37.7749,
                centerLongitude = -122.4194,
                radiusMeters = 250.0,
                isEnabled = true,
                createdAtEpochMs = 1_000L,
            ),
        )

        manager.startSession(activityType = ActivityType.WALKING, autoTagActivity = false)
        // Inside Home zone
        manager.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f, speedMps = 1.5f))
        // Outside Home zone (~1.1km north)
        clock.advanceBy(120_000L)
        manager.onGpsFix(GpsSample(latitude = 37.7850, longitude = -122.4194, accuracyMeters = 5f, speedMps = 1.5f))
        // Still outside Home zone (~2.2km north)
        clock.advanceBy(120_000L)
        manager.onGpsFix(GpsSample(latitude = 37.7950, longitude = -122.4194, accuracyMeters = 5f, speedMps = 1.5f))
        // Back inside Home zone
        clock.advanceBy(180_000L)
        manager.onGpsFix(GpsSample(latitude = 37.7750, longitude = -122.4194, accuracyMeters = 5f, speedMps = 1.5f))

        manager.finishSessionForReview(zoneId = ZoneOffset.UTC)
        val savedId = manager.commitPendingDraft(
            title = "",
            activityType = ActivityType.WALKING,
            notes = "",
            perceivedEffort = 4,
            applyPrivacyTrimOnSave = true,
        )
        assertNotNull(savedId)

        // Blank title falls back to suggested title
        val savedSession = trackingDao.getSessionById(savedId!!)
        assertEquals("Morning Walk", savedSession!!.title)

        // Start & end points inside privacy zone trimmed, middle 2 points preserved
        val savedPoints = trackingDao.getLocationPoints(savedId)
        assertEquals(2, savedPoints.size)
        assertEquals(37.7850, savedPoints[0].latitude, 1e-4)
        assertEquals(37.7950, savedPoints[1].latitude, 1e-4)
    }

    @Test
    fun discardPendingDraft_clearsDraftWithoutPersistingAnything() = runTest {
        manager.startSession(activityType = ActivityType.CYCLING, autoTagActivity = false)
        manager.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f, speedMps = 6.0f))
        clock.advanceBy(20_000L)

        val draft = manager.finishSessionForReview(zoneId = ZoneOffset.UTC)
        assertNotNull(draft)
        assertEquals("Morning Ride", draft!!.suggestedTitle)

        manager.discardPendingDraft()
        assertNull(manager.pendingDraft.value)
        assertTrue(trackingDao.sessionsFlow.value.isEmpty())
        assertTrue(trackingDao.observeAllLocationPoints().first().isEmpty())
    }

    @Test
    fun locationHistoryMode_togglesPassiveFlagAndAutoSavesOnStop() = runTest {
        assertFalse(manager.isPassiveHistoryEnabled.value)

        manager.startSession(
            activityType = ActivityType.WALKING,
            autoTagActivity = false,
            sessionKind = SessionKind.LOCATION_HISTORY,
        )
        assertTrue(manager.isPassiveHistoryEnabled.value)
        assertEquals(SessionKind.LOCATION_HISTORY, manager.liveMetrics.value.sessionKind)

        manager.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 6f, speedMps = 1.4f))
        clock.advanceBy(30_000L)
        manager.onGpsFix(GpsSample(latitude = 37.7753, longitude = -122.4194, accuracyMeters = 6f, speedMps = 1.4f))

        val completed = manager.stopAndPersistSession(zoneId = ZoneOffset.UTC)
        assertNotNull(completed)
        assertFalse(manager.isPassiveHistoryEnabled.value)
        assertEquals(SessionKind.LOCATION_HISTORY, completed!!.session.sessionKind)
        assertEquals("Morning Location History", completed.session.title)

        val stored = trackingDao.getSessionById(completed.session.id)
        assertNotNull(stored)
        assertEquals(SessionKind.LOCATION_HISTORY.name, stored!!.sessionKind)
        assertEquals(2, trackingDao.getLocationPoints(completed.session.id).size)
    }

    @Test
    fun setAutoPauseEnabled_updatesLiveMetricsAndSuggestSessionTitleCoversAllDayPeriods() {
        assertTrue(manager.liveMetrics.value.autoPauseEnabled)
        manager.setAutoPauseEnabled(false)
        assertFalse(manager.liveMetrics.value.autoPauseEnabled)

        val morning = ZonedDateTime.of(2025, 5, 1, 7, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val afternoon = ZonedDateTime.of(2025, 5, 1, 14, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val evening = ZonedDateTime.of(2025, 5, 1, 19, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val night = ZonedDateTime.of(2025, 5, 1, 23, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

        assertEquals(
            "Morning Run",
            TrackingSessionManager.suggestSessionTitle(ActivityType.RUNNING, SessionKind.ACTIVITY_SESSION, morning, ZoneOffset.UTC),
        )
        assertEquals(
            "Afternoon Hike",
            TrackingSessionManager.suggestSessionTitle(ActivityType.HIKING, SessionKind.ACTIVITY_SESSION, afternoon, ZoneOffset.UTC),
        )
        assertEquals(
            "Evening Walk",
            TrackingSessionManager.suggestSessionTitle(ActivityType.WALKING, SessionKind.ACTIVITY_SESSION, evening, ZoneOffset.UTC),
        )
        assertEquals(
            "Night Ride",
            TrackingSessionManager.suggestSessionTitle(ActivityType.CYCLING, SessionKind.ACTIVITY_SESSION, night, ZoneOffset.UTC),
        )
        assertEquals(
            "Evening Location History",
            TrackingSessionManager.suggestSessionTitle(ActivityType.WALKING, SessionKind.LOCATION_HISTORY, evening, ZoneOffset.UTC),
        )
    }

    @Test
    fun previewLocationAndGpsSignal_handlesCoarseLockAndApproximateOnlyTransitions() = runTest {
        manager.setLocationContext(
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.SEARCHING, manager.gpsSignal.value.state)

        // Coarse preview fix (1500m) seeds map marker immediately
        manager.onPreviewLocation(
            sample = GpsSample(latitude = 12.9716, longitude = 77.5946, accuracyMeters = 1500f),
            provider = "Network",
        )
        assertNotNull(manager.previewLocation.value)
        assertEquals(12.9716, manager.previewLocation.value!!.latitude, 1e-5)
        assertEquals(GpsSignalState.ACQUIRING_COARSE, manager.gpsSignal.value.state)
        assertEquals("Network", manager.gpsSignal.value.lastFixProvider)

        // High-accuracy fix (12m) locks signal
        manager.onPreviewLocation(
            sample = GpsSample(latitude = 12.9720, longitude = 77.5950, accuracyMeters = 12f),
            provider = "Fused",
        )
        assertEquals(GpsSignalState.LOCKED, manager.gpsSignal.value.state)
        assertEquals(12f, manager.gpsSignal.value.lastFixAccuracyMeters)

        // Switching to approximate-only downgrades status honestly
        manager.setLocationContext(
            hasLocationPermission = true,
            hasFineLocationPermission = false,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.APPROXIMATE_ONLY, manager.gpsSignal.value.state)

        // System toggle off overrides status to DISABLED
        manager.setLocationContext(
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = false,
        )
        assertEquals(GpsSignalState.DISABLED, manager.gpsSignal.value.state)
    }
}

private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

private class InMemoryUserProfileDao : UserProfileDao {
    private val profileFlow = MutableStateFlow<UserProfileEntity?>(UserProfile().toEntity())
    override fun observeProfile(): Flow<UserProfileEntity?> = profileFlow
    override suspend fun getProfile(): UserProfileEntity? = profileFlow.value
    override suspend fun upsertProfile(profile: UserProfileEntity) {
        profileFlow.value = profile
    }
    override fun observeWeightLogs(): Flow<List<WeightLogEntity>> = MutableStateFlow(emptyList())
    override fun observeWeightLogsInRange(startMs: Long, endMs: Long): Flow<List<WeightLogEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun insertWeightLog(log: WeightLogEntity): Long = 1L
    override suspend fun deleteWeightLog(id: Long) = Unit
}

private class InMemoryPrivacyZoneDao : PrivacyZoneDao {
    val zonesFlow = MutableStateFlow<List<PrivacyZoneEntity>>(emptyList())
    override fun observeAllZones(): Flow<List<PrivacyZoneEntity>> = zonesFlow
    override fun observeEnabledZones(): Flow<List<PrivacyZoneEntity>> =
        zonesFlow.map { list -> list.filter { it.isEnabled } }
    override suspend fun getEnabledZones(): List<PrivacyZoneEntity> =
        zonesFlow.value.filter { it.isEnabled }
    override suspend fun insertZone(zone: PrivacyZoneEntity): Long = zone.id
    override suspend fun updateZone(zone: PrivacyZoneEntity) = Unit
    override suspend fun deleteZone(zone: PrivacyZoneEntity) = Unit
    override suspend fun deleteZoneById(id: Long) = Unit
}

private class InMemoryTrackingDao : TrackingDao {
    val sessionsFlow = MutableStateFlow<List<TrackingSessionEntity>>(emptyList())
    private val pointsFlow = MutableStateFlow<Map<Long, List<LocationPointEntity>>>(emptyMap())
    private var nextId = 1L

    override fun observeAllSessions(): Flow<List<TrackingSessionEntity>> = sessionsFlow
    override fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSessionEntity>> =
        sessionsFlow.map { list -> list.filter { it.startedAtEpochMs in startEpochMs..endEpochMs } }
    override fun observeSessionById(sessionId: Long): Flow<TrackingSessionEntity?> =
        sessionsFlow.map { list -> list.firstOrNull { it.id == sessionId } }
    override suspend fun getSessionById(sessionId: Long): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { it.id == sessionId }
    override suspend fun getActiveSession(): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { !it.isCompleted }
    override suspend fun insertSession(session: TrackingSessionEntity): Long {
        val id = if (session.id > 0L) session.id else nextId++
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == id } + session.copy(id = id)
        return id
    }
    override suspend fun updateSession(session: TrackingSessionEntity) {
        sessionsFlow.value = sessionsFlow.value.map { if (it.id == session.id) session else it }
    }
    override suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        activityType: String,
        notes: String,
        perceivedEffort: Int?,
    ) {
        sessionsFlow.value = sessionsFlow.value.map { s ->
            if (s.id == sessionId) {
                s.copy(title = title, activityType = activityType, notes = notes, perceivedEffort = perceivedEffort)
            } else {
                s
            }
        }
    }
    override suspend fun deleteSession(sessionId: Long) {
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == sessionId }
        pointsFlow.value = pointsFlow.value - sessionId
    }
    override fun observeLocationPoints(sessionId: Long): Flow<List<LocationPointEntity>> =
        pointsFlow.map { it[sessionId].orEmpty() }
    override fun observeAllLocationPoints(): Flow<List<LocationPointEntity>> =
        pointsFlow.map { map -> map.values.flatten().sortedBy { it.recordedAtEpochMs } }
    override fun observeLocationPointsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<LocationPointEntity>> =
        pointsFlow.map { map ->
            map.values.flatten().filter { it.recordedAtEpochMs in startEpochMs..endEpochMs }
        }
    override suspend fun getLocationPoints(sessionId: Long): List<LocationPointEntity> =
        pointsFlow.value[sessionId].orEmpty()
    override suspend fun insertLocationPoint(point: LocationPointEntity): Long {
        val current = pointsFlow.value[point.sessionId].orEmpty()
        pointsFlow.value = pointsFlow.value + (point.sessionId to (current + point))
        return point.id
    }
    override suspend fun insertLocationPoints(points: List<LocationPointEntity>) {
        if (points.isEmpty()) return
        val sid = points.first().sessionId
        val current = pointsFlow.value[sid].orEmpty()
        pointsFlow.value = pointsFlow.value + (sid to (current + points))
    }
    override suspend fun deleteLocationPointsForSession(sessionId: Long) {
        pointsFlow.value = pointsFlow.value - sessionId
    }
}
