package com.pulsetrack.core.sensors

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.TrackingSession

typealias TrackingLap = com.pulsetrack.core.model.TrackingLap

@Immutable
data class GpsSample(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float = 0f,
    val speedMps: Float? = null,
    val timestampEpochMs: Long? = null,
    val provider: String? = null,
)

@Immutable
enum class GpsSignalState {
    UNKNOWN,
    DISABLED,
    PERMISSION_DENIED,
    APPROXIMATE_ONLY,
    SEARCHING,
    ACQUIRING_COARSE,
    LOCKED,
    ERROR,
}

@Immutable
data class GpsSignalInfo(
    val state: GpsSignalState = GpsSignalState.UNKNOWN,
    val lastFixAccuracyMeters: Float? = null,
    val lastFixProvider: String? = null,
    val lastFixEpochMs: Long? = null,
    val errorMessage: String? = null,
)

fun classifyGpsSignal(
    accuracyMeters: Float?,
    provider: String?,
    timestampEpochMs: Long?,
    hasLocationPermission: Boolean,
    hasFineLocationPermission: Boolean,
    isSystemLocationEnabled: Boolean,
    maxAccurateMeters: Float = TrackingStateMachine.DEFAULT_MAX_GPS_ACCURACY_METERS,
    errorMessage: String? = null,
): GpsSignalInfo {
    val state = when {
        !hasLocationPermission -> GpsSignalState.PERMISSION_DENIED
        !isSystemLocationEnabled -> GpsSignalState.DISABLED
        errorMessage != null && accuracyMeters == null -> GpsSignalState.ERROR
        accuracyMeters == null -> GpsSignalState.SEARCHING
        !hasFineLocationPermission -> GpsSignalState.APPROXIMATE_ONLY
        accuracyMeters <= maxAccurateMeters -> GpsSignalState.LOCKED
        else -> GpsSignalState.ACQUIRING_COARSE
    }
    return GpsSignalInfo(
        state = state,
        lastFixAccuracyMeters = accuracyMeters,
        lastFixProvider = provider,
        lastFixEpochMs = timestampEpochMs,
        errorMessage = errorMessage,
    )
}

@Immutable
data class CompletedTrackingResult(
    val session: TrackingSession,
    val routePoints: List<LocationPoint>,
    val laps: List<TrackingLap>,
    val calibratedStrideCm: Double,
)
