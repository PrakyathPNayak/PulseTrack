package com.pulsetrack.feature.hydration

import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HydrationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedNowMs = 1_760_000_000_000L // Deterministic timestamp

    private lateinit var profileDao: FakeUserProfileDao
    private lateinit var hydrationDao: FakeHydrationDao
    private lateinit var trackingDao: FakeTrackingDao
    private lateinit var preferencesRepository: FakeHydrationPreferencesRepository
    private lateinit var healthSync: FakeHydrationHealthSync
    private lateinit var reminderScheduler: FakeHydrationReminderScheduler
    private lateinit var clock: FakeHydrationClock

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = FakeHydrationClock(currentTimeMs = fixedNowMs)
        profileDao = FakeUserProfileDao(
            UserProfileEntity(
                id = 1L,
                name = "Runner",
                ageYears = 30,
                gender = Gender.MALE.name,
                heightCm = 180.0,
                weightKg = 80.0, // Base = 80 * 35 = 2800 ml
                dailyStepGoal = 10_000,
                dailyActiveCalorieGoal = 600,
                dailyHydrationBaseOverrideMl = null,
                unitSystem = UnitSystem.METRIC.name,
                activityMultiplier = 1.55,
                updatedAtEpochMs = fixedNowMs,
            ),
        )
        hydrationDao = FakeHydrationDao(
            initialVessels = listOf(
                VesselPresetEntity(
                    id = 1L,
                    name = "Glass",
                    volumeMl = 250,
                    defaultDrinkType = DrinkType.WATER.name,
                    iconKey = "local_drink",
                    sortOrder = 0,
                ),
                VesselPresetEntity(
                    id = 2L,
                    name = "Gym Bottle",
                    volumeMl = 750,
                    defaultDrinkType = DrinkType.ELECTROLYTES.name,
                    iconKey = "sports_bar",
                    sortOrder = 1,
                ),
                VesselPresetEntity(
                    id = 3L,
                    name = "Coffee",
                    volumeMl = 200,
                    defaultDrinkType = DrinkType.TEA_COFFEE.name,
                    iconKey = "coffee",
                    sortOrder = 2,
                ),
            ),
        )
        trackingDao = FakeTrackingDao(
            initialSessions = listOf(
                TrackingSessionEntity(
                    id = 10L,
                    activityType = ActivityType.RUNNING.name,
                    startedAtEpochMs = fixedNowMs - 3_600_000L,
                    endedAtEpochMs = fixedNowMs - 1_800_000L,
                    activeDurationMs = 1_800_000L,
                    distanceMeters = 6_000.0,
                    steps = 6_500,
                    elevationGainMeters = 120.0, // +240 ml
                    elevationLossMeters = 120.0,
                    activeCaloriesKcal = 450.0, // +450 ml
                    averagePaceSecPerKm = 300.0,
                    maxSpeedMps = 4.2,
                    elevationSource = ElevationSource.BAROMETER.name,
                    isCompleted = true,
                    notes = "",
                ),
            ),
        )
        preferencesRepository = FakeHydrationPreferencesRepository()
        healthSync = FakeHydrationHealthSync()
        reminderScheduler = FakeHydrationReminderScheduler()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): HydrationViewModel = HydrationViewModel(
        userProfileDao = profileDao,
        hydrationDao = hydrationDao,
        trackingDao = trackingDao,
        preferencesRepository = preferencesRepository,
        healthSync = healthSync,
        reminderScheduler = reminderScheduler,
        clock = clock,
    )

    @Test
    fun dynamicGoalCalculation_combinesProfileCaloriesAndElevation() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = (viewModel.uiState.value as UiState.Success).data
        assertEquals(2800, state.breakdown.baseGoalMl)
        assertEquals(450, state.breakdown.activityBonusMl)
        assertEquals(240, state.breakdown.altitudeBonusMl)
        assertEquals(3490, state.breakdown.totalGoalMl)
        assertEquals(0, state.breakdown.consumedEffectiveMl)
        assertEquals(3490, state.breakdown.remainingMl)

        collector.cancel()
    }

    @Test
    fun quickLogVessel_usesDefaultMultiplierAndOverrideMultiplierAndSyncsHealthConnect() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val initialVessels = (viewModel.uiState.value as UiState.Success).data.vessels
        val gymBottle = initialVessels.first { it.name == "Gym Bottle" } // 750ml, Electrolytes 1.1x = 825ml
        viewModel.onAction(HydrationAction.QuickLogVessel(gymBottle))
        advanceUntilIdle()

        var state = (viewModel.uiState.value as UiState.Success).data
        assertEquals(1, state.todayLogs.size)
        assertEquals(750, state.breakdown.consumedRawMl)
        assertEquals(825, state.breakdown.consumedEffectiveMl)
        assertEquals(listOf(750), healthSync.syncedVolumesMl)

        // Override drink type to SUGARY_ALCOHOLIC (0.5x) and tap 250ml Glass -> 125ml net
        val glass = state.vessels.first { it.name == "Glass" }
        viewModel.onAction(HydrationAction.ToggleDrinkTypeOverride(DrinkType.SUGARY_ALCOHOLIC))
        viewModel.onAction(HydrationAction.QuickLogVessel(glass))
        advanceUntilIdle()

        state = (viewModel.uiState.value as UiState.Success).data
        assertEquals(2, state.todayLogs.size)
        assertEquals(1000, state.breakdown.consumedRawMl)
        assertEquals(950, state.breakdown.consumedEffectiveMl)
        assertEquals(listOf(750, 250), healthSync.syncedVolumesMl)

        collector.cancel()
    }

    @Test
    fun deleteLogAndUndo_removesThenRestoresExactEntry() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val coffee = (viewModel.uiState.value as UiState.Success).data.vessels.first { it.name == "Coffee" }
        viewModel.onAction(HydrationAction.QuickLogVessel(coffee))
        advanceUntilIdle()

        val logged = (viewModel.uiState.value as UiState.Success).data.todayLogs.single()
        assertEquals(160, logged.effectiveMl)

        viewModel.onAction(HydrationAction.DeleteLog(logged))
        advanceUntilIdle()

        val afterDelete = (viewModel.uiState.value as UiState.Success).data
        assertTrue(afterDelete.todayLogs.isEmpty())
        assertEquals(0, afterDelete.breakdown.consumedEffectiveMl)

        val snackbarEvent = viewModel.snackbarEvents.first() as HydrationSnackbarEvent.LogDeleted
        assertEquals(logged, snackbarEvent.deletedLog)

        viewModel.onAction(HydrationAction.UndoDeleteLog(snackbarEvent.deletedLog))
        advanceUntilIdle()

        val afterUndo = (viewModel.uiState.value as UiState.Success).data
        assertEquals(1, afterUndo.todayLogs.size)
        assertEquals(160, afterUndo.breakdown.consumedEffectiveMl)
        assertEquals(logged.id, afterUndo.todayLogs.single().id)

        collector.cancel()
    }

    @Test
    fun vesselCrud_addEditAndDeleteCustomVessel() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Add new vessel
        viewModel.onAction(HydrationAction.OpenAddVessel)
        viewModel.onAction(HydrationAction.UpdateVesselName("Trail Flask"))
        viewModel.onAction(HydrationAction.UpdateVesselVolume("600"))
        viewModel.onAction(HydrationAction.UpdateVesselDrinkType(DrinkType.ELECTROLYTES))
        viewModel.onAction(HydrationAction.UpdateVesselIcon("bolt"))
        viewModel.onAction(HydrationAction.SaveVessel)
        advanceUntilIdle()

        var state = (viewModel.uiState.value as UiState.Success).data
        assertNull(state.vesselEditor)
        val created = state.vessels.firstOrNull { it.name == "Trail Flask" }
        assertNotNull(created)
        assertEquals(600, created!!.volumeMl)
        assertEquals(DrinkType.ELECTROLYTES, created.defaultDrinkType)
        assertEquals("bolt", created.iconKey)

        // Edit existing vessel
        viewModel.onAction(HydrationAction.OpenEditVessel(created))
        viewModel.onAction(HydrationAction.UpdateVesselName("Ultra Flask"))
        viewModel.onAction(HydrationAction.UpdateVesselVolume("650"))
        viewModel.onAction(HydrationAction.SaveVessel)
        advanceUntilIdle()

        state = (viewModel.uiState.value as UiState.Success).data
        val updated = state.vessels.first { it.id == created.id }
        assertEquals("Ultra Flask", updated.name)
        assertEquals(650, updated.volumeMl)

        // Delete vessel
        viewModel.onAction(HydrationAction.DeleteVessel(created.id))
        advanceUntilIdle()

        state = (viewModel.uiState.value as UiState.Success).data
        assertFalse(state.vessels.any { it.id == created.id })

        collector.cancel()
    }

    @Test
    fun customLogModal_validatesAndLogsNetAmount() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onAction(HydrationAction.OpenCustomLog)
        viewModel.onAction(HydrationAction.UpdateCustomVolume("0"))
        viewModel.onAction(HydrationAction.ConfirmCustomLog)
        advanceUntilIdle()

        var state = (viewModel.uiState.value as UiState.Success).data
        assertNotNull(state.customLogModal?.validationError)
        assertTrue(state.todayLogs.isEmpty())

        viewModel.onAction(HydrationAction.UpdateCustomVolume("400"))
        viewModel.onAction(HydrationAction.UpdateCustomDrinkType(DrinkType.TEA_COFFEE))
        viewModel.onAction(HydrationAction.ConfirmCustomLog)
        advanceUntilIdle()

        state = (viewModel.uiState.value as UiState.Success).data
        assertNull(state.customLogModal)
        assertEquals(1, state.todayLogs.size)
        assertEquals(400, state.todayLogs.single().amountMl)
        assertEquals(320, state.todayLogs.single().effectiveMl)

        collector.cancel()
    }

    @Test
    fun reminderToggleIntervalAndPostExertionScheduling() = runTest {
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onAction(HydrationAction.SelectReminderInterval(60))
        advanceUntilIdle()
        assertEquals(true to 60, reminderScheduler.lastSyncedSchedule)

        viewModel.onAction(HydrationAction.ToggleReminders(false))
        advanceUntilIdle()
        assertEquals(false to 60, reminderScheduler.lastSyncedSchedule)

        // Post-exertion should not schedule while reminders are disabled
        viewModel.notifyWorkoutCompleted(activeCaloriesKcal = 500.0, elevationGainMeters = 200.0)
        assertEquals(0, reminderScheduler.postExertionCalls)

        // Re-enable reminders and notify workout completion
        viewModel.onAction(HydrationAction.ToggleReminders(true))
        advanceUntilIdle()
        viewModel.notifyWorkoutCompleted(activeCaloriesKcal = 500.0, elevationGainMeters = 200.0)
        assertEquals(1, reminderScheduler.postExertionCalls)

        collector.cancel()
    }

    @Test
    fun imperialUnitSystem_convertsVesselVolumeOnAddAndUsesProfileBaseOverride() = runTest {
        profileDao.upsertProfile(
            profileDao.getProfile()!!.copy(
                unitSystem = UnitSystem.IMPERIAL.name,
                dailyHydrationBaseOverrideMl = 3000,
            ),
        )
        val viewModel = createViewModel()
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        var state = (viewModel.uiState.value as UiState.Success).data
        assertEquals(UnitSystem.IMPERIAL, state.unitSystem)
        assertEquals(3000, state.breakdown.baseGoalMl)
        assertEquals(3690, state.breakdown.totalGoalMl)

        viewModel.onAction(HydrationAction.OpenAddVessel)
        viewModel.onAction(HydrationAction.UpdateVesselName("Pint Glass"))
        viewModel.onAction(HydrationAction.UpdateVesselVolume("16")) // 16 fl oz ~= 473 ml
        viewModel.onAction(HydrationAction.SaveVessel)
        advanceUntilIdle()

        state = (viewModel.uiState.value as UiState.Success).data
        val created = state.vessels.first { it.name == "Pint Glass" }
        assertEquals(473, created.volumeMl)

        collector.cancel()
    }

    @Test
    fun upstreamFailureEmitsErrorStateAndRetryRecovers() = runTest {
        val failingPrefs = FakeHydrationPreferencesRepository(failOnce = true)
        val viewModel = HydrationViewModel(
            userProfileDao = profileDao,
            hydrationDao = hydrationDao,
            trackingDao = trackingDao,
            preferencesRepository = failingPrefs,
            healthSync = healthSync,
            reminderScheduler = reminderScheduler,
            clock = clock,
        )
        val collector = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is UiState.Error)

        viewModel.onAction(HydrationAction.Retry)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is UiState.Success)
        collector.cancel()
    }
}

