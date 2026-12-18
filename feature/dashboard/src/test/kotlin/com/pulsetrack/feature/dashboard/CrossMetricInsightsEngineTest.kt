package com.pulsetrack.feature.dashboard

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.InsightSeverity
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.feature.dashboard.domain.CrossMetricInsightsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CrossMetricInsightsEngineTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 18)
    private val nowMs = today.atTime(18, 0).toInstant(zone).toEpochMilli()

    private fun epochOnDayOffset(daysBack: Long, hour: Int = 9): Long =
        today.minusDays(daysBack).atTime(hour, 0).toInstant(zone).toEpochMilli()

    private val defaultProfile = UserProfile(
        name = "Alex",
        ageYears = 30,
        gender = Gender.MALE,
        heightCm = 178.0,
        weightKg = 70.0, // base hydration = 2450 mL
        dailyStepGoal = 8_000,
        dailyActiveCalorieGoal = 500,
        unitSystem = UnitSystem.METRIC,
    )

    @Test
    fun emitsPositivePaceInsightWhenHydratedDaysAreFaster() {
        val sessions = listOf(
            // Hydrated day: 5km in 20 min => 4.17 m/s (15.0 km/h)
            TrackingSession(
                id = 1L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(1),
                activeDurationMs = 1_200_000L,
                distanceMeters = 5_000.0,
                steps = 5_200,
                activeCaloriesKcal = 350.0,
                isCompleted = true,
            ),
            // Under-hydrated day: 5km in 26 min => 3.21 m/s (11.5 km/h)
            TrackingSession(
                id = 2L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(2),
                activeDurationMs = 1_560_000L,
                distanceMeters = 5_000.0,
                steps = 5_100,
                activeCaloriesKcal = 340.0,
                isCompleted = true,
            ),
        )
        val hydrationLogs = listOf(
            HydrationLog(
                id = 1L,
                amountMl = 3_000,
                effectiveMl = 3_000,
                drinkType = DrinkType.WATER,
                loggedAtEpochMs = epochOnDayOffset(1, 14),
            ),
            HydrationLog(
                id = 2L,
                amountMl = 1_100,
                effectiveMl = 1_100,
                drinkType = DrinkType.WATER,
                loggedAtEpochMs = epochOnDayOffset(2, 14),
            ),
        )

        val insights = CrossMetricInsightsEngine.generateInsights(
            profile = defaultProfile,
            sessions = sessions,
            hydrationLogs = hydrationLogs,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        val paceInsight = insights.firstOrNull { it.id == "hydration_speed_boost" }
        assertTrue("Expected hydration_speed_boost insight, got $insights", paceInsight != null)
        assertEquals(InsightSeverity.POSITIVE, paceInsight!!.severity)
        assertEquals("HYDRATION x PACE", paceInsight.metricTag)
    }

    @Test
    fun emitsCalorieHydrationDeficitWarningOnHighExertionLowFluidDay() {
        val sessions = listOf(
            TrackingSession(
                id = 10L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(0, 8),
                activeDurationMs = 2_400_000L,
                distanceMeters = 8_000.0,
                steps = 7_500,
                elevationGainMeters = 120.0,
                activeCaloriesKcal = 520.0,
                isCompleted = true,
            ),
        )
        val hydrationLogs = listOf(
            HydrationLog(
                id = 10L,
                amountMl = 600,
                effectiveMl = 600,
                drinkType = DrinkType.WATER,
                loggedAtEpochMs = epochOnDayOffset(0, 10),
            ),
        )

        val insights = CrossMetricInsightsEngine.generateInsights(
            profile = defaultProfile,
            sessions = sessions,
            hydrationLogs = hydrationLogs,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        val warning = insights.firstOrNull { it.id == "calorie_hydration_deficit" }
        assertTrue("Expected calorie_hydration_deficit warning, got $insights", warning != null)
        assertEquals(InsightSeverity.WARNING, warning!!.severity)
    }

    @Test
    fun emitsElevationStreakInsightForConsecutiveClimbingDays() {
        val sessions = listOf(
            TrackingSession(
                id = 21L,
                activityType = ActivityType.HIKING,
                startedAtEpochMs = epochOnDayOffset(2),
                activeDurationMs = 3_600_000L,
                distanceMeters = 4_500.0,
                elevationGainMeters = 180.0,
                activeCaloriesKcal = 300.0,
                isCompleted = true,
            ),
            TrackingSession(
                id = 22L,
                activityType = ActivityType.HIKING,
                startedAtEpochMs = epochOnDayOffset(1),
                activeDurationMs = 3_000_000L,
                distanceMeters = 4_000.0,
                elevationGainMeters = 140.0,
                activeCaloriesKcal = 260.0,
                isCompleted = true,
            ),
            TrackingSession(
                id = 23L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(0),
                activeDurationMs = 1_800_000L,
                distanceMeters = 5_000.0,
                elevationGainMeters = 85.0,
                activeCaloriesKcal = 320.0,
                isCompleted = true,
            ),
        )

        val insights = CrossMetricInsightsEngine.generateInsights(
            profile = defaultProfile,
            sessions = sessions,
            hydrationLogs = emptyList(),
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        val streak = insights.firstOrNull { it.id == "elevation_streak" }
        assertTrue("Expected elevation_streak insight, got $insights", streak != null)
        assertTrue(streak!!.title.contains("3-day"))
    }

    @Test
    fun returnsBaselineInfoInsightWhenNoDataLogged() {
        val insights = CrossMetricInsightsEngine.generateInsights(
            profile = defaultProfile,
            sessions = emptyList(),
            hydrationLogs = emptyList(),
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertEquals(1, insights.size)
        assertEquals("baseline_building", insights.first().id)
        assertEquals(InsightSeverity.INFO, insights.first().severity)
    }
}
