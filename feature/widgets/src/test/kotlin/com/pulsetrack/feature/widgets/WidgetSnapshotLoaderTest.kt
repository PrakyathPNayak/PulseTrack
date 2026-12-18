package com.pulsetrack.feature.widgets

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulsetrack.core.database.PulseTrackDatabase
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.widgets.action.LogWaterActionCallback
import com.pulsetrack.feature.widgets.data.WidgetSnapshotLoader
import java.io.File
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetSnapshotLoaderTest {

    private lateinit var context: Context
    private lateinit var database: PulseTrackDatabase
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var prefsStore: UserPreferencesDataStore
    private lateinit var loader: WidgetSnapshotLoader
    private lateinit var tempPrefsFile: File

    private val json = Json { encodeDefaults = true }
    private val fixedZone = ZoneOffset.UTC
    // 2026-06-15T14:00:00Z
    private val fixedNowEpochMs = 1_781_532_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PulseTrackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tempPrefsFile = File(context.cacheDir, "widget_test_${UUID.randomUUID()}.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempPrefsFile },
        )
        prefsStore = UserPreferencesDataStore(dataStore)
        loader = WidgetSnapshotLoader(
            userProfileDao = database.userProfileDao(),
            hydrationDao = database.hydrationDao(),
            trackingDao = database.trackingDao(),
            utilityDao = database.utilityDao(),
            userPreferencesDataStore = prefsStore,
        )
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        tempPrefsFile.delete()
    }

    @Test
    fun emptyDatabase_loadsAllSnapshotsWithoutCrashing() = runTest {
        val snapshots = loader.loadAllSnapshots(
            nowEpochMs = fixedNowEpochMs,
            nowElapsedRealtimeMs = 10_000L,
            zoneId = fixedZone,
        )

        // Default UserProfile: 70kg UNSPECIFIED -> 70 * 33 = 2310 mL
        assertEquals(0, snapshots.quickWater.consumedEffectiveMl)
        assertEquals(2_310, snapshots.quickWater.targetMl)
        assertEquals(2_310, snapshots.quickWater.remainingMl)
        assertEquals(0f, snapshots.quickWater.progressFraction, 0.001f)

        assertEquals(0, snapshots.dailyTelemetry.steps)
        assertEquals(10_000, snapshots.dailyTelemetry.stepGoal)
        assertEquals(0, snapshots.dailyTelemetry.activeCaloriesKcal)
        assertEquals(500, snapshots.dailyTelemetry.activeCalorieGoal)
        assertEquals(0.0, snapshots.dailyTelemetry.elevationGainMeters, 0.001)
        assertEquals("Today", snapshots.dailyTelemetry.summaryBadge)

        assertFalse(snapshots.activeUtility.hasItem)
        assertEquals("EMPTY", snapshots.activeUtility.statusLabel)
    }

    @Test
    fun quickWater_dynamicGoalAndQuickLog250And500Ml() = runTest {
        // Male 80kg -> base = 2800 mL
        database.userProfileDao().upsertProfile(
            UserProfileEntity(
                id = 1L,
                name = "Alex",
                ageYears = 30,
                gender = Gender.MALE.name,
                heightCm = 180.0,
                weightKg = 80.0,
                dailyStepGoal = 12_000,
                dailyActiveCalorieGoal = 600,
                dailyHydrationBaseOverrideMl = null,
                unitSystem = UnitSystem.METRIC.name,
                activityMultiplier = 1.55,
                updatedAtEpochMs = fixedNowEpochMs,
            ),
        )
        // Today's workout: 400 kcal (+400 mL) + 125 m elevation (+250 mL) => target = 3450 mL
        database.trackingDao().insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = fixedNowEpochMs - 3_600_000L,
                endedAtEpochMs = fixedNowEpochMs - 1_800_000L,
                activeDurationMs = 1_800_000L,
                distanceMeters = 6_200.0,
                steps = 6_400,
                elevationGainMeters = 125.0,
                elevationLossMeters = 90.0,
                activeCaloriesKcal = 400.0,
                averagePaceSecPerKm = 290.0,
                maxSpeedMps = 4.2,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
            ),
        )

        // Log +250 mL and +500 mL via widget quick-log helper
        loader.logQuickWater(amountMl = LogWaterActionCallback.AMOUNT_250_ML, nowEpochMs = fixedNowEpochMs)
        loader.logQuickWater(amountMl = LogWaterActionCallback.AMOUNT_500_ML, nowEpochMs = fixedNowEpochMs + 1_000L)

        // Also log a coffee (200 mL * 0.8 = 160 effective mL)
        database.hydrationDao().insertLog(
            HydrationLogEntity(
                amountMl = 200,
                effectiveMl = 160,
                drinkType = DrinkType.TEA_COFFEE.name,
                vesselName = "Coffee",
                loggedAtEpochMs = fixedNowEpochMs - 600_000L,
            ),
        )

        val state = loader.loadQuickWaterSnapshot(
            nowEpochMs = fixedNowEpochMs,
            zoneId = fixedZone,
        )

        assertEquals(910, state.consumedEffectiveMl)
        assertEquals(950, state.consumedRawMl)
        assertEquals(3_450, state.targetMl)
        assertEquals(400, state.activityBonusMl)
        assertEquals(250, state.altitudeBonusMl)
        assertEquals(2_540, state.remainingMl)
        assertEquals(26, state.progressPercent)
        assertEquals("910 / 3,450 mL", state.primaryReadout)
    }

    @Test
    fun dailyTelemetry_aggregatesOnlyTodaySessions() = runTest {
        // Today session 1
        database.trackingDao().insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.WALKING.name,
                startedAtEpochMs = fixedNowEpochMs - 7_200_000L,
                endedAtEpochMs = fixedNowEpochMs - 5_400_000L,
                activeDurationMs = 1_800_000L,
                distanceMeters = 2_400.0,
                steps = 3_100,
                elevationGainMeters = 42.0,
                elevationLossMeters = 30.0,
                activeCaloriesKcal = 145.4,
                averagePaceSecPerKm = 750.0,
                maxSpeedMps = 1.8,
                elevationSource = ElevationSource.GPS.name,
                isCompleted = true,
                notes = "",
            ),
        )
        // Today session 2
        database.trackingDao().insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.RUNNING.name,
                startedAtEpochMs = fixedNowEpochMs - 1_800_000L,
                endedAtEpochMs = fixedNowEpochMs - 600_000L,
                activeDurationMs = 1_200_000L,
                distanceMeters = 4_000.0,
                steps = 4_250,
                elevationGainMeters = 118.0,
                elevationLossMeters = 115.0,
                activeCaloriesKcal = 272.6,
                averagePaceSecPerKm = 300.0,
                maxSpeedMps = 4.1,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
            ),
        )
        // Yesterday session (must be excluded!)
        database.trackingDao().insertSession(
            TrackingSessionEntity(
                activityType = ActivityType.HIKING.name,
                startedAtEpochMs = fixedNowEpochMs - 90_000_000L,
                endedAtEpochMs = fixedNowEpochMs - 86_400_000L,
                activeDurationMs = 3_600_000L,
                distanceMeters = 8_000.0,
                steps = 9_999,
                elevationGainMeters = 600.0,
                elevationLossMeters = 600.0,
                activeCaloriesKcal = 800.0,
                averagePaceSecPerKm = 450.0,
                maxSpeedMps = 2.0,
                elevationSource = ElevationSource.BAROMETER.name,
                isCompleted = true,
                notes = "",
            ),
        )

        val state = loader.loadDailyTelemetrySnapshot(
            nowEpochMs = fixedNowEpochMs,
            zoneId = fixedZone,
        )

        assertEquals(7_350, state.steps)
        assertEquals("7,350", state.stepsFormatted)
        assertEquals(418, state.activeCaloriesKcal)
        assertEquals(160.0, state.elevationGainMeters, 0.01)
        assertEquals("160 m", state.elevationFormatted)
        assertEquals(2, state.workoutCountToday)
        assertEquals("2 sessions", state.summaryBadge)
    }

    @Test
    fun activeUtility_selectsPinnedFromActiveProfileAndPersistsToggle() = runTest {
        val gymId = database.utilityDao().insertProfile(
            UtilityProfileEntity(name = "Gym", iconKey = "fitness_center", sortOrder = 0, isDefault = true),
        )
        val hiitId = database.utilityDao().insertProfile(
            UtilityProfileEntity(name = "HIIT", iconKey = "bolt", sortOrder = 1, isDefault = false),
        )
        database.utilityDao().insertItem(
            UtilityItemEntity(
                profileId = gymId,
                name = "Sets Counter",
                type = UtilityItemType.COUNTER.name,
                sortOrder = 0,
                configJson = "{}",
                isPinned = true,
                createdAtEpochMs = fixedNowEpochMs,
            ),
        )
        val tabataId = database.utilityDao().insertItem(
            UtilityItemEntity(
                profileId = hiitId,
                name = "Tabata 40/20",
                type = UtilityItemType.TIMER.name,
                sortOrder = 0,
                configJson = json.encodeToString(
                    TimerConfig(mode = TimerMode.HIIT, workSeconds = 40, restSeconds = 20, rounds = 8),
                ),
                isPinned = true,
                createdAtEpochMs = fixedNowEpochMs,
            ),
        )

        prefsStore.setActiveUtilityProfileId(hiitId)

        val readyState = loader.loadActiveUtilitySnapshot(nowElapsedRealtimeMs = 20_000L)
        assertTrue(readyState.hasItem)
        assertEquals(tabataId, readyState.itemId)
        assertEquals("HIIT", readyState.profileName)
        assertEquals("Tabata 40/20", readyState.itemName)
        assertEquals("00:40", readyState.formattedTime)
        assertFalse(readyState.isRunning)
        assertEquals("READY", readyState.statusLabel)

        // Toggle Play at t = 20s
        val toggled = loader.toggleUtilityPlayPause(itemId = tabataId, nowElapsedRealtimeMs = 20_000L)
        assertTrue(toggled)

        // Check live countdown 12s later -> 00:28 remaining
        val runningState = loader.loadActiveUtilitySnapshot(nowElapsedRealtimeMs = 32_000L)
        assertTrue(runningState.isRunning)
        assertEquals("00:28", runningState.formattedTime)
        assertEquals("RUNNING", runningState.statusLabel)
        assertEquals("Pause", runningState.actionLabel)

        // Toggle Pause at t = 32s -> stays frozen at 00:28 even at t = 50s
        assertTrue(loader.toggleUtilityPlayPause(itemId = tabataId, nowElapsedRealtimeMs = 32_000L))
        val pausedState = loader.loadActiveUtilitySnapshot(nowElapsedRealtimeMs = 50_000L)
        assertFalse(pausedState.isRunning)
        assertEquals("00:28", pausedState.formattedTime)
        assertEquals("PAUSED", pausedState.statusLabel)
        assertEquals("Play", pausedState.actionLabel)
    }
}
