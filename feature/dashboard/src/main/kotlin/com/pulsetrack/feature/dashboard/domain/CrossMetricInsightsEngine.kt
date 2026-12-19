package com.pulsetrack.feature.dashboard.domain

import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.biometrics.NutritionCalculator
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.CrossMetricInsight
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.InsightSeverity
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UserProfile
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure local rule engine computing cross-metric insights over the recent 7-day window
 * by correlating workouts, hydration adherence, elevation momentum, and calorie/hydration balance.
 */
object CrossMetricInsightsEngine {

    private const val LOOKBACK_DAYS = 7L

    private data class DailyBucket(
        val date: LocalDate,
        val steps: Int,
        val distanceMeters: Double,
        val activeDurationMs: Long,
        val activeCaloriesKcal: Double,
        val elevationGainMeters: Double,
        val effectiveHydrationMl: Int,
        val hydrationTargetMl: Int,
        val hasWorkout: Boolean,
        val hasHydrationLog: Boolean,
    ) {
        val averageSpeedMps: Double?
            get() = if (activeDurationMs > 0L && distanceMeters > 0.0) {
                distanceMeters / (activeDurationMs / 1_000.0)
            } else {
                null
            }

        val hydrationTargetMet: Boolean
            get() = hydrationTargetMl > 0 && effectiveHydrationMl >= hydrationTargetMl
    }

