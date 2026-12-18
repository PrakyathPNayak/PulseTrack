package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.ActivityType

/**
 * Active calorie estimation engine using ACSM metabolic equations for walking/running
 * with grade adjustments, plus MET-based and step-based fallback calculators.
 */
object CalorieCalculator {

    private const val RUNNING_SPEED_THRESHOLD_MPS = 2.0
    private const val MIN_VO2_ML_KG_MIN = 1.0

    /**
     * Calculates energy expenditure rate (kcal/min) using ACSM walking/running VO2 equations:
     * - Walking (`speedMps < 2.0`): `VO2 = 0.1 * speedMpm + 1.8 * speedMpm * grade + 3.5`
     * - Running (`speedMps >= 2.0`): `VO2 = 0.2 * speedMpm + 0.9 * speedMpm * grade + 3.5`
     * - `kcal/min = (VO2.coerceAtLeast(1.0) * weightKg) / 200.0`
     */
    fun calculateAcsmKcalPerMinute(
        speedMps: Double,
        fractionalGrade: Double,
        weightKg: Double,
    ): Double {
        if (
            !speedMps.isFinite() ||
            !fractionalGrade.isFinite() ||
            !weightKg.isFinite() ||
            speedMps <= 0.0 ||
            weightKg <= 0.0
        ) {
            return 0.0
        }
        val speedMetersPerMin = speedMps * 60.0
        val vo2 = if (speedMps < RUNNING_SPEED_THRESHOLD_MPS) {
            0.1 * speedMetersPerMin + 1.8 * speedMetersPerMin * fractionalGrade + 3.5
        } else {
            0.2 * speedMetersPerMin + 0.9 * speedMetersPerMin * fractionalGrade + 3.5
        }
        return (vo2.coerceAtLeast(MIN_VO2_ML_KG_MIN) * weightKg) / 200.0
    }

    /**
     * Calculates active calories burned over an interval of [durationSeconds].
     */
    fun calculateIntervalActiveKcal(
        speedMps: Double,
        fractionalGrade: Double,
        weightKg: Double,
        durationSeconds: Double,
    ): Double {
        if (!durationSeconds.isFinite() || durationSeconds <= 0.0) {
            return 0.0
        }
        val kcalPerMinute = calculateAcsmKcalPerMinute(
            speedMps = speedMps,
            fractionalGrade = fractionalGrade,
            weightKg = weightKg,
        )
        return (kcalPerMinute * (durationSeconds / 60.0)).coerceAtLeast(0.0)
    }

    /**
     * Fallback step-based MET calorie estimator for indoor/no-GPS workouts.
     */
    fun estimateCaloriesFromSteps(
        steps: Int,
        weightKg: Double,
        strideLengthCm: Double,
        activityType: ActivityType = ActivityType.WALKING,
    ): Double {
        if (
            steps <= 0 ||
            !weightKg.isFinite() ||
            weightKg <= 0.0 ||
            !strideLengthCm.isFinite() ||
            strideLengthCm <= 0.0
        ) {
            return 0.0
        }
        val distanceMeters = StrideCalculator.estimateDistanceMeters(
            steps = steps,
            strideLengthCm = strideLengthCm,
        )
        val typicalSpeedMps = when (activityType) {
            ActivityType.WALKING -> 1.35
            ActivityType.RUNNING -> 2.8
            ActivityType.HIKING -> 1.1
            ActivityType.CYCLING -> 5.0
        }
        val estimatedDurationMinutes = (distanceMeters / typicalSpeedMps) / 60.0
        return calculateMetKcal(
            met = activityType.baseMet,
            weightKg = weightKg,
            durationMinutes = estimatedDurationMinutes,
        )
    }

    /**
     * Standard MET energy expenditure formula:
     * `MET * 3.5 * weightKg / 200.0 * durationMinutes`.
     */
    fun calculateMetKcal(
        met: Double,
        weightKg: Double,
        durationMinutes: Double,
    ): Double {
        if (
            !met.isFinite() ||
            !weightKg.isFinite() ||
            !durationMinutes.isFinite() ||
            met <= 0.0 ||
            weightKg <= 0.0 ||
            durationMinutes <= 0.0
        ) {
            return 0.0
        }
        return (met * 3.5 * weightKg / 200.0) * durationMinutes
    }
}
