package com.pulsetrack.core.sensors

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class HealthConnectRepositoryTest {

    private lateinit var clock: FakeClock
    private lateinit var fakeGateway: FakeHealthConnectGateway
    private lateinit var repository: HealthConnectRepository

    @Before
    fun setUp() {
        clock = FakeClock()
        fakeGateway = FakeHealthConnectGateway()
        repository = HealthConnectRepository(gateway = fakeGateway, clock = clock)
    }

    @Test
    fun unavailableSdk_notInstalled_degradesGracefullyWithoutCrashing() = runTest {
        fakeGateway.currentAvailability = HealthConnectAvailability.NotInstalled

        assertEquals(HealthConnectAvailability.NotInstalled, repository.checkAvailability())
        assertFalse(repository.hasAllRequiredPermissions())

        val stepsResult = repository.readTodaySteps()
        assertTrue(stepsResult.isFailure)
        val ex = stepsResult.exceptionOrNull() as HealthConnectUnavailableException
        assertEquals(HealthConnectAvailability.NotInstalled, ex.availability)

        val writeResult = repository.writeHydration(volumeMl = 500, startEpochMs = clock.currentTimeMs())
        assertTrue(writeResult.isFailure)
        assertTrue(writeResult.exceptionOrNull() is HealthConnectUnavailableException)
    }

    @Test
    fun unavailableSdk_notSupported_degradesGracefully() = runTest {
        fakeGateway.currentAvailability = HealthConnectAvailability.NotSupported

        assertEquals(HealthConnectAvailability.NotSupported, repository.checkAvailability())
        assertTrue(repository.readTodayActiveCalories().isFailure)
        assertTrue(repository.readTodayHydrationMl().isFailure)
        assertTrue(repository.readLatestWeightKg().isFailure)
    }

    @Test
    fun missingPermissions_returnsPermissionDeniedFailureSafely() = runTest {
        fakeGateway.currentAvailability = HealthConnectAvailability.Available
        fakeGateway.currentGrantedPermissions = setOf(HealthConnectRepository.PERM_READ_STEPS)

        assertFalse(repository.hasAllRequiredPermissions())

        // Permitted read succeeds
        fakeGateway.stepsToReturn = 7_540L
        assertEquals(7_540L, repository.readTodaySteps().getOrThrow())

        // Unpermitted read fails gracefully with HealthConnectPermissionDeniedException
        val caloriesResult = repository.readTodayActiveCalories()
        assertTrue(caloriesResult.isFailure)
        val denied = caloriesResult.exceptionOrNull() as HealthConnectPermissionDeniedException
        assertEquals(HealthConnectRepository.PERM_READ_ACTIVE_CALORIES, denied.missingPermission)

        // Unpermitted write fails gracefully
        val writeStepsResult = repository.writeSteps(500L, clock.currentTimeMs() - 60_000L, clock.currentTimeMs())
        assertTrue(writeStepsResult.isFailure)
        assertTrue(writeStepsResult.exceptionOrNull() is HealthConnectPermissionDeniedException)
    }

    @Test
    fun securityExceptionFromGateway_isCaughtAndWrappedInFailureResult() = runTest {
        fakeGateway.currentAvailability = HealthConnectAvailability.Available
        fakeGateway.currentGrantedPermissions = HealthConnectRepository.REQUIRED_PERMISSIONS
        fakeGateway.throwSecurityExceptionOnCall = true

        val result = repository.readTodaySteps()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test
    fun twoWaySync_readsAndWritesAllSupportedRecordTypesWhenAuthorized() = runTest {
        fakeGateway.currentAvailability = HealthConnectAvailability.Available
        fakeGateway.currentGrantedPermissions = HealthConnectRepository.REQUIRED_PERMISSIONS
        fakeGateway.stepsToReturn = 9_120L
        fakeGateway.activeCaloriesToReturn = 435.5
        fakeGateway.hydrationMlToReturn = 1_850.4
        fakeGateway.latestWeightKgToReturn = 72.3

        assertTrue(repository.hasAllRequiredPermissions())
        assertEquals(8, repository.requiredPermissions.size)

        assertEquals(9_120L, repository.readTodaySteps().getOrThrow())
        assertEquals(435.5, repository.readTodayActiveCalories().getOrThrow(), 0.01)
        assertEquals(1_850, repository.readTodayHydrationMl().getOrThrow())
        assertEquals(72.3, repository.readLatestWeightKg().getOrThrow()!!, 0.01)

        val now = clock.currentTimeMs()
        assertTrue(repository.writeSteps(1_200L, now - 600_000L, now).isSuccess)
        assertTrue(repository.writeActiveCalories(145.0, now - 600_000L, now).isSuccess)
        assertTrue(repository.writeHydration(350, now).isSuccess)
        assertTrue(repository.writeWeight(72.1, now).isSuccess)

        assertEquals(1_200L, fakeGateway.writtenSteps.single())
        assertEquals(145.0, fakeGateway.writtenCalories.single(), 0.01)
        assertEquals(350.0, fakeGateway.writtenHydrationMl.single(), 0.01)
        assertEquals(72.1, fakeGateway.writtenWeightsKg.single(), 0.01)

        // Invalid non-positive inputs fail cleanly without hitting gateway
        assertTrue(repository.writeSteps(0L, now, now + 1000L).isFailure)
        assertTrue(repository.writeActiveCalories(-10.0, now, now + 1000L).isFailure)
        assertTrue(repository.writeHydration(0, now).isFailure)
        assertTrue(repository.writeWeight(0.0, now).isFailure)
    }

    private class FakeHealthConnectGateway : HealthConnectGateway {
        var currentAvailability: HealthConnectAvailability = HealthConnectAvailability.Available
        var currentGrantedPermissions: Set<String> = emptySet()
        var throwSecurityExceptionOnCall: Boolean = false

        var stepsToReturn: Long = 0L
        var activeCaloriesToReturn: Double = 0.0
        var hydrationMlToReturn: Double = 0.0
        var latestWeightKgToReturn: Double? = null

        val writtenSteps = mutableListOf<Long>()
        val writtenCalories = mutableListOf<Double>()
        val writtenHydrationMl = mutableListOf<Double>()
        val writtenWeightsKg = mutableListOf<Double>()

        override fun getAvailability(): HealthConnectAvailability = currentAvailability

        override suspend fun getGrantedPermissions(): Set<String> {
            if (throwSecurityExceptionOnCall) throw SecurityException("Revoked by system")
            return currentGrantedPermissions
        }

        override suspend fun aggregateSteps(start: Instant, end: Instant): Long {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            return stepsToReturn
        }

        override suspend fun aggregateActiveCaloriesKcal(start: Instant, end: Instant): Double {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            return activeCaloriesToReturn
        }

        override suspend fun aggregateHydrationMl(start: Instant, end: Instant): Double {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            return hydrationMlToReturn
        }

        override suspend fun readLatestWeightKg(start: Instant, end: Instant): Double? {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            return latestWeightKgToReturn
        }

        override suspend fun insertSteps(count: Long, start: Instant, end: Instant) {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            writtenSteps.add(count)
        }

        override suspend fun insertActiveCalories(kcal: Double, start: Instant, end: Instant) {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            writtenCalories.add(kcal)
        }

        override suspend fun insertHydration(volumeMl: Double, start: Instant, end: Instant) {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            writtenHydrationMl.add(volumeMl)
        }

        override suspend fun insertWeight(weightKg: Double, time: Instant) {
            if (throwSecurityExceptionOnCall) throw SecurityException("Denied")
            writtenWeightsKg.add(weightKg)
        }
    }
}
