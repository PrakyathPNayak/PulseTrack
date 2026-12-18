package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.PrivacyZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryMathTest {

    @Test
    fun haversineMeters_matchesKnownDistances() {
        // Same point -> 0
        assertEquals(0.0, TelemetryMath.haversineMeters(37.7749, -122.4194, 37.7749, -122.4194), 1e-3)

        // 1 degree along equator = R * (pi / 180) ~= 111,194.9266 m
        val oneDegEquator = TelemetryMath.haversineMeters(0.0, 0.0, 0.0, 1.0)
        assertEquals(111_194.927, oneDegEquator, 1.0)

        // Antipodal points -> pi * 6_371_000 ~= 20,015,086.8 m (no NaN)
        val antipodal = TelemetryMath.haversineMeters(0.0, 0.0, 0.0, 180.0)
        assertEquals(Math.PI * 6_371_000.0, antipodal, 1.0)

        // Non-finite coordinates -> 0.0
        assertEquals(0.0, TelemetryMath.haversineMeters(Double.NaN, 0.0, 0.0, 1.0), 1e-3)
    }

    @Test
    fun speedMpsToPace_convertsAndGuardsLowSpeeds() {
        assertEquals(500.0, TelemetryMath.speedMpsToPaceSecPerKm(2.0), 1e-3)
        assertEquals(250.0, TelemetryMath.speedMpsToPaceSecPerKm(4.0), 1e-3)
        assertEquals(804.672, TelemetryMath.speedMpsToPaceSecPerMile(2.0), 1e-3)

        // Speed <= 0.1 -> 0.0
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerKm(0.1), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerKm(0.05), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerKm(0.0), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerKm(-2.0), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerKm(Double.NaN), 1e-3)

        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerMile(0.1), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerMile(0.0), 1e-3)
        assertEquals(0.0, TelemetryMath.speedMpsToPaceSecPerMile(Double.POSITIVE_INFINITY), 1e-3)
    }

    @Test
    fun classifyActivity_distinguishesWalkingHikingRunningCycling() {
        // Stationary / normal walking
        assertEquals(ActivityType.WALKING, TelemetryMath.classifyActivity(0.0))
        assertEquals(ActivityType.WALKING, TelemetryMath.classifyActivity(1.4, cadenceSpm = 110.0, fractionalGrade = 0.01))
        assertEquals(ActivityType.WALKING, TelemetryMath.classifyActivity(-1.0))
        assertEquals(ActivityType.WALKING, TelemetryMath.classifyActivity(Double.NaN))

        // Hiking on steep incline or descent at walking speed
        assertEquals(ActivityType.HIKING, TelemetryMath.classifyActivity(1.2, cadenceSpm = 95.0, fractionalGrade = 0.09))
        assertEquals(ActivityType.HIKING, TelemetryMath.classifyActivity(1.3, cadenceSpm = null, fractionalGrade = -0.08))

        // Running
        assertEquals(ActivityType.RUNNING, TelemetryMath.classifyActivity(2.0, fractionalGrade = 0.0))
        assertEquals(ActivityType.RUNNING, TelemetryMath.classifyActivity(2.5))
        assertEquals(ActivityType.RUNNING, TelemetryMath.classifyActivity(3.3, cadenceSpm = 172.0, fractionalGrade = 0.02))
        assertEquals(ActivityType.RUNNING, TelemetryMath.classifyActivity(1.6, cadenceSpm = 155.0, fractionalGrade = 0.0))
        assertEquals(ActivityType.RUNNING, TelemetryMath.classifyActivity(6.0, cadenceSpm = 185.0, fractionalGrade = 0.0))

        // Steep climb at 2.0 m/s with walking cadence -> Hiking
        assertEquals(ActivityType.HIKING, TelemetryMath.classifyActivity(2.0, cadenceSpm = 110.0, fractionalGrade = 0.08))

        // Cycling
        assertEquals(ActivityType.CYCLING, TelemetryMath.classifyActivity(6.5))
        assertEquals(ActivityType.CYCLING, TelemetryMath.classifyActivity(5.0, cadenceSpm = 15.0))
        assertEquals(ActivityType.CYCLING, TelemetryMath.classifyActivity(9.5, cadenceSpm = 160.0))
    }

    @Test
    fun isInsidePrivacyZone_checksRadiusAndEnabledState() {
        val home = PrivacyZone(
            id = 1L,
            label = "Home",
            centerLatitude = 37.7749,
            centerLongitude = -122.4194,
            radiusMeters = 250.0,
            isEnabled = true,
        )
        assertTrue(TelemetryMath.isInsidePrivacyZone(37.7749, -122.4194, home))
        // ~111m north -> inside 250m radius
        assertTrue(TelemetryMath.isInsidePrivacyZone(37.7759, -122.4194, home))
        // ~556m north -> outside 250m radius
        assertFalse(TelemetryMath.isInsidePrivacyZone(37.7799, -122.4194, home))

        // Disabled zone -> false
        assertFalse(TelemetryMath.isInsidePrivacyZone(37.7749, -122.4194, home.copy(isEnabled = false)))
        // Non-positive or non-finite radius / coordinates -> false
        assertFalse(TelemetryMath.isInsidePrivacyZone(37.7749, -122.4194, home.copy(radiusMeters = 0.0)))
        assertFalse(TelemetryMath.isInsidePrivacyZone(Double.NaN, -122.4194, home))
        assertFalse(TelemetryMath.isInsidePrivacyZone(37.7749, -122.4194, home.copy(radiusMeters = Double.NaN)))
    }

    @Test
    fun trimRouteForPrivacyZones_trimsContiguousStartAndEndOnly() {
        val home = PrivacyZone(
            id = 1L,
            label = "Home",
            centerLatitude = 0.0,
            centerLongitude = 0.0,
            radiusMeters = 200.0,
            isEnabled = true,
        )
        val midZone = PrivacyZone(
            id = 2L,
            label = "Friend",
            centerLatitude = 0.0,
            centerLongitude = 0.010, // ~1112m east
            radiusMeters = 200.0,
            isEnabled = true,
        )
        val work = PrivacyZone(
            id = 3L,
            label = "Work",
            centerLatitude = 0.0,
            centerLongitude = 0.020, // ~2224m east
            radiusMeters = 200.0,
            isEnabled = true,
        )

        fun pt(id: Long, lon: Double) = LocationPoint(
            id = id,
            sessionId = 1L,
            latitude = 0.0,
            longitude = lon,
            recordedAtEpochMs = id * 1000L,
        )

        val route = listOf(
            pt(1, 0.000), // inside home -> trim
            pt(2, 0.001), // ~111m, inside home -> trim
            pt(3, 0.005), // outside -> keep (start)
            pt(4, 0.010), // inside midZone in middle of route -> keep!
            pt(5, 0.015), // outside -> keep (end)
            pt(6, 0.019), // ~111m from work, inside work -> trim
            pt(7, 0.020), // inside work -> trim
        )

        val trimmed = TelemetryMath.trimRouteForPrivacyZones(route, listOf(home, midZone, work))
        assertEquals(listOf(3L, 4L, 5L), trimmed.map { it.id })
    }

    @Test
    fun trimRouteForPrivacyZones_edgeCases() {
        val home = PrivacyZone(
            id = 1L,
            label = "Home",
            centerLatitude = 0.0,
            centerLongitude = 0.0,
            radiusMeters = 500.0,
            isEnabled = true,
        )
        fun pt(id: Long, lon: Double) = LocationPoint(
            id = id,
            sessionId = 1L,
            latitude = 0.0,
            longitude = lon,
            recordedAtEpochMs = id * 1000L,
        )

        // All points inside -> empty list
        val allInside = listOf(pt(1, 0.0), pt(2, 0.001))
        assertTrue(TelemetryMath.trimRouteForPrivacyZones(allInside, listOf(home)).isEmpty())

        // Disabled zone -> untouched
        val disabledResult = TelemetryMath.trimRouteForPrivacyZones(allInside, listOf(home.copy(isEnabled = false)))
        assertEquals(2, disabledResult.size)

        // Empty points or empty zones
        assertTrue(TelemetryMath.trimRouteForPrivacyZones(emptyList(), listOf(home)).isEmpty())
        assertEquals(2, TelemetryMath.trimRouteForPrivacyZones(allInside, emptyList()).size)

        // Single point inside vs outside
        assertTrue(TelemetryMath.trimRouteForPrivacyZones(listOf(pt(1, 0.0)), listOf(home)).isEmpty())
        assertEquals(1, TelemetryMath.trimRouteForPrivacyZones(listOf(pt(2, 0.02)), listOf(home)).size)
    }
}
