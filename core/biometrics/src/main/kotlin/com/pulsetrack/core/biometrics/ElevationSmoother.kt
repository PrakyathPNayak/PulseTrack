package com.pulsetrack.core.biometrics

import kotlin.math.abs
import kotlin.math.pow

/**
 * Result of ingesting a single altitude or barometric pressure sample into [ElevationSmoother].
 */
data class ElevationDelta(
    val gainDeltaMeters: Double,
    val lossDeltaMeters: Double,
    val totalGainMeters: Double,
    val totalLossMeters: Double,
    val acceptedAltitudeMeters: Double,
)

/**
 * Stateful hysteresis/deadband elevation smoother that rejects barometric and GPS altitude
 * noise below [deadbandMeters] while accurately accumulating sustained climbs and descents.
 */
class ElevationSmoother(
    val deadbandMeters: Double = 2.5,
) {

    init {
        require(deadbandMeters.isFinite() && deadbandMeters >= 0.0) {
            "deadbandMeters must be finite and non-negative, was $deadbandMeters"
        }
    }

    var totalGainMeters: Double = 0.0
        private set

    var totalLossMeters: Double = 0.0
        private set

    var lastAcceptedAltitudeMeters: Double? = null
        private set

    /**
     * Resets accumulated gain/loss and clears the reference altitude anchor.
     */
    fun reset() {
        totalGainMeters = 0.0
        totalLossMeters = 0.0
        lastAcceptedAltitudeMeters = null
    }

    /**
     * Processes a raw altitude sample in meters. Gain or loss is accumulated and the anchor
     * advances only when `abs(altitudeMeters - anchor) >= deadbandMeters`.
     */
    fun addAltitudeSample(altitudeMeters: Double): ElevationDelta {
        if (!altitudeMeters.isFinite()) {
            return ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = lastAcceptedAltitudeMeters ?: 0.0,
            )
        }

        val anchor = lastAcceptedAltitudeMeters
        if (anchor == null) {
            lastAcceptedAltitudeMeters = altitudeMeters
            return ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = altitudeMeters,
            )
        }

        val diff = altitudeMeters - anchor
        if (abs(diff) < deadbandMeters) {
            return ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = anchor,
            )
        }

        lastAcceptedAltitudeMeters = altitudeMeters
        return if (diff > 0.0) {
            totalGainMeters += diff
            ElevationDelta(
                gainDeltaMeters = diff,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = altitudeMeters,
            )
        } else if (diff < 0.0) {
            val loss = -diff
            totalLossMeters += loss
            ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = loss,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = altitudeMeters,
            )
        } else {
            ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = altitudeMeters,
            )
        }
    }

    /**
     * Converts a barometric pressure reading in hPa to altitude and applies the hysteresis filter.
     */
    fun addPressureSample(
        pressureHpa: Double,
        referenceSeaLevelHpa: Double = STANDARD_SEA_LEVEL_HPA,
    ): ElevationDelta {
        if (
            !pressureHpa.isFinite() ||
            pressureHpa <= 0.0 ||
            !referenceSeaLevelHpa.isFinite() ||
            referenceSeaLevelHpa <= 0.0
        ) {
            return ElevationDelta(
                gainDeltaMeters = 0.0,
                lossDeltaMeters = 0.0,
                totalGainMeters = totalGainMeters,
                totalLossMeters = totalLossMeters,
                acceptedAltitudeMeters = lastAcceptedAltitudeMeters ?: 0.0,
            )
        }
        val altitudeMeters = pressureToAltitudeMeters(
            pressureHpa = pressureHpa,
            referenceSeaLevelHpa = referenceSeaLevelHpa,
        )
        return addAltitudeSample(altitudeMeters)
    }

    companion object {
        private const val STANDARD_SEA_LEVEL_HPA = 1013.25
        private const val BAROMETRIC_SCALE_METERS = 44330.0
        private const val BAROMETRIC_EXPONENT = 1.0 / 5.255
        private const val MIN_HORIZONTAL_DISTANCE_METERS = 1.0
        private const val MAX_FRACTIONAL_GRADE = 0.45

        /**
         * Standard international barometric altitude formula:
         * `44330.0 * (1.0 - (pressureHpa / referenceSeaLevelHpa)^(1 / 5.255))`.
         */
        fun pressureToAltitudeMeters(
            pressureHpa: Double,
            referenceSeaLevelHpa: Double = STANDARD_SEA_LEVEL_HPA,
        ): Double {
            if (
                !pressureHpa.isFinite() ||
                pressureHpa <= 0.0 ||
                !referenceSeaLevelHpa.isFinite() ||
                referenceSeaLevelHpa <= 0.0
            ) {
                return 0.0
            }
            return BAROMETRIC_SCALE_METERS * (1.0 - (pressureHpa / referenceSeaLevelHpa).pow(BAROMETRIC_EXPONENT))
        }

        /**
         * Calculates fractional slope grade (`deltaElevation / horizontalDistance`),
         * returning `0.0` when [horizontalDistanceMeters] < 1.0 and clamping to `[-0.45, 0.45]`.
         */
        fun calculateFractionalGrade(
            deltaElevationMeters: Double,
            horizontalDistanceMeters: Double,
        ): Double {
            if (
                !deltaElevationMeters.isFinite() ||
                !horizontalDistanceMeters.isFinite() ||
                horizontalDistanceMeters < MIN_HORIZONTAL_DISTANCE_METERS
            ) {
                return 0.0
            }
            return (deltaElevationMeters / horizontalDistanceMeters)
                .coerceIn(-MAX_FRACTIONAL_GRADE, MAX_FRACTIONAL_GRADE)
        }
    }
}
