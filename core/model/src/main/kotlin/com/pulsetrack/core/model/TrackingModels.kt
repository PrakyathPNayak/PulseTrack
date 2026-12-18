package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class TrackingSession(
    val id: Long = 0L,
    val activityType: ActivityType,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long? = null,
    val activeDurationMs: Long = 0L,
    val distanceMeters: Double = 0.0,
    val steps: Int = 0,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val activeCaloriesKcal: Double = 0.0,
    val averagePaceSecPerKm: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    val elevationSource: ElevationSource = ElevationSource.NONE,
    val isCompleted: Boolean = false,
    val notes: String = "",
)

@Immutable
data class LocationPoint(
    val id: Long = 0L,
    val sessionId: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val barometricAltitudeMeters: Double? = null,
    val accuracyMeters: Float = 0f,
    val speedMps: Float = 0f,
    val recordedAtEpochMs: Long,
    val isMaskedByPrivacyZone: Boolean = false,
)

@Immutable
data class PrivacyZone(
    val id: Long = 0L,
    val label: String,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val radiusMeters: Double = 250.0,
    val isEnabled: Boolean = true,
    val createdAtEpochMs: Long = 0L,
)

@Immutable
data class LiveTrackingMetrics(
    val sessionId: Long? = null,
    val activityType: ActivityType = ActivityType.WALKING,
    val status: TrackingStatus = TrackingStatus.IDLE,
    val elapsedActiveMs: Long = 0L,
    val distanceMeters: Double = 0.0,
    val steps: Int = 0,
    val currentPaceSecPerKm: Double = 0.0,
    val averagePaceSecPerKm: Double = 0.0,
    val currentSpeedMps: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val currentAltitudeMeters: Double? = null,
    val activeCaloriesKcal: Double = 0.0,
    val elevationSource: ElevationSource = ElevationSource.NONE,
    val gpsAccuracyMeters: Float? = null,
    val routePoints: ImmutableList<LocationPoint> = persistentListOf(),
)
