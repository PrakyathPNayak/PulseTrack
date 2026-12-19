package com.pulsetrack.core.biometrics

import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.UserProfile
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionCalculatorTest {

    private val sampleProfile = UserProfile(
        ageYears = 30,
        gender = Gender.MALE,
        heightCm = 180.0,
        weightKg = 80.0,
    )

    @Test
    fun `calculateDailyGoal derives BMR TDEE adjustments active bonus and macros`() {
        // BMR = 10*80 + 6.25*180 - 5*30 + 5 = 800 + 1125 - 150 + 5 = 1780
        // TDEE = 1780 * 1.375 = 2447.5
        // LOSE budget = 2447.5 - 500 = 1947.5
        // Total goal with 300 active kcal = 2247.5
        val logs = listOf(
            log(
                id = 1L,
                calories = 500.0,
                protein = 40.0,
                carbs = 50.0,
                fat = 15.0,
                fiber = 6.0,
                sugar = 8.0,
                sodium = 400.0,
                potassium = 500.0,
            ),
            log(
                id = 2L,
                calories = 750.0,
                protein = 55.0,
                carbs = 70.0,
                fat = 25.0,
                fiber = 9.0,
                sugar = 12.0,
                sodium = 600.0,
                potassium = 700.0,
            ),
        )

        val breakdown = NutritionCalculator.calculateDailyGoal(
            profile = sampleProfile,
            goalMode = CalorieGoalMode.LOSE,
            activeCaloriesBurned = 300.0,
            logs = logs,
            activityMultiplier = 1.375,
            macroSplit = MacroSplit(proteinPct = 30, carbsPct = 40, fatPct = 30),
        )

        assertEquals(1780.0, breakdown.bmrKcal, 1e-4)
        assertEquals(2447.5, breakdown.tdeeKcal, 1e-4)
        assertEquals(1947.5, breakdown.baseBudgetKcal, 1e-4)
        assertEquals(2247.5, breakdown.totalGoalKcal, 1e-4)
        assertEquals(1250.0, breakdown.consumedKcal, 1e-4)
        assertEquals(997.5, breakdown.remainingKcal, 1e-4)
        assertEquals(950.0, breakdown.netCaloriesKcal, 1e-4)
        assertEquals((2247.5 * 0.30) / 4.0, breakdown.proteinGoalGrams, 1e-4)
        assertEquals((2247.5 * 0.40) / 4.0, breakdown.carbsGoalGrams, 1e-4)
        assertEquals((2247.5 * 0.30) / 9.0, breakdown.fatGoalGrams, 1e-4)
        assertEquals(95.0, breakdown.consumedProteinGrams, 1e-4)
        assertEquals(120.0, breakdown.consumedCarbsGrams, 1e-4)
        assertEquals(40.0, breakdown.consumedFatGrams, 1e-4)
        assertEquals(15.0, breakdown.consumedFiberGrams, 1e-4)
        assertEquals(20.0, breakdown.consumedSugarGrams, 1e-4)
        assertEquals(1000.0, breakdown.consumedSodiumMg, 1e-4)
        assertEquals(1200.0, breakdown.consumedPotassiumMg, 1e-4)
    }

    @Test
    fun `calculateDailyGoal respects custom override floor and negative surplus`() {
        val breakdown = NutritionCalculator.calculateDailyGoal(
            profile = sampleProfile,
            goalMode = CalorieGoalMode.GAIN,
            activeCaloriesBurned = -50.0,
            logs = listOf(log(id = 1L, calories = 1600.0, protein = 80.0, carbs = 180.0, fat = 50.0)),
            customDailyGoalOverride = 900,
        )
        assertEquals(1200.0, breakdown.baseBudgetKcal, 1e-4)
        assertEquals(1200.0, breakdown.totalGoalKcal, 1e-4)
        assertEquals(-400.0, breakdown.remainingKcal, 1e-4)
        assertEquals(1.3333f, breakdown.progressFraction, 1e-3f)
        assertEquals(0.0, breakdown.activeCaloriesBurned, 1e-4)
    }

    @Test
    fun `sumNutrition and scaleNutrition aggregate all macro and micro fields`() {
        val base = NutritionFacts(
            caloriesKcal = 120.0,
            proteinGrams = 10.0,
            carbsGrams = 12.0,
            fatGrams = 4.0,
            saturatedFatGrams = 1.0,
            polyunsaturatedFatGrams = 1.5,
            monounsaturatedFatGrams = 1.0,
            transFatGrams = 0.0,
            cholesterolMg = 15.0,
            sodiumMg = 90.0,
            potassiumMg = 210.0,
            fiberGrams = 2.0,
            sugarGrams = 5.0,
            addedSugarsGrams = 1.0,
            vitaminAMcg = 50.0,
            vitaminCMg = 12.0,
            vitaminDMcg = 2.0,
            calciumMg = 100.0,
            ironMg = 1.8,
        )
        val scaled = NutritionCalculator.scaleNutrition(base, 2.5)
        assertEquals(300.0, scaled.caloriesKcal, 1e-4)
        assertEquals(25.0, scaled.proteinGrams, 1e-4)
        assertEquals(30.0, scaled.carbsGrams, 1e-4)
        assertEquals(10.0, scaled.fatGrams, 1e-4)
        assertEquals(4.5, scaled.ironMg, 1e-4)
        assertEquals(0.0, NutritionCalculator.scaleNutrition(base, Double.POSITIVE_INFINITY).caloriesKcal, 1e-4)
        assertEquals(0.0, NutritionCalculator.scaleNutrition(base, -1.0).caloriesKcal, 1e-4)

        val total = NutritionCalculator.sumNutrition(
            listOf(
                NutritionLog(
                    foodId = "a",
                    foodName = "A",
                    servingDescription = "1 serving",
                    nutrition = base,
                    loggedAtEpochMs = 1L,
                ),
                NutritionLog(
                    foodId = "b",
                    foodName = "B",
                    servingDescription = "2.5 servings",
                    nutrition = scaled,
                    loggedAtEpochMs = 2L,
                ),
            ),
        )
        assertEquals(420.0, total.caloriesKcal, 1e-4)
        assertEquals(35.0, total.proteinGrams, 1e-4)
        assertEquals(350.0, total.calciumMg, 1e-4)
    }

    @Test
    fun `calculateDailyGoal normalizes non-100 macro splits safely`() {
        val zeroSplit = NutritionCalculator.calculateDailyGoal(
            profile = sampleProfile,
            goalMode = CalorieGoalMode.MAINTAIN,
            customDailyGoalOverride = 2000,
            macroSplit = MacroSplit(0, 0, 0),
        )
        assertEquals(150.0, zeroSplit.proteinGoalGrams, 1e-4)
        assertEquals(200.0, zeroSplit.carbsGoalGrams, 1e-4)
        assertEquals(600.0 / 9.0, zeroSplit.fatGoalGrams, 1e-4)

        val unnormalized = NutritionCalculator.calculateDailyGoal(
            profile = sampleProfile,
            goalMode = CalorieGoalMode.MAINTAIN,
            customDailyGoalOverride = 2000,
            macroSplit = MacroSplit(50, 25, 25),
        )
        assertEquals(250.0, unnormalized.proteinGoalGrams, 1e-4)
        assertEquals(125.0, unnormalized.carbsGoalGrams, 1e-4)
        assertEquals(500.0 / 9.0, unnormalized.fatGoalGrams, 1e-4)
    }

    @Test
    fun `buildDailySummaries emits contiguous day range in UTC zone`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 19)
        val todayMs = today.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L
        val twoDaysAgoMs = today.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli() + 7_200_000L
        val outsideMs = today.minusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()

        val logs = listOf(
            log(id = 1L, calories = 400.0, protein = 30.0, carbs = 40.0, fat = 12.0, loggedAtMs = todayMs),
            log(id = 2L, calories = 600.0, protein = 45.0, carbs = 60.0, fat = 20.0, loggedAtMs = todayMs + 1000L),
            log(id = 3L, calories = 500.0, protein = 25.0, carbs = 55.0, fat = 18.0, loggedAtMs = twoDaysAgoMs),
            log(id = 4L, calories = 999.0, protein = 50.0, carbs = 90.0, fat = 30.0, loggedAtMs = outsideMs),
        )

        val summaries = NutritionCalculator.buildDailySummaries(
            logs = logs,
            zoneId = zone,
            days = 4,
            todayEpochDay = today.toEpochDay(),
        )

        assertEquals(4, summaries.size)
        assertEquals(today.minusDays(3).toEpochDay(), summaries[0].dateEpochDay)
        assertEquals(0, summaries[0].logCount)
        assertEquals(0.0, summaries[0].totalCaloriesKcal, 1e-4)

        assertEquals(today.minusDays(2).toEpochDay(), summaries[1].dateEpochDay)
        assertEquals(1, summaries[1].logCount)
        assertEquals(500.0, summaries[1].totalCaloriesKcal, 1e-4)

        assertEquals(today.minusDays(1).toEpochDay(), summaries[2].dateEpochDay)
        assertEquals(0, summaries[2].logCount)

        assertEquals(today.toEpochDay(), summaries[3].dateEpochDay)
        assertEquals(2, summaries[3].logCount)
        assertEquals(1000.0, summaries[3].totalCaloriesKcal, 1e-4)
        assertEquals(75.0, summaries[3].proteinGrams, 1e-4)
        assertTrue(NutritionCalculator.buildDailySummaries(logs, zone, days = 0, today.toEpochDay()).isEmpty())
    }

    private fun log(
        id: Long,
        calories: Double,
        protein: Double,
        carbs: Double,
        fat: Double,
        fiber: Double = 0.0,
        sugar: Double = 0.0,
        sodium: Double = 0.0,
        potassium: Double = 0.0,
        loggedAtMs: Long = 1_000_000L,
    ) = NutritionLog(
        id = id,
        foodId = "food-$id",
        foodName = "Food $id",
        mealType = MealType.LUNCH,
        servingDescription = "1 serving",
        servingsCount = 1.0,
        nutrition = NutritionFacts(
            caloriesKcal = calories,
            proteinGrams = protein,
            carbsGrams = carbs,
            fatGrams = fat,
            fiberGrams = fiber,
            sugarGrams = sugar,
            sodiumMg = sodium,
            potassiumMg = potassium,
        ),
        loggedAtEpochMs = loggedAtMs,
    )
}
