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
)

@Immutable
data class CompletedTrackingResult(
    val session: TrackingSession,
    val routePoints: List<LocationPoint>,
    val laps: List<TrackingLap>,
    val calibratedStrideCm: Double,
)
