package com.pulsetrack.feature.tracking

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.GpsSample
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.SensorCapabilitiesProvider
import com.pulsetrack.core.sensors.TrackingSessionManager
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.service.TrackingServiceController
import com.pulsetrack.feature.tracking.viewmodel.TrackingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var clock: TestClock
    private lateinit var trackingDao: FakeTrackingDao
    private lateinit var profileDao: FakeUserProfileDao
    private lateinit var sessionManager: TrackingSessionManager
    private lateinit var serviceController: FakeTrackingServiceController
    private lateinit var viewModel: TrackingViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = TestClock()
        trackingDao = FakeTrackingDao()
        profileDao = FakeUserProfileDao()
        sessionManager = TrackingSessionManager(
            clock = clock,
            capabilitiesProvider = object : SensorCapabilitiesProvider {
                override fun getCapabilities(): SensorCapabilities =
                    SensorCapabilities(hasBarometer = true, hasStepCounter = true, hasGps = true)
            },
            trackingDao = trackingDao,
            userProfileDao = profileDao,
            preferencesDataStore = FakePreferencesDataStore(),
            privacyZoneDao = FakePrivacyZoneDao(),
        )
        serviceController = FakeTrackingServiceController()
        viewModel = TrackingViewModel(
            trackingSessionManager = sessionManager,
            trackingDao = trackingDao,
            userProfileDao = profileDao,
            serviceController = serviceController,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun controlsAndActionsDelegateToServiceControllerAndUpdateUiState() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.onAction(TrackingAction.SelectActivityType(ActivityType.HIKING))
        viewModel.onAction(TrackingAction.ToggleAutoTag(false))
        viewModel.onAction(TrackingAction.SelectRouteColorMode(RouteColorMode.GRADE))
        viewModel.onAction(TrackingAction.StartTracking)
        viewModel.onAction(TrackingAction.PauseTracking)
        viewModel.onAction(TrackingAction.ResumeTracking)
        viewModel.onAction(TrackingAction.RecordLap)
        viewModel.onAction(TrackingAction.StopTracking)
        advanceUntilIdle()

        assertEquals(ActivityType.HIKING, viewModel.uiState.value.selectedActivityType)
        assertFalse(viewModel.uiState.value.autoTagActivity)
        assertEquals(RouteColorMode.GRADE, viewModel.uiState.value.routeColorMode)
        assertEquals(
            listOf("start:HIKING:false", "pause", "resume", "lap", "stop"),
            serviceController.recordedCalls,
        )
        collectJob.cancel()
    }

    @Test
    fun liveTelemetryAndLapsPropagateFromSessionManager() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        sessionManager.startSession(ActivityType.RUNNING, autoTagActivity = false)
        sessionManager.onGpsFix(
            GpsSample(latitude = 37.7700, longitude = -122.4194, altitudeMeters = 20.0, accuracyMeters = 4f, speedMps = 3.5f),
        )
        clock.advanceMs(10_000L)
        sessionManager.onGpsFix(
            GpsSample(latitude = 37.7703, longitude = -122.4194, altitudeMeters = 25.0, accuracyMeters = 4f, speedMps = 3.8f),
        )
        sessionManager.recordLap()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(TrackingStatus.ACTIVE, state.liveMetrics.status)
        assertEquals(1, state.laps.size)
        assertEquals(2, state.liveMetrics.routePoints.size)
        assertEquals(3.8, state.maxSpeedMps, 0.01)
        assertTrue(state.averageSpeedMps > 0.0)

        collectJob.cancel()
    }

    @Test
    fun historyObservesCompletedSessionsAndHandlesRetryOnError() = runTest(testDispatcher) {
        trackingDao.throwOnObserveSessions = true
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.historyState is UiState.Error)

        trackingDao.throwOnObserveSessions = false
        trackingDao.sessionsFlow.value = listOf(
            TrackingSessionEntity(
                id = 10L,
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = 1_700_000_000_000L,
                endedAtEpochMs = 1_700_001_800_000L,
                activeDurationMs = 1_800_000L,
                distanceMeters = 5200.0,
                steps = 4800,
                elevationGainMeters = 85.0,
                elevationLossMeters = 80.0,
                activeCaloriesKcal = 380.0,
                averagePaceSecPerKm = 346.0,
                maxSpeedMps = 4.2,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
            ),
            TrackingSessionEntity(
                id = 11L,
                activityType = ActivityType.WALKING.name,
                startedAtEpochMs = 1_700_002_000_000L,
                endedAtEpochMs = null,
                activeDurationMs = 60_000L,
                distanceMeters = 100.0,
                steps = 120,
                elevationGainMeters = 0.0,
                elevationLossMeters = 0.0,
                activeCaloriesKcal = 5.0,
                averagePaceSecPerKm = 600.0,
                maxSpeedMps = 1.5,
                elevationSource = ElevationSource.GPS.name,
                isCompleted = false,
                notes = "",
            ),
        )
        profileDao.profileFlow.value = UserProfile(unitSystem = UnitSystem.IMPERIAL).toEntity()

        viewModel.onAction(TrackingAction.RetryHistory)
        viewModel.onAction(TrackingAction.SelectTab(TrackingTab.HISTORY))
        viewModel.onAction(
            TrackingAction.UpdatePermissions(
                PermissionStatus(hasLocationPermission = false, hasActivityRecognitionPermission = true),
            ),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(TrackingTab.HISTORY, state.selectedTab)
        assertEquals(UnitSystem.IMPERIAL, state.unitSystem)
        assertFalse(state.permissionStatus.hasLocationPermission)
        val history = state.historyState as UiState.Success
        assertEquals(1, history.data.size)
        assertEquals(10L, history.data.first().id)

        collectJob.cancel()
    }
}

