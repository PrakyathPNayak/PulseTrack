package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationGoalBreakdown
import kotlin.math.roundToInt

/**
 * Dynamic hydration target calculator with exertion and elevation gain bonuses,
 * plus drink-type effective hydration factor scaling.
 */
object HydrationCalculator {

    private const val MIN_BASE_GOAL_ML = 500
    private const val ML_PER_ACTIVE_KCAL = 1.0
    private const val ML_PER_ELEVATION_GAIN_METER = 2.0

    /**
     * Calculates daily baseline hydration target in mL:
     * `weightKg * 35` (Male), `* 31` (Female), `* 33` (Non-binary / Unspecified),
     * rounded to nearest integer with a minimum floor of 500 mL.
     */
    fun calculateBaseGoalMl(
        weightKg: Double,
        gender: Gender,
    ): Int {
        if (!weightKg.isFinite() || weightKg <= 0.0) {
            return MIN_BASE_GOAL_ML
        }
        val mlPerKg = when (gender) {
            Gender.MALE -> 35.0
            Gender.FEMALE -> 31.0
            Gender.NON_BINARY, Gender.UNSPECIFIED -> 33.0
        }
        return (weightKg * mlPerKg).roundToInt().coerceAtLeast(MIN_BASE_GOAL_ML)
    }

    /**
     * Calculates dynamic daily hydration breakdown including real-time exertion bonuses:
     * `+1.0 mL` per active kcal burned and `+2.0 mL` per meter of elevation gained.
     */
    fun calculateDynamicGoal(
        weightKg: Double,
        gender: Gender,
        activeKcalBurned: Double = 0.0,
        elevationGainMeters: Double = 0.0,
        consumedEffectiveMl: Int = 0,
        consumedRawMl: Int = 0,
    ): HydrationGoalBreakdown {
        val baseGoalMl = calculateBaseGoalMl(weightKg = weightKg, gender = gender)
        val activityBonusMl = if (activeKcalBurned.isFinite() && activeKcalBurned > 0.0) {
            (activeKcalBurned * ML_PER_ACTIVE_KCAL).roundToInt()
        } else {
            0
        }
        val altitudeBonusMl = if (elevationGainMeters.isFinite() && elevationGainMeters > 0.0) {
            (elevationGainMeters * ML_PER_ELEVATION_GAIN_METER).roundToInt()
        } else {
            0
        }
        return HydrationGoalBreakdown(
            baseGoalMl = baseGoalMl,
            activityBonusMl = activityBonusMl,
            climateBonusMl = 0,
            altitudeBonusMl = altitudeBonusMl,
            consumedEffectiveMl = consumedEffectiveMl.coerceAtLeast(0),
            consumedRawMl = consumedRawMl.coerceAtLeast(0),
        )
    }

    /**
     * Applies [DrinkType.hydrationFactor] to calculate effective net hydration in mL.
     */
    fun calculateNetHydrationMl(
        volumeMl: Int,
        drinkType: DrinkType,
    ): Int {
        if (volumeMl <= 0) {
            return 0
        }
        return (volumeMl * drinkType.hydrationFactor).roundToInt().coerceAtLeast(0)
    }
}