private class FakeHydrationClock(
    private val currentTimeMs: Long,
    private val elapsedRealtimeMs: Long = 10_000L,
) : Clock {
    override fun elapsedRealtimeMs(): Long = elapsedRealtimeMs
    override fun currentTimeMs(): Long = currentTimeMs
}

private class FakeHydrationHealthSync : HydrationHealthSync {
    val syncedVolumesMl = mutableListOf<Int>()
    override suspend fun writeHydrationIfAuthorized(volumeMl: Int, loggedAtEpochMs: Long) {
        syncedVolumesMl += volumeMl
    }
}

private class FakeHydrationReminderScheduler : HydrationReminderScheduling {
    var lastSyncedSchedule: Pair<Boolean, Int>? = null
    var postExertionCalls: Int = 0

    override fun syncReminderSchedule(enabled: Boolean, intervalMinutes: Int) {
        lastSyncedSchedule = enabled to intervalMinutes
    }

    override fun schedulePeriodicInactivityCheck(intervalMinutes: Int) {
        lastSyncedSchedule = true to intervalMinutes
    }

    override fun cancelPeriodicReminders() {
        lastSyncedSchedule = false to (lastSyncedSchedule?.second ?: 90)
    }

    override fun schedulePostExertionReminder(
        workoutCaloriesKcal: Double,
        workoutElevationGainMeters: Double,
        delayMinutes: Long,
    ) {
        if (HydrationReminderPolicy.isHighExertionWorkout(workoutCaloriesKcal, workoutElevationGainMeters)) {
            postExertionCalls += 1
        }
    }
}

