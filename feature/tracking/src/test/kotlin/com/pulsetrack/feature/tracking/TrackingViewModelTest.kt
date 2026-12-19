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
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.GpsSample
import com.pulsetrack.core.sensors.GpsSignalInfo
import com.pulsetrack.core.sensors.GpsSignalState
import com.pulsetrack.core.sensors.SensorCapabilities
import com.pulsetrack.core.sensors.SensorCapabilitiesProvider
import com.pulsetrack.core.sensors.TrackingSessionManager
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ExploreOverlayMode
import com.pulsetrack.feature.tracking.model.ExplorePathColorMode
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.PermissionStatus
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionKindFilter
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
            listOf("start:HIKING:false:ACTIVITY_SESSION", "pause", "resume", "lap", "stop"),
            serviceController.recordedCalls,
        )
        collectJob.cancel()
    }

    @Test
    fun stravaSaveAndDiscardDraftFlowPersistsAndClearsPendingDraft() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.onAction(TrackingAction.SelectSessionKind(SessionKind.ACTIVITY_SESSION))
        viewModel.onAction(TrackingAction.ToggleAutoPause(false))
        viewModel.onAction(TrackingAction.SelectMapLayerStyle(MapLayerStyle.DARK_ROADS))
        viewModel.onAction(TrackingAction.FinishForReview)
        advanceUntilIdle()

        assertEquals(listOf("finishForReview"), serviceController.recordedCalls)
        assertFalse(viewModel.uiState.value.liveMetrics.autoPauseEnabled)
        assertEquals(MapLayerStyle.DARK_ROADS, viewModel.uiState.value.mapLayerStyle)

        // Start & finish a real session via sessionManager to produce a pendingDraft
        sessionManager.startSession(ActivityType.RUNNING, autoTagActivity = false)
        sessionManager.onGpsFix(
            GpsSample(latitude = 37.7700, longitude = -122.4194, altitudeMeters = 20.0, accuracyMeters = 4f, speedMps = 3.5f),
        )
        clock.advanceMs(20_000L)
        sessionManager.onGpsFix(
            GpsSample(latitude = 37.7708, longitude = -122.4190, altitudeMeters = 24.0, accuracyMeters = 4f, speedMps = 3.6f),
        )
        sessionManager.finishSessionForReview()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pendingDraft != null)

        // Save draft commits to Room and sets lastSavedSessionId
        viewModel.onAction(
            TrackingAction.SavePendingDraft(
                title = "Sunset Tempo Run",
                activityType = ActivityType.RUNNING,
                notes = "Strong finish",
                perceivedEffort = 8,
                applyPrivacyTrimOnSave = false,
            ),
        )
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pendingDraft == null)
        val savedId = viewModel.uiState.value.lastSavedSessionId
        assertTrue(savedId != null && savedId > 0L)
        val persisted = trackingDao.getSessionById(savedId!!)
        assertEquals("Sunset Tempo Run", persisted?.title)
        assertEquals(8, persisted?.perceivedEffort)

        viewModel.onAction(TrackingAction.ConsumeSavedSessionNavigation)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.lastSavedSessionId == null)

        // Discard draft does not persist
        val countBeforeDiscard = trackingDao.sessionsFlow.value.size
        sessionManager.startSession(ActivityType.WALKING, autoTagActivity = false)
        sessionManager.finishSessionForReview()
        advanceUntilIdle()
        viewModel.onAction(TrackingAction.DiscardPendingDraft)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pendingDraft == null)
        assertEquals(countBeforeDiscard, trackingDao.sessionsFlow.value.size)

        collectJob.cancel()
    }

    @Test
    fun exploreFiltersAndHeatmapComputePathsAndAggregateStats() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        trackingDao.sessionsFlow.value = listOf(
            TrackingSessionEntity(
                id = 100L,
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = now - 3_600_000L,
                endedAtEpochMs = now,
                activeDurationMs = 1_800_000L,
                movingDurationMs = 1_700_000L,
                distanceMeters = 5_000.0,
                steps = 4_500,
                elevationGainMeters = 90.0,
                elevationLossMeters = 85.0,
                activeCaloriesKcal = 350.0,
                averagePaceSecPerKm = 340.0,
                maxSpeedMps = 4.5,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
                title = "Park Loop",
                sessionKind = SessionKind.ACTIVITY_SESSION.name,
            ),
        )
        trackingDao.pointsBySession.value = mapOf(
            100L to listOf(
                LocationPointEntity(1L, 100L, 37.7700, -122.4200, 20.0, 20.0, 4f, 3.2f, now - 3_000_000L, false),
                LocationPointEntity(2L, 100L, 37.7720, -122.4180, 28.0, 28.0, 4f, 3.6f, now - 2_000_000L, false),
            ),
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        viewModel.onAction(TrackingAction.SelectTab(TrackingTab.EXPLORE))
        viewModel.onAction(TrackingAction.SelectExploreTimeframe(ExploreTimeframe.ALL_TIME))
        viewModel.onAction(TrackingAction.SelectExploreOverlayMode(ExploreOverlayMode.HEATMAP))
        viewModel.onAction(TrackingAction.SelectExplorePathColorMode(ExplorePathColorMode.GRADE))
        viewModel.onAction(TrackingAction.SelectExploreKindFilter(SessionKindFilter.ACTIVITY))
        viewModel.onAction(TrackingAction.SelectExploreActivityFilter(ActivityType.RUNNING))
        viewModel.onAction(TrackingAction.SelectExploreSession(100L))
        advanceUntilIdle()

        val explore = viewModel.uiState.value.exploreState
        assertEquals(TrackingTab.EXPLORE, viewModel.uiState.value.selectedTab)
        assertEquals(ExploreOverlayMode.HEATMAP, explore.overlayMode)
        assertEquals(ExplorePathColorMode.GRADE, explore.pathColorMode)
        assertEquals(1, explore.paths.size)
        assertTrue(explore.heatmapCells.isNotEmpty())
        assertEquals(100L, explore.selectedSessionId)
        assertEquals(5_000.0, explore.stats.totalDistanceMeters, 0.01)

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

    @Test
    fun previewLocationGpsSignalAndApproximateOnlyPermissionFlow() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.onAction(
            TrackingAction.UpdatePermissions(
                PermissionStatus(
                    hasLocationPermission = true,
                    hasFineLocationPermission = false,
                    isSystemLocationEnabled = true,
                ),
            ),
        )
        sessionManager.onPreviewLocation(
            sample = GpsSample(latitude = 12.9716, longitude = 77.5946, accuracyMeters = 1200f),
            provider = "Network",
        )
        advanceUntilIdle()

        val approxState = viewModel.uiState.value
        assertFalse(approxState.permissionStatus.allGranted)
        assertFalse(approxState.permissionStatus.hasFineLocationPermission)
        assertEquals(GpsSignalState.APPROXIMATE_ONLY, approxState.gpsSignal.state)
        assertEquals(12.9716, approxState.previewLocation?.latitude ?: 0.0, 1e-5)
        assertTrue(serviceController.recordedCalls.contains("refreshCurrentLocation"))

        // Upgrade to fine location mid-session refreshes active service updates
        sessionManager.startSession(ActivityType.RUNNING, autoTagActivity = false)
        viewModel.onAction(
            TrackingAction.UpdatePermissions(
                PermissionStatus(
                    hasLocationPermission = true,
                    hasFineLocationPermission = true,
                    isSystemLocationEnabled = true,
                ),
            ),
        )
        advanceUntilIdle()
        assertTrue(serviceController.recordedCalls.contains("refreshLocationUpdates"))

        collectJob.cancel()
    }

    @Test
    fun gpsSignalPillFormatter_displaysHonestProviderAccuracyAndState() {
        assertEquals(
            "GPS locked • ±8m (Fused)",
            TrackingFormatters.formatGpsSignalPill(
                signal = GpsSignalInfo(
                    state = GpsSignalState.LOCKED,
                    lastFixAccuracyMeters = 8.2f,
                    lastFixProvider = "Fused",
                ),
                hasLocationPermission = true,
                hasFineLocationPermission = true,
                isSystemLocationEnabled = true,
            ),
        )
        assertEquals(
            "Refining GPS • ±64m",
            TrackingFormatters.formatGpsSignalPill(
                signal = GpsSignalInfo(
                    state = GpsSignalState.ACQUIRING_COARSE,
                    lastFixAccuracyMeters = 64f,
                    lastFixProvider = "Network",
                ),
                hasLocationPermission = true,
                hasFineLocationPermission = true,
                isSystemLocationEnabled = true,
            ),
        )
        assertEquals(
            "Approximate • ±1.2km",
            TrackingFormatters.formatGpsSignalPill(
                signal = GpsSignalInfo(
                    state = GpsSignalState.APPROXIMATE_ONLY,
                    lastFixAccuracyMeters = 1_200f,
                    lastFixProvider = "Network",
                ),
                hasLocationPermission = true,
                hasFineLocationPermission = false,
                isSystemLocationEnabled = true,
            ),
        )
        assertEquals(
            "Acquiring GPS fix...",
            TrackingFormatters.formatGpsSignalPill(
                signal = GpsSignalInfo(state = GpsSignalState.SEARCHING),
                hasLocationPermission = true,
                hasFineLocationPermission = true,
                isSystemLocationEnabled = true,
            ),
        )
        assertEquals(
            "Location services off",
            TrackingFormatters.formatGpsSignalPill(
                signal = GpsSignalInfo(state = GpsSignalState.DISABLED),
                hasLocationPermission = true,
                hasFineLocationPermission = true,
                isSystemLocationEnabled = false,
            ),
        )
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

    override fun start(
        activityType: ActivityType,
        autoTagActivity: Boolean,
        sessionKind: SessionKind,
    ) {
        recordedCalls.add("start:${activityType.name}:$autoTagActivity:${sessionKind.name}")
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

    override fun finishForReview() {
        recordedCalls.add("finishForReview")
    }

    override fun stop() {
        recordedCalls.add("stop")
    }

    override fun refreshCurrentLocation() {
        recordedCalls.add("refreshCurrentLocation")
    }

    override fun refreshLocationUpdates() {
        recordedCalls.add("refreshLocationUpdates")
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
