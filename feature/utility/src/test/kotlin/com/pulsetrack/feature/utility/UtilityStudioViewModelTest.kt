package com.pulsetrack.feature.utility

import com.pulsetrack.core.database.DatabaseSeeder
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.sensors.UtilityTimerController
import com.pulsetrack.feature.utility.data.UtilityRepository
import com.pulsetrack.feature.utility.model.CounterCardUiModel
import com.pulsetrack.feature.utility.model.StopwatchCardUiModel
import com.pulsetrack.feature.utility.model.TimerCardUiModel
import com.pulsetrack.feature.utility.model.UtilityAccentColor
import com.pulsetrack.feature.utility.model.UtilityItemDraft
import com.pulsetrack.feature.utility.model.UtilityStudioAction
import com.pulsetrack.feature.utility.worker.DailyCounterResetProcessor
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UtilityStudioViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var clock: FakeClock
    private lateinit var utilityDao: FakeUtilityDao
    private lateinit var timerController: UtilityTimerController
    private lateinit var timerGateway: FakeTimerServiceGateway
    private lateinit var scheduler: FakeDailyCounterResetScheduler
    private lateinit var preferencesDataStore: UserPreferencesDataStore
    private lateinit var seeder: DatabaseSeeder
    private lateinit var viewModel: UtilityStudioViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = FakeClock(elapsedMs = 100_000L, wallMs = 1_735_000_000_000L)
        utilityDao = FakeUtilityDao()
        timerController = UtilityTimerController(clock)
        timerGateway = FakeTimerServiceGateway(timerController)
        scheduler = FakeDailyCounterResetScheduler()
        preferencesDataStore = UserPreferencesDataStore(FakePreferencesDataStore())
        seeder = DatabaseSeeder(
            userProfileDao = StubUserProfileDao(),
            hydrationDao = StubHydrationDao(),
            utilityDao = utilityDao,
        )
        val processor = DailyCounterResetProcessor(utilityDao, clock)
        val repository = UtilityRepository(
            utilityDao = utilityDao,
            preferencesDataStore = preferencesDataStore,
            clock = clock,
            dailyCounterResetProcessor = processor,
            dailyCounterResetScheduler = scheduler,
        )
        viewModel = UtilityStudioViewModel(
            repository = repository,
            timerGateway = timerGateway,
            clock = clock,
            databaseSeeder = seeder,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun seedsDefaultProfilesAndPersistsActiveProfileSwitchAndCrud() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val initial = (viewModel.uiState.value as UiState.Success).data
        assertEquals(listOf("Gym", "HIIT", "Daily Habits"), initial.profiles.map { it.name })
        assertEquals("Gym", initial.activeProfileName)

        // Switch to HIIT profile and verify DataStore persistence
        val hiitProfile = initial.profiles.first { it.name == "HIIT" }
        viewModel.onAction(UtilityStudioAction.SelectProfile(hiitProfile.id))
        advanceUntilIdle()

        val afterSwitch = (viewModel.uiState.value as UiState.Success).data
        assertEquals("HIIT", afterSwitch.activeProfileName)
        assertEquals(hiitProfile.id, preferencesDataStore.preferences.first().activeUtilityProfileId)

        // Create, rename, and delete a custom profile
        viewModel.onAction(UtilityStudioAction.CreateProfile("Boxing", "bolt"))
        advanceUntilIdle()
        val afterCreate = (viewModel.uiState.value as UiState.Success).data
        assertEquals("Boxing", afterCreate.activeProfileName)
        val boxingId = afterCreate.activeProfileId!!

        viewModel.onAction(UtilityStudioAction.RenameProfile(boxingId, "Kickboxing", "bolt"))
        advanceUntilIdle()
        val afterRename = (viewModel.uiState.value as UiState.Success).data
        assertEquals("Kickboxing", afterRename.activeProfileName)

        viewModel.onAction(UtilityStudioAction.ConfirmDeleteProfile(boxingId))
        advanceUntilIdle()
        val afterDelete = (viewModel.uiState.value as UiState.Success).data
        assertFalse(afterDelete.profiles.any { it.id == boxingId })

        collectJob.cancel()
    }

    @Test
    fun boardReorderViaDragAndMoveButtonsPersistsSortOrderInRoom() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val initial = (viewModel.uiState.value as UiState.Success).data
        val initialIds = initial.items.map { it.id }
        assertEquals(3, initialIds.size)

        // Drag first item (index 0) to last (index 2) and commit
        viewModel.onAction(UtilityStudioAction.MoveItemByDrag(fromIndex = 0, toIndex = 2))
        advanceUntilIdle()
        viewModel.onAction(UtilityStudioAction.CommitDragReorder)
        advanceUntilIdle()

        val expectedAfterDrag = listOf(initialIds[1], initialIds[2], initialIds[0])
        val afterDrag = (viewModel.uiState.value as UiState.Success).data
        assertEquals(expectedAfterDrag, afterDrag.items.map { it.id })

        // Verify persisted sortOrder in Room DAO
        val persistedEntities = utilityDao.observeItemsForProfile(afterDrag.activeProfileId!!).first()
        assertEquals(expectedAfterDrag, persistedEntities.map { it.id })
        assertEquals(listOf(0, 1, 2), persistedEntities.map { it.sortOrder })

        // Accessible Move Up on the last item shifts it to middle and persists immediately
        viewModel.onAction(UtilityStudioAction.MoveItemUp(expectedAfterDrag[2]))
        advanceUntilIdle()

        val expectedAfterUp = listOf(expectedAfterDrag[0], expectedAfterDrag[2], expectedAfterDrag[1])
        val persistedAfterUp = utilityDao.observeItemsForProfile(afterDrag.activeProfileId!!).first()
        assertEquals(expectedAfterUp, persistedAfterUp.map { it.id })

        collectJob.cancel()
    }

    @Test
    fun hiitAndChainedTimersConfigureStartPauseSkipAndResetViaTimerController() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Create a custom HIIT timer with warmup + cooldown
        viewModel.onAction(
            UtilityStudioAction.SaveItem(
                UtilityItemDraft(
                    name = "Tabata Blast",
                    type = UtilityItemType.TIMER,
                    accentColor = UtilityAccentColor.CORAL,
                    timerMode = TimerMode.HIIT,
                    workSeconds = 20,
                    restSeconds = 10,
                    rounds = 2,
                    warmupSeconds = 15,
                    cooldownSeconds = 30,
                ),
            ),
        )
        advanceUntilIdle()

        val afterAdd = (viewModel.uiState.value as UiState.Success).data
        val tabata = afterAdd.items.filterIsInstance<TimerCardUiModel>().first { it.name == "Tabata Blast" }
        // Warmup + Work1 + Rest1 + Work2 + Cooldown = 5 stages
        assertEquals(5, tabata.totalStages)
        assertEquals("Warmup", tabata.currentStageLabel)

        // Start timer
        viewModel.onAction(UtilityStudioAction.ToggleTimer(tabata.id))
        advanceUntilIdle()
        assertEquals(1, timerGateway.startCalls)
        assertTrue(timerController.timerState.value.isRunning)

        // Advance 5 seconds and tick
        clock.advanceBy(5_000L)
        timerController.tick()
        advanceUntilIdle()
        val runningCard = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<TimerCardUiModel>()
            .first { it.id == tabata.id }
        assertEquals(10_000L, runningCard.remainingMs)

        // Skip stage -> Work 1/2
        viewModel.onAction(UtilityStudioAction.SkipTimerStage(tabata.id))
        advanceUntilIdle()
        val skippedCard = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<TimerCardUiModel>()
            .first { it.id == tabata.id }
        assertEquals("Work 1/2", skippedCard.currentStageLabel)
        assertEquals(20_000L, skippedCard.remainingMs)

        // Pause & reset
        viewModel.onAction(UtilityStudioAction.ToggleTimer(tabata.id))
        advanceUntilIdle()
        assertFalse(timerController.timerState.value.isRunning)

        viewModel.onAction(UtilityStudioAction.ResetTimer(tabata.id))
        advanceUntilIdle()
        val resetCard = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<TimerCardUiModel>()
            .first { it.id == tabata.id }
        assertEquals(0, resetCard.currentStageIndex)
        assertEquals("Warmup", resetCard.currentStageLabel)

        // Also test Chained timer creation
        viewModel.onAction(
            UtilityStudioAction.SaveItem(
                UtilityItemDraft(
                    name = "Mobility Flow",
                    type = UtilityItemType.TIMER,
                    accentColor = UtilityAccentColor.TEAL,
                    timerMode = TimerMode.CHAINED,
                    stages = persistentListOf(
                        TimerStage("Hamstrings", 45, isRest = false),
                        TimerStage("Hips", 60, isRest = false),
                    ),
                ),
            ),
        )
        advanceUntilIdle()
        val chained = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<TimerCardUiModel>()
            .first { it.name == "Mobility Flow" }
        assertEquals(2, chained.totalStages)
        assertEquals("Hamstrings", chained.currentStageLabel)

        collectJob.cancel()
    }

    @Test
    fun counterAdjustmentsRecordTapHistoryAndSupportMultiStepUndo() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val initial = (viewModel.uiState.value as UiState.Success).data
        val counter = initial.items.filterIsInstance<CounterCardUiModel>().first()
        assertEquals(0, counter.count)

        viewModel.onAction(UtilityStudioAction.AdjustCounter(counter.id, +5))
        clock.advanceBy(1_000L)
        viewModel.onAction(UtilityStudioAction.AdjustCounter(counter.id, +10))
        advanceUntilIdle()

        val afterTaps = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<CounterCardUiModel>()
            .first { it.id == counter.id }
        assertEquals(15, afterTaps.count)
        assertEquals(2, afterTaps.tapHistory.size)
        assertEquals(10, afterTaps.tapHistory.first().delta)

        // First Undo reverts +10 -> 5
        viewModel.onAction(UtilityStudioAction.UndoCounterTap(counter.id))
        advanceUntilIdle()
        val afterFirstUndo = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<CounterCardUiModel>()
            .first { it.id == counter.id }
        assertEquals(5, afterFirstUndo.count)
        assertEquals(1, afterFirstUndo.tapHistory.size)

        // Second Undo reverts +5 -> 0
        viewModel.onAction(UtilityStudioAction.UndoCounterTap(counter.id))
        advanceUntilIdle()
        val afterSecondUndo = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<CounterCardUiModel>()
            .first { it.id == counter.id }
        assertEquals(0, afterSecondUndo.count)
        assertTrue(afterSecondUndo.tapHistory.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun multipleStopwatchesCanStartLapAndPauseIndependently() = runTest(testDispatcher) {
        val collectJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Add a second stopwatch to the Gym board
        viewModel.onAction(
            UtilityStudioAction.SaveItem(
                UtilityItemDraft(
                    name = "Rest Splits",
                    type = UtilityItemType.STOPWATCH,
                    accentColor = UtilityAccentColor.LIME,
                ),
            ),
        )
        advanceUntilIdle()

        val stopwatches = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<StopwatchCardUiModel>()
        assertEquals(2, stopwatches.size)

        // Start both stopwatches staggered by 2 seconds (use runCurrent while live ticker is active)
        viewModel.onAction(UtilityStudioAction.ToggleStopwatch(stopwatches[0].id))
        runCurrent()
        clock.advanceBy(2_000L)
        viewModel.onAction(UtilityStudioAction.ToggleStopwatch(stopwatches[1].id))
        runCurrent()
        clock.advanceBy(3_000L)

        // Record laps on first stopwatch and pause both
        viewModel.onAction(UtilityStudioAction.RecordStopwatchLap(stopwatches[0].id))
        runCurrent()
        viewModel.onAction(UtilityStudioAction.ToggleStopwatch(stopwatches[0].id))
        viewModel.onAction(UtilityStudioAction.ToggleStopwatch(stopwatches[1].id))
        advanceUntilIdle()

        val updated = (viewModel.uiState.value as UiState.Success).data.items
            .filterIsInstance<StopwatchCardUiModel>()
        val sw0 = updated.first { it.id == stopwatches[0].id }
        val sw1 = updated.first { it.id == stopwatches[1].id }

        assertFalse(sw0.isRunning)
        assertFalse(sw1.isRunning)
        assertEquals(5_000L, sw0.elapsedMs)
        assertEquals(3_000L, sw1.elapsedMs)
        assertEquals(1, sw0.laps.size)

        collectJob.cancel()
    }
}