private class FakeHydrationPreferencesRepository(
    private var failOnce: Boolean = false,
) : HydrationPreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())

    override val preferences: Flow<UserPreferences> = flow {
        if (failOnce) {
            failOnce = false
            throw IllegalStateException("Preferences read failed")
        }
        state.collect { emit(it) }
    }

    override suspend fun setHydrationReminder(enabled: Boolean, intervalMinutes: Int) {
        state.value = state.value.copy(
            hydrationReminderEnabled = enabled,
            hydrationReminderIntervalMinutes = intervalMinutes,
        )
    }
}

private class FakeUserProfileDao(
    initialProfile: UserProfileEntity?,
) : UserProfileDao {
    private val profileFlow = MutableStateFlow(initialProfile)
    private val weightsFlow = MutableStateFlow<List<WeightLogEntity>>(emptyList())

    override fun observeProfile(): Flow<UserProfileEntity?> = profileFlow
    override suspend fun getProfile(): UserProfileEntity? = profileFlow.value
    override suspend fun upsertProfile(profile: UserProfileEntity) {
        profileFlow.value = profile
    }
    override fun observeWeightLogs(): Flow<List<WeightLogEntity>> = weightsFlow
    override fun observeWeightLogsInRange(startMs: Long, endMs: Long): Flow<List<WeightLogEntity>> = weightsFlow
    override suspend fun insertWeightLog(log: WeightLogEntity): Long = 1L
    override suspend fun deleteWeightLog(id: Long) = Unit
}