    fun generateInsights(
        profile: UserProfile,
        sessions: List<TrackingSession>,
        hydrationLogs: List<HydrationLog>,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nutritionLogs: List<NutritionLog> = emptyList(),
        calorieGoalMode: CalorieGoalMode = CalorieGoalMode.MAINTAIN,
        customDailyCalorieGoal: Int? = null,
        macroSplit: MacroSplit = MacroSplit(),
    ): ImmutableList<CrossMetricInsight> {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val startDate = today.minusDays(LOOKBACK_DAYS - 1L)
        val dates = (0L until LOOKBACK_DAYS).map { offset -> startDate.plusDays(offset) }

        val sessionsByDate = sessions
            .filter { it.startedAtEpochMs > 0L }
            .groupBy { Instant.ofEpochMilli(it.startedAtEpochMs).atZone(zoneId).toLocalDate() }

        val hydrationByDate = hydrationLogs
            .filter { it.loggedAtEpochMs > 0L }
            .groupBy { Instant.ofEpochMilli(it.loggedAtEpochMs).atZone(zoneId).toLocalDate() }

        val buckets = dates.map { date ->
            val daySessions = sessionsByDate[date].orEmpty()
            val dayHydration = hydrationByDate[date].orEmpty()
            val activeKcal = daySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
            val elevationGain = daySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }
            val effectiveMl = dayHydration.sumOf { it.effectiveMl.coerceAtLeast(0) }
            val baseTarget = profile.dailyHydrationBaseOverrideMl
                ?.coerceAtLeast(500)
                ?: HydrationCalculator.calculateBaseGoalMl(profile.weightKg, profile.gender)
            val dynamicGoal = HydrationCalculator.calculateDynamicGoal(
                weightKg = profile.weightKg,
                gender = profile.gender,
                activeKcalBurned = activeKcal,
                elevationGainMeters = elevationGain,
                consumedEffectiveMl = effectiveMl,
            )
            val targetMl = (baseTarget + dynamicGoal.activityBonusMl + dynamicGoal.altitudeBonusMl)
                .coerceAtLeast(500)

            DailyBucket(
                date = date,
                steps = daySessions.sumOf { it.steps.coerceAtLeast(0) },
                distanceMeters = daySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) },
                activeDurationMs = daySessions.sumOf { it.activeDurationMs.coerceAtLeast(0L) },
                activeCaloriesKcal = activeKcal,
                elevationGainMeters = elevationGain,
                effectiveHydrationMl = effectiveMl,
                hydrationTargetMl = targetMl,
                hasWorkout = daySessions.isNotEmpty(),
                hasHydrationLog = dayHydration.isNotEmpty(),
            )
        }

        val insights = mutableListOf<CrossMetricInsight>()

        // Rule 1: Compare average speed & steps on days hydration target was met vs. missed
        val workoutDaysMet = buckets.filter { it.hasWorkout && it.hydrationTargetMet }
        val workoutDaysMissed = buckets.filter { it.hasWorkout && !it.hydrationTargetMet }

        if (workoutDaysMet.isNotEmpty() && workoutDaysMissed.isNotEmpty()) {
            val metSpeeds = workoutDaysMet.mapNotNull { it.averageSpeedMps }
            val missedSpeeds = workoutDaysMissed.mapNotNull { it.averageSpeedMps }
            if (metSpeeds.isNotEmpty() && missedSpeeds.isNotEmpty()) {
                val avgMetMps = metSpeeds.average()
                val avgMissedMps = missedSpeeds.average()
                if (avgMissedMps > 0.1) {
                    val speedDeltaPct = ((avgMetMps - avgMissedMps) / avgMissedMps) * 100.0
                    if (speedDeltaPct >= 5.0) {
                        val metSpeedLabel = DashboardFormatters.formatSpeed(avgMetMps, profile.unitSystem)
                        val missedSpeedLabel = DashboardFormatters.formatSpeed(avgMissedMps, profile.unitSystem)
                        insights += CrossMetricInsight(
                            id = "hydration_speed_boost",
                            title = "Hydration boosts your pace",
                            description = String.format(
                                Locale.US,
                                "You averaged %.0f%% faster on hydrated days (%s vs %s).",
                                speedDeltaPct,
                                metSpeedLabel,
                                missedSpeedLabel,
                            ),
                            metricTag = "HYDRATION x PACE",
                            severity = InsightSeverity.POSITIVE,
                        )
                    }
                }
            }

            if (insights.none { it.id == "hydration_speed_boost" }) {
                val avgMetSteps = workoutDaysMet.map { it.steps }.average()
                val avgMissedSteps = workoutDaysMissed.map { it.steps }.average()
                if (avgMissedSteps > 0.0) {
                    val stepDeltaPct = ((avgMetSteps - avgMissedSteps) / avgMissedSteps) * 100.0
                    if (stepDeltaPct >= 10.0) {
                        insights += CrossMetricInsight(
                            id = "hydration_steps_boost",
                            title = "Hydrated days drive more volume",
                            description = String.format(
                                Locale.US,
                                "You logged %.0f%% more steps when hitting your daily fluid target (%,d vs %,d steps).",
                                stepDeltaPct,
                                avgMetSteps.roundToInt(),
                                avgMissedSteps.roundToInt(),
                            ),
                            metricTag = "HYDRATION x STEPS",
                            severity = InsightSeverity.POSITIVE,
                        )
                    }
                }
            }
        }

        // Rule 2: Today's calorie & hydration exertion balance
        val todayBucket = buckets.last()
        val hydrationRatio = if (todayBucket.hydrationTargetMl > 0) {
            todayBucket.effectiveHydrationMl.toDouble() / todayBucket.hydrationTargetMl.toDouble()
        } else {
            0.0
        }
        if (todayBucket.activeCaloriesKcal >= 250.0 && hydrationRatio < 0.60) {
            val remaining = (todayBucket.hydrationTargetMl - todayBucket.effectiveHydrationMl).coerceAtLeast(0)
            insights += CrossMetricInsight(
                id = "calorie_hydration_deficit",
                title = "Refuel hydration after exertion",
                description = String.format(
                    Locale.US,
                    "Burned %d active kcal today with %s remaining to meet your exertion-adjusted fluid target.",
                    todayBucket.activeCaloriesKcal.roundToInt(),
                    DashboardFormatters.formatVolume(remaining, profile.unitSystem),
                ),
                metricTag = "CALORIES x FLUIDS",
                severity = InsightSeverity.WARNING,
            )
        } else if (
            todayBucket.activeCaloriesKcal >= profile.dailyActiveCalorieGoal * 0.8 &&
            hydrationRatio >= 0.85
        ) {
            insights += CrossMetricInsight(
                id = "calorie_hydration_balanced",
                title = "Strong fuel & hydration balance",
                description = String.format(
                    Locale.US,
                    "You matched %d active kcal with %s of effective hydration today.",
                    todayBucket.activeCaloriesKcal.roundToInt(),
                    DashboardFormatters.formatVolume(todayBucket.effectiveHydrationMl, profile.unitSystem),
                ),
                metricTag = "RECOVERY",
                severity = InsightSeverity.POSITIVE,
            )
        }

        // Rule 2.5: Today's nutrition & protein fueling insight
        val todayNutrition = nutritionLogs.filter {
            it.loggedAtEpochMs > 0L &&
                Instant.ofEpochMilli(it.loggedAtEpochMs).atZone(zoneId).toLocalDate() == today
        }
        if (todayNutrition.isNotEmpty()) {
            val breakdown = NutritionCalculator.calculateDailyGoal(
                profile = profile,
                goalMode = calorieGoalMode,
                activeCaloriesBurned = todayBucket.activeCaloriesKcal,
                logs = todayNutrition,
                activityMultiplier = profile.activityMultiplier,
                customDailyGoalOverride = customDailyCalorieGoal,
                macroSplit = macroSplit,
            )
            when {
                breakdown.consumedKcal > breakdown.totalGoalKcal * 1.15 -> {
                    val over = (breakdown.consumedKcal - breakdown.totalGoalKcal).roundToInt()
                    insights += CrossMetricInsight(
                        id = "nutrition_over_target",
                        title = "Above daily calorie target",
                        description = String.format(
                            Locale.US,
                            "Logged %,d kcal today (+%,d kcal above your %,d kcal budget).",
                            breakdown.consumedKcal.roundToInt(),
                            over,
                            breakdown.totalGoalKcal.roundToInt(),
                        ),
                        metricTag = "NUTRITION",
                        severity = InsightSeverity.WARNING,
                    )
                }

                todayBucket.activeCaloriesKcal >= 250.0 &&
                    breakdown.proteinGoalGrams > 0.0 &&
                    breakdown.consumedProteinGrams < breakdown.proteinGoalGrams * 0.5 -> {
                    insights += CrossMetricInsight(
                        id = "nutrition_protein_recovery",
                        title = "Top up protein after training",
                        description = String.format(
                            Locale.US,
                            "Logged %dg of your %dg protein target after burning %,d active kcal.",
                            breakdown.consumedProteinGrams.roundToInt(),
                            breakdown.proteinGoalGrams.roundToInt(),
                            todayBucket.activeCaloriesKcal.roundToInt(),
                        ),
                        metricTag = "NUTRITION x WORKOUT",
                        severity = InsightSeverity.INFO,
                    )
                }

                breakdown.proteinGoalGrams > 0.0 &&
                    breakdown.consumedProteinGrams >= breakdown.proteinGoalGrams * 0.85 -> {
                    insights += CrossMetricInsight(
                        id = "nutrition_protein_on_track",
                        title = "Strong daily protein intake",
                        description = String.format(
                            Locale.US,
                            "Hit %dg / %dg protein with %,d kcal remaining today.",
                            breakdown.consumedProteinGrams.roundToInt(),
                            breakdown.proteinGoalGrams.roundToInt(),
                            breakdown.remainingKcal.coerceAtLeast(0.0).roundToInt(),
                        ),
                        metricTag = "NUTRITION",
                        severity = InsightSeverity.POSITIVE,
                    )
                }
            }
        }

        // Rule 3: Elevation streak & climbing momentum over 7 days
        val totalWeekElevation = buckets.sumOf { it.elevationGainMeters }
        val climbingStreakDays = computeTrailingStreak(buckets) { it.elevationGainMeters >= 20.0 }
        if (climbingStreakDays >= 2) {
            insights += CrossMetricInsight(
                id = "elevation_streak",
                title = "$climbingStreakDays-day elevation streak",
                description = String.format(
                    Locale.US,
                    "Climbed %s over the last 7 days with sustained uphill momentum.",
                    DashboardFormatters.formatElevation(totalWeekElevation, profile.unitSystem),
                ),
                metricTag = "ELEVATION",
                severity = InsightSeverity.POSITIVE,
            )
        } else if (totalWeekElevation >= 150.0) {
            insights += CrossMetricInsight(
                id = "elevation_weekly_volume",
                title = "Solid weekly climb volume",
                description = String.format(
                    Locale.US,
                    "Logged %s of vertical gain across the past 7 days.",
                    DashboardFormatters.formatElevation(totalWeekElevation, profile.unitSystem),
                ),
                metricTag = "ELEVATION",
                severity = InsightSeverity.INFO,
            )
        }

        // Rule 4: Step goal consistency or hydration warning across 7-day window
        val stepGoalDays = buckets.count { profile.dailyStepGoal > 0 && it.steps >= profile.dailyStepGoal }
        if (stepGoalDays >= 4) {
            insights += CrossMetricInsight(
                id = "step_consistency",
                title = "Consistent step cadence",
                description = "Hit your %,d daily step target on $stepGoalDays of the last 7 days."
                    .format(Locale.US, profile.dailyStepGoal),
                metricTag = "STEPS",
                severity = InsightSeverity.POSITIVE,
            )
        } else {
            val activeOrLoggedDays = buckets.filter { it.hasWorkout || it.hasHydrationLog }
            val missedHydrationDays = activeOrLoggedDays.count { !it.hydrationTargetMet }
            if (activeOrLoggedDays.size >= 4 && missedHydrationDays >= 4) {
                insights += CrossMetricInsight(
                    id = "hydration_consistency_warning",
                    title = "Hydration goal missed frequently",
                    description = "Reached your dynamic hydration target on only ${activeOrLoggedDays.size - missedHydrationDays} of ${activeOrLoggedDays.size} tracked days this week.",
                    metricTag = "HYDRATION",
                    severity = InsightSeverity.WARNING,
                )
            }
        }

        if (insights.isEmpty()) {
            val unitHint = if (profile.unitSystem == UnitSystem.METRIC) "km and mL" else "mi and fl oz"
            insights += CrossMetricInsight(
                id = "baseline_building",
                title = "Building your 7-day baseline",
                description = "Log workouts and hydration ($unitHint) across the week to unlock pace, climb, and recovery insights.",
                metricTag = "GETTING STARTED",
                severity = InsightSeverity.INFO,
            )
        }

        return insights.take(3).toImmutableList()
    }

    private fun computeTrailingStreak(
        buckets: List<DailyBucket>,
        predicate: (DailyBucket) -> Boolean,
    ): Int {
        var streak = 0
        for (bucket in buckets.asReversed()) {
            if (predicate(bucket)) {
                streak++
            } else if (streak > 0 || bucket.date != buckets.last().date) {
                break
            }
        }
        return streak
    }
}
