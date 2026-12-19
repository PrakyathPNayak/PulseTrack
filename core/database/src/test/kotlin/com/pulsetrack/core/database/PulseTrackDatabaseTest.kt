package com.pulsetrack.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulsetrack.core.database.entity.CachedFoodEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.NutritionLogEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PulseTrackDatabaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: PulseTrackDatabase
    private lateinit var seeder: DatabaseSeeder

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PulseTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        seeder = DatabaseSeeder(
            userProfileDao = database.userProfileDao(),
            hydrationDao = database.hydrationDao(),
            utilityDao = database.utilityDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `seeder populates defaults idempotently`() = runTest {
        seeder.seedIfEmpty(nowEpochMs = 10_000L)
        seeder.seedIfEmpty(nowEpochMs = 20_000L)

        val profile = database.userProfileDao().getProfile()
        assertNotNull(profile)
        assertEquals(10_000L, profile?.updatedAtEpochMs)

        val vessels = database.hydrationDao().getVesselPresets()
        assertEquals(4, vessels.size)
        assertEquals(listOf("Glass", "Bottle", "Gym Bottle", "Coffee"), vessels.map { it.name })

        val utilityProfiles = database.utilityDao().getProfiles()
        assertEquals(listOf("Gym", "HIIT", "Daily Habits"), utilityProfiles.map { it.name })

        val allItems = database.utilityDao().observeAllItems().first()
        assertEquals(7, allItems.size)
    }

    @Test
    fun `deleting tracking session cascades location points`() = runTest {
        val sessionId = database.trackingDao().insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = 1000L,
                endedAtEpochMs = 2000L,
                activeDurationMs = 1000L,
                distanceMeters = 500.0,
                steps = 600,
                elevationGainMeters = 10.0,
                elevationLossMeters = 5.0,
                activeCaloriesKcal = 40.0,
                averagePaceSecPerKm = 300.0,
                maxSpeedMps = 4.0,
                elevationSource = ElevationSource.GPS.name,
                isCompleted = true,
                notes = "",
            ),
        )
        database.trackingDao().insertLocationPoint(
            LocationPointEntity(
                sessionId = sessionId,
                latitude = 37.0,
                longitude = -122.0,
                altitudeMeters = 20.0,
                barometricAltitudeMeters = null,
                accuracyMeters = 5f,
                speedMps = 3f,
                recordedAtEpochMs = 1500L,
                isMaskedByPrivacyZone = false,
            ),
        )
        assertEquals(1, database.trackingDao().getLocationPoints(sessionId).size)

        database.trackingDao().deleteSession(sessionId)
        assertTrue(database.trackingDao().getLocationPoints(sessionId).isEmpty())
        assertTrue(database.trackingDao().observeAllLocationPoints().first().isEmpty())
    }

    @Test
    fun `tracking dao updates metadata and filters sessions and location points by range`() = runTest {
        val dao = database.trackingDao()
        val s1 = dao.insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.WALKING.name,
                startedAtEpochMs = 10_000L,
                endedAtEpochMs = 20_000L,
                activeDurationMs = 10_000L,
                distanceMeters = 1_200.0,
                steps = 1_500,
                elevationGainMeters = 15.0,
                elevationLossMeters = 12.0,
                activeCaloriesKcal = 80.0,
                averagePaceSecPerKm = 500.0,
                maxSpeedMps = 2.0,
                elevationSource = ElevationSource.GPS.name,
                isCompleted = true,
                notes = "Initial note",
                title = "Morning Walk",
                movingDurationMs = 9_500L,
            ),
        )
        val s2 = dao.insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = 50_000L,
                endedAtEpochMs = 80_000L,
                activeDurationMs = 30_000L,
                distanceMeters = 5_000.0,
                steps = 5_200,
                elevationGainMeters = 40.0,
                elevationLossMeters = 35.0,
                activeCaloriesKcal = 340.0,
                averagePaceSecPerKm = 310.0,
                maxSpeedMps = 4.5,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
                title = "Evening Run",
                movingDurationMs = 28_000L,
                perceivedEffort = 7,
            ),
        )

        dao.insertLocationPoints(
            listOf(
                LocationPointEntity(
                    sessionId = s1,
                    latitude = 37.77,
                    longitude = -122.41,
                    altitudeMeters = 10.0,
                    barometricAltitudeMeters = null,
                    accuracyMeters = 5f,
                    speedMps = 1.5f,
                    recordedAtEpochMs = 12_000L,
                    isMaskedByPrivacyZone = false,
                ),
                LocationPointEntity(
                    sessionId = s2,
                    latitude = 37.78,
                    longitude = -122.42,
                    altitudeMeters = 20.0,
                    barometricAltitudeMeters = null,
                    accuracyMeters = 4f,
                    speedMps = 3.5f,
                    recordedAtEpochMs = 60_000L,
                    isMaskedByPrivacyZone = false,
                ),
                LocationPointEntity(
                    sessionId = s2,
                    latitude = 37.79,
                    longitude = -122.43,
                    altitudeMeters = 25.0,
                    barometricAltitudeMeters = null,
                    accuracyMeters = 4f,
                    speedMps = 3.8f,
                    recordedAtEpochMs = 75_000L,
                    isMaskedByPrivacyZone = false,
                ),
            ),
        )

        dao.updateSessionMetadata(
            sessionId = s1,
            title = "Tempo Park Run",
            activityType = ActivityType.RUNNING.name,
            notes = "Felt strong",
            perceivedEffort = 9,
        )
        val updated = dao.getSessionById(s1)
        assertNotNull(updated)
        assertEquals("Tempo Park Run", updated?.title)
        assertEquals(ActivityType.RUNNING.name, updated?.activityType)
        assertEquals("Felt strong", updated?.notes)
        assertEquals(9, updated?.perceivedEffort)

        val rangeSessions = dao.observeSessionsInRange(40_000L, 90_000L).first()
        assertEquals(listOf(s2), rangeSessions.map { it.id })

        val allPoints = dao.observeAllLocationPoints().first()
        assertEquals(3, allPoints.size)
        assertEquals(listOf(12_000L, 60_000L, 75_000L), allPoints.map { it.recordedAtEpochMs })

        val rangePoints = dao.observeLocationPointsInRange(50_000L, 70_000L).first()
        assertEquals(1, rangePoints.size)
        assertEquals(60_000L, rangePoints.first().recordedAtEpochMs)
    }

    @Test
    fun `user preferences datastore persists theme, onboarding, cards, and reminders`() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val prefsFile = File(tempFolder.newFolder(), "test.preferences_pb")
            val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { prefsFile },
            )
            val store = UserPreferencesDataStore(dataStore)

            val initial = store.preferences.first()
            assertEquals(ThemeMode.OLED_DARK, initial.themeMode)
            assertEquals(false, initial.onboardingCompleted)

            store.setThemeMode(ThemeMode.LIGHT)
            store.setDynamicColor(true)
            store.setOnboardingCompleted(true)
            store.setActiveUtilityProfileId(2L)
            store.setHydrationReminder(enabled = false, intervalMinutes = 60)
            store.setDashboardCards(
                listOf(
                    DashboardCardConfig(DashboardCardType.HYDRATION, visible = true, sortOrder = 0),
                    DashboardCardConfig(DashboardCardType.STEPS, visible = false, sortOrder = 1),
                ),
            )

            val updated = store.preferences.first()
            assertEquals(ThemeMode.LIGHT, updated.themeMode)
            assertEquals(true, updated.dynamicColor)
            assertEquals(true, updated.onboardingCompleted)
            assertEquals(2L, updated.activeUtilityProfileId)
            assertEquals(false, updated.hydrationReminderEnabled)
            assertEquals(60, updated.hydrationReminderIntervalMinutes)
            assertEquals(2, updated.dashboardCards.size)
            assertEquals(DashboardCardType.HYDRATION, updated.dashboardCards.first().type)

            assertEquals(CalorieGoalMode.MAINTAIN, initial.calorieGoalMode)
            assertEquals(null, initial.customDailyCalorieGoal)
            assertEquals(30, initial.macroProteinPct)
            assertEquals(40, initial.macroCarbsPct)
            assertEquals(30, initial.macroFatPct)
            assertEquals("", initial.fatSecretClientId)

            store.setCalorieGoalMode(CalorieGoalMode.LOSE)
            store.setCustomDailyCalorieGoal(2100)
            store.setMacroSplit(proteinPct = 35, carbsPct = 35, fatPct = 30)
            store.setFatSecretCredentials(
                clientId = "  test-client-id  ",
                clientSecret = "  test-secret  ",
                proxyBaseUrl = " https://proxy.example.com ",
            )
            val nutritionPrefs = store.preferences.first()
            assertEquals(CalorieGoalMode.LOSE, nutritionPrefs.calorieGoalMode)
            assertEquals(2100, nutritionPrefs.customDailyCalorieGoal)
            assertEquals(35, nutritionPrefs.macroProteinPct)
            assertEquals(35, nutritionPrefs.macroCarbsPct)
            assertEquals(30, nutritionPrefs.macroFatPct)
            assertEquals("test-client-id", nutritionPrefs.fatSecretClientId)
            assertEquals("test-secret", nutritionPrefs.fatSecretClientSecret)
            assertEquals("https://proxy.example.com", nutritionPrefs.fatSecretProxyBaseUrl)

            store.setCustomDailyCalorieGoal(null)
            assertEquals(null, store.preferences.first().customDailyCalorieGoal)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `nutrition dao supports crud range queries favorites custom filter and cached search`() = runTest {
        val dao = database.nutritionDao()
        val id1 = dao.insertLog(
            NutritionLogEntity(
                foodId = "f1",
                foodName = "Banana",
                brandName = null,
                mealType = MealType.BREAKFAST.name,
                servingDescription = "1 medium",
                servingsCount = 1.0,
                caloriesKcal = 105.0,
                proteinGrams = 1.3,
                carbsGrams = 27.0,
                fatGrams = 0.4,
                saturatedFatGrams = 0.1,
                polyunsaturatedFatGrams = 0.1,
                monounsaturatedFatGrams = 0.0,
                transFatGrams = 0.0,
                cholesterolMg = 0.0,
                sodiumMg = 1.0,
                potassiumMg = 422.0,
                fiberGrams = 3.1,
                sugarGrams = 14.4,
                addedSugarsGrams = 0.0,
                vitaminAMcg = 4.0,
                vitaminCMg = 10.3,
                vitaminDMcg = 0.0,
                calciumMg = 6.0,
                ironMg = 0.3,
                source = FoodSource.FATSECRET.name,
                loggedAtEpochMs = 10_000L,
            ),
        )
        val id2 = dao.insertLog(
            NutritionLogEntity(
                foodId = "f2",
                foodName = "Protein Shake",
                brandName = "Optimum",
                mealType = MealType.SNACKS.name,
                servingDescription = "1 scoop",
                servingsCount = 2.0,
                caloriesKcal = 240.0,
                proteinGrams = 48.0,
                carbsGrams = 6.0,
                fatGrams = 2.0,
                saturatedFatGrams = 1.0,
                polyunsaturatedFatGrams = 0.0,
                monounsaturatedFatGrams = 0.0,
                transFatGrams = 0.0,
                cholesterolMg = 60.0,
                sodiumMg = 260.0,
                potassiumMg = 300.0,
                fiberGrams = 0.0,
                sugarGrams = 2.0,
                addedSugarsGrams = 0.0,
                vitaminAMcg = 0.0,
                vitaminCMg = 0.0,
                vitaminDMcg = 0.0,
                calciumMg = 260.0,
                ironMg = 0.0,
                source = FoodSource.CUSTOM.name,
                loggedAtEpochMs = 50_000L,
            ),
        )

        assertEquals(listOf(id2, id1), dao.observeRecentLogs(limit = 10).first().map { it.id })
        assertEquals(listOf(id2), dao.observeLogsInRange(40_000L, 60_000L).first().map { it.id })
        assertEquals(listOf(id1), dao.getLogsInRange(0L, 20_000L).map { it.id })

        val updatedEntity = dao.getLogsInRange(0L, 20_000L).first().copy(caloriesKcal = 120.0)
        dao.updateLog(updatedEntity)
        assertEquals(120.0, dao.getLogsInRange(0L, 20_000L).first().caloriesKcal, 1e-6)

        dao.deleteLog(id1)
        assertEquals(listOf(id2), dao.observeRecentLogs(limit = 10).first().map { it.id })

        dao.upsertCachedFood(
            CachedFoodEntity(
                foodId = "fs-1",
                name = "Chicken Breast",
                brandName = null,
                foodType = "Generic",
                source = FoodSource.FATSECRET.name,
                servingsJson = "[]",
                allergensJson = "[]",
                preferencesJson = "[]",
                foodUrl = null,
                isFavorite = false,
                lastUsedEpochMs = 1_000L,
            ),
        )
        dao.upsertCachedFood(
            CachedFoodEntity(
                foodId = "cust-1",
                name = "Homemade Chili",
                brandName = "Kitchen",
                foodType = "Custom",
                source = FoodSource.CUSTOM.name,
                servingsJson = "[]",
                allergensJson = "[]",
                preferencesJson = "[]",
                foodUrl = null,
                isFavorite = false,
                lastUsedEpochMs = 2_000L,
            ),
        )

        assertEquals(2, dao.observeCachedFoods().first().size)
        assertEquals(listOf("cust-1"), dao.observeCustomFoods().first().map { it.foodId })
        assertEquals(listOf("cust-1"), dao.searchCachedFoods("kitchen").map { it.foodId })
        assertEquals(listOf("fs-1"), dao.searchCachedFoods("chicken").map { it.foodId })

        dao.setFavorite("fs-1", true)
        assertEquals(listOf("fs-1"), dao.observeFavoriteFoods().first().map { it.foodId })
        assertEquals("fs-1", dao.observeCachedFoods().first().first().foodId)

        dao.deleteCachedFood("cust-1")
        assertEquals(listOf("fs-1"), dao.observeCachedFoods().first().map { it.foodId })
    }
}