private class FakeHydrationDao(
    initialLogs: List<HydrationLogEntity> = emptyList(),
    initialVessels: List<VesselPresetEntity> = emptyList(),
) : HydrationDao {
    private val logsFlow = MutableStateFlow(initialLogs)
    private val vesselsFlow = MutableStateFlow(initialVessels)
    private var nextLogId = (initialLogs.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextVesselId = (initialVessels.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeLogsInRange(startMs: Long, endMs: Long): Flow<List<HydrationLogEntity>> =
        logsFlow.map { logs ->
            logs.filter { it.loggedAtEpochMs in startMs..endMs }
                .sortedByDescending { it.loggedAtEpochMs }
        }

    override fun observeAllLogs(): Flow<List<HydrationLogEntity>> = logsFlow

    override fun observeEffectiveMlInRange(startMs: Long, endMs: Long): Flow<Int> =
        observeLogsInRange(startMs, endMs).map { logs -> logs.sumOf { it.effectiveMl } }

    override suspend fun insertLog(log: HydrationLogEntity): Long {
        val assignedId = if (log.id == 0L) nextLogId++ else log.id
        val inserted = log.copy(id = assignedId)
        logsFlow.value = logsFlow.value.filterNot { it.id == assignedId } + inserted
        return assignedId
    }

    override suspend fun deleteLog(id: Long) {
        logsFlow.value = logsFlow.value.filterNot { it.id == id }
    }

    override fun observeVesselPresets(): Flow<List<VesselPresetEntity>> =
        vesselsFlow.map { list -> list.sortedWith(compareBy<VesselPresetEntity> { it.sortOrder }.thenBy { it.id }) }

    override suspend fun getVesselPresets(): List<VesselPresetEntity> = vesselsFlow.value

    override suspend fun insertVesselPreset(preset: VesselPresetEntity): Long {
        val assignedId = if (preset.id == 0L) nextVesselId++ else preset.id
        val inserted = preset.copy(id = assignedId)
        vesselsFlow.value = vesselsFlow.value.filterNot { it.id == assignedId } + inserted
        return assignedId
    }

    override suspend fun insertVesselPresets(presets: List<VesselPresetEntity>) {
        presets.forEach { insertVesselPreset(it) }
    }

    override suspend fun updateVesselPreset(preset: VesselPresetEntity) {
        vesselsFlow.value = vesselsFlow.value.map { if (it.id == preset.id) preset else it }
    }

    override suspend fun deleteVesselPreset(id: Long) {
        vesselsFlow.value = vesselsFlow.value.filterNot { it.id == id }
    }
}

private class FakeTrackingDao(
    initialSessions: List<TrackingSessionEntity> = emptyList(),
) : TrackingDao {
    private val sessionsFlow = MutableStateFlow(initialSessions)

    override fun observeAllSessions(): Flow<List<TrackingSessionEntity>> = sessionsFlow

    override fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSessionEntity>> =
        sessionsFlow.map { list -> list.filter { it.startedAtEpochMs in startEpochMs..endEpochMs } }

    override fun observeSessionById(sessionId: Long): Flow<TrackingSessionEntity?> =
        sessionsFlow.map { list -> list.firstOrNull { it.id == sessionId } }

    override suspend fun getSessionById(sessionId: Long): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { it.id == sessionId }

    override suspend fun getActiveSession(): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { !it.isCompleted }

    override suspend fun insertSession(session: TrackingSessionEntity): Long = session.id
    override suspend fun updateSession(session: TrackingSessionEntity) = Unit
    override suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        activityType: String,
        notes: String,
        perceivedEffort: Int?,
    ) = Unit
    override suspend fun deleteSession(sessionId: Long) = Unit
    override fun observeLocationPoints(sessionId: Long): Flow<List<LocationPointEntity>> =
        MutableStateFlow(emptyList())
    override fun observeAllLocationPoints(): Flow<List<LocationPointEntity>> =
        MutableStateFlow(emptyList())
    override fun observeLocationPointsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<LocationPointEntity>> = MutableStateFlow(emptyList())
    override suspend fun getLocationPoints(sessionId: Long): List<LocationPointEntity> = emptyList()
    override suspend fun insertLocationPoint(point: LocationPointEntity): Long = 0L
    override suspend fun insertLocationPoints(points: List<LocationPointEntity>) = Unit
    override suspend fun deleteLocationPointsForSession(sessionId: Long) = Unit
}
