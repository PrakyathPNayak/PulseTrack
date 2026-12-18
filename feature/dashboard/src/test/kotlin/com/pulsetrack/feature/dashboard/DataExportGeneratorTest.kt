package com.pulsetrack.feature.dashboard

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.WeightLog
import com.pulsetrack.feature.dashboard.domain.DataExportGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataExportGeneratorTest {

    @Test
    fun generateGpxTrimsStartAndEndInsideEnabledPrivacyZone() {
        val homeZone = PrivacyZone(
            id = 1L,
            label = "Home",
            centerLatitude = 37.7749,
            centerLongitude = -122.4194,
            radiusMeters = 300.0,
            isEnabled = true,
        )
        val disabledZone = PrivacyZone(
            id = 2L,
            label = "Disabled Office",
            centerLatitude = 37.7850,
            centerLongitude = -122.4050,
            radiusMeters = 500.0,
            isEnabled = false,
        )
        val baseTime = 1_766_000_000_000L
        val points = listOf(
            // Inside Home zone (start -> trimmed)
            LocationPoint(id = 1, sessionId = 9, latitude = 37.7749, longitude = -122.4194, altitudeMeters = 20.0, recordedAtEpochMs = baseTime),
            LocationPoint(id = 2, sessionId = 9, latitude = 37.7755, longitude = -122.4190, altitudeMeters = 22.0, recordedAtEpochMs = baseTime + 10_000),
            // Outside Home zone (kept, even if inside disabledZone)
            LocationPoint(id = 3, sessionId = 9, latitude = 37.7850, longitude = -122.4050, altitudeMeters = 45.0, barometricAltitudeMeters = 47.2, recordedAtEpochMs = baseTime + 60_000),
            LocationPoint(id = 4, sessionId = 9, latitude = 37.7900, longitude = -122.4000, altitudeMeters = 62.5, recordedAtEpochMs = baseTime + 120_000),
            // Back inside Home zone (end -> trimmed)
            LocationPoint(id = 5, sessionId = 9, latitude = 37.7750, longitude = -122.4195, altitudeMeters = 21.0, recordedAtEpochMs = baseTime + 180_000),
        )
        val session = TrackingSession(
            id = 9L,
            activityType = ActivityType.RUNNING,
            startedAtEpochMs = baseTime,
            activeDurationMs = 180_000L,
            distanceMeters = 3_200.0,
            notes = "Morning <Hill> & Park",
            isCompleted = true,
        )

        val result = DataExportGenerator.generateGpx(
            session = session,
            points = points,
            privacyZones = listOf(homeZone, disabledZone),
        )

        assertEquals(5, result.originalPointCount)
        assertEquals(2, result.exportedPointCount)
        assertEquals(3, result.trimmedPointCount)
        assertTrue(result.xml.contains("""<gpx version="1.1" creator="PulseTrack""""))
        assertTrue(result.xml.contains("Morning &lt;Hill&gt; &amp; Park"))
        assertTrue(result.xml.contains("""lat="37.785000" lon="-122.405000""""))
        assertTrue(result.xml.contains("<ele>47.2</ele>"))
        assertFalse("Start home coordinate must be trimmed", result.xml.contains("""lat="37.774900""""))
        assertFalse("End home coordinate must be trimmed", result.xml.contains("""lat="37.775000""""))
    }

    @Test
    fun generateTelemetryCsvIncludesSessionsHydrationAndWeightWithEscaping() {
        val csv = DataExportGenerator.generateTelemetryCsv(
            sessions = listOf(
                TrackingSession(
                    id = 1L,
                    activityType = ActivityType.CYCLING,
                    startedAtEpochMs = 1_766_000_200_000L,
                    activeDurationMs = 1_800_000L,
                    distanceMeters = 12_500.0,
                    steps = 0,
                    elevationGainMeters = 210.5,
                    activeCaloriesKcal = 420.0,
                    notes = "Bay trail, \"windy\"",
                    isCompleted = true,
                ),
            ),
            hydrationLogs = listOf(
                HydrationLog(
                    id = 2L,
                    amountMl = 500,
                    effectiveMl = 550,
                    drinkType = DrinkType.ELECTROLYTES,
                    vesselName = "Bottle, Large",
                    loggedAtEpochMs = 1_766_000_300_000L,
                ),
            ),
            weightLogs = listOf(
                WeightLog(
                    id = 3L,
                    weightKg = 71.25,
                    recordedAtEpochMs = 1_766_000_100_000L,
                    note = "Morning weigh-in",
                ),
            ),
        )

        val lines = csv.lines()
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("record_type,timestamp_iso,category,"))
        // Sorted descending by timestamp: HYDRATION (300s), WORKOUT (200s), WEIGHT (100s)
        assertTrue(lines[1].startsWith("HYDRATION,"))
        assertTrue(lines[1].contains("\"Bottle, Large\""))
        assertTrue(lines[2].startsWith("WORKOUT,"))
        assertTrue(lines[2].contains("\"Bay trail, \"\"windy\"\"\""))
        assertTrue(lines[3].startsWith("WEIGHT,"))
        assertTrue(lines[3].contains("71.25"))
    }
}
