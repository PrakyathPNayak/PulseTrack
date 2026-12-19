package com.pulsetrack.core.sensors

import com.pulsetrack.core.biometrics.ElevationSmoother
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TrackingStateMachineTest {

    private lateinit var clock: FakeClock
    private lateinit var machine: TrackingStateMachine

    @Before
    fun setUp() {
        clock = FakeClock()
        machine = TrackingStateMachine(clock = clock)
        machine.configureUser(
            weightKg = 75.0,
            heightCm = 178.0,
            gender = Gender.MALE,
            calibratedStrideCm = 75.0,
        )
    }

    @Test
    fun pauseAndResume_excludesPausedTimeAndIgnoresWallClockJumps() {
        machine.start(ActivityType.RUNNING, sessionId = 42L)

        clock.advanceBy(15_000L)
        clock.jumpWallClockBy(3_600_000L) // +1 hour NTP/DST jump
        assertEquals(15_000L, machine.tick().elapsedActiveMs)

        machine.pause()
        assertEquals(TrackingStatus.PAUSED, machine.currentMetrics.status)

        // Advance 2 minutes while paused — active time must stay frozen at 15s
        clock.advanceBy(120_000L)
        assertEquals(15_000L, machine.tick().elapsedActiveMs)

        machine.resume()
        assertEquals(TrackingStatus.ACTIVE, machine.currentMetrics.status)

        clock.advanceBy(10_000L)
        assertEquals(25_000L, machine.tick().elapsedActiveMs)
    }

    @Test
    fun barometerElevation_appliesDeadbandHysteresisAndRejectsJitter() {
        machine.start(ActivityType.HIKING)

        // Baseline pressure at sea level (~0m)
        machine.onPressureSample(1013.25)
        assertEquals(ElevationSource.BAROMETER, machine.currentMetrics.elevationSource)
        assertEquals(0.0, machine.currentMetrics.elevationGainMeters, 0.01)

        // Small jitter (< 2.5m): 1013.10 hPa is ~1.25m above sea level -> rejected
        machine.onPressureSample(1013.10)
        assertEquals(0.0, machine.currentMetrics.elevationGainMeters, 0.01)

        // Real climb (~10m): ~1012.05 hPa
        val expectedClimbAlt = ElevationSmoother.pressureToAltitudeMeters(1012.05)
        val afterClimb = machine.onPressureSample(1012.05)
        assertTrue("Expected elevation gain > 5m, was ${afterClimb.elevationGainMeters}", afterClimb.elevationGainMeters > 5.0)
        assertEquals(expectedClimbAlt, afterClimb.elevationGainMeters, 0.25)
        assertEquals(ElevationSource.BAROMETER, afterClimb.elevationSource)
    }

    @Test
    fun missingBarometer_fallsBackGracefullyToGpsAltitudeWithDeadband() {
        machine.onBarometerAvailabilityChanged(false)
        machine.start(ActivityType.HIKING)

        // First GPS fix sets baseline altitude = 100.0m
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, altitudeMeters = 100.0, accuracyMeters = 8f))
        assertEquals(ElevationSource.GPS, machine.currentMetrics.elevationSource)
        assertEquals(0.0, machine.currentMetrics.elevationGainMeters, 0.01)

        // Minor GPS jitter (+1.5m < 2.5m deadband) -> ignored
        clock.advanceBy(5_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7750, longitude = -122.4194, altitudeMeters = 101.5, accuracyMeters = 8f))
        assertEquals(0.0, machine.currentMetrics.elevationGainMeters, 0.01)

        // Sustained climb (+6.0m >= 2.5m deadband) -> accumulated
        clock.advanceBy(5_000L)
        val afterClimb = machine.onGpsFix(GpsSample(latitude = 37.7751, longitude = -122.4194, altitudeMeters = 106.0, accuracyMeters = 8f))
        assertEquals(ElevationSource.GPS, afterClimb.elevationSource)
        assertEquals(6.0, afterClimb.elevationGainMeters, 0.01)

        // Sustained descent (-4.0m >= 2.5m deadband) -> accumulated in loss
        clock.advanceBy(5_000L)
        val afterDescent = machine.onGpsFix(GpsSample(latitude = 37.7752, longitude = -122.4194, altitudeMeters = 102.0, accuracyMeters = 8f))
        assertEquals(4.0, afterDescent.elevationLossMeters, 0.01)
    }

    @Test
    fun stepMetFallback_estimatesDistanceCaloriesAndCadenceWithoutGps() {
        machine.start(ActivityType.WALKING, autoTagActivity = false)

        // Establish step counter hardware baseline (e.g., 5000 steps since boot)
        machine.onStepCounterReading(5000f)
        assertEquals(0, machine.currentMetrics.steps)

        // Walk 60 steps in 30 seconds without any GPS fixes
        clock.advanceBy(30_000L)
        val afterSteps = machine.onStepCounterReading(5060f)

        assertEquals(60, afterSteps.steps)
        // 60 steps * 0.75m stride = 45.0m
        assertEquals(45.0, afterSteps.distanceMeters, 0.1)
        assertTrue("Expected positive step fallback calories", afterSteps.activeCaloriesKcal > 0.0)
        assertEquals(120.0, machine.currentCadenceSpm, 1.0)

        // Steps taken during pause must be excluded
        machine.pause()
        clock.advanceBy(10_000L)
        machine.onStepCounterReading(5100f)
        assertEquals(60, machine.currentMetrics.steps)

        // Resume and take 20 more steps
        machine.resume()
        clock.advanceBy(10_000L)
        val afterResume = machine.onStepCounterReading(5120f)
        assertEquals(80, afterResume.steps)
    }

    @Test
    fun stepCounterRebootReset_handlesDropBelowBaselineSafely() {
        machine.start(ActivityType.WALKING, autoTagActivity = false)
        machine.onStepCounterReading(10_000f)
        clock.advanceBy(10_000L)
        machine.onStepCounterReading(10_030f)
        assertEquals(30, machine.currentMetrics.steps)

        // Counter drops below baseline after reboot
        clock.advanceBy(10_000L)
        val afterReboot = machine.onStepCounterReading(25f)
        assertEquals(55, afterReboot.steps)
    }

    @Test
    fun gpsActivePath_computesAcsmCaloriesAutoTagsRunningAndFiltersPoorAccuracy() {
        machine.onBarometerAvailabilityChanged(false)
        machine.start(ActivityType.WALKING, sessionId = 7L, autoTagActivity = true)

        // Start point
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, altitudeMeters = 10.0, accuracyMeters = 6f))

        // Warm-up fix at 55m (<= 75m) should be accepted; poor fix (> 75m) should be rejected once locked
        clock.advanceBy(5_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7849, longitude = -122.4194, altitudeMeters = 10.0, accuracyMeters = 120f))
        assertEquals(0.0, machine.currentMetrics.distanceMeters, 0.01)
        assertEquals(1, machine.currentMetrics.routePoints.size)

        // Valid running segment: ~111m north in 30s -> ~3.7 m/s (Running)
        clock.advanceBy(30_000L)
        val afterRun = machine.onGpsFix(
            GpsSample(
                latitude = 37.7759,
                longitude = -122.4194,
                altitudeMeters = 14.0,
                accuracyMeters = 5f,
            ),
        )

        assertTrue("Expected ~111m distance, got ${afterRun.distanceMeters}", afterRun.distanceMeters in 105.0..118.0)
        assertTrue("Expected ACSM calories > 3 kcal, got ${afterRun.activeCaloriesKcal}", afterRun.activeCaloriesKcal > 3.0)
        assertEquals(ActivityType.RUNNING, afterRun.activityType)
        assertTrue("Expected positive grade percent", machine.currentGradePercent > 0.0)
        assertTrue("Expected max speed > 3.0 m/s", machine.maxSpeedMps > 3.0)
    }

    @Test
    fun recordLap_andStop_producesLapsCompletedSessionAndCalibratedStride() {
        machine.onBarometerAvailabilityChanged(false)
        machine.start(ActivityType.RUNNING, sessionId = 99L, autoTagActivity = false)

        machine.onStepCounterReading(1000f)
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, altitudeMeters = 50.0, accuracyMeters = 5f))

        // Segment 1: ~111m in 40s with 120 steps (~92.5cm stride)
        clock.advanceBy(40_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7759, longitude = -122.4194, altitudeMeters = 50.0, accuracyMeters = 5f))
        machine.onStepCounterReading(1120f)

        val lap1 = machine.recordLap()
        assertNotNull(lap1)
        assertEquals(1, lap1!!.lapNumber)
        assertEquals(40_000L, lap1.lapDurationMs)
        assertTrue(lap1.lapDistanceMeters in 105.0..118.0)
        assertTrue(lap1.lapPaceSecPerKm > 0.0)

        // Segment 2: ~111m in 50s with 120 steps
        clock.advanceBy(50_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7769, longitude = -122.4194, altitudeMeters = 50.0, accuracyMeters = 5f))
        machine.onStepCounterReading(1240f)

        val lap2 = machine.recordLap()
        assertNotNull(lap2)
        assertEquals(2, lap2!!.lapNumber)
        assertEquals(50_000L, lap2.lapDurationMs)
        assertEquals(90_000L, lap2.totalElapsedMs)

        val completed = machine.stop(notes = "Morning intervals")
        assertNotNull(completed)
        assertEquals(99L, completed!!.session.id)
        assertTrue(completed.session.isCompleted)
        assertEquals(90_000L, completed.session.activeDurationMs)
        assertEquals(240, completed.session.steps)
        assertEquals(3, completed.routePoints.size)
        assertEquals(2, completed.laps.size)
        // Starting stride was 75cm; measured ~92.5cm over 222m & 240 steps -> calibrated stride increases
        assertTrue("Expected stride calibration > 75cm, was ${completed.calibratedStrideCm}", completed.calibratedStrideCm > 75.0)
        assertEquals(TrackingStatus.IDLE, machine.currentMetrics.status)
    }

    @Test
    fun pauseGap_doesNotAddStraightLineTeleportDistanceAcrossPause() {
        machine.onBarometerAvailabilityChanged(false)
        machine.start(ActivityType.WALKING, autoTagActivity = false)

        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f))
        clock.advanceBy(10_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7751, longitude = -122.4194, accuracyMeters = 5f))
        val distanceBeforePause = machine.currentMetrics.distanceMeters
        assertTrue(distanceBeforePause > 15.0)

        machine.pause()
        clock.advanceBy(60_000L)
        machine.resume()

        // First GPS fix after resume is 1km away (user drove while paused) -> should not add 1km
        clock.advanceBy(5_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7840, longitude = -122.4194, accuracyMeters = 5f))
        assertEquals(distanceBeforePause, machine.currentMetrics.distanceMeters, 0.01)
    }

    @Test
    fun barometerLossMidSession_fallsBackToGpsAltitudeWithoutCrash() {
        machine.start(ActivityType.HIKING, autoTagActivity = false)
        machine.onPressureSample(1013.25)
        assertEquals(ElevationSource.BAROMETER, machine.currentMetrics.elevationSource)

        // Barometer becomes unreliable mid-workout
        machine.onBarometerAvailabilityChanged(false)
        clock.advanceBy(5_000L)
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, altitudeMeters = 200.0, accuracyMeters = 5f))
        clock.advanceBy(5_000L)
        val afterGpsClimb = machine.onGpsFix(GpsSample(latitude = 37.7750, longitude = -122.4194, altitudeMeters = 205.0, accuracyMeters = 5f))

        assertEquals(ElevationSource.GPS, afterGpsClimb.elevationSource)
        assertEquals(5.0, afterGpsClimb.elevationGainMeters, 0.01)
    }

    @Test
    fun autoPause_freezesMovingDurationAfter5sBelowThresholdAndResumesWithHysteresis() {
        machine.onBarometerAvailabilityChanged(false)
        machine.start(ActivityType.RUNNING, autoTagActivity = false, autoPauseEnabled = true)

        // Move for 10s at 3.0 m/s
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f, speedMps = 3.0f))
        clock.advanceBy(10_000L)
        val running = machine.onGpsFix(
            GpsSample(latitude = 37.7752, longitude = -122.4194, accuracyMeters = 5f, speedMps = 3.0f),
        )
        assertFalse(running.isAutoPaused)
        assertEquals(10_000L, running.elapsedActiveMs)
        assertEquals(10_000L, running.movingDurationMs)

        // Stop at a red light: speed drops to 0.2 m/s (< 0.45)
        clock.advanceBy(2_000L) // t=12s -> low speed begins
        val lowStart = machine.onGpsFix(
            GpsSample(latitude = 37.7752, longitude = -122.4194, accuracyMeters = 5f, speedMps = 0.2f),
        )
        assertFalse(lowStart.isAutoPaused)

        // 4s after low speed started (t=16s) -> still not auto-paused (< 5s delay)
        clock.advanceBy(4_000L)
        val almostPaused = machine.tick()
        assertFalse(almostPaused.isAutoPaused)
        assertEquals(16_000L, almostPaused.movingDurationMs)

        // 1s later (t=17s, 5s of low speed) -> enters auto-pause, freezing movingDurationMs at 17s
        clock.advanceBy(1_000L)
        val autoPaused = machine.tick()
        assertTrue(autoPaused.isAutoPaused)
        assertEquals(17_000L, autoPaused.elapsedActiveMs)
        assertEquals(17_000L, autoPaused.movingDurationMs)

        // Wait 10s while stopped (t=27s): elapsed advances to 27s, moving stays frozen at 17s
        clock.advanceBy(10_000L)
        val stillStopped = machine.tick()
        assertTrue(stillStopped.isAutoPaused)
        assertEquals(27_000L, stillStopped.elapsedActiveMs)
        assertEquals(17_000L, stillStopped.movingDurationMs)

        // Drift speed 0.60 m/s inside hysteresis band [0.45, 0.75) -> remains auto-paused
        clock.advanceBy(3_000L)
        val hysteresis = machine.onGpsFix(
            GpsSample(latitude = 37.77521, longitude = -122.4194, accuracyMeters = 5f, speedMps = 0.60f),
        )
        assertTrue(hysteresis.isAutoPaused)
        assertEquals(30_000L, hysteresis.elapsedActiveMs)
        assertEquals(17_000L, hysteresis.movingDurationMs)

        // Resume running at 2.8 m/s (>= 0.75) -> exits auto-pause
        clock.advanceBy(2_000L) // t=32s -> moving resumes here
        val resumed = machine.onGpsFix(
            GpsSample(latitude = 37.7753, longitude = -122.4194, accuracyMeters = 5f, speedMps = 2.8f),
        )
        assertFalse(resumed.isAutoPaused)
        assertEquals(32_000L, resumed.elapsedActiveMs)
        assertEquals(17_000L, resumed.movingDurationMs)

        // Run 8 more seconds (t=40s) -> moving = 17s + 8s = 25s, elapsed = 40s
        clock.advanceBy(8_000L)
        val completed = machine.stop()
        assertNotNull(completed)
        assertEquals(40_000L, completed!!.session.activeDurationMs)
        assertEquals(25_000L, completed.session.movingDurationMs)
    }

    @Test
    fun disablingAutoPauseMidSession_resumesMovingTimerImmediately() {
        machine.start(ActivityType.WALKING, autoTagActivity = false, autoPauseEnabled = true)
        machine.onGpsFix(GpsSample(latitude = 37.7749, longitude = -122.4194, accuracyMeters = 5f, speedMps = 0.1f))
        clock.advanceBy(5_000L)
        assertTrue(machine.tick().isAutoPaused)
        assertEquals(5_000L, machine.currentMetrics.movingDurationMs)

        clock.advanceBy(10_000L) // frozen at 5s while auto-paused
        assertEquals(5_000L, machine.tick().movingDurationMs)

        // Disabling auto-pause resumes moving timer from t=15s
        val disabled = machine.setAutoPauseEnabled(false)
        assertFalse(disabled.autoPauseEnabled)
        assertFalse(disabled.isAutoPaused)

        clock.advanceBy(5_000L)
        val after = machine.tick()
        assertEquals(20_000L, after.elapsedActiveMs)
        assertEquals(10_000L, after.movingDurationMs)
    }

    @Test
    fun locationHistoryMode_propagatesSessionKindToLiveMetricsAndCompletedSession() {
        val started = machine.start(
            activityType = ActivityType.WALKING,
            autoTagActivity = false,
            sessionKind = SessionKind.LOCATION_HISTORY,
        )
        assertEquals(SessionKind.LOCATION_HISTORY, started.sessionKind)

        clock.advanceBy(15_000L)
        val completed = machine.stop(title = "Afternoon Location History")
        assertNotNull(completed)
        assertEquals(SessionKind.LOCATION_HISTORY, completed!!.session.sessionKind)
        assertEquals("Afternoon Location History", completed.session.title)
        assertEquals(15_000L, completed.session.movingDurationMs)
    }

    @Test
    fun warmupFixAt55m_isAcceptedUnder75mThreshold() {
        machine.start(ActivityType.RUNNING, autoTagActivity = false)
        val afterWarmup = machine.onGpsFix(
            GpsSample(latitude = 12.9716, longitude = 77.5946, accuracyMeters = 55f, provider = "Fused"),
        )
        assertEquals(1, afterWarmup.routePoints.size)
        assertEquals(55f, afterWarmup.gpsAccuracyMeters)
        assertEquals(12.9716, afterWarmup.routePoints.first().latitude, 1e-5)
    }

    @Test
    fun initialCoarseAnchorAt180m_populatesMapWithoutBogusDistanceJump() {
        machine.start(ActivityType.WALKING, autoTagActivity = false)
        val afterCoarse = machine.onGpsFix(
            GpsSample(latitude = 12.9716, longitude = 77.5946, accuracyMeters = 180f, provider = "Network"),
        )
        assertEquals(1, afterCoarse.routePoints.size)
        assertEquals(0.0, afterCoarse.distanceMeters, 0.01)
        assertEquals(180f, afterCoarse.gpsAccuracyMeters)

        // First accurate fix 500m away replaces the temporary anchor with zero distance spike
        clock.advanceBy(4_000L)
        val afterLock = machine.onGpsFix(
            GpsSample(latitude = 12.9760, longitude = 77.5946, accuracyMeters = 10f, provider = "Fused"),
        )
        assertEquals(1, afterLock.routePoints.size)
        assertEquals(0.0, afterLock.distanceMeters, 0.01)
        assertEquals(12.9760, afterLock.routePoints.first().latitude, 1e-5)
        assertEquals(10f, afterLock.gpsAccuracyMeters)

        // Subsequent accurate fix accumulates real distance
        clock.advanceBy(30_000L)
        val afterMove = machine.onGpsFix(
            GpsSample(latitude = 12.9770, longitude = 77.5946, accuracyMeters = 8f, provider = "Fused"),
        )
        assertEquals(2, afterMove.routePoints.size)
        assertTrue("Expected ~111m distance, got ${afterMove.distanceMeters}", afterMove.distanceMeters in 105.0..118.0)
    }

    @Test
    fun approximateOnlyMode_accepts1500mAnchorWithoutDistanceJump() {
        machine.setLocationPermissionMode(hasFineLocation = false)
        machine.start(ActivityType.WALKING, autoTagActivity = false)

        val firstCoarse = machine.onGpsFix(
            GpsSample(latitude = 12.9716, longitude = 77.5946, accuracyMeters = 1500f, provider = "Network"),
        )
        assertEquals(1, firstCoarse.routePoints.size)
        assertEquals(0.0, firstCoarse.distanceMeters, 0.01)
        assertEquals(1500f, firstCoarse.gpsAccuracyMeters)

        // Second approximate fix updates the single anchor instead of creating noisy jumps
        clock.advanceBy(10_000L)
        val secondCoarse = machine.onGpsFix(
            GpsSample(latitude = 12.9780, longitude = 77.6010, accuracyMeters = 1200f, provider = "Network"),
        )
        assertEquals(1, secondCoarse.routePoints.size)
        assertEquals(0.0, secondCoarse.distanceMeters, 0.01)
        assertEquals(12.9780, secondCoarse.routePoints.first().latitude, 1e-5)
    }

    @Test
    fun classifyGpsSignal_transitionsAcrossStatesCleanly() {
        val searching = classifyGpsSignal(
            accuracyMeters = null,
            provider = null,
            timestampEpochMs = null,
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.SEARCHING, searching.state)

        val coarse = classifyGpsSignal(
            accuracyMeters = 180f,
            provider = "Network",
            timestampEpochMs = 1000L,
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.ACQUIRING_COARSE, coarse.state)

        val locked = classifyGpsSignal(
            accuracyMeters = 55f,
            provider = "Fused",
            timestampEpochMs = 2000L,
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.LOCKED, locked.state)

        val approx = classifyGpsSignal(
            accuracyMeters = 1200f,
            provider = "Network",
            timestampEpochMs = 3000L,
            hasLocationPermission = true,
            hasFineLocationPermission = false,
            isSystemLocationEnabled = true,
        )
        assertEquals(GpsSignalState.APPROXIMATE_ONLY, approx.state)

        val disabled = classifyGpsSignal(
            accuracyMeters = null,
            provider = null,
            timestampEpochMs = null,
            hasLocationPermission = true,
            hasFineLocationPermission = true,
            isSystemLocationEnabled = false,
        )
        assertEquals(GpsSignalState.DISABLED, disabled.state)
    }

    @Test
    fun locationFallbackPolicy_triggersOnFailureOrTimeoutAndUsesZeroMinDistance() {
        val activeConfig = LocationFallbackPolicy.resolveLocationRequestConfig(
            sessionKind = SessionKind.ACTIVITY_SESSION,
            hasFineLocationPermission = true,
        )
        assertEquals(0f, activeConfig.minUpdateDistanceMeters, 0.001f)
        assertFalse(activeConfig.waitForAccurateLocation)
        assertEquals(0L, activeConfig.maxUpdateDelayMillis)

        assertTrue(
            LocationFallbackPolicy.shouldTriggerFallback(
                isFusedRegistered = false,
                hasReceivedFix = false,
                elapsedSinceRegistrationMs = 0L,
                fusedFailed = true,
                isSystemLocationEnabled = true,
            ),
        )
        assertFalse(
            LocationFallbackPolicy.shouldTriggerFallback(
                isFusedRegistered = true,
                hasReceivedFix = false,
                elapsedSinceRegistrationMs = 2_000L,
                fusedFailed = false,
                isSystemLocationEnabled = true,
            ),
        )
        assertTrue(
            LocationFallbackPolicy.shouldTriggerFallback(
                isFusedRegistered = true,
                hasReceivedFix = false,
                elapsedSinceRegistrationMs = 4_000L,
                fusedFailed = false,
                isSystemLocationEnabled = true,
            ),
        )
        assertFalse(
            LocationFallbackPolicy.shouldTriggerFallback(
                isFusedRegistered = true,
                hasReceivedFix = true,
                elapsedSinceRegistrationMs = 10_000L,
                fusedFailed = false,
                isSystemLocationEnabled = true,
            ),
        )

        val providersApi36 = LocationFallbackPolicy.resolveFallbackProviders(
            availableProviders = listOf("network", "gps", "fused"),
            enabledProviders = listOf("gps", "fused"),
            sdkInt = 36,
        )
        assertEquals(listOf("fused", "gps"), providersApi36)

        val providersApi29 = LocationFallbackPolicy.resolveFallbackProviders(
            availableProviders = listOf("network", "gps", "fused"),
            enabledProviders = listOf("network", "gps", "fused"),
            sdkInt = 29,
        )
        assertEquals(listOf("gps", "network"), providersApi29)
    }
}
