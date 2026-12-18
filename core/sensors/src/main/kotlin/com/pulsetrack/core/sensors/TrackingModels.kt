package com.pulsetrack.core.sensors

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.TrackingSession

@Immutable
data class TrackingLap(
    val lapNumber: Int,
    val lapDurationMs: Long,
    val totalElapsedMs: Long,
    val lapDistanceMeters: Double,
    val totalDistanceMeters: Double,
    val lapPaceSecPerKm: Double,
    val recordedAtEpochMs: Long,
)

@Immutable
data class GpsSample(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float = 0f,
    val speedMps: Float? = null,
    val timestampEpochMs: Long? = null,
)

@Immutable
data class CompletedTrackingResult(
    val session: TrackingSession,
    val routePoints: List<LocationPoint>,
    val laps: List<TrackingLap>,
    val calibratedStrideCm: Double,
)
