package com.pulsetrack.feature.nutrition

import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FatSecretBuildConfigCredentials
import com.pulsetrack.feature.nutrition.data.FatSecretResult
import com.pulsetrack.feature.nutrition.data.FoodSearchFilter
import com.pulsetrack.feature.nutrition.data.FoodSearchResult
import com.pulsetrack.feature.nutrition.data.NutritionRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeNutritionRepository : NutritionRepository {
    private val logsFlow = MutableStateFlow<List<NutritionLog>>(emptyList())
    private val cachedFoodsFlow = MutableStateFlow<List<FoodItem>>(emptyList())
    private val _lastApiStatus = MutableStateFlow<FatSecretApiStatus>(FatSecretApiStatus.Ready)
    private var nextId = 1L
    var lookupResult: FatSecretResult<FoodItem> = FatSecretResult.IpNotAllowlisted("152.57.65.186", "Invalid IP")

    override val lastApiStatus: StateFlow<FatSecretApiStatus> = _lastApiStatus

    override fun observeLogsForDay(epochDay: Long, zoneId: ZoneId): Flow<List<NutritionLog>> {
        val date = LocalDate.ofEpochDay(epochDay)
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return observeLogsInRange(start, end)
    }

    override fun observeLogsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<NutritionLog>> =
        logsFlow.map { list -> list.filter { it.loggedAtEpochMs in startEpochMs..endEpochMs } }

    override fun observeFavoriteFoods(): Flow<List<FoodItem>> =
        cachedFoodsFlow.map { list -> list.filter { it.isFavorite } }

    override fun observeCustomFoods(): Flow<List<FoodItem>> =
        cachedFoodsFlow.map { list -> list.filter { it.source == FoodSource.CUSTOM } }

    override fun observeRecentFoods(): Flow<List<FoodItem>> = cachedFoodsFlow

    override suspend fun searchFoods(query: String, filter: FoodSearchFilter): FoodSearchResult =
        FoodSearchResult(cachedFoodsFlow.value, _lastApiStatus.value, false)

    override suspend fun lookupFoodById(foodId: String): FatSecretResult<FoodItem> {
        val result = lookupResult
        if (result is FatSecretResult.IpNotAllowlisted) {
            _lastApiStatus.value = FatSecretApiStatus.IpNotAllowlisted(result.detectedIp, result.message)
        } else if (result is FatSecretResult.Success) {
            _lastApiStatus.value = FatSecretApiStatus.Live()
            cachedFoodsFlow.value = cachedFoodsFlow.value + result.data
        }
        return result
    }

    override suspend fun fetchFoodDetail(food: FoodItem): FatSecretResult<FoodItem> =
        FatSecretResult.Success(food)

    override suspend fun logFood(
        food: FoodItem,
        serving: FoodServing,
        servingsCount: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long {
        val id = nextId++
        val log = NutritionLog(
            id = id,
            foodId = food.foodId,
            foodName = food.name,
            brandName = food.brandName,
            mealType = mealType,
            servingDescription = serving.description,
            servingsCount = servingsCount,
            nutrition = serving.nutrition.scale(servingsCount),
            source = food.source,
            loggedAtEpochMs = loggedAtEpochMs,
        )
        logsFlow.value = logsFlow.value + log
        return id
    }

    override suspend fun quickAddCalories(
        name: String,
        caloriesKcal: Double,
        proteinGrams: Double,
        carbsGrams: Double,
        fatGrams: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long {
        val id = nextId++
        logsFlow.value = logsFlow.value + NutritionLog(
            id = id,
            foodId = "quick_$id",
            foodName = name,
            mealType = mealType,
            servingDescription = "1 quick entry",
            servingsCount = 1.0,
            nutrition = NutritionFacts(caloriesKcal, proteinGrams, carbsGrams, fatGrams),
            source = FoodSource.CUSTOM,
            loggedAtEpochMs = loggedAtEpochMs,
        )
        return id
    }

    override suspend fun updateLog(log: NutritionLog) {
        logsFlow.value = logsFlow.value.map { if (it.id == log.id) log else it }
    }

    override suspend fun deleteLog(id: Long) {
        logsFlow.value = logsFlow.value.filterNot { it.id == id }
    }

    override suspend fun restoreLog(log: NutritionLog): Long {
        logsFlow.value = logsFlow.value + log
        return log.id
    }

    override suspend fun saveCustomFood(
        name: String,
        brandName: String?,
        servingDescription: String,
        metricAmount: Double?,
        metricUnit: String?,
        nutrition: NutritionFacts,
    ): FoodItem {
        val id = "custom_${nextId++}"
        val food = FoodItem(
            foodId = id,
            name = name,
            brandName = brandName,
            source = FoodSource.CUSTOM,
            servings = persistentListOf(
                FoodServing("${id}_s", servingDescription, metricAmount, metricUnit, nutrition = nutrition, isDefault = true),
            ),
        )
        cachedFoodsFlow.value = cachedFoodsFlow.value + food
        return food
    }

    override suspend fun toggleFavorite(food: FoodItem): Boolean = !food.isFavorite

    override suspend fun resetApiStatus() {
        _lastApiStatus.value = FatSecretApiStatus.Ready
    }
}

private class FakePreferencesRepo : NutritionPreferencesRepository {
    override val preferences = MutableStateFlow(UserPreferences())
    override suspend fun setCalorieGoalMode(mode: CalorieGoalMode) {
        preferences.value = preferences.value.copy(calorieGoalMode = mode)
    }
    override suspend fun setCustomDailyCalorieGoal(goalKcal: Int?) {
        preferences.value = preferences.value.copy(customDailyCalorieGoal = goalKcal)
    }
    override suspend fun setMacroSplit(proteinPct: Int, carbsPct: Int, fatPct: Int) {
        preferences.value = preferences.value.copy(
            macroProteinPct = proteinPct,
            macroCarbsPct = carbsPct,
            macroFatPct = fatPct,
        )
    }
    override suspend fun setFatSecretCredentials(clientId: String, clientSecret: String, proxyBaseUrl: String) {
        preferences.value = preferences.value.copy(
            fatSecretClientId = clientId,
            fatSecretClientSecret = clientSecret,
            fatSecretProxyBaseUrl = proxyBaseUrl,
        )
    }
}

private class FakeContextRepo(
    val sessionsFlow: MutableStateFlow<List<TrackingSession>> = MutableStateFlow(emptyList()),
) : NutritionContextRepository {
    override fun observeProfile(): Flow<UserProfile?> = MutableStateFlow(UserProfile())
    override fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSession>> =
        sessionsFlow
}

@OptIn(ExperimentalCoroutinesApi::class)
class NutritionViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedNowMs = LocalDate.of(2026, 6, 15)
        .atTime(12, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createVm(
        repo: FakeNutritionRepository = FakeNutritionRepository(),
        prefs: FakePreferencesRepo = FakePreferencesRepo(),
        ctx: FakeContextRepo = FakeContextRepo(),
    ) = NutritionViewModel(
        repository = repo,
        preferencesRepository = prefs,
        contextRepository = ctx,
        buildConfigCredentials = FatSecretBuildConfigCredentials("", ""),
        clock = object : Clock {
            override fun currentTimeMs(): Long = fixedNowMs
            override fun elapsedRealtimeMs(): Long = fixedNowMs
        },
    )

    @Test
    fun quickAdd_editServing_deleteAndUndo_updateMealTotals() = runTest {
        val repo = FakeNutritionRepository()
        val vm = createVm(repo = repo)
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.onAction(NutritionAction.OpenQuickAdd(MealType.BREAKFAST))
        advanceUntilIdle()
        var content = (vm.uiState.value as UiState.Success).data
        assertNotNull(content.quickAddSheet)

        vm.onAction(
            NutritionAction.UpdateQuickAdd(
                content.quickAddSheet!!.copy(
                    name = "Protein Oats",
                    caloriesText = "400",
                    proteinText = "30",
                    carbsText = "50",
                    fatText = "8",
                ),
            ),
        )
        vm.onAction(NutritionAction.SubmitQuickAdd)
        advanceUntilIdle()

        content = (vm.uiState.value as UiState.Success).data
        assertNull(content.quickAddSheet)
        assertEquals(400.0, content.breakdown.consumedKcal, 0.001)
        val breakfast = content.mealSections.first { it.mealType == MealType.BREAKFAST }
        assertEquals(1, breakfast.logs.size)
        val logged = breakfast.logs.first()

        // Edit servings from 1 -> 1.5
        vm.onAction(NutritionAction.OpenEditLog(logged))
        vm.onAction(NutritionAction.UpdateEditLog(servingsText = "1.5", mealType = MealType.LUNCH))
        vm.onAction(NutritionAction.SubmitEditLog)
        advanceUntilIdle()

        content = (vm.uiState.value as UiState.Success).data
        assertEquals(600.0, content.breakdown.consumedKcal, 0.001)
        val lunch = content.mealSections.first { it.mealType == MealType.LUNCH }
        assertEquals(1, lunch.logs.size)

        // Delete & Undo restore
        val editedLog = lunch.logs.first()
        vm.onAction(NutritionAction.DeleteLog(editedLog))
        advanceUntilIdle()
        val event = vm.snackbarEvents.first { it is NutritionSnackbarEvent.LogDeleted } as NutritionSnackbarEvent.LogDeleted
        assertEquals(0.0, (vm.uiState.value as UiState.Success).data.breakdown.consumedKcal, 0.001)

        vm.onAction(NutritionAction.UndoDeleteLog(event.deletedLog))
        advanceUntilIdle()
        assertEquals(600.0, (vm.uiState.value as UiState.Success).data.breakdown.consumedKcal, 0.001)

        collector.cancel()
    }

    @Test
    fun calorieGoal_updatesDynamicallyWithWorkoutActiveCalories() = runTest {
        val ctx = FakeContextRepo()
        val vm = createVm(ctx = ctx)
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val baseline = (vm.uiState.value as UiState.Success).data.breakdown.totalGoalKcal

        ctx.sessionsFlow.value = listOf(
            TrackingSession(
                id = 1L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = fixedNowMs - 1_800_000L,
                endedAtEpochMs = fixedNowMs,
                activeDurationMs = 1_800_000L,
                activeCaloriesKcal = 450.0,
                isCompleted = true,
            ),
        )
        advanceUntilIdle()

        val updated = (vm.uiState.value as UiState.Success).data.breakdown
        assertEquals(450.0, updated.activeCaloriesBurned, 0.001)
        assertEquals(baseline + 450.0, updated.totalGoalKcal, 0.001)

        collector.cancel()
    }

    @Test
    fun customFood_creationLogsAndPersists() = runTest {
        val vm = createVm()
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.onAction(NutritionAction.OpenCustomFood(MealType.DINNER))
        advanceUntilIdle()
        val sheet = (vm.uiState.value as UiState.Success).data.customFoodSheet!!
        vm.onAction(
            NutritionAction.UpdateCustomFood(
                sheet.copy(
                    name = "Homemade Paneer Wrap",
                    servingDescription = "1 wrap",
                    caloriesText = "480",
                    proteinText = "28",
                    carbsText = "42",
                    fatText = "22",
                    logImmediately = true,
                ),
            ),
        )
        vm.onAction(NutritionAction.SubmitCustomFood)
        advanceUntilIdle()

        val dinner = (vm.uiState.value as UiState.Success).data.mealSections.first { it.mealType == MealType.DINNER }
        assertEquals(1, dinner.logs.size)
        assertEquals("Homemade Paneer Wrap", dinner.logs.first().foodName)
        assertEquals(480.0, dinner.totalCaloriesKcal, 0.001)

        collector.cancel()
    }

    @Test
    fun idLookup_surfacesIpAllowlistAndOpensDetailOnSuccess() = runTest {
        val repo = FakeNutritionRepository()
        val vm = createVm(repo = repo)
        val collector = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // First simulate code-21 IP block
        repo.lookupResult = FatSecretResult.IpNotAllowlisted("152.57.65.186", "Invalid IP")
        vm.onAction(NutritionAction.OpenIdLookup)
        vm.onAction(NutritionAction.UpdateIdLookupText("33691"))
        vm.onAction(NutritionAction.SubmitIdLookup)
        advanceUntilIdle()

        var state = (vm.uiState.value as UiState.Success).data
        assertTrue(state.apiStatus is FatSecretApiStatus.IpNotAllowlisted)
        assertEquals("152.57.65.186", (state.apiStatus as FatSecretApiStatus.IpNotAllowlisted).detectedIp)
        assertNotNull(state.idLookupDialog?.errorMessage)

        // Now simulate live success -> opens FoodDetailSheet
        repo.lookupResult = FatSecretResult.Success(
            FoodItem(
                foodId = "33691",
                name = "Banana",
                source = FoodSource.FATSECRET,
                servings = persistentListOf(
                    FoodServing(
                        servingId = "s1",
                        description = "1 medium (118g)",
                        nutrition = NutritionFacts(caloriesKcal = 105.0, carbsGrams = 27.0, proteinGrams = 1.3),
                        isDefault = true,
                    ),
                ),
            ),
        )
        vm.onAction(NutritionAction.SubmitIdLookup)
        advanceUntilIdle()

        state = (vm.uiState.value as UiState.Success).data
        assertNull(state.idLookupDialog)
        assertNotNull(state.foodDetailSheet)
        assertEquals("33691", state.foodDetailSheet!!.food.foodId)
        assertTrue(state.apiStatus is FatSecretApiStatus.Live)

        collector.cancel()
    }
}
