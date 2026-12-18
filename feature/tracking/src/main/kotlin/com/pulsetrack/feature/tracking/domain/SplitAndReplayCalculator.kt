package com.pulsetrack.feature.tracking.domain

import com.pulsetrack.core.biometrics.ElevationSmoother
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.model.ElevationSamplePoint
import com.pulsetrack.feature.tracking.model.ReplayMarkerState
import com.pulsetrack.feature.tracking.model.TrackingSplit
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Pure Kotlin calculator for per-km / per-mi splits, topographic elevation profiles,
 * and smooth distance-interpolated route replay marker positions.
 */
object SplitAndReplayCalculator {

    private const val MIN_PARTIAL_SPLIT_METERS = 50.0
    private const val MIN_SINGLE_PARTIAL_METERS = 10.0

    /**
     * Computes per-km (Metric) or per-mi (Imperial) splits from chronologically ordered [points].
     * Uses linear interpolation across split boundaries for accurate split durations and elevation deltas.
     */
    fun computeSplits(
        points: List<LocationPoint>,
        unitSystem: UnitSystem,
    ): ImmutableList<TrackingSplit> {
        if (points.size < 2) return persistentListOf()

        val splitLengthMeters = when (unitSystem) {
            UnitSystem.METRIC -> TrackingFormatters.METERS_PER_KM
            UnitSystem.IMPERIAL -> TrackingFormatters.METERS_PER_MILE
        }

        val rawSplits = mutableListOf<TrackingSplit>()
        var cumulativeDistance = 0.0
        var nextBoundary = splitLengthMeters

        var splitStartTimeMs = points.first().recordedAtEpochMs
        var splitStartAlt = resolvedAltitude(points.first()) ?: 0.0
        var lastKnownAlt = splitStartAlt
        var splitStartDistance = 0.0

        for (index in 1 until points.size) {
            val prev = points[index - 1]
            val curr = points[index]

            val segDistance = TelemetryMath.haversineMeters(
                lat1 = prev.latitude,
                lon1 = prev.longitude,
                lat2 = curr.latitude,
                lon2 = curr.longitude,
            )
            if (segDistance <= 0.0) {
                resolvedAltitude(curr)?.let { lastKnownAlt = it }
                continue
            }

            val prevAlt = resolvedAltitude(prev) ?: lastKnownAlt
            val currAlt = resolvedAltitude(curr) ?: prevAlt
            lastKnownAlt = currAlt

            val prevTime = prev.recordedAtEpochMs
            val currTime = curr.recordedAtEpochMs.coerceAtLeast(prevTime)
            val segDurationMs = currTime - prevTime
            val segStartDistance = cumulativeDistance
            val segEndDistance = cumulativeDistance + segDistance

            // Emit all full split boundaries crossed by this segment.
            while (segEndDistance >= nextBoundary) {
                val fraction = ((nextBoundary - segStartDistance) / segDistance).coerceIn(0.0, 1.0)
                val crossingTimeMs = prevTime + (segDurationMs * fraction).toLong()
                val crossingAlt = prevAlt + (currAlt - prevAlt) * fraction
                val splitDurationMs = (crossingTimeMs - splitStartTimeMs).coerceAtLeast(1L)
                val splitAvgSpeedMps = splitLengthMeters / (splitDurationMs / 1000.0)
                val paceSecPerUnit = splitDurationMs / 1000.0

                rawSplits.add(
                    TrackingSplit(
                        splitIndex = rawSplits.size + 1,
                        distanceMeters = splitLengthMeters,
                        isPartial = false,
                        durationMs = splitDurationMs,
                        paceSecPerUnit = paceSecPerUnit,
                        avgSpeedMps = splitAvgSpeedMps,
                        elevationDeltaMeters = crossingAlt - splitStartAlt,
                        isFastest = false,
                    ),
                )

                splitStartTimeMs = crossingTimeMs
                splitStartAlt = crossingAlt
                splitStartDistance = nextBoundary
                nextBoundary += splitLengthMeters
            }

            cumulativeDistance = segEndDistance
        }

        val remainingDistance = cumulativeDistance - splitStartDistance
        val minRemainingThreshold = if (rawSplits.isEmpty()) {
            MIN_SINGLE_PARTIAL_METERS
        } else {
            MIN_PARTIAL_SPLIT_METERS
        }

        if (remainingDistance >= minRemainingThreshold) {
            val finalPoint = points.last()
            val finalAlt = resolvedAltitude(finalPoint) ?: lastKnownAlt
            val finalDurationMs = (finalPoint.recordedAtEpochMs - splitStartTimeMs).coerceAtLeast(1L)
            val avgSpeedMps = remainingDistance / (finalDurationMs / 1000.0)
            val paceSecPerUnit = if (avgSpeedMps > 0.05) {
                splitLengthMeters / avgSpeedMps
            } else {
                0.0
            }

            rawSplits.add(
                TrackingSplit(
                    splitIndex = rawSplits.size + 1,
                    distanceMeters = remainingDistance,
                    isPartial = true,
                    durationMs = finalDurationMs,
                    paceSecPerUnit = paceSecPerUnit,
                    avgSpeedMps = avgSpeedMps,
                    elevationDeltaMeters = finalAlt - splitStartAlt,
                    isFastest = false,
                ),
            )
        }

        if (rawSplits.isEmpty()) return persistentListOf()

        // Highlight the fastest full split (or fastest partial split if none are full).
        val candidates = rawSplits.filter { !it.isPartial && it.paceSecPerUnit > 0.0 }
            .ifEmpty { rawSplits.filter { it.paceSecPerUnit > 0.0 } }
        val fastestSplitIndex = candidates.minByOrNull { it.paceSecPerUnit }?.splitIndex

        return rawSplits.map { split ->
            split.copy(isFastest = split.splitIndex == fastestSplitIndex)
        }.toImmutableList()
    }

