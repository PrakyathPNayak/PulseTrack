package com.pulsetrack.feature.dashboard

import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.feature.dashboard.domain.PersonalRecordsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class PersonalRecordsCalculatorTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 18)
    private val nowMs = today.atTime(18, 0).toInstant(zone).toEpochMilli()

    private fun epochOnDayOffset(daysBack: Long, hour: Int = 10): Long =
        today.minusDays(daysBack).atTime(hour, 0).toInstant(zone).toEpochMilli()

    private val profile = UserProfile(
        weightKg = 70.0,
        gender = Gender.MALE, // base hydration = 2450 mL
        dailyStepGoal = 8_000,
    )

    @Test
    fun computesAllTimeRecordsAndStreaksAccurately() {
        val sessions = listOf(
            // Day -4: 8,500 steps (streak day 1)
            TrackingSession(
                id = 1L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(4),
                activeDurationMs = 2_400_000L,
                distanceMeters = 8_200.0,
                steps = 8_500,
                elevationGainMeters = 95.0,
                activeCaloriesKcal = 520.0,
                averagePaceSecPerKm = 292.0,
                isCompleted = true,
            ),
            // Day -3: 9,200 steps (streak day 2), fastest pace
            TrackingSession(
                id = 2L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(3),
                activeDurationMs = 1_400_000L,
                distanceMeters = 5_000.0,
                steps = 9_200,
                elevationGainMeters = 45.0,
                activeCaloriesKcal = 340.0,
                averagePaceSecPerKm = 278.0,
                isCompleted = true,
            ),
            // Day -2: 8,100 steps (streak day 3), longest distance & highest elevation
            TrackingSession(
                id = 3L,
                activityType = ActivityType.HIKING,
                startedAtEpochMs = epochOnDayOffset(2),
                activeDurationMs = 5_400_000L,
                distanceMeters = 12_400.0,
                steps = 8_100,
                elevationGainMeters = 460.0,
                activeCaloriesKcal = 710.0,
                averagePaceSecPerKm = 435.0,
                isCompleted = true,
            ),
            // Day 0: short noise session (< 500m) with super-fast pace shouldn't override >=500m PR
            TrackingSession(
                id = 4L,
                activityType = ActivityType.RUNNING,
                startedAtEpochMs = epochOnDayOffset(0),
                activeDurationMs = 40_000L,
                distanceMeters = 200.0,
                steps = 220,
                elevationGainMeters = 5.0,
                activeCaloriesKcal = 20.0,
                averagePaceSecPerKm = 200.0,
                isCompleted = true,
            ),
        )

        // Hydration streak: days -5, -4 (2 days), gap on -3, then days -2, -1, 0 (3 days current & longest)
        val hydrationLogs = listOf(
            HydrationLog(id = 1L, amountMl = 2_600, effectiveMl = 2_600, drinkType = DrinkType.WATER, loggedAtEpochMs = epochOnDayOffset(5)),
            HydrationLog(id = 2L, amountMl = 3_300, effectiveMl = 3_300, drinkType = DrinkType.WATER, loggedAtEpochMs = epochOnDayOffset(4)),
            HydrationLog(id = 3L, amountMl = 4_200, effectiveMl = 4_200, drinkType = DrinkType.WATER, loggedAtEpochMs = epochOnDayOffset(2)),
            HydrationLog(id = 4L, amountMl = 2_600, effectiveMl = 2_600, drinkType = DrinkType.WATER, loggedAtEpochMs = epochOnDayOffset(1)),
            HydrationLog(id = 5L, amountMl = 2_600, effectiveMl = 2_600, drinkType = DrinkType.WATER, loggedAtEpochMs = epochOnDayOffset(0)),
        )

        val summary = PersonalRecordsCalculator.calculate(
            profile = profile,
            sessions = sessions,
            hydrationLogs = hydrationLogs,
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertEquals(12_400.0, summary.records.longestDistanceMeters, 0.01)
        assertEquals(460.0, summary.records.highestElevationGainMeters, 0.01)
        assertEquals(278.0, summary.records.fastestPaceSecPerKm!!, 0.01)
        assertEquals(9_200, summary.records.mostStepsInSession)
        assertEquals(710.0, summary.records.highestCaloriesInSession, 0.01)
        assertEquals(3, summary.records.longestHydrationStreakDays)
        assertEquals(3, summary.currentHydrationStreakDays)
        assertEquals(3, summary.longestStepStreakDays)
        assertEquals(0, summary.currentStepStreakDays) // gap on day -1 and day 0
        assertEquals(4, summary.totalSessionsCompleted)
    }

    @Test
    fun handlesEmptyHistoryGracefully() {
        val summary = PersonalRecordsCalculator.calculate(
            profile = profile,
            sessions = emptyList(),
            hydrationLogs = emptyList(),
            nowEpochMs = nowMs,
            zoneId = zone,
        )

        assertEquals(0.0, summary.records.longestDistanceMeters, 0.0)
        assertNull(summary.records.fastestPaceSecPerKm)
        assertEquals(0, summary.records.longestHydrationStreakDays)
        assertEquals(0, summary.longestStepStreakDays)
    }
}
