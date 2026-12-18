package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.UserProfile

/**
 * Basal Metabolic Rate (BMR) and Total Daily Energy Expenditure (TDEE) calculator
 * using the Mifflin-St Jeor equation.
 */
object BmrCalculator {

    /**
     * Calculates BMR in kcal/day using Mifflin-St Jeor:
     * `10 * weightKg + 6.25 * heightCm - 5 * ageYears + offset`,
     * where offset is `+5` (Male), `-161` (Female), or `-78` (Non-binary / Unspecified).
     */
    fun calculateBmrKcal(
        weightKg: Double,
        heightCm: Double,
        ageYears: Int,
        gender: Gender,
    ): Double {
        if (!weightKg.isFinite() || !heightCm.isFinite() || weightKg <= 0.0 || heightCm <= 0.0 || ageYears <= 0) {
            return 0.0
        }
        val offset = when (gender) {
            Gender.MALE -> 5.0
            Gender.FEMALE -> -161.0
            Gender.NON_BINARY, Gender.UNSPECIFIED -> -78.0
        }
        return (10.0 * weightKg + 6.25 * heightCm - 5.0 * ageYears + offset).coerceAtLeast(0.0)
    }

    /**
     * Calculates BMR in kcal/day from a [UserProfile].
     */
    fun calculateBmrKcal(profile: UserProfile): Double = calculateBmrKcal(
        weightKg = profile.weightKg,
        heightCm = profile.heightCm,
        ageYears = profile.ageYears,
        gender = profile.gender,
    )

    /**
     * Calculates Total Daily Energy Expenditure (TDEE) in kcal/day.
     */
    fun calculateTdeeKcal(
        bmrKcal: Double,
        activityMultiplier: Double = 1.2,
    ): Double {
        if (!bmrKcal.isFinite() || !activityMultiplier.isFinite() || bmrKcal <= 0.0 || activityMultiplier <= 0.0) {
            return 0.0
        }
        return (bmrKcal * activityMultiplier).coerceAtLeast(0.0)
    }
}
