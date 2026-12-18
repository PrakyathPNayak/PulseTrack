package com.pulsetrack.feature.tracking

import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitAndReplayCalculatorTest {

    @Test
    fun computeSplits_metric_producesFullAndPartialSplitsAndHighlightsFastest() {
        // 1 degree of latitude is ~111,195 m -> 0.0045 deg ≈ 500.38 m per step.
        // 5 steps ≈ 2,501.9 m -> 2 full km splits + 1 partial (~502 m) split.
        // Make km 2 faster than km 1 so split 2 is highlighted as fastest.
        val baseTime = 1_700_000_000_000L
        val stepLat = 0.0045
        val points = listOf(
            point(0, 37.7700, -122.4194, alt = 20.0, speed = 3.2f, timeMs = baseTime),
            point(1, 37.7700 + stepLat * 1, -122.4194, alt = 30.0, speed = 3.2f, timeMs = baseTime + 160_000L),
            point(2, 37.7700 + stepLat * 2, -122.4194, alt = 40.0, speed = 3.2f, timeMs = baseTime + 320_000L), // ~1000.7m, 320s
            point(3, 37.7700 + stepLat * 3, -122.4194, alt = 35.0, speed = 4.2f, timeMs = baseTime + 440_000L),
            point(4, 37.7700 + stepLat * 4, -122.4194, alt = 25.0, speed = 4.2f, timeMs = baseTime + 560_000L), // ~2001.5m, 240s
            point(5, 37.7700 + stepLat * 5, -122.4194, alt = 30.0, speed = 3.5f, timeMs = baseTime + 700_000L), // ~2501.9m
        )

        val splits = SplitAndReplayCalculator.computeSplits(points, UnitSystem.METRIC)

        assertEquals(3, splits.size)
        assertFalse(splits[0].isPartial)
        assertFalse(splits[1].isPartial)
        assertTrue(splits[2].isPartial)

        // Split 1: ~320 sec/km, Split 2: ~240 sec/km -> Split 2 must be fastest.
        assertFalse(splits[0].isFastest)
        assertTrue(splits[1].isFastest)
        assertFalse(splits[2].isFastest)

        assertTrue(splits[0].elevationDeltaMeters > 15.0)
        assertTrue(splits[1].elevationDeltaMeters < -10.0)
        assertEquals(1000.0, splits[0].distanceMeters, 0.01)
        assertTrue(splits[2].distanceMeters in 450.0..550.0)
    }

    @Test
    fun computeSplits_imperial_usesMileBoundaries() {
        val baseTime = 1_700_000_000_000L
        val stepLat = 0.005 // ~556 m per step -> 4 steps ≈ 2224 m (1 full mile + partial)
        val points = (0..4).map { idx ->
            point(
                id = idx,
                lat = 37.7700 + idx * stepLat,
                lon = -122.4194,
                alt = 50.0 + idx * 4.0,
                speed = 3.5f,
                timeMs = baseTime + idx * 150_000L,
            )
        }

        val splits = SplitAndReplayCalculator.computeSplits(points, UnitSystem.IMPERIAL)

        assertEquals(2, splits.size)
        assertFalse(splits[0].isPartial)
        assertTrue(splits[1].isPartial)
        assertEquals(TrackingFormatters.METERS_PER_MILE, splits[0].distanceMeters, 0.01)
        assertTrue(splits[0].isFastest)
    }

    @Test
    fun buildElevationProfile_prefersBarometerAndFallsBackToGps() {
        val baseTime = 1_700_000_000_000L
        val points = listOf(
            LocationPoint(
                id = 1,
                sessionId = 1,
                latitude = 37.7700,
                longitude = -122.4194,
                altitudeMeters = 100.0,
                barometricAltitudeMeters = 104.5,
                speedMps = 3.0f,
                recordedAtEpochMs = baseTime,
            ),
            LocationPoint(
                id = 2,
                sessionId = 1,
                latitude = 37.7710,
                longitude = -122.4194,
                altitudeMeters = 112.0,
                barometricAltitudeMeters = null,
                speedMps = 3.2f,
                recordedAtEpochMs = baseTime + 35_000L,
            ),
        )

        val profile = SplitAndReplayCalculator.buildElevationProfile(points)
        assertEquals(2, profile.size)
        assertEquals(104.5, profile[0].altitudeMeters, 0.01)
        assertEquals(112.0, profile[1].altitudeMeters, 0.01)
        assertTrue(profile[1].distanceMeters > 100.0)
        assertTrue(profile[1].gradePercent > 0.0)
    }

    @Test
    fun resolveReplayMarker_interpolatesCoordinatesAltitudeAndSpeed() {
        val baseTime = 1_700_000_000_000L
        val points = listOf(
            point(1, 37.7700, -122.4200, alt = 10.0, speed = 2.0f, timeMs = baseTime),
            point(2, 37.7800, -122.4200, alt = 50.0, speed = 4.0f, timeMs = baseTime + 300_000L),
        )
        val profile = SplitAndReplayCalculator.buildElevationProfile(points)

        val start = SplitAndReplayCalculator.resolveReplayMarker(profile, 0f, isPlaying = false)
        val mid = SplitAndReplayCalculator.resolveReplayMarker(profile, 0.5f, isPlaying = true)
        val end = SplitAndReplayCalculator.resolveReplayMarker(profile, 1f, isPlaying = false)

        assertNotNull(start)
        assertNotNull(mid)
        assertNotNull(end)

        assertEquals(37.7700, start!!.latitude, 1e-6)
        assertEquals(37.7750, mid!!.latitude, 1e-4)
        assertEquals(30.0, mid.altitudeMeters, 0.5)
        assertEquals(3.0, mid.speedMps, 0.1)
        assertEquals(150_000L, mid.elapsedMs)
        assertTrue(mid.isPlaying)
        assertEquals(37.7800, end!!.latitude, 1e-6)
        assertEquals(50.0, end.altitudeMeters, 0.01)

        assertNull(SplitAndReplayCalculator.resolveReplayMarker(emptyList(), 0.5f, false))
    }

    private fun point(
        id: Int,
        lat: Double,
        lon: Double,
        alt: Double,
        speed: Float,
        timeMs: Long,
    ): LocationPoint = LocationPoint(
        id = id.toLong(),
        sessionId = 1L,
        latitude = lat,
        longitude = lon,
        altitudeMeters = alt,
        barometricAltitudeMeters = alt,
        accuracyMeters = 4f,
        speedMps = speed,
        recordedAtEpochMs = timeMs,
    )
}