    /**
     * Builds an elevation/telemetry sample series along cumulative route distance.
     */
    fun buildElevationProfile(points: List<LocationPoint>): ImmutableList<ElevationSamplePoint> {
        if (points.isEmpty()) return persistentListOf()

        val firstTimeMs = points.first().recordedAtEpochMs
        val firstAlt = points.firstNotNullOfOrNull { resolvedAltitude(it) } ?: 0.0
        var lastAlt = firstAlt
        var cumulativeDistance = 0.0

        val samples = ArrayList<ElevationSamplePoint>(points.size)
        for (index in points.indices) {
            val point = points[index]
            val alt = resolvedAltitude(point) ?: lastAlt
            var gradePercent = 0.0
            var speedMps = point.speedMps.toDouble().coerceAtLeast(0.0)

            if (index > 0) {
                val prev = points[index - 1]
                val segDistance = TelemetryMath.haversineMeters(
                    lat1 = prev.latitude,
                    lon1 = prev.longitude,
                    lat2 = point.latitude,
                    lon2 = point.longitude,
                )
                cumulativeDistance += segDistance
                gradePercent = ElevationSmoother.calculateFractionalGrade(
                    deltaElevationMeters = alt - lastAlt,
                    horizontalDistanceMeters = segDistance,
                ) * 100.0

                if (speedMps <= 0.01 && segDistance > 0.0) {
                    val dtSec = ((point.recordedAtEpochMs - prev.recordedAtEpochMs).coerceAtLeast(1L)) / 1000.0
                    speedMps = (segDistance / dtSec).coerceAtMost(25.0)
                }
            }

            samples.add(
                ElevationSamplePoint(
                    distanceMeters = cumulativeDistance,
                    altitudeMeters = alt,
                    speedMps = speedMps,
                    gradePercent = gradePercent,
                    elapsedMs = (point.recordedAtEpochMs - firstTimeMs).coerceAtLeast(0L),
                    latitude = point.latitude,
                    longitude = point.longitude,
                ),
            )
            lastAlt = alt
        }

        return samples.toImmutableList()
    }

