package com.pulsetrack.feature.tracking

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.feature.tracking.domain.LocationHistoryAnalyzer
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.SessionKindFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class LocationHistoryAnalyzerTest {

    private val dayMs = 86_400_000L
    private val nowMs = 1_734_600_000_000L
    private val utc = ZoneId.of("UTC")

    @Test
    fun filterSessionsAppliesTimeframeKindAndActivityFilters() {
        val sessions = listOf(
            session(id = 1L, activity = ActivityType.RUNNING, kind = SessionKind.ACTIVITY_SESSION, startedAt = nowMs - 2 * 3_600_000L),
            session(id = 2L, activity = ActivityType.WALKING, kind = SessionKind.LOCATION_HISTORY, startedAt = nowMs - 3 * dayMs),
            session(id = 3L, activity = ActivityType.CYCLING, kind = SessionKind.ACTIVITY_SESSION, startedAt = nowMs - 14 * dayMs),
            session(id = 4L, activity = ActivityType.HIKING, kind = SessionKind.ACTIVITY_SESSION, startedAt = nowMs - 60 * dayMs),
            session(id = 5L, activity = ActivityType.RUNNING, kind = SessionKind.ACTIVITY_SESSION, startedAt = nowMs - 1 * 3_600_000L, completed = false),
        )

        val todayAll = LocationHistoryAnalyzer.filterSessions(
            sessions = sessions,
            timeframe = ExploreTimeframe.TODAY,
            sessionKindFilter = SessionKindFilter.ALL,
            activityFilter = null,
            nowEpochMs = nowMs,
            zoneId = utc,
        )
        assertEquals(listOf(1L), todayAll.map { it.id })

        val weekHistory = LocationHistoryAnalyzer.filterSessions(
            sessions = sessions,
            timeframe = ExploreTimeframe.SEVEN_DAYS,
            sessionKindFilter = SessionKindFilter.LOCATION_HISTORY,
            activityFilter = null,
            nowEpochMs = nowMs,
            zoneId = utc,
        )
        assertEquals(listOf(2L), weekHistory.map { it.id })

        val monthActivities = LocationHistoryAnalyzer.filterSessions(
            sessions = sessions,
            timeframe = ExploreTimeframe.THIRTY_DAYS,
            sessionKindFilter = SessionKindFilter.ACTIVITY,
            activityFilter = ActivityType.CYCLING,
            nowEpochMs = nowMs,
            zoneId = utc,
        )
        assertEquals(listOf(3L), monthActivities.map { it.id })

        val allTime = LocationHistoryAnalyzer.filterSessions(
            sessions = sessions,
            timeframe = ExploreTimeframe.ALL_TIME,
            sessionKindFilter = SessionKindFilter.ALL,
            activityFilter = null,
            nowEpochMs = nowMs,
            zoneId = utc,
        )
        assertEquals(listOf(1L, 2L, 3L, 4L), allTime.map { it.id })
    }

    @Test
    fun heatmapNormalizesRepeatedCorridorsHigherThanSinglePassPoints() {
        val s1 = session(id = 1L, activity = ActivityType.RUNNING, kind = SessionKind.ACTIVITY_SESSION, startedAt = nowMs)
        val s2 = session(id = 2L, activity = ActivityType.WALKING, kind = SessionKind.LOCATION_HISTORY, startedAt = nowMs)
        val sharedPoints = listOf(
            pt(1L, 37.7700, -122.4200, 1L),
            pt(1L, 37.7701, -122.4200, 2L),
            pt(1L, 37.7750, -122.4150, 3L),
        )
        val secondPoints = listOf(
            pt(2L, 37.7700, -122.4200, 4L),
            pt(2L, 37.7701, -122.4200, 5L),
            pt(2L, 37.7800, -122.4100, 6L),
        )

        val paths = LocationHistoryAnalyzer.buildExplorePaths(
            sessions = listOf(s1, s2),
            pointsBySession = mapOf(1L to sharedPoints, 2L to secondPoints),
        )
        assertEquals(2, paths.size)

        val bounds = LocationHistoryAnalyzer.computeBounds(paths)
        assertNotNull(bounds)
        assertTrue(bounds!!.spanMeters > 1000.0)

        val cells = LocationHistoryAnalyzer.computeHeatmapCells(paths, gridResolution = 16)
        assertTrue(cells.isNotEmpty())
        val hottest = cells.maxByOrNull { it.hitCount }!!
        val coldest = cells.minByOrNull { it.hitCount }!!
        assertEquals(4, hottest.hitCount)
        assertEquals(1.0f, hottest.intensity, 0.001f)
        assertTrue(coldest.intensity < hottest.intensity)

        val stats = LocationHistoryAnalyzer.computeAggregateStats(listOf(s1, s2), exploredCellCount = cells.size)
        assertEquals(2, stats.totalSessions)
        assertEquals(10_000.0, stats.totalDistanceMeters, 0.01)
        assertEquals(200.0, stats.totalElevationGainMeters, 0.01)
        assertEquals(3_600_000L, stats.totalMovingDurationMs)
        assertEquals(cells.size, stats.exploredCellCount)
    }

    @Test
    fun emptyPathsReturnNullBoundsAndEmptyHeatmap() {
        assertNull(LocationHistoryAnalyzer.computeBounds(emptyList()))
        assertTrue(LocationHistoryAnalyzer.computeHeatmapCells(emptyList()).isEmpty())
    }

    private fun session(
        id: Long,
        activity: ActivityType,
        kind: SessionKind,
        startedAt: Long,
        completed: Boolean = true,
    ) = TrackingSession(
        id = id,
        activityType = activity,
        startedAtEpochMs = startedAt,
        endedAtEpochMs = if (completed) startedAt + 1_800_000L else null,
        activeDurationMs = 1_800_000L,
        movingDurationMs = 1_800_000L,
        distanceMeters = 5_000.0,
        elevationGainMeters = 100.0,
        isCompleted = completed,
        sessionKind = kind,
    )

    private fun pt(sessionId: Long, lat: Double, lon: Double, id: Long) = LocationPoint(
        id = id,
        sessionId = sessionId,
        latitude = lat,
        longitude = lon,
        recordedAtEpochMs = nowMs + id * 1_000L,
    )
}
