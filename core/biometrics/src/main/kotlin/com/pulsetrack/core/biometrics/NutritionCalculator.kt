package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.NutritionDailySummary
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.UserProfile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Daily calorie goal, macronutrient target, serving scaling, and multi-day summary calculator.
 */
object NutritionCalculator {

    private const val KCAL_PER_GRAM_PROTEIN = 4.0
    private const val KCAL_PER_GRAM_CARBS = 4.0
    private const val KCAL_PER_GRAM_FAT = 9.0

    fun calculateDailyGoal(
        profile: UserProfile,
        goalMode: CalorieGoalMode,
        activeCaloriesBurned: Double = 0.0,
        logs: List<NutritionLog> = emptyList(),
        activityMultiplier: Double = 1.375,
        customDailyGoalOverride: Int? = null,
        macroSplit: MacroSplit = MacroSplit(),
    ): CalorieGoalBreakdown {
        val bmr = BmrCalculator.calculateBmrKcal(profile)
        val tdee = BmrCalculator.calculateTdeeKcal(bmr, activityMultiplier)
        val safeActiveBurned = if (activeCaloriesBurned.isFinite() && activeCaloriesBurned > 0.0) {
            activeCaloriesBurned
        } else {
            0.0
        }
        val baseBudget = (customDailyGoalOverride?.toDouble() ?: (tdee + goalMode.adjustmentKcal))
            .coerceAtLeast(CalorieGoalBreakdown.MIN_DAILY_GOAL_KCAL)
        val totalGoal = (baseBudget + safeActiveBurned)
            .coerceAtLeast(CalorieGoalBreakdown.MIN_DAILY_GOAL_KCAL)

        val proteinPct = macroSplit.proteinPct.coerceAtLeast(0)
        val carbsPct = macroSplit.carbsPct.coerceAtLeast(0)
        val fatPct = macroSplit.fatPct.coerceAtLeast(0)
        val totalPct = proteinPct + carbsPct + fatPct

        val (normProtein, normCarbs, normFat) = if (totalPct > 0) {
            Triple(
                proteinPct.toDouble() / totalPct.toDouble(),
                carbsPct.toDouble() / totalPct.toDouble(),
                fatPct.toDouble() / totalPct.toDouble(),
            )
        } else {
            Triple(0.30, 0.40, 0.30)
        }

        val consumed = sumNutrition(logs)

        return CalorieGoalBreakdown(
            bmrKcal = bmr,
            tdeeKcal = tdee,
            goalMode = goalMode,
            targetAdjustmentKcal = goalMode.adjustmentKcal,
            customDailyGoalOverride = customDailyGoalOverride,
            activeCaloriesBurned = safeActiveBurned,
            consumedKcal = consumed.caloriesKcal,
            proteinGoalGrams = (totalGoal * normProtein) / KCAL_PER_GRAM_PROTEIN,
            carbsGoalGrams = (totalGoal * normCarbs) / KCAL_PER_GRAM_CARBS,
            fatGoalGrams = (totalGoal * normFat) / KCAL_PER_GRAM_FAT,
            consumedProteinGrams = consumed.proteinGrams,
            consumedCarbsGrams = consumed.carbsGrams,
            consumedFatGrams = consumed.fatGrams,
            consumedFiberGrams = consumed.fiberGrams,
            consumedSugarGrams = consumed.sugarGrams,
            consumedSodiumMg = consumed.sodiumMg,
            consumedPotassiumMg = consumed.potassiumMg,
        )
    }

    fun sumNutrition(logs: List<NutritionLog>): NutritionFacts =
        logs.fold(NutritionFacts()) { acc, log -> acc + log.nutrition }

    fun scaleNutrition(base: NutritionFacts, servingsCount: Double): NutritionFacts =
        base.scale(servingsCount)

    fun buildDailySummaries(
        logs: List<NutritionLog>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        days: Int = 7,
        todayEpochDay: Long = LocalDate.now(zoneId).toEpochDay(),
    ): List<NutritionDailySummary> {
        if (days <= 0) return emptyList()
        val startEpochDay = todayEpochDay - (days - 1)
        val grouped = logs.groupBy { log ->
            Instant.ofEpochMilli(log.loggedAtEpochMs).atZone(zoneId).toLocalDate().toEpochDay()
        }
        return (startEpochDay..todayEpochDay).map { epochDay ->
            val dayLogs = grouped[epochDay].orEmpty()
            val totals = sumNutrition(dayLogs)
            NutritionDailySummary(
                dateEpochDay = epochDay,
                totalCaloriesKcal = totals.caloriesKcal,
                proteinGrams = totals.proteinGrams,
                carbsGrams = totals.carbsGrams,
                fatGrams = totals.fatGrams,
                logCount = dayLogs.size,
            )
        }
    }
}
