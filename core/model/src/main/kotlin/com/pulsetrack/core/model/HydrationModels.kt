package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable
import kotlin.math.max

@Immutable
data class HydrationLog(
    val id: Long = 0L,
    val amountMl: Int,
    val effectiveMl: Int,
    val drinkType: DrinkType = DrinkType.WATER,
    val vesselName: String? = null,
    val loggedAtEpochMs: Long,
)

@Immutable
data class VesselPreset(
    val id: Long = 0L,
    val name: String,
    val volumeMl: Int,
    val defaultDrinkType: DrinkType = DrinkType.WATER,
    val iconKey: String = "water_drop",
    val sortOrder: Int = 0,
)

@Immutable
data class HydrationGoalBreakdown(
    val baseGoalMl: Int,
    val activityBonusMl: Int = 0,
    val climateBonusMl: Int = 0,
    val altitudeBonusMl: Int = 0,
    val consumedEffectiveMl: Int = 0,
    val consumedRawMl: Int = 0,
) {
    val totalGoalMl: Int
        get() = max(500, baseGoalMl + activityBonusMl + climateBonusMl + altitudeBonusMl)

    val remainingMl: Int
        get() = max(0, totalGoalMl - consumedEffectiveMl)

    val progressFraction: Float
        get() = if (totalGoalMl <= 0) 0f else (consumedEffectiveMl.toFloat() / totalGoalMl.toFloat()).coerceIn(0f, 1.5f)
}
