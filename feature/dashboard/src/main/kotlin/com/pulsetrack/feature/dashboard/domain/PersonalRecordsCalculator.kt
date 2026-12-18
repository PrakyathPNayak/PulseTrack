package com.pulsetrack.feature.dashboard.domain

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.PersonalRecords
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UserProfile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Immutable
data class PersonalRecordsSummary(
    val records: PersonalRecords = PersonalRecords(),
    val longestStepStreakDays: Int = 0,
    val currentStepStreakDays: Int = 0,
    val currentHydrationStreakDays: Int = 0,
    val totalSessionsCompleted: Int = 0,
)

/**
 * Pure calculator deriving all-time Personal Records and longest step/hydration streaks
 * from Room workout sessions and hydration logs.
 */
object PersonalRecordsCalculator {

    private const val MIN_DISTANCE_FOR_PACE_PR_METERS = 500.0

    fun calculate(
        profile: UserProfile,
        sessions: List<TrackingSession>,
        hydrationLogs: List<HydrationLog>,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): PersonalRecordsSummary {
        val validSessions = sessions.filter { it.isCompleted || it.distanceMeters > 0.0 || it.steps > 0 }

        val longestDistance = validSessions.maxOfOrNull { it.distanceMeters.coerceAtLeast(0.0) } ?: 0.0
        val highestElevation = validSessions.maxOfOrNull { it.elevationGainMeters.coerceAtLeast(0.0) } ?: 0.0
        val mostSteps = validSessions.maxOfOrNull { it.steps.coerceAtLeast(0) } ?: 0
        val highestCalories = validSessions.maxOfOrNull { it.activeCaloriesKcal.coerceAtLeast(0.0) } ?: 0.0

        val paceCandidatesQualified = validSessions
            .filter { it.distanceMeters >= MIN_DISTANCE_FOR_PACE_PR_METERS }
            .mapNotNull(::resolveSessionPaceSecPerKm)
        val fastestPace = paceCandidatesQualified.minOrNull()
            ?: validSessions.mapNotNull(::resolveSessionPaceSecPerKm).minOrNull()

        val sessionsByDate = validSessions
            .filter { it.startedAtEpochMs > 0L }
            .groupBy { Instant.ofEpochMilli(it.startedAtEpochMs).atZone(zoneId).toLocalDate() }

        val hydrationByDate = hydrationLogs
            .filter { it.loggedAtEpochMs > 0L }
            .groupBy { Instant.ofEpochMilli(it.loggedAtEpochMs).atZone(zoneId).toLocalDate() }

        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()

        val stepGoalMetDates = sessionsByDate
            .filterValues { daySessions ->
                profile.dailyStepGoal > 0 && daySessions.sumOf { it.steps.coerceAtLeast(0) } >= profile.dailyStepGoal
            }
            .keys

        val baseHydrationMl = profile.dailyHydrationBaseOverrideMl
            ?.coerceAtLeast(500)
            ?: HydrationCalculator.calculateBaseGoalMl(profile.weightKg, profile.gender)

        val hydrationGoalMetDates = hydrationByDate
            .filter { (date, logs) ->
                val daySessions = sessionsByDate[date].orEmpty()
                val activeKcal = daySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
                val elevationGain = daySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }
                val dynamicGoal = HydrationCalculator.calculateDynamicGoal(
                    weightKg = profile.weightKg,
                    gender = profile.gender,
                    activeKcalBurned = activeKcal,
                    elevationGainMeters = elevationGain,
                )
                val targetMl = (baseHydrationMl + dynamicGoal.activityBonusMl + dynamicGoal.altitudeBonusMl)
                    .coerceAtLeast(500)
                logs.sumOf { it.effectiveMl.coerceAtLeast(0) } >= targetMl
            }
            .keys

        val (longestHydrationStreak, currentHydrationStreak) = computeStreaks(hydrationGoalMetDates, today)
        val (longestStepStreak, currentStepStreak) = computeStreaks(stepGoalMetDates, today)

        return PersonalRecordsSummary(
            records = PersonalRecords(
                longestDistanceMeters = longestDistance,
                fastestPaceSecPerKm = fastestPace,
                highestElevationGainMeters = highestElevation,
                mostStepsInSession = mostSteps,
                highestCaloriesInSession = highestCalories,
                longestHydrationStreakDays = longestHydrationStreak,
            ),
            longestStepStreakDays = longestStepStreak,
            currentStepStreakDays = currentStepStreak,
            currentHydrationStreakDays = currentHydrationStreak,
            totalSessionsCompleted = validSessions.count { it.isCompleted },
        )
    }

    private fun resolveSessionPaceSecPerKm(session: TrackingSession): Double? {
        if (session.averagePaceSecPerKm.isFinite() && session.averagePaceSecPerKm > 0.0) {
            return session.averagePaceSecPerKm
        }
        if (session.distanceMeters > 0.0 && session.activeDurationMs > 0L) {
            val seconds = session.activeDurationMs / 1_000.0
            val km = session.distanceMeters / 1_000.0
            val pace = seconds / km
            if (pace.isFinite() && pace > 0.0) return pace
        }
        return null
    }

    private fun computeStreaks(
        metDates: Set<LocalDate>,
        today: LocalDate,
    ): Pair<Int, Int> {
        if (metDates.isEmpty()) return 0 to 0

        val sorted = metDates.sorted()
        var longest = 1
        var running = 1
        for (i in 1 until sorted.size) {
            if (sorted[i - 1].plusDays(1L) == sorted[i]) {
                running++
                if (running > longest) longest = running
            } else {
                running = 1
            }
        }

        // Current streak counts backward from today (or yesterday if today isn't completed yet)
        var anchor = when {
            today in metDates -> today
            today.minusDays(1L) in metDates -> today.minusDays(1L)
            else -> return longest to 0
        }
        var current = 0
        while (anchor in metDates) {
            current++
            anchor = anchor.minusDays(1L)
        }

        return longest to current
    }
}
