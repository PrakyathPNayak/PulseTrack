package com.pulsetrack.feature.dashboard

import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.NutritionLogEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.dashboard.model.DashboardAction
import com.pulsetrack.feature.dashboard.viewmodel.DashboardViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun aggregatesTodayTelemetryAndPersistsCardCustomization() = runTest(testDispatcher) {
        val nowMs = 1_766_073_600_000L
        val clock = FakeClock(nowMs = nowMs)
        val profileDao = FakeUserProfileDao(
            initialProfile = UserProfileEntity(
                id = 1L,
                name = "Jordan",
                ageYears = 29,
                gender = Gender.MALE.name,
                heightCm = 180.0,
                weightKg = 75.0,
                dailyStepGoal = 10_000,
                dailyActiveCalorieGoal = 600,
                dailyHydrationBaseOverrideMl = null,
                unitSystem = UnitSystem.METRIC.name,
                activityMultiplier = 1.375,
                updatedAtEpochMs = nowMs,
            ),
        )
        val trackingDao = FakeTrackingDao(
            initialSessions = listOf(
                TrackingSessionEntity(
                    id = 1L,
                    activityType = ActivityType.RUNNING.name,
                    startedAtEpochMs = nowMs - 3_600_000L,
                    endedAtEpochMs = nowMs - 1_800_000L,
                    activeDurationMs = 1_800_000L,
                    distanceMeters = 5_400.0,
                    steps = 5_100,
                    elevationGainMeters = 110.0,
                    elevationLossMeters = 90.0,
                    activeCaloriesKcal = 410.0,
                    averagePaceSecPerKm = 333.0,
                    maxSpeedMps = 4.1,
                    elevationSource = ElevationSource.BAROMETER.name,
                    isCompleted = true,
                    notes = "Park tempo",
                ),
            ),
        )
        val hydrationDao = FakeHydrationDao(
            initialLogs = listOf(
                HydrationLogEntity(
                    id = 1L,
                    amountMl = 1_500,
                    effectiveMl = 1_500,
                    drinkType = DrinkType.WATER.name,
                    vesselName = "Bottle",
                    loggedAtEpochMs = nowMs - 1_200_000L,
                ),
            ),
        )
        val utilityDao = FakeUtilityDao(
            initialPinned = listOf(
                UtilityItemEntity(
                    id = 1L,
                    profileId = 1L,
                    name = "HIIT 30/15",
                    type = UtilityItemType.TIMER.name,
                    sortOrder = 0,
                    configJson = "{}",
                    isPinned = true,
                    createdAtEpochMs = nowMs,
                ),
            ),
        )
        val nutritionDao = FakeNutritionDao(
            initialLogs = listOf(
                NutritionLogEntity(
                    id = 1L,
                    foodId = "offline_chicken",
                    foodName = "Grilled Chicken Bowl",
                    brandName = null,
                    mealType = MealType.LUNCH.name,
                    servingDescription = "1 bowl",
                    servingsCount = 1.0,
                    caloriesKcal = 620.0,
                    proteinGrams = 54.0,
                    carbsGrams = 58.0,
                    fatGrams = 18.0,
                    saturatedFatGrams = 4.0,
                    polyunsaturatedFatGrams = 3.0,
                    monounsaturatedFatGrams = 6.0,
                    transFatGrams = 0.0,
                    cholesterolMg = 95.0,
                    sodiumMg = 540.0,
                    potassiumMg = 620.0,
                    fiberGrams = 7.0,
                    sugarGrams = 4.0,
                    addedSugarsGrams = 0.0,
                    vitaminAMcg = 80.0,
                    vitaminCMg = 12.0,
                    vitaminDMcg = 0.5,
                    calciumMg = 65.0,
                    ironMg = 3.2,
                    source = FoodSource.OFFLINE_CATALOG.name,
                    loggedAtEpochMs = nowMs - 900_000L,
                ),
            ),
        )
        val prefs = createTestPreferencesDataStore()
        prefs.setCalorieGoalMode(CalorieGoalMode.LOSE)

        val viewModel = DashboardViewModel(
            userProfileDao = profileDao,
            trackingDao = trackingDao,
            hydrationDao = hydrationDao,
            utilityDao = utilityDao,
            nutritionDao = nutritionDao,
            preferencesDataStore = prefs,
            clock = clock,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val initial = viewModel.uiState.value as UiState.Success
        assertEquals("Jordan", initial.data.profile.name)
        assertEquals(5_100, initial.data.todaySteps)
        assertEquals(410.0, initial.data.todayActiveCaloriesKcal, 0.01)
        assertEquals(1_500, initial.data.hydrationBreakdown.consumedEffectiveMl)
        assertEquals(620.0, initial.data.calorieBreakdown.consumedKcal, 0.01)
        assertEquals(54.0, initial.data.calorieBreakdown.consumedProteinGrams, 0.01)
        assertEquals(CalorieGoalMode.LOSE, initial.data.calorieBreakdown.goalMode)
        assertEquals(410.0, initial.data.calorieBreakdown.activeCaloriesBurned, 0.01)
        assertEquals(1, initial.data.pinnedUtilityCount)
        assertTrue(initial.data.insights.isNotEmpty())

        // Hide CALORIES card and move STEPS up to position 0
        viewModel.onAction(DashboardAction.OpenCustomizeSheet)
        viewModel.onAction(DashboardAction.ToggleCardVisibility(DashboardCardType.CALORIES, false))
        viewModel.onAction(DashboardAction.MoveCardUp(DashboardCardType.STEPS))
        advanceUntilIdle()

        val customized = (viewModel.uiState.value as UiState.Success).data
        assertTrue(customized.isCustomizeSheetOpen)
        assertFalse(customized.cardConfigs.first { it.type == DashboardCardType.CALORIES }.visible)
        assertEquals(DashboardCardType.STEPS, customized.cardConfigs.first().type)
        assertTrue(customized.visibleCards.none { it.type == DashboardCardType.CALORIES })

        // Reset defaults
        viewModel.onAction(DashboardAction.ResetCardDefaults)
        viewModel.onAction(DashboardAction.CloseCustomizeSheet)
        advanceUntilIdle()

        val reset = (viewModel.uiState.value as UiState.Success).data
        assertFalse(reset.isCustomizeSheetOpen)
        assertTrue(reset.cardConfigs.all { it.visible })
        assertEquals(DashboardCardType.CALORIES, reset.cardConfigs.first().type)

        collectorJob.cancel()
    }
}
