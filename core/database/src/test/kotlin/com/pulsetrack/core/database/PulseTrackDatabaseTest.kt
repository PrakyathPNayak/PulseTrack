package com.pulsetrack.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.ElevationSource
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
        } finally {
            scope.cancel()
        }
    }
}
