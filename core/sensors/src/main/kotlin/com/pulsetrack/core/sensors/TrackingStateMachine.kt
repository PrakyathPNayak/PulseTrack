package com.pulsetrack.core.sensors

import com.pulsetrack.core.biometrics.CalorieCalculator
import com.pulsetrack.core.biometrics.ElevationSmoother
import com.pulsetrack.core.biometrics.StrideCalculator
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.LiveTrackingMetrics
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.max

/**
 * Pure, deterministic state machine that fuses GPS fixes, barometric pressure,
 * and hardware step-counter deltas into real-time workout telemetry.
 */
class TrackingStateMachine(
    private val clock: Clock,
    private val elevationDeadbandMeters: Double = DEFAULT_ELEVATION_DEADBAND_METERS,
    private val maxGpsAccuracyMeters: Float = DEFAULT_MAX_GPS_ACCURACY_METERS,
    private val initialAnchorMaxAccuracyMeters: Float = DEFAULT_INITIAL_ANCHOR_MAX_ACCURACY_METERS,
    private val coarsePermissionMaxAccuracyMeters: Float = DEFAULT_COARSE_PERMISSION_MAX_ACCURACY_METERS,
    private val maxPlausibleSpeedMps: Double = DEFAULT_MAX_PLAUSIBLE_SPEED_MPS,
    private val gpsStaleTimeoutMs: Long = DEFAULT_GPS_STALE_TIMEOUT_MS,
    private val autoPauseSpeedThresholdMps: Double = DEFAULT_AUTO_PAUSE_SPEED_THRESHOLD_MPS,
    private val autoResumeSpeedThresholdMps: Double = DEFAULT_AUTO_RESUME_SPEED_THRESHOLD_MPS,
    private val autoPauseDelayMs: Long = DEFAULT_AUTO_PAUSE_DELAY_MS,
) {
    private val barometerSmoother = ElevationSmoother(deadbandMeters = elevationDeadbandMeters)
    private val gpsElevationSmoother = ElevationSmoother(deadbandMeters = elevationDeadbandMeters)

    // User biometric parameters
    private var userWeightKg: Double = DEFAULT_WEIGHT_KG
    private var userHeightCm: Double = DEFAULT_HEIGHT_CM
    private var userGender: Gender = Gender.UNSPECIFIED
    private var currentStrideCm: Double = StrideCalculator.defaultStrideCm(DEFAULT_HEIGHT_CM, Gender.UNSPECIFIED)

    // Session lifecycle state
    private var status: TrackingStatus = TrackingStatus.IDLE
    private var sessionId: Long? = null
    private var activityType: ActivityType = ActivityType.WALKING
    private var sessionKindInternal: SessionKind = SessionKind.ACTIVITY_SESSION
    private var autoTagActivity: Boolean = true
    private var startedAtEpochMsInternal: Long? = null

    // Monotonic active & moving time bookkeeping
    private var accumulatedActiveMs: Long = 0L
    private var activeSegmentStartRealtimeMs: Long? = null
    private var accumulatedMovingMs: Long = 0L
    private var movingSegmentStartRealtimeMs: Long? = null
    private var autoPauseEnabledInternal: Boolean = true
    private var isAutoPausedInternal: Boolean = false
    private var lowSpeedSinceRealtimeMs: Long? = null

    // Telemetry accumulators
    private var totalDistanceMeters: Double = 0.0
    private var gpsDistanceMeters: Double = 0.0
    private var totalSteps: Int = 0
    private var activeCaloriesKcal: Double = 0.0
    private var currentSpeedMps: Double = 0.0
    private var maxSpeedMpsInternal: Double = 0.0
    private var currentCadenceSpmInternal: Double = 0.0
    private var currentGradePercentInternal: Double = 0.0
    private var currentAltitudeMeters: Double? = null
    private var latestBarometricAltitudeMeters: Double? = null
    private var elevationGainMeters: Double = 0.0
    private var elevationLossMeters: Double = 0.0
    private var elevationSource: ElevationSource = ElevationSource.NONE
    private var gpsAccuracyMeters: Float? = null

    // Sensor fusion state
    private var barometerAvailable: Boolean = true
    private var barometerSampleReceived: Boolean = false
    private var hasFineLocationPermission: Boolean = true
    private var lastGpsSample: GpsSample? = null
    private var lastGpsRealtimeMs: Long? = null
    private var lastGpsAltitudeForGrade: Double? = null
    private var lastGpsWasAnchorOnly: Boolean = false
    private var pauseGapPending: Boolean = false

    // Step counter baseline & rolling cadence window
    private var lastRawStepCounter: Float? = null
    private var lastStepRealtimeMs: Long? = null
    private val recentStepWindow = ArrayDeque<StepEvent>()

    // Recorded route and laps
    private val routePoints = mutableListOf<LocationPoint>()
    private val recordedLaps = mutableListOf<TrackingLap>()
    private var lastLapElapsedMs: Long = 0L
    private var lastLapDistanceMeters: Double = 0.0

    val currentMetrics: LiveTrackingMetrics
        get() = buildSnapshot()

    val laps: List<TrackingLap>
        get() = recordedLaps.toList()

    val maxSpeedMps: Double
        get() = maxSpeedMpsInternal

    val averageSpeedMps: Double
        get() {
            val activeSeconds = computeActiveElapsedMs() / 1000.0
            return if (activeSeconds > 0.0) totalDistanceMeters / activeSeconds else 0.0
        }

    val currentCadenceSpm: Double
        get() = currentCadenceSpmInternal

    val currentGradePercent: Double
        get() = currentGradePercentInternal

    val strideLengthCm: Double
        get() = currentStrideCm

    val startedAtEpochMs: Long?
        get() = startedAtEpochMsInternal

    fun configureUser(
        weightKg: Double,
        heightCm: Double,
        gender: Gender,
        calibratedStrideCm: Double? = null,
    ) {
        if (weightKg > 0.0) userWeightKg = weightKg
        if (heightCm > 0.0) userHeightCm = heightCm
        userGender = gender
        currentStrideCm = calibratedStrideCm?.takeIf { it in 35.0..150.0 }
            ?: StrideCalculator.defaultStrideCm(userHeightCm, userGender)
    }

    fun setAutoTagActivity(enabled: Boolean) {
        autoTagActivity = enabled
    }

    fun setLocationPermissionMode(hasFineLocation: Boolean) {
        hasFineLocationPermission = hasFineLocation
    }

    fun setAutoPauseEnabled(enabled: Boolean): LiveTrackingMetrics {
        autoPauseEnabledInternal = enabled
        if (!enabled) {
            lowSpeedSinceRealtimeMs = null
            if (isAutoPausedInternal) {
                isAutoPausedInternal = false
                if (status == TrackingStatus.ACTIVE && movingSegmentStartRealtimeMs == null) {
                    movingSegmentStartRealtimeMs = clock.elapsedRealtimeMs()
                }
            }
        }
        return buildSnapshot()
    }

    fun onBarometerAvailabilityChanged(available: Boolean) {
        barometerAvailable = available
        if (!available) {
            barometerSampleReceived = false
            if (elevationSource == ElevationSource.BAROMETER) {
                elevationSource = if (gpsElevationSmoother.lastAcceptedAltitudeMeters != null) {
                    ElevationSource.GPS
                } else {
                    ElevationSource.NONE
                }
            }
        }
    }

    fun start(
        activityType: ActivityType,
        sessionId: Long? = null,
        autoTagActivity: Boolean = true,
        sessionKind: SessionKind = SessionKind.ACTIVITY_SESSION,
        autoPauseEnabled: Boolean = autoPauseEnabledInternal,
    ): LiveTrackingMetrics {
        resetInternalState()
        val nowRealtime = clock.elapsedRealtimeMs()
        this.activityType = activityType
        this.sessionId = sessionId
        this.autoTagActivity = autoTagActivity
        this.sessionKindInternal = sessionKind
        this.autoPauseEnabledInternal = autoPauseEnabled
        this.status = TrackingStatus.ACTIVE
        this.startedAtEpochMsInternal = clock.currentTimeMs()
        this.activeSegmentStartRealtimeMs = nowRealtime
        this.movingSegmentStartRealtimeMs = nowRealtime
        return buildSnapshot()
    }

    fun pause(): LiveTrackingMetrics {
        if (status != TrackingStatus.ACTIVE) return buildSnapshot()
        val nowRealtime = clock.elapsedRealtimeMs()
        accumulatedActiveMs = computeActiveElapsedMs(nowRealtime)
        activeSegmentStartRealtimeMs = null
        accumulatedMovingMs = computeMovingDurationMs(nowRealtime)
        movingSegmentStartRealtimeMs = null
        isAutoPausedInternal = false
        lowSpeedSinceRealtimeMs = null
        status = TrackingStatus.PAUSED
        currentSpeedMps = 0.0
        currentCadenceSpmInternal = 0.0
        pauseGapPending = true
        recentStepWindow.clear()
        return buildSnapshot()
    }

    fun resume(): LiveTrackingMetrics {
        if (status != TrackingStatus.PAUSED) return buildSnapshot()
        val nowRealtime = clock.elapsedRealtimeMs()
        activeSegmentStartRealtimeMs = nowRealtime
        movingSegmentStartRealtimeMs = nowRealtime
        isAutoPausedInternal = false
        lowSpeedSinceRealtimeMs = null
        status = TrackingStatus.ACTIVE
        return buildSnapshot()
    }

    fun tick(): LiveTrackingMetrics {
        if (status == TrackingStatus.ACTIVE) {
            val now = clock.elapsedRealtimeMs()
            pruneStepWindow(now)
            if (recentStepWindow.isEmpty()) {
                currentCadenceSpmInternal = 0.0
            }
            if (lastGpsRealtimeMs != null && now - lastGpsRealtimeMs!! > gpsStaleTimeoutMs) {
                if (recentStepWindow.isEmpty()) {
                    currentSpeedMps = 0.0
                }
            }
            if (autoPauseEnabledInternal && !isAutoPausedInternal) {
                val lowSince = lowSpeedSinceRealtimeMs
                if (lowSince != null && now - lowSince >= autoPauseDelayMs) {
                    enterAutoPause(now)
                }
            }
        }
        return buildSnapshot()
    }

    fun recordLap(): TrackingLap? {
        if (status == TrackingStatus.IDLE) return null
        val totalElapsed = computeActiveElapsedMs()
        val lapDuration = (totalElapsed - lastLapElapsedMs).coerceAtLeast(0L)
        val lapDistance = (totalDistanceMeters - lastLapDistanceMeters).coerceAtLeast(0.0)
        val lapPace = if (lapDuration > 0L && lapDistance > 0.0) {
            val lapSpeedMps = lapDistance / (lapDuration / 1000.0)
            TelemetryMath.speedMpsToPaceSecPerKm(lapSpeedMps)
        } else {
            0.0
        }
        val lap = TrackingLap(
            lapNumber = recordedLaps.size + 1,
            lapDurationMs = lapDuration,
            totalElapsedMs = totalElapsed,
            lapDistanceMeters = lapDistance,
            totalDistanceMeters = totalDistanceMeters,
            lapPaceSecPerKm = lapPace,
            recordedAtEpochMs = clock.currentTimeMs(),
        )
        recordedLaps.add(lap)
        lastLapElapsedMs = totalElapsed
        lastLapDistanceMeters = totalDistanceMeters
        return lap
    }

    fun onPressureSample(
        pressureHpa: Double,
        referenceSeaLevelHpa: Double = STANDARD_SEA_LEVEL_HPA,
    ): LiveTrackingMetrics {
        if (status != TrackingStatus.ACTIVE || !barometerAvailable || pressureHpa <= 0.0) {
            return buildSnapshot()
        }
        barometerSampleReceived = true
        val delta = barometerSmoother.addPressureSample(pressureHpa, referenceSeaLevelHpa)
        latestBarometricAltitudeMeters = delta.acceptedAltitudeMeters
        currentAltitudeMeters = delta.acceptedAltitudeMeters
        elevationGainMeters = delta.totalGainMeters
        elevationLossMeters = delta.totalLossMeters
        elevationSource = ElevationSource.BAROMETER
        return buildSnapshot()
    }

    fun onGpsFix(sample: GpsSample): LiveTrackingMetrics {
        if (status != TrackingStatus.ACTIVE) return buildSnapshot()

        val nowRealtime = clock.elapsedRealtimeMs()
        gpsAccuracyMeters = sample.accuracyMeters

        // Filter out inaccurate GPS fixes from route/distance accumulation.
        // While waiting for a first accurate fix (or in Approximate-only mode),
        // accept a coarse anchor so the map immediately centers on the user
        // without creating bogus distance jumps.
        if (sample.accuracyMeters > maxGpsAccuracyMeters) {
            val anchorLimit = if (hasFineLocationPermission) {
                initialAnchorMaxAccuracyMeters
            } else {
                coarsePermissionMaxAccuracyMeters
            }
            if (sample.accuracyMeters <= anchorLimit &&
                (routePoints.isEmpty() || (lastGpsWasAnchorOnly && routePoints.size == 1))
            ) {
                val anchorPoint = LocationPoint(
                    sessionId = sessionId ?: 0L,
                    latitude = sample.latitude,
                    longitude = sample.longitude,
                    altitudeMeters = sample.altitudeMeters,
                    barometricAltitudeMeters = latestBarometricAltitudeMeters,
                    accuracyMeters = sample.accuracyMeters,
                    speedMps = 0f,
                    recordedAtEpochMs = sample.timestampEpochMs ?: clock.currentTimeMs(),
                    isMaskedByPrivacyZone = false,
                )
                if (routePoints.isEmpty()) {
                    routePoints.add(anchorPoint)
                } else {
                    routePoints[0] = anchorPoint
                }
                lastGpsWasAnchorOnly = true
            }
            return buildSnapshot()
        }

        // Replace temporary coarse anchor with the first accurate fix so the
        // route polyline starts cleanly with zero distance spike.
        if (lastGpsWasAnchorOnly && routePoints.size == 1) {
            routePoints.clear()
            lastGpsWasAnchorOnly = false
        }

        // Update GPS altitude fallback whenever barometer is absent or has not produced readings.
        val useBarometer = barometerAvailable && barometerSampleReceived
        var currentAltForGrade = latestBarometricAltitudeMeters
        if (!useBarometer && sample.altitudeMeters != null) {
            val delta = gpsElevationSmoother.addAltitudeSample(sample.altitudeMeters)
            currentAltitudeMeters = delta.acceptedAltitudeMeters
            elevationGainMeters = delta.totalGainMeters
            elevationLossMeters = delta.totalLossMeters
            elevationSource = ElevationSource.GPS
            currentAltForGrade = delta.acceptedAltitudeMeters
        } else if (currentAltForGrade == null) {
            currentAltForGrade = sample.altitudeMeters
        }

        val prev = lastGpsSample
        val prevRealtime = lastGpsRealtimeMs
        if (prev != null && prevRealtime != null && !pauseGapPending) {
            val dtMs = nowRealtime - prevRealtime
            val dtSeconds = dtMs / 1000.0
            val segmentDistance = TelemetryMath.haversineMeters(
                lat1 = prev.latitude,
                lon1 = prev.longitude,
                lat2 = sample.latitude,
                lon2 = sample.longitude,
            )
            val impliedSpeed = if (dtSeconds > 0.0) segmentDistance / dtSeconds else 0.0

            // Reject impossible GPS teleport spikes.
            if (dtSeconds > 0.0 && impliedSpeed > maxPlausibleSpeedMps) {
                return buildSnapshot()
            }

            val resolvedSpeed = when {
                sample.speedMps != null && sample.speedMps >= 0f && sample.speedMps <= maxPlausibleSpeedMps -> {
                    sample.speedMps.toDouble()
                }
                else -> impliedSpeed
            }

            val deltaAlt = if (currentAltForGrade != null && lastGpsAltitudeForGrade != null) {
                currentAltForGrade - lastGpsAltitudeForGrade!!
            } else {
                0.0
            }
            val fractionalGrade = ElevationSmoother.calculateFractionalGrade(deltaAlt, segmentDistance)
            currentGradePercentInternal = fractionalGrade * 100.0

            gpsDistanceMeters += segmentDistance
            totalDistanceMeters += segmentDistance
            currentSpeedMps = resolvedSpeed
            maxSpeedMpsInternal = max(maxSpeedMpsInternal, resolvedSpeed)
            evaluateAutoPauseFromSpeed(resolvedSpeed, nowRealtime)

            if (dtSeconds > 0.0 && resolvedSpeed > 0.0) {
                activeCaloriesKcal += CalorieCalculator.calculateIntervalActiveKcal(
                    speedMps = resolvedSpeed,
                    fractionalGrade = fractionalGrade,
                    weightKg = userWeightKg,
                    durationSeconds = dtSeconds,
                )
            }

            if (autoTagActivity && resolvedSpeed > AUTO_TAG_MIN_SPEED_MPS) {
                activityType = TelemetryMath.classifyActivity(
                    speedMps = resolvedSpeed,
                    cadenceSpm = currentCadenceSpmInternal.takeIf { it > 0.0 },
                    fractionalGrade = fractionalGrade,
                )
            }
        } else if (sample.speedMps != null && sample.speedMps >= 0f && sample.speedMps <= maxPlausibleSpeedMps) {
            currentSpeedMps = sample.speedMps.toDouble()
            maxSpeedMpsInternal = max(maxSpeedMpsInternal, currentSpeedMps)
            evaluateAutoPauseFromSpeed(currentSpeedMps, nowRealtime)
        }

        lastGpsSample = sample
        lastGpsRealtimeMs = nowRealtime
        lastGpsAltitudeForGrade = currentAltForGrade
        lastGpsWasAnchorOnly = false
        pauseGapPending = false

        routePoints.add(
            LocationPoint(
                sessionId = sessionId ?: 0L,
                latitude = sample.latitude,
                longitude = sample.longitude,
                altitudeMeters = sample.altitudeMeters,
                barometricAltitudeMeters = latestBarometricAltitudeMeters,
                accuracyMeters = sample.accuracyMeters,
                speedMps = currentSpeedMps.toFloat(),
                recordedAtEpochMs = sample.timestampEpochMs ?: clock.currentTimeMs(),
                isMaskedByPrivacyZone = false,
            ),
        )

        return buildSnapshot()
    }

    fun onStepCounterReading(cumulativeSteps: Float): LiveTrackingMetrics {
        if (status == TrackingStatus.IDLE) return buildSnapshot()

        // While paused, advance baseline so steps taken during pause are not counted.
        if (status == TrackingStatus.PAUSED) {
            lastRawStepCounter = cumulativeSteps
            return buildSnapshot()
        }

        val previousRaw = lastRawStepCounter
        lastRawStepCounter = cumulativeSteps
        if (previousRaw == null) {
            lastStepRealtimeMs = clock.elapsedRealtimeMs()
            return buildSnapshot()
        }

        val deltaSteps = if (cumulativeSteps < previousRaw) {
            // Device rebooted mid-session; cumulative counter restarted from 0.
            cumulativeSteps.toInt().coerceAtLeast(0)
        } else {
            (cumulativeSteps - previousRaw).toInt().coerceAtLeast(0)
        }
        return applyStepDelta(deltaSteps)
    }

    fun onStepDelta(deltaSteps: Int): LiveTrackingMetrics {
        if (status != TrackingStatus.ACTIVE || deltaSteps <= 0) return buildSnapshot()
        return applyStepDelta(deltaSteps)
    }

    fun stop(
        notes: String = "",
        title: String = "",
        perceivedEffort: Int? = null,
    ): CompletedTrackingResult? {
        if (status == TrackingStatus.IDLE) return null

        val nowRealtime = clock.elapsedRealtimeMs()
        val finalElapsedMs = computeActiveElapsedMs(nowRealtime)
        val finalMovingMs = computeMovingDurationMs(nowRealtime).coerceAtMost(finalElapsedMs)
        val effectivePaceDurationMs = if (finalMovingMs > 0L) finalMovingMs else finalElapsedMs
        val finalAveragePace = computeAveragePaceSecPerKm(effectivePaceDurationMs)
        val calibratedStride = StrideCalculator.calibrateStrideCm(
            currentStrideCm = currentStrideCm,
            gpsDistanceMeters = gpsDistanceMeters,
            steps = totalSteps,
        )
        currentStrideCm = calibratedStride

        val completedSession = TrackingSession(
            id = sessionId ?: 0L,
            activityType = activityType,
            startedAtEpochMs = startedAtEpochMsInternal ?: clock.currentTimeMs(),
            endedAtEpochMs = clock.currentTimeMs(),
            activeDurationMs = finalElapsedMs,
            distanceMeters = totalDistanceMeters,
            steps = totalSteps,
            elevationGainMeters = elevationGainMeters,
            elevationLossMeters = elevationLossMeters,
            activeCaloriesKcal = activeCaloriesKcal,
            averagePaceSecPerKm = finalAveragePace,
            maxSpeedMps = maxSpeedMpsInternal,
            elevationSource = elevationSource,
            isCompleted = true,
            notes = notes,
            title = title,
            sessionKind = sessionKindInternal,
            movingDurationMs = finalMovingMs,
            perceivedEffort = perceivedEffort?.coerceIn(1, 10),
        )
        val result = CompletedTrackingResult(
            session = completedSession,
            routePoints = routePoints.toList(),
            laps = recordedLaps.toList(),
            calibratedStrideCm = calibratedStride,
        )
        resetInternalState()
        return result
    }

    private fun applyStepDelta(deltaSteps: Int): LiveTrackingMetrics {
        if (deltaSteps <= 0) return buildSnapshot()

        val nowRealtime = clock.elapsedRealtimeMs()
        val prevStepRealtime = lastStepRealtimeMs
        lastStepRealtimeMs = nowRealtime

        totalSteps += deltaSteps
        recentStepWindow.addLast(StepEvent(realtimeMs = nowRealtime, steps = deltaSteps))
        pruneStepWindow(nowRealtime)

        val windowDurationMs = if (recentStepWindow.size >= 2) {
            (nowRealtime - recentStepWindow.first().realtimeMs).coerceAtLeast(1_000L)
        } else if (prevStepRealtime != null && nowRealtime > prevStepRealtime) {
            (nowRealtime - prevStepRealtime).coerceAtLeast(1_000L)
        } else {
            computeActiveElapsedMs().coerceAtLeast(1_000L)
        }
        val windowSteps = recentStepWindow.sumOf { it.steps }
        currentCadenceSpmInternal = (windowSteps * 60_000.0) / windowDurationMs

        // When GPS is inactive/stale, fall back to stride distance + step MET calorie estimation.
        val isGpsActive = lastGpsRealtimeMs != null && (nowRealtime - lastGpsRealtimeMs!!) <= gpsStaleTimeoutMs
        if (!isGpsActive) {
            val stepDistance = StrideCalculator.estimateDistanceMeters(deltaSteps, currentStrideCm)
            totalDistanceMeters += stepDistance
            activeCaloriesKcal += CalorieCalculator.estimateCaloriesFromSteps(
                steps = deltaSteps,
                weightKg = userWeightKg,
                strideLengthCm = currentStrideCm,
                activityType = activityType,
            )
            if (prevStepRealtime != null && nowRealtime > prevStepRealtime) {
                val dtSeconds = (nowRealtime - prevStepRealtime) / 1000.0
                if (dtSeconds > 0.0) {
                    val estimatedSpeed = (stepDistance / dtSeconds).coerceAtMost(maxPlausibleSpeedMps)
                    currentSpeedMps = estimatedSpeed
                    maxSpeedMpsInternal = max(maxSpeedMpsInternal, estimatedSpeed)
                }
            }
        }

        return buildSnapshot()
    }

    private fun pruneStepWindow(nowRealtimeMs: Long) {
        while (recentStepWindow.isNotEmpty() && nowRealtimeMs - recentStepWindow.first().realtimeMs > CADENCE_WINDOW_MS) {
            recentStepWindow.removeFirst()
        }
    }

    private fun evaluateAutoPauseFromSpeed(speedMps: Double, nowRealtime: Long) {
        if (status != TrackingStatus.ACTIVE || !autoPauseEnabledInternal) return
        if (speedMps < autoPauseSpeedThresholdMps) {
            if (!isAutoPausedInternal) {
                val lowSince = lowSpeedSinceRealtimeMs
                if (lowSince == null) {
                    lowSpeedSinceRealtimeMs = nowRealtime
                } else if (nowRealtime - lowSince >= autoPauseDelayMs) {
                    enterAutoPause(nowRealtime)
                }
            }
        } else if (speedMps >= autoResumeSpeedThresholdMps) {
            lowSpeedSinceRealtimeMs = null
            if (isAutoPausedInternal) {
                exitAutoPause(nowRealtime)
            }
        } else if (!isAutoPausedInternal) {
            lowSpeedSinceRealtimeMs = null
        }
    }

    private fun enterAutoPause(nowRealtime: Long) {
        accumulatedMovingMs = computeMovingDurationMs(nowRealtime)
        movingSegmentStartRealtimeMs = null
        isAutoPausedInternal = true
    }

    private fun exitAutoPause(nowRealtime: Long) {
        isAutoPausedInternal = false
        movingSegmentStartRealtimeMs = nowRealtime
    }

    private fun computeActiveElapsedMs(nowRealtime: Long = clock.elapsedRealtimeMs()): Long {
        val segmentStart = activeSegmentStartRealtimeMs
        return if (status == TrackingStatus.ACTIVE && segmentStart != null) {
            accumulatedActiveMs + (nowRealtime - segmentStart).coerceAtLeast(0L)
        } else {
            accumulatedActiveMs
        }
    }

    private fun computeMovingDurationMs(nowRealtime: Long = clock.elapsedRealtimeMs()): Long {
        val segmentStart = movingSegmentStartRealtimeMs
        return if (status == TrackingStatus.ACTIVE && !isAutoPausedInternal && segmentStart != null) {
            accumulatedMovingMs + (nowRealtime - segmentStart).coerceAtLeast(0L)
        } else {
            accumulatedMovingMs
        }
    }

    private fun computeAveragePaceSecPerKm(elapsedMs: Long): Double {
        val activeSeconds = elapsedMs / 1000.0
        if (activeSeconds <= 0.0 || totalDistanceMeters <= 0.0) return 0.0
        val avgSpeedMps = totalDistanceMeters / activeSeconds
        return TelemetryMath.speedMpsToPaceSecPerKm(avgSpeedMps)
    }

    private fun buildSnapshot(): LiveTrackingMetrics {
        val nowRealtime = clock.elapsedRealtimeMs()
        val elapsedMs = computeActiveElapsedMs(nowRealtime)
        val movingMs = computeMovingDurationMs(nowRealtime).coerceAtMost(elapsedMs)
        val effectivePaceDurationMs = if (movingMs > 0L) movingMs else elapsedMs
        return LiveTrackingMetrics(
            sessionId = sessionId,
            activityType = activityType,
            status = status,
            elapsedActiveMs = elapsedMs,
            distanceMeters = totalDistanceMeters,
            steps = totalSteps,
            currentPaceSecPerKm = TelemetryMath.speedMpsToPaceSecPerKm(currentSpeedMps),
            averagePaceSecPerKm = computeAveragePaceSecPerKm(effectivePaceDurationMs),
            currentSpeedMps = currentSpeedMps,
            elevationGainMeters = elevationGainMeters,
            elevationLossMeters = elevationLossMeters,
            currentAltitudeMeters = currentAltitudeMeters,
            activeCaloriesKcal = activeCaloriesKcal,
            elevationSource = elevationSource,
            gpsAccuracyMeters = gpsAccuracyMeters,
            routePoints = routePoints.toImmutableList(),
            sessionKind = sessionKindInternal,
            movingDurationMs = movingMs,
            autoPauseEnabled = autoPauseEnabledInternal,
            isAutoPaused = isAutoPausedInternal,
        )
    }

    private fun resetInternalState() {
        status = TrackingStatus.IDLE
        sessionId = null
        sessionKindInternal = SessionKind.ACTIVITY_SESSION
        startedAtEpochMsInternal = null
        accumulatedActiveMs = 0L
        activeSegmentStartRealtimeMs = null
        accumulatedMovingMs = 0L
        movingSegmentStartRealtimeMs = null
        isAutoPausedInternal = false
        lowSpeedSinceRealtimeMs = null
        totalDistanceMeters = 0.0
        gpsDistanceMeters = 0.0
        totalSteps = 0
        activeCaloriesKcal = 0.0
        currentSpeedMps = 0.0
        maxSpeedMpsInternal = 0.0
        currentCadenceSpmInternal = 0.0
        currentGradePercentInternal = 0.0
        currentAltitudeMeters = null
        latestBarometricAltitudeMeters = null
        elevationGainMeters = 0.0
        elevationLossMeters = 0.0
        elevationSource = ElevationSource.NONE
        gpsAccuracyMeters = null
        barometerSampleReceived = false
        lastGpsSample = null
        lastGpsRealtimeMs = null
        lastGpsAltitudeForGrade = null
        lastGpsWasAnchorOnly = false
        pauseGapPending = false
        lastRawStepCounter = null
        lastStepRealtimeMs = null
        recentStepWindow.clear()
        routePoints.clear()
        recordedLaps.clear()
        lastLapElapsedMs = 0L
        lastLapDistanceMeters = 0.0
        barometerSmoother.reset()
        gpsElevationSmoother.reset()
    }

    private data class StepEvent(
        val realtimeMs: Long,
        val steps: Int,
    )

    companion object {
        const val DEFAULT_ELEVATION_DEADBAND_METERS = 2.5
        const val DEFAULT_MAX_GPS_ACCURACY_METERS = 75f
        const val DEFAULT_INITIAL_ANCHOR_MAX_ACCURACY_METERS = 250f
        const val DEFAULT_COARSE_PERMISSION_MAX_ACCURACY_METERS = 2_500f
        const val DEFAULT_PREVIEW_MAX_ACCURACY_METERS = 5_000f
        const val DEFAULT_MAX_PLAUSIBLE_SPEED_MPS = 25.0
        const val DEFAULT_GPS_STALE_TIMEOUT_MS = 15_000L
        const val DEFAULT_AUTO_PAUSE_SPEED_THRESHOLD_MPS = 0.45
        const val DEFAULT_AUTO_RESUME_SPEED_THRESHOLD_MPS = 0.75
        const val DEFAULT_AUTO_PAUSE_DELAY_MS = 5_000L
        const val CADENCE_WINDOW_MS = 15_000L
        const val STANDARD_SEA_LEVEL_HPA = 1013.25
        private const val DEFAULT_WEIGHT_KG = 70.0
        private const val DEFAULT_HEIGHT_CM = 175.0
        private const val AUTO_TAG_MIN_SPEED_MPS = 0.3
    }
}
