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
