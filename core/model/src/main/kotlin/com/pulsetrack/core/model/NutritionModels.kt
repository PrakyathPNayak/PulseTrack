package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class NutritionFacts(
    val caloriesKcal: Double = 0.0,
    val proteinGrams: Double = 0.0,
    val carbsGrams: Double = 0.0,
    val fatGrams: Double = 0.0,
    val saturatedFatGrams: Double = 0.0,
    val polyunsaturatedFatGrams: Double = 0.0,
    val monounsaturatedFatGrams: Double = 0.0,
    val transFatGrams: Double = 0.0,
    val cholesterolMg: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val fiberGrams: Double = 0.0,
    val sugarGrams: Double = 0.0,
    val addedSugarsGrams: Double = 0.0,
    val vitaminAMcg: Double = 0.0,
    val vitaminCMg: Double = 0.0,
    val vitaminDMcg: Double = 0.0,
    val calciumMg: Double = 0.0,
    val ironMg: Double = 0.0,
) {
    fun scale(multiplier: Double): NutritionFacts {
        val factor = if (multiplier.isFinite() && multiplier > 0.0) multiplier else 0.0
        return NutritionFacts(
            caloriesKcal = caloriesKcal * factor,
            proteinGrams = proteinGrams * factor,
            carbsGrams = carbsGrams * factor,
            fatGrams = fatGrams * factor,
            saturatedFatGrams = saturatedFatGrams * factor,
            polyunsaturatedFatGrams = polyunsaturatedFatGrams * factor,
            monounsaturatedFatGrams = monounsaturatedFatGrams * factor,
            transFatGrams = transFatGrams * factor,
            cholesterolMg = cholesterolMg * factor,
            sodiumMg = sodiumMg * factor,
            potassiumMg = potassiumMg * factor,
            fiberGrams = fiberGrams * factor,
            sugarGrams = sugarGrams * factor,
            addedSugarsGrams = addedSugarsGrams * factor,
            vitaminAMcg = vitaminAMcg * factor,
            vitaminCMg = vitaminCMg * factor,
            vitaminDMcg = vitaminDMcg * factor,
            calciumMg = calciumMg * factor,
            ironMg = ironMg * factor,
        )
    }

    operator fun plus(other: NutritionFacts): NutritionFacts = NutritionFacts(
        caloriesKcal = caloriesKcal + other.caloriesKcal,
        proteinGrams = proteinGrams + other.proteinGrams,
        carbsGrams = carbsGrams + other.carbsGrams,
        fatGrams = fatGrams + other.fatGrams,
        saturatedFatGrams = saturatedFatGrams + other.saturatedFatGrams,
        polyunsaturatedFatGrams = polyunsaturatedFatGrams + other.polyunsaturatedFatGrams,
        monounsaturatedFatGrams = monounsaturatedFatGrams + other.monounsaturatedFatGrams,
        transFatGrams = transFatGrams + other.transFatGrams,
        cholesterolMg = cholesterolMg + other.cholesterolMg,
        sodiumMg = sodiumMg + other.sodiumMg,
        potassiumMg = potassiumMg + other.potassiumMg,
        fiberGrams = fiberGrams + other.fiberGrams,
        sugarGrams = sugarGrams + other.sugarGrams,
        addedSugarsGrams = addedSugarsGrams + other.addedSugarsGrams,
        vitaminAMcg = vitaminAMcg + other.vitaminAMcg,
        vitaminCMg = vitaminCMg + other.vitaminCMg,
        vitaminDMcg = vitaminDMcg + other.vitaminDMcg,
        calciumMg = calciumMg + other.calciumMg,
        ironMg = ironMg + other.ironMg,
    )
}

@Immutable
@Serializable
data class FoodServing(
    val servingId: String,
    val description: String,
    val metricAmount: Double? = null,
    val metricUnit: String? = null,
    val numberOfUnits: Double = 1.0,
    val measurementDescription: String = "serving",
    val nutrition: NutritionFacts,
    val isDefault: Boolean = false,
)

@Immutable
data class FoodItem(
    val foodId: String,
    val name: String,
    val brandName: String? = null,
    val foodType: String = "Generic",
    val source: FoodSource = FoodSource.FATSECRET,
    val servings: ImmutableList<FoodServing> = persistentListOf(),
    val isFavorite: Boolean = false,
    val foodUrl: String? = null,
    val allergens: ImmutableList<String> = persistentListOf(),
    val preferences: ImmutableList<String> = persistentListOf(),
)

@Immutable
data class NutritionLog(
    val id: Long = 0L,
    val foodId: String,
    val foodName: String,
    val brandName: String? = null,
    val mealType: MealType = MealType.SNACKS,
    val servingDescription: String,
    val servingsCount: Double = 1.0,
    val nutrition: NutritionFacts,
    val source: FoodSource = FoodSource.FATSECRET,
    val loggedAtEpochMs: Long,
)

@Immutable
data class CalorieGoalBreakdown(
    val bmrKcal: Double,
    val tdeeKcal: Double,
    val goalMode: CalorieGoalMode = CalorieGoalMode.MAINTAIN,
    val targetAdjustmentKcal: Int = 0,
    val customDailyGoalOverride: Int? = null,
    val activeCaloriesBurned: Double = 0.0,
    val consumedKcal: Double = 0.0,
    val proteinGoalGrams: Double = 0.0,
    val carbsGoalGrams: Double = 0.0,
    val fatGoalGrams: Double = 0.0,
    val consumedProteinGrams: Double = 0.0,
    val consumedCarbsGrams: Double = 0.0,
    val consumedFatGrams: Double = 0.0,
    val consumedFiberGrams: Double = 0.0,
    val consumedSugarGrams: Double = 0.0,
    val consumedSodiumMg: Double = 0.0,
    val consumedPotassiumMg: Double = 0.0,
) {
    val baseBudgetKcal: Double
        get() = (customDailyGoalOverride?.toDouble() ?: (tdeeKcal + targetAdjustmentKcal))
            .coerceAtLeast(MIN_DAILY_GOAL_KCAL)

    val totalGoalKcal: Double
        get() = (baseBudgetKcal + activeCaloriesBurned.coerceAtLeast(0.0))
            .coerceAtLeast(MIN_DAILY_GOAL_KCAL)

    val remainingKcal: Double
        get() = totalGoalKcal - consumedKcal

    val progressFraction: Float
        get() = if (totalGoalKcal <= 0.0) {
            0f
        } else {
            (consumedKcal / totalGoalKcal).toFloat().coerceIn(0f, 1.5f)
        }

    val netCaloriesKcal: Double
        get() = consumedKcal - activeCaloriesBurned.coerceAtLeast(0.0)

    companion object {
        const val MIN_DAILY_GOAL_KCAL = 1200.0
    }
}

@Immutable
data class NutritionDailySummary(
    val dateEpochDay: Long,
    val totalCaloriesKcal: Double,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val logCount: Int,
)

@Immutable
data class MacroSplit(
    val proteinPct: Int = 30,
    val carbsPct: Int = 40,
    val fatPct: Int = 30,
)
