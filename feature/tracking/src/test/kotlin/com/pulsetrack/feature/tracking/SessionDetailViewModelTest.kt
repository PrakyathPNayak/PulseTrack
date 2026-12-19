package com.pulsetrack.feature.tracking

import androidx.lifecycle.SavedStateHandle
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.UiState
import com.pulsetrack.feature.tracking.model.RouteColorMode
import com.pulsetrack.feature.tracking.model.SessionDetailAction
import com.pulsetrack.feature.tracking.viewmodel.SessionDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var trackingDao: FakeTrackingDao
    private lateinit var privacyZoneDao: FakePrivacyZoneDao
    private lateinit var profileDao: FakeUserProfileDao

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        trackingDao = FakeTrackingDao()
        privacyZoneDao = FakePrivacyZoneDao()
        profileDao = FakeUserProfileDao()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun replayPlaybackAdvancesAndStopsAtEndAndScrubPausesReplay() = runTest(testDispatcher) {
        val baseTime = 1_700_000_000_000L
        trackingDao.sessionsFlow.value = listOf(
            TrackingSessionEntity(
                id = 42L,
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = baseTime,
                endedAtEpochMs = baseTime + 600_000L,
                activeDurationMs = 600_000L,
                distanceMeters = 2200.0,
                steps = 2100,
                elevationGainMeters = 45.0,
                elevationLossMeters = 30.0,
                activeCaloriesKcal = 185.0,
                averagePaceSecPerKm = 272.0,
                maxSpeedMps = 4.4,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
            ),
        )
        trackingDao.pointsBySession.value = mapOf(
            42L to (0..4).map { idx ->
                LocationPointEntity(
                    id = idx.toLong() + 1L,
                    sessionId = 42L,
                    latitude = 37.7700 + idx * 0.005,
                    longitude = -122.4194,
                    altitudeMeters = 20.0 + idx * 10.0,
                    barometricAltitudeMeters = 20.0 + idx * 10.0,
                    accuracyMeters = 4f,
                    speedMps = 3.8f,
                    recordedAtEpochMs = baseTime + idx * 150_000L,
                    isMaskedByPrivacyZone = false,
                )
            },
        )

        val viewModel = SessionDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to 42L)),
            trackingDao = trackingDao,
            privacyZoneDao = privacyZoneDao,
            userProfileDao = profileDao,
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        val initial = viewModel.uiState.value as UiState.Success
        assertEquals(5, initial.data.routePoints.size)
        assertTrue(initial.data.splits.isNotEmpty())
        assertNotNull(initial.data.replayMarker)

        // Start animated replay
        viewModel.onAction(SessionDetailAction.ToggleReplayPlayback)
        advanceTimeBy(550L)
        val midState = viewModel.uiState.value as UiState.Success
        assertTrue(midState.data.isReplaying)
        assertTrue(midState.data.replayProgress > 0.05f)

        // Scrubbing pauses replay and sets exact position
        viewModel.onAction(SessionDetailAction.ScrubReplay(0.65f))
        advanceUntilIdle()
        val scrubbed = viewModel.uiState.value as UiState.Success
        assertFalse(scrubbed.data.isReplaying)
        assertEquals(0.65f, scrubbed.data.replayProgress, 0.001f)
        assertEquals(0.65f, scrubbed.data.replayMarker!!.progress, 0.001f)

        // Play to end auto-stops at 1.0f
        viewModel.onAction(SessionDetailAction.SelectRouteColorMode(RouteColorMode.GRADE))
        viewModel.onAction(SessionDetailAction.ToggleReplayPlayback)
        advanceTimeBy(3_000L)
        advanceUntilIdle()
        val finished = viewModel.uiState.value as UiState.Success
        assertFalse(finished.data.isReplaying)
        assertEquals(1.0f, finished.data.replayProgress, 0.001f)
        assertEquals(RouteColorMode.GRADE, finished.data.routeColorMode)

        // Reset returns to 0f
        viewModel.onAction(SessionDetailAction.ResetReplay)
        advanceUntilIdle()
        val reset = viewModel.uiState.value as UiState.Success
        assertEquals(0f, reset.data.replayProgress, 0.001f)

        collectJob.cancel()
    }

    @Test
    fun missingSessionEmitsErrorState() = runTest(testDispatcher) {
        val viewModel = SessionDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to 999L)),
            trackingDao = trackingDao,
            privacyZoneDao = privacyZoneDao,
            userProfileDao = profileDao,
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is UiState.Error)
        collectJob.cancel()
    }

    @Test
    fun editMetadataLayerStyleAndDeleteSessionPersistToDao() = runTest(testDispatcher) {
        val baseTime = 1_700_000_000_000L
        trackingDao.sessionsFlow.value = listOf(
            TrackingSessionEntity(
                id = 77L,
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = baseTime,
                endedAtEpochMs = baseTime + 600_000L,
                activeDurationMs = 600_000L,
                movingDurationMs = 580_000L,
                distanceMeters = 2_000.0,
                steps = 1_900,
                elevationGainMeters = 30.0,
                elevationLossMeters = 20.0,
                activeCaloriesKcal = 150.0,
                averagePaceSecPerKm = 290.0,
                maxSpeedMps = 4.2,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "Initial notes",
                title = "Morning Jog",
                perceivedEffort = 5,
            ),
        )

        val viewModel = SessionDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to 77L)),
            trackingDao = trackingDao,
            privacyZoneDao = privacyZoneDao,
            userProfileDao = profileDao,
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        viewModel.onAction(SessionDetailAction.SelectMapLayerStyle(MapLayerStyle.TOPO))
        viewModel.onAction(
            SessionDetailAction.UpdateSessionMetadata(
                title = "Ridge Trail Run",
                activityType = ActivityType.HIKING,
                notes = "Technical climb",
                perceivedEffort = 8,
            ),
        )
        advanceUntilIdle()

        val updated = viewModel.uiState.value as UiState.Success
        assertEquals(MapLayerStyle.TOPO, updated.data.mapLayerStyle)
        assertEquals("Ridge Trail Run", updated.data.session.title)
        assertEquals(ActivityType.HIKING, updated.data.session.activityType)
        assertEquals("Technical climb", updated.data.session.notes)
        assertEquals(8, updated.data.session.perceivedEffort)

        viewModel.onAction(SessionDetailAction.DeleteSession)
        advanceUntilIdle()

        assertTrue(trackingDao.getSessionById(77L) == null)
        collectJob.cancel()
    }
}

internal class FakePrivacyZoneDao : PrivacyZoneDao {
    val zonesFlow = MutableStateFlow<List<PrivacyZoneEntity>>(emptyList())
    override fun observeAllZones(): Flow<List<PrivacyZoneEntity>> = zonesFlow
    override fun observeEnabledZones(): Flow<List<PrivacyZoneEntity>> =
        zonesFlow.map { list -> list.filter { it.isEnabled } }

    override suspend fun getEnabledZones(): List<PrivacyZoneEntity> =
        zonesFlow.value.filter { it.isEnabled }

    override suspend fun insertZone(zone: PrivacyZoneEntity): Long = 1L
    override suspend fun updateZone(zone: PrivacyZoneEntity) = Unit
    override suspend fun deleteZone(zone: PrivacyZoneEntity) = Unit
    override suspend fun deleteZoneById(id: Long) = Unit
}
