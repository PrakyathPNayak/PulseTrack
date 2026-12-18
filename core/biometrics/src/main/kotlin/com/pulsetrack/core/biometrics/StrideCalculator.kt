package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.Gender

/**
 * Stride length estimation, GPS-assisted exponential moving average (EMA) auto-calibration,
 * and step-to-distance conversion.
 */
object StrideCalculator {

    private const val MIN_CALIBRATION_DISTANCE_METERS = 50.0
    private const val MIN_CALIBRATION_STEPS = 40
    private const val MIN_STRIDE_CM = 35.0
    private const val MAX_STRIDE_CM = 150.0

    /**
     * Estimates default stride length in centimeters from height and gender:
     * `0.415 * heightCm` (Male), `0.413 * heightCm` (Female), `0.414 * heightCm` (Other).
     */
    fun defaultStrideCm(
        heightCm: Double,
        gender: Gender,
    ): Double {
        if (!heightCm.isFinite() || heightCm <= 0.0) {
            return 0.0
        }
        val factor = when (gender) {
            Gender.MALE -> 0.415
            Gender.FEMALE -> 0.413
            Gender.NON_BINARY, Gender.UNSPECIFIED -> 0.414
        }
        return heightCm * factor
    }

    /**
     * Auto-calibrates stride length using GPS distance and step count when
     * `gpsDistanceMeters >= 50.0` and `steps >= 40`, clamping measured stride to
     * `[35.0, 150.0]` cm and EMA-blending with [currentStrideCm].
     *
     * Returns [currentStrideCm] unchanged if inputs are invalid or below thresholds.
     */
    fun calibrateStrideCm(
        currentStrideCm: Double,
        gpsDistanceMeters: Double,
        steps: Int,
        smoothingAlpha: Double = 0.3,
    ): Double {
        if (
            !currentStrideCm.isFinite() ||
            currentStrideCm <= 0.0 ||
            !gpsDistanceMeters.isFinite() ||
            gpsDistanceMeters < MIN_CALIBRATION_DISTANCE_METERS ||
            steps < MIN_CALIBRATION_STEPS ||
            !smoothingAlpha.isFinite() ||
            smoothingAlpha <= 0.0 ||
            smoothingAlpha > 1.0
        ) {
            return currentStrideCm
        }
        val measuredStrideCm = ((gpsDistanceMeters * 100.0) / steps.toDouble())
            .coerceIn(MIN_STRIDE_CM, MAX_STRIDE_CM)
        return (smoothingAlpha * measuredStrideCm) + ((1.0 - smoothingAlpha) * currentStrideCm)
    }

    /**
     * Estimates distance in meters from step count and stride length in centimeters.
     */
    fun estimateDistanceMeters(
        steps: Int,
        strideLengthCm: Double,
    ): Double {
        if (steps <= 0 || !strideLengthCm.isFinite() || strideLengthCm <= 0.0) {
            return 0.0
        }
        return steps.toDouble() * (strideLengthCm / 100.0)
    }
}
