package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.PrivacyZone
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure telemetry math utilities for Haversine geodesic distance, pace conversion,
 * heuristic activity classification, and privacy zone route trimming.
 */
object TelemetryMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val METERS_PER_KM = 1000.0
    private const val METERS_PER_MILE = 1609.344
    private const val MIN_VALID_PACE_SPEED_MPS = 0.1

    /**
     * Calculates great-circle distance in meters between two WGS84 coordinates using Haversine.
     */
    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) {
            return 0.0
        }
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val a = (sinDLat * sinDLat + cos(rLat1) * cos(rLat2) * sinDLon * sinDLon).coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Converts speed in meters/second to pace in seconds per kilometer.
     * Returns `0.0` if `speedMps <= 0.1` or non-finite.
     */
    fun speedMpsToPaceSecPerKm(speedMps: Double): Double {
        if (!speedMps.isFinite() || speedMps <= MIN_VALID_PACE_SPEED_MPS) {
            return 0.0
        }
        return METERS_PER_KM / speedMps
    }

    /**
     * Converts speed in meters/second to pace in seconds per mile.
     * Returns `0.0` if `speedMps <= 0.1` or non-finite.
     */
    fun speedMpsToPaceSecPerMile(speedMps: Double): Double {
        if (!speedMps.isFinite() || speedMps <= MIN_VALID_PACE_SPEED_MPS) {
            return 0.0
        }
        return METERS_PER_MILE / speedMps
    }

    /**
     * Classifies activity from speed, optional step cadence (steps/min), and fractional grade.
     */
    fun classifyActivity(
        speedMps: Double,
        cadenceSpm: Double? = null,
        fractionalGrade: Double = 0.0,
    ): ActivityType {
        if (!speedMps.isFinite() || speedMps <= 0.0) {
            return ActivityType.WALKING
        }
        val safeGrade = if (fractionalGrade.isFinite()) fractionalGrade else 0.0
        val safeCadence = cadenceSpm?.takeIf { it.isFinite() && it >= 0.0 }

        // Very high speed or fast movement with low/absent running step cadence -> Cycling
        if (speedMps >= 8.5) {
            return ActivityType.CYCLING
        }
        if (speedMps >= 5.5 && (safeCadence == null || safeCadence < 130.0)) {
            return ActivityType.CYCLING
        }
        if (speedMps >= 4.2 && safeCadence != null && safeCadence < 80.0) {
            return ActivityType.CYCLING
        }

        // Running speed or high running cadence
        if (speedMps >= 2.2) {
            return ActivityType.RUNNING
        }
        if (safeCadence != null && safeCadence >= 150.0 && speedMps >= 1.5) {
            return ActivityType.RUNNING
        }
        if (speedMps >= 2.0 && abs(safeGrade) < 0.06) {
            return ActivityType.RUNNING
        }

        // Steep trail grade at walking speeds -> Hiking
        if (abs(safeGrade) >= 0.06) {
            return ActivityType.HIKING
        }

        return ActivityType.WALKING
    }

    /**
     * Returns `true` if [lat], [lon] falls within an enabled [zone]'s radius.
     */
    fun isInsidePrivacyZone(
        lat: Double,
        lon: Double,
        zone: PrivacyZone,
    ): Boolean {
        if (
            !zone.isEnabled ||
            !zone.radiusMeters.isFinite() ||
            zone.radiusMeters <= 0.0 ||
            !lat.isFinite() ||
            !lon.isFinite() ||
            !zone.centerLatitude.isFinite() ||
            !zone.centerLongitude.isFinite()
        ) {
            return false
        }
        return haversineMeters(lat, lon, zone.centerLatitude, zone.centerLongitude) <= zone.radiusMeters
    }

    /**
     * Trims contiguous start and end points of [points] that fall inside any enabled [PrivacyZone].
     * Points in the middle of the route that pass through a privacy zone are preserved.
     */
    fun trimRouteForPrivacyZones(
        points: List<LocationPoint>,
        zones: List<PrivacyZone>,
    ): List<LocationPoint> {
        val enabledZones = zones.filter { it.isEnabled && it.radiusMeters.isFinite() && it.radiusMeters > 0.0 }
        if (points.isEmpty() || enabledZones.isEmpty()) {
            return points
        }

        var startIndex = 0
        while (
            startIndex < points.size &&
            enabledZones.any { zone ->
                isInsidePrivacyZone(points[startIndex].latitude, points[startIndex].longitude, zone)
            }
        ) {
            startIndex++
        }
        if (startIndex >= points.size) {
            return emptyList()
        }

        var endIndex = points.lastIndex
        while (
            endIndex >= startIndex &&
            enabledZones.any { zone ->
                isInsidePrivacyZone(points[endIndex].latitude, points[endIndex].longitude, zone)
            }
        ) {
            endIndex--
        }

        return points.subList(startIndex, endIndex + 1).toList()
    }
}