internal class TestClock(
    private var realtimeMs: Long = 10_000L,
    private var wallMs: Long = 1_700_000_000_000L,
) : Clock {
    override fun elapsedRealtimeMs(): Long = realtimeMs
    override fun currentTimeMs(): Long = wallMs

    fun advanceMs(deltaMs: Long) {
        realtimeMs += deltaMs
        wallMs += deltaMs
    }
}

internal class FakeTrackingServiceController : TrackingServiceController {
    val recordedCalls = mutableListOf<String>()

    override fun start(activityType: ActivityType, autoTagActivity: Boolean) {
        recordedCalls.add("start:${activityType.name}:$autoTagActivity")
    }

    override fun pause() {
        recordedCalls.add("pause")
    }

    override fun resume() {
        recordedCalls.add("resume")
    }

    override fun lap() {
        recordedCalls.add("lap")
    }

    override fun stop() {
        recordedCalls.add("stop")
    }
}

internal class FakePreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}

internal class FakeTrackingDao : TrackingDao {
    val sessionsFlow = MutableStateFlow<List<TrackingSessionEntity>>(emptyList())
    val pointsBySession = MutableStateFlow<Map<Long, List<LocationPointEntity>>>(emptyMap())
    var throwOnObserveSessions = false
    private var nextId = 1L

    override fun observeAllSessions(): Flow<List<TrackingSessionEntity>> =
        if (throwOnObserveSessions) {
            flow { throw IllegalStateException("Disk I/O failure") }
        } else {
            sessionsFlow
        }

    override fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSessionEntity>> =
        sessionsFlow.map { list -> list.filter { it.startedAtEpochMs in startEpochMs..endEpochMs } }

    override fun observeSessionById(sessionId: Long): Flow<TrackingSessionEntity?> =
        sessionsFlow.map { list -> list.firstOrNull { it.id == sessionId } }

    override suspend fun getSessionById(sessionId: Long): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { it.id == sessionId }

    override suspend fun getActiveSession(): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { !it.isCompleted }

    override suspend fun insertSession(session: TrackingSessionEntity): Long {
        val assignedId = if (session.id > 0L) session.id else nextId++
        val stored = session.copy(id = assignedId)
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == assignedId } + stored
        return assignedId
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
        sessionsFlow.value = sessionsFlow.value.map { session ->
            if (session.id == sessionId) {
                session.copy(
                    title = title,
                    activityType = activityType,
                    notes = notes,
                    perceivedEffort = perceivedEffort,
                )
            } else {
                session
            }
        }
    }

    override suspend fun deleteSession(sessionId: Long) {
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == sessionId }
        pointsBySession.value = pointsBySession.value - sessionId
    }

    override fun observeLocationPoints(sessionId: Long): Flow<List<LocationPointEntity>> =
        pointsBySession.map { it[sessionId].orEmpty() }

    override fun observeAllLocationPoints(): Flow<List<LocationPointEntity>> =
        pointsBySession.map { map -> map.values.flatten().sortedBy { it.recordedAtEpochMs } }

    override fun observeLocationPointsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<LocationPointEntity>> =
        pointsBySession.map { map ->
            map.values.flatten()
                .filter { it.recordedAtEpochMs in startEpochMs..endEpochMs }
                .sortedBy { it.recordedAtEpochMs }
        }

    override suspend fun getLocationPoints(sessionId: Long): List<LocationPointEntity> =
        pointsBySession.value[sessionId].orEmpty()

    override suspend fun insertLocationPoint(point: LocationPointEntity): Long {
        val current = pointsBySession.value[point.sessionId].orEmpty()
        pointsBySession.value = pointsBySession.value + (point.sessionId to (current + point))
        return point.id
    }

    override suspend fun insertLocationPoints(points: List<LocationPointEntity>) {
        if (points.isEmpty()) return
        val sid = points.first().sessionId
        val current = pointsBySession.value[sid].orEmpty()
        pointsBySession.value = pointsBySession.value + (sid to (current + points))
    }

    override suspend fun deleteLocationPointsForSession(sessionId: Long) {
        pointsBySession.value = pointsBySession.value - sessionId
    }
}

internal class FakeUserProfileDao : UserProfileDao {
    val profileFlow = MutableStateFlow<UserProfileEntity?>(UserProfile().toEntity())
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
