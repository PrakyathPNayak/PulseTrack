package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable

@Immutable
data class UserProfile(
    val id: Long = 1L,
    val name: String = "Athlete",
    val ageYears: Int = 28,
    val gender: Gender = Gender.UNSPECIFIED,
    val heightCm: Double = 175.0,
    val weightKg: Double = 70.0,
    val dailyStepGoal: Int = 10_000,
    val dailyActiveCalorieGoal: Int = 500,
    val dailyHydrationBaseOverrideMl: Int? = null,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val activityMultiplier: Double = 1.375,
    val updatedAtEpochMs: Long = 0L,
)

@Immutable
data class WeightLog(
    val id: Long = 0L,
    val weightKg: Double,
    val recordedAtEpochMs: Long,
    val note: String = "",
)