    /**
     * Resolves an interpolated [ReplayMarkerState] at normalized [progress] (`0f..1f`)
     * along [samples], keeping map polyline marker and elevation chart strictly synchronized.
     */
    fun resolveReplayMarker(
        samples: List<ElevationSamplePoint>,
        progress: Float,
        isPlaying: Boolean,
    ): ReplayMarkerState? {
        if (samples.isEmpty()) return null

        val clampedProgress = progress.coerceIn(0f, 1f)
        if (samples.size == 1) {
            val only = samples.first()
            return ReplayMarkerState(
                progress = clampedProgress,
                isPlaying = isPlaying,
                latitude = only.latitude,
                longitude = only.longitude,
                distanceMeters = only.distanceMeters,
                altitudeMeters = only.altitudeMeters,
                speedMps = only.speedMps,
                gradePercent = only.gradePercent,
                elapsedMs = only.elapsedMs,
                pointIndex = 0,
            )
        }

        val totalDistance = samples.last().distanceMeters
        if (totalDistance <= 0.0) {
            val scaledIndex = clampedProgress * samples.lastIndex
            val lowIndex = scaledIndex.toInt().coerceIn(0, samples.lastIndex - 1)
            val highIndex = (lowIndex + 1).coerceAtMost(samples.lastIndex)
            val localT = (scaledIndex - lowIndex).toDouble().coerceIn(0.0, 1.0)
            return interpolateMarker(
                from = samples[lowIndex],
                to = samples[highIndex],
                t = localT,
                progress = clampedProgress,
                isPlaying = isPlaying,
                pointIndex = lowIndex,
            )
        }

        val targetDistance = totalDistance * clampedProgress.toDouble()
        var lowIndex = 0
        var highIndex = samples.lastIndex
        while (lowIndex < highIndex - 1) {
            val mid = (lowIndex + highIndex) ushr 1
            if (samples[mid].distanceMeters <= targetDistance) {
                lowIndex = mid
            } else {
                highIndex = mid
            }
        }

        val from = samples[lowIndex]
        val to = samples[highIndex]
        val span = (to.distanceMeters - from.distanceMeters).coerceAtLeast(0.0)
        val localT = if (span > 0.0) {
            ((targetDistance - from.distanceMeters) / span).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        return interpolateMarker(
            from = from,
            to = to,
            t = localT,
            progress = clampedProgress,
            isPlaying = isPlaying,
            pointIndex = lowIndex,
        )
    }

    private fun interpolateMarker(
        from: ElevationSamplePoint,
        to: ElevationSamplePoint,
        t: Double,
        progress: Float,
        isPlaying: Boolean,
        pointIndex: Int,
    ): ReplayMarkerState = ReplayMarkerState(
        progress = progress,
        isPlaying = isPlaying,
        latitude = lerp(from.latitude, to.latitude, t),
        longitude = lerp(from.longitude, to.longitude, t),
        distanceMeters = lerp(from.distanceMeters, to.distanceMeters, t),
        altitudeMeters = lerp(from.altitudeMeters, to.altitudeMeters, t),
        speedMps = lerp(from.speedMps, to.speedMps, t),
        gradePercent = lerp(from.gradePercent, to.gradePercent, t),
        elapsedMs = (from.elapsedMs + ((to.elapsedMs - from.elapsedMs) * t).toLong()).coerceAtLeast(0L),
        pointIndex = pointIndex,
    )

    private fun lerp(start: Double, end: Double, t: Double): Double = start + (end - start) * t

    fun resolvedAltitude(point: LocationPoint): Double? =
        point.barometricAltitudeMeters ?: point.altitudeMeters
}
