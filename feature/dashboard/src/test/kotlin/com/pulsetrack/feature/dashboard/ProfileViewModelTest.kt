package com.pulsetrack.feature.dashboard

import com.pulsetrack.core.biometrics.BmrCalculator
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.HealthConnectAvailability
import com.pulsetrack.core.sensors.HealthConnectRepository
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.OnboardingAction
import com.pulsetrack.feature.dashboard.model.ProfileAction
import com.pulsetrack.feature.dashboard.viewmodel.OnboardingViewModel
import com.pulsetrack.feature.dashboard.viewmodel.ProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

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
    fun loggingWeightAutoUpdatesUserProfileAndRecalculatesBiometrics() = runTest(testDispatcher) {
        val nowMs = 1_766_073_600_000L
        val clock = FakeClock(nowMs = nowMs)
        val profileDao = FakeUserProfileDao(
            initialProfile = UserProfileEntity(
                id = 1L,
                name = "Sam",
                ageYears = 30,
                gender = Gender.MALE.name,
                heightCm = 180.0,
                weightKg = 70.0,
                dailyStepGoal = 10_000,
                dailyActiveCalorieGoal = 500,
                dailyHydrationBaseOverrideMl = null,
                unitSystem = UnitSystem.METRIC.name,
                activityMultiplier = 1.375,
                updatedAtEpochMs = nowMs - 86_400_000L,
            ),
        )
        val prefs = createTestPreferencesDataStore()
        val hcGateway = FakeHealthConnectGateway(
            currentAvailability = HealthConnectAvailability.Available,
            currentGrantedPermissions = HealthConnectRepository.REQUIRED_PERMISSIONS,
        )
        val sharer = FakeDataExportSharer()

        val viewModel = ProfileViewModel(
            userProfileDao = profileDao,
            trackingDao = FakeTrackingDao(),
            hydrationDao = FakeHydrationDao(),
            privacyZoneDao = FakePrivacyZoneDao(),
            preferencesDataStore = prefs,
            healthConnectRepository = HealthConnectRepository(hcGateway, clock),
            dataExportSharer = sharer,
            clock = clock,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onAction(ProfileAction.UpdateNewWeightInput("80.0"))
        viewModel.onAction(ProfileAction.UpdateNewWeightNote("Post strength block"))
        viewModel.onAction(ProfileAction.LogWeightEntry)
        advanceUntilIdle()

        val updatedProfile = profileDao.getProfile()
        assertNotNull(updatedProfile)
        assertEquals(80.0, updatedProfile!!.weightKg, 0.01)

        val state = (viewModel.uiState.value as UiState.Success).data
        assertEquals(1, state.weightLogs.size)
        assertEquals(80.0, state.weightLogs.first().weightKg, 0.01)
        assertEquals(
            BmrCalculator.calculateBmrKcal(80.0, 180.0, 30, Gender.MALE),
            state.bmrKcal,
            0.01,
        )
        assertEquals(
            HydrationCalculator.calculateBaseGoalMl(80.0, Gender.MALE),
            state.baseHydrationTargetMl,
        )

        // Verify Theme & Dynamic Color persistence
        viewModel.onAction(ProfileAction.UpdateThemeMode(ThemeMode.LIGHT))
        viewModel.onAction(ProfileAction.ToggleDynamicColor(true))
        advanceUntilIdle()

        val afterTheme = (viewModel.uiState.value as UiState.Success).data
        assertEquals(ThemeMode.LIGHT, afterTheme.themeMode)
        assertTrue(afterTheme.dynamicColor)

        collectorJob.cancel()
    }

    @Test
    fun privacyZoneCrudAndGpxCsvExportAndHealthConnectSyncWorkEndToEnd() = runTest(testDispatcher) {
        val nowMs = 1_766_073_600_000L
        val clock = FakeClock(nowMs = nowMs)
        val profileDao = FakeUserProfileDao(
            initialProfile = UserProfileEntity(
                id = 1L,
                name = "Sam",
                ageYears = 28,
                gender = Gender.FEMALE.name,
                heightCm = 168.0,
                weightKg = 62.0,
                dailyStepGoal = 9_000,
                dailyActiveCalorieGoal = 450,
                dailyHydrationBaseOverrideMl = null,
                unitSystem = UnitSystem.METRIC.name,
                activityMultiplier = 1.375,
                updatedAtEpochMs = nowMs,
            ),
        )
        val trackingDao = FakeTrackingDao(
            initialSessions = listOf(
                TrackingSessionEntity(
                    id = 42L,
                    activityType = ActivityType.RUNNING.name,
                    startedAtEpochMs = nowMs - 1_800_000L,
                    endedAtEpochMs = nowMs - 600_000L,
                    activeDurationMs = 1_200_000L,
                    distanceMeters = 4_000.0,
                    steps = 4_200,
                    elevationGainMeters = 60.0,
                    elevationLossMeters = 60.0,
                    activeCaloriesKcal = 280.0,
                    averagePaceSecPerKm = 300.0,
                    maxSpeedMps = 4.0,
                    elevationSource = ElevationSource.GPS.name,
                    isCompleted = true,
                    notes = "River loop",
                ),
            ),
            initialPoints = mapOf(
                42L to listOf(
                    LocationPointEntity(1, 42L, 37.7749, -122.4194, 15.0, null, 4f, 3f, nowMs - 1_800_000L, false),
                    LocationPointEntity(2, 42L, 37.7850, -122.4050, 35.0, null, 4f, 3.2f, nowMs - 1_200_000L, false),
                    LocationPointEntity(3, 42L, 37.7750, -122.4193, 16.0, null, 4f, 2.9f, nowMs - 600_000L, false),
                ),
            ),
        )
        val hydrationDao = FakeHydrationDao(
            initialLogs = listOf(
                HydrationLogEntity(1L, 500, 500, DrinkType.WATER.name, "Glass", nowMs - 300_000L),
            ),
        )
        val zoneDao = FakePrivacyZoneDao()
        val prefs = createTestPreferencesDataStore()
        val hcGateway = FakeHealthConnectGateway(
            currentAvailability = HealthConnectAvailability.Available,
            currentGrantedPermissions = HealthConnectRepository.REQUIRED_PERMISSIONS,
        )
        val sharer = FakeDataExportSharer()

        val viewModel = ProfileViewModel(
            userProfileDao = profileDao,
            trackingDao = trackingDao,
            hydrationDao = hydrationDao,
            privacyZoneDao = zoneDao,
            preferencesDataStore = prefs,
            healthConnectRepository = HealthConnectRepository(hcGateway, clock),
            dataExportSharer = sharer,
            clock = clock,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // 1. Add Privacy Zone
        viewModel.onAction(
            ProfileAction.SavePrivacyZone(
                id = 0L,
                label = "Home",
                latitude = 37.7749,
                longitude = -122.4194,
                radiusMeters = 300.0,
                isEnabled = true,
            ),
        )
        advanceUntilIdle()

        val withZone = (viewModel.uiState.value as UiState.Success).data
        assertEquals(1, withZone.privacyZones.size)
        assertEquals("Home", withZone.privacyZones.first().label)

        // 2. Export GPX -> verifies 2 privacy points (start + end) trimmed
        viewModel.onAction(ProfileAction.ExportSelectedSessionGpx)
        advanceUntilIdle()

        assertEquals(1, sharer.shares.size)
        assertEquals("application/gpx+xml", sharer.shares.first().mimeType)
        assertEquals(2, sharer.shares.first().trimmedPrivacyPoints)

        // 3. Export CSV
        viewModel.onAction(ProfileAction.ExportAllLogsCsv)
        advanceUntilIdle()

        assertEquals(2, sharer.shares.size)
        assertEquals("text/csv", sharer.shares[1].mimeType)
        assertTrue(sharer.shares[1].content.contains("WORKOUT"))
        assertTrue(sharer.shares[1].content.contains("HYDRATION"))

        // 4. Health Connect two-way sync
        viewModel.onAction(ProfileAction.SyncHealthConnectNow)
        advanceUntilIdle()

        val synced = (viewModel.uiState.value as UiState.Success).data
        assertEquals(HealthConnectAvailabilityUi.AVAILABLE, synced.healthConnect.availability)
        assertNotNull(synced.healthConnect.lastSyncSummary)
        assertTrue(hcGateway.insertedWeights.contains(62.0))
        assertTrue(hcGateway.insertedHydrations.contains(500.0))

        // 5. Delete Privacy Zone
        val zoneId = synced.privacyZones.first().id
        viewModel.onAction(ProfileAction.DeletePrivacyZone(zoneId))
        advanceUntilIdle()

        assertTrue((viewModel.uiState.value as UiState.Success).data.privacyZones.isEmpty())

        collectorJob.cancel()
    }

    @Test
    fun onboardingPersistsBiometricsInitialWeightAndCompletionFlag() = runTest(testDispatcher) {
        val nowMs = 1_766_073_600_000L
        val clock = FakeClock(nowMs = nowMs)
        val profileDao = FakeUserProfileDao()
        val prefs = createTestPreferencesDataStore()

        val vm = OnboardingViewModel(profileDao, prefs, clock)
        vm.onAction(OnboardingAction.UpdateName("Taylor"))
        vm.onAction(OnboardingAction.UpdateAge("32"))
        vm.onAction(OnboardingAction.UpdateHeight("172"))
        vm.onAction(OnboardingAction.UpdateWeight("66.5"))
        vm.onAction(OnboardingAction.UpdateGender(Gender.FEMALE))
        vm.onAction(OnboardingAction.CompleteOnboarding)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isCompleted)
        val saved = profileDao.getProfile()
        assertNotNull(saved)
        assertEquals("Taylor", saved!!.name)
        assertEquals(66.5, saved.weightKg, 0.01)
        assertTrue(prefs.preferences.first().onboardingCompleted)
    }
}
