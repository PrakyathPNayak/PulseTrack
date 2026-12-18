package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class DashboardCardConfig(
    val type: DashboardCardType,
    val visible: Boolean = true,
    val sortOrder: Int = 0,
)

@Immutable
data class PersonalRecords(
    val longestDistanceMeters: Double = 0.0,
    val fastestPaceSecPerKm: Double? = null,
    val highestElevationGainMeters: Double = 0.0,
    val mostStepsInSession: Int = 0,
    val highestCaloriesInSession: Double = 0.0,
    val longestHydrationStreakDays: Int = 0,
)

@Immutable
data class CrossMetricInsight(
    val id: String,
    val title: String,
    val description: String,
    val metricTag: String,
    val severity: InsightSeverity = InsightSeverity.INFO,
)
