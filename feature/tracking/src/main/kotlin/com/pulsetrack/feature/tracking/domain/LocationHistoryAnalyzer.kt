package com.pulsetrack.feature.tracking.domain

import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.HeatmapCell
import com.pulsetrack.feature.tracking.model.HistoricalRoutePath
import com.pulsetrack.feature.tracking.model.HistoryAggregateStats
import com.pulsetrack.feature.tracking.model.SessionKindFilter
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

data class GeoBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val spanMeters: Double,
)

/**
 * Pure, deterministic analyzer for multi-session location history exploration,
 * corridor heatmap density computation, bounding boxes, and aggregate metrics.
 */
object LocationHistoryAnalyzer {

    private const val DAY_MS = 86_400_000L

    fun timeframeRangeEpochMs(
        timeframe: ExploreTimeframe,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long, Long> {
        val endMs = nowEpochMs + DAY_MS
        val startMs = when (timeframe) {
            ExploreTimeframe.TODAY -> {
                Instant.ofEpochMilli(nowEpochMs)
                    .atZone(zoneId)
                    .toLocalDate()
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }

            ExploreTimeframe.SEVEN_DAYS -> nowEpochMs - 7L * DAY_MS
            ExploreTimeframe.THIRTY_DAYS -> nowEpochMs - 30L * DAY_MS
            ExploreTimeframe.ALL_TIME -> 0L
        }
        return startMs to endMs
    }

    fun filterSessions(
        sessions: List<TrackingSession>,
        timeframe: ExploreTimeframe,
        sessionKindFilter: SessionKindFilter,
        activityFilter: ActivityType?,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<TrackingSession> {
        val (startMs, endMs) = timeframeRangeEpochMs(timeframe, nowEpochMs, zoneId)
        return sessions.filter { session ->
            if (!session.isCompleted) return@filter false
            if (timeframe != ExploreTimeframe.ALL_TIME && session.startedAtEpochMs !in startMs..endMs) {
                return@filter false
            }
            val matchesKind = when (sessionKindFilter) {
                SessionKindFilter.ALL -> true
                SessionKindFilter.ACTIVITY -> session.sessionKind == SessionKind.ACTIVITY_SESSION
                SessionKindFilter.LOCATION_HISTORY -> session.sessionKind == SessionKind.LOCATION_HISTORY
            }
            if (!matchesKind) return@filter false
            activityFilter == null || session.activityType == activityFilter
        }.sortedByDescending { it.startedAtEpochMs }
    }

    fun buildExplorePaths(
        sessions: List<TrackingSession>,
        pointsBySession: Map<Long, List<LocationPoint>>,
    ): ImmutableList<HistoricalRoutePath> = sessions.mapNotNull { session ->
        val pts = pointsBySession[session.id].orEmpty()
        if (pts.size < 2) {
            null
        } else {
            HistoricalRoutePath(
                session = session,
                points = pts.toImmutableList(),
            )
        }
    }.toImmutableList()

    fun computeBounds(paths: List<HistoricalRoutePath>): GeoBounds? {
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        var hasPoint = false

        for (path in paths) {
            for (point in path.points) {
                if (!point.latitude.isFinite() || !point.longitude.isFinite()) continue
                hasPoint = true
                if (point.latitude < minLat) minLat = point.latitude
                if (point.latitude > maxLat) maxLat = point.latitude
                if (point.longitude < minLon) minLon = point.longitude
                if (point.longitude > maxLon) maxLon = point.longitude
            }
        }

        if (!hasPoint) return null
        val spanMeters = TelemetryMath.haversineMeters(minLat, minLon, maxLat, maxLon)
        return GeoBounds(
            minLat = minLat,
            maxLat = maxLat,
            minLon = minLon,
            maxLon = maxLon,
            spanMeters = spanMeters,
        )
    }

    fun computeHeatmapCells(
        paths: List<HistoricalRoutePath>,
        gridResolution: Int = 28,
    ): ImmutableList<HeatmapCell> {
        val bounds = computeBounds(paths) ?: return persistentListOf()
        val resolution = gridResolution.coerceIn(6, 64)
        val latSpan = (bounds.maxLat - bounds.minLat).coerceAtLeast(1e-5)
        val lonSpan = (bounds.maxLon - bounds.minLon).coerceAtLeast(1e-5)
        val latStep = latSpan / resolution
        val lonStep = lonSpan / resolution

        val buckets = HashMap<Pair<Int, Int>, MutableCellAccumulator>()

        for (path in paths) {
            for (point in path.points) {
                if (!point.latitude.isFinite() || !point.longitude.isFinite()) continue
                val row = floor((point.latitude - bounds.minLat) / latStep)
                    .toInt()
                    .coerceIn(0, resolution - 1)
                val col = floor((point.longitude - bounds.minLon) / lonStep)
                    .toInt()
                    .coerceIn(0, resolution - 1)
                val key = row to col
                val acc = buckets.getOrPut(key) { MutableCellAccumulator() }
                acc.sumLat += point.latitude
                acc.sumLon += point.longitude
                acc.count += 1
            }
        }

        if (buckets.isEmpty()) return persistentListOf()
        val maxHits = max(1, buckets.values.maxOf { it.count })

        return buckets.values
            .map { acc ->
                // Square-root curve boosts moderate corridors so heatmaps remain readable.
                val normalized = sqrt(acc.count.toDouble() / maxHits.toDouble())
                    .toFloat()
                    .coerceIn(0.12f, 1.0f)
                HeatmapCell(
                    latitude = acc.sumLat / acc.count,
                    longitude = acc.sumLon / acc.count,
                    hitCount = acc.count,
                    intensity = normalized,
                )
            }
            .sortedBy { it.intensity }
            .toImmutableList()
    }

    fun computeAggregateStats(
        sessions: List<TrackingSession>,
        exploredCellCount: Int,
    ): HistoryAggregateStats {
        var totalDistance = 0.0
        var totalElevationGain = 0.0
        var totalMovingMs = 0L

        for (session in sessions) {
            totalDistance += session.distanceMeters.coerceAtLeast(0.0)
            totalElevationGain += session.elevationGainMeters.coerceAtLeast(0.0)
            totalMovingMs += session.movingDurationMs.coerceAtLeast(session.activeDurationMs).coerceAtLeast(0L)
        }

        return HistoryAggregateStats(
            totalSessions = sessions.size,
            totalDistanceMeters = totalDistance,
            totalElevationGainMeters = totalElevationGain,
            totalMovingDurationMs = totalMovingMs,
            exploredCellCount = exploredCellCount.coerceAtLeast(0),
        )
    }

    private class MutableCellAccumulator(
        var sumLat: Double = 0.0,
        var sumLon: Double = 0.0,
        var count: Int = 0,
    )
}
