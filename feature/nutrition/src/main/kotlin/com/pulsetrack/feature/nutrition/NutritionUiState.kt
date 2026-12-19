package com.pulsetrack.feature.nutrition

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionDailySummary
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FoodSearchFilter
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

@Immutable
data class MealSectionUiModel(
    val mealType: MealType,
    val logs: ImmutableList<NutritionLog> = persistentListOf(),
    val totalCaloriesKcal: Double = 0.0,
    val proteinGrams: Double = 0.0,
    val carbsGrams: Double = 0.0,
    val fatGrams: Double = 0.0,
)

@Immutable
data class FoodDetailSheetState(
    val food: FoodItem,
    val selectedServingIndex: Int = 0,
    val quantityText: String = "1",
    val quantity: Double = 1.0,
    val mealType: MealType = MealType.SNACKS,
    val isFavorite: Boolean = food.isFavorite,
    val isLoadingDetail: Boolean = false,
    val statusNote: String? = null,
) {
    val selectedServing: FoodServing?
        get() = food.servings.getOrNull(selectedServingIndex) ?: food.servings.firstOrNull()

    val scaledNutrition: NutritionFacts
        get() = selectedServing?.nutrition?.scale(quantity) ?: NutritionFacts()
}

@Immutable
data class QuickAddSheetState(
    val name: String = "",
    val caloriesText: String = "",
    val proteinText: String = "",
    val carbsText: String = "",
    val fatText: String = "",
    val mealType: MealType = MealType.SNACKS,
    val errorMessage: String? = null,
)

@Immutable
data class CustomFoodSheetState(
    val name: String = "",
    val brandName: String = "",
    val servingDescription: String = "1 serving",
    val metricAmountText: String = "",
    val metricUnit: String = "g",
    val caloriesText: String = "",
    val proteinText: String = "",
    val carbsText: String = "",
    val fatText: String = "",
    val fiberText: String = "",
    val sugarText: String = "",
    val sodiumText: String = "",
    val mealType: MealType = MealType.SNACKS,
    val logImmediately: Boolean = true,
    val errorMessage: String? = null,
)

@Immutable
data class EditNutritionLogState(
    val log: NutritionLog,
    val servingsCountText: String,
    val servingsCount: Double,
    val mealType: MealType,
    val errorMessage: String? = null,
) {
    val previewNutrition: NutritionFacts
        get() {
            val baseFactor = if (log.servingsCount > 0.0) log.servingsCount else 1.0
            return log.nutrition.scale(servingsCount / baseFactor)
        }
}

@Immutable
data class IdLookupDialogState(
    val foodIdText: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class NutritionSettingsSheetState(
    val goalMode: CalorieGoalMode = CalorieGoalMode.MAINTAIN,
    val customCalorieOverrideText: String = "",
    val proteinPct: Int = 30,
    val carbsPct: Int = 40,
    val fatPct: Int = 30,
    val fatSecretClientId: String = "",
    val fatSecretClientSecret: String = "",
    val fatSecretProxyBaseUrl: String = "",
    val hasBuildConfigCredentials: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class NutritionContentState(
    val selectedEpochDay: Long,
    val todayEpochDay: Long,
    val dateLabel: String,
    val isToday: Boolean,
    val breakdown: CalorieGoalBreakdown,
    val macroSplit: MacroSplit,
    val mealSections: ImmutableList<MealSectionUiModel> = persistentListOf(),
    val weeklySummaries: ImmutableList<NutritionDailySummary> = persistentListOf(),
    val weeklyAverageKcal: Double = 0.0,
    val apiStatus: FatSecretApiStatus = FatSecretApiStatus.Ready,
    val quickAddSheet: QuickAddSheetState? = null,
    val customFoodSheet: CustomFoodSheetState? = null,
    val editingLogSheet: EditNutritionLogState? = null,
    val foodDetailSheet: FoodDetailSheetState? = null,
    val idLookupDialog: IdLookupDialogState? = null,
    val settingsSheet: NutritionSettingsSheetState? = null,
)

@Immutable
data class FoodSearchContentState(
    val query: String = "",
    val isIdLookupMode: Boolean = false,
    val selectedFilter: FoodSearchFilter = FoodSearchFilter.ALL,
    val preferredMealType: MealType = MealType.SNACKS,
    val isSearching: Boolean = false,
    val results: ImmutableList<FoodItem> = persistentListOf(),
    val favoriteIds: ImmutableSet<String> = persistentSetOf(),
    val apiStatus: FatSecretApiStatus = FatSecretApiStatus.Ready,
    val infoMessage: String? = null,
    val isLiveResult: Boolean = false,
    val selectedFoodDetail: FoodDetailSheetState? = null,
    val customFoodSheet: CustomFoodSheetState? = null,
)

sealed interface NutritionAction {
    data object PreviousDay : NutritionAction
    data object NextDay : NutritionAction
    data object GoToToday : NutritionAction
    data object Retry : NutritionAction
    data object RetryApiConnection : NutritionAction

    data class OpenSearch(val mealType: MealType? = null) : NutritionAction
    data object OpenIdLookup : NutritionAction
    data object DismissIdLookup : NutritionAction
    data class UpdateIdLookupText(val value: String) : NutritionAction
    data object SubmitIdLookup : NutritionAction

    data class OpenQuickAdd(val mealType: MealType = MealType.SNACKS) : NutritionAction
    data object DismissQuickAdd : NutritionAction
    data class UpdateQuickAdd(val update: QuickAddSheetState) : NutritionAction
    data object SubmitQuickAdd : NutritionAction

    data class OpenCustomFood(val mealType: MealType = MealType.SNACKS) : NutritionAction
    data object DismissCustomFood : NutritionAction
    data class UpdateCustomFood(val update: CustomFoodSheetState) : NutritionAction
    data object SubmitCustomFood : NutritionAction

    data class OpenEditLog(val log: NutritionLog) : NutritionAction
    data object DismissEditLog : NutritionAction
    data class UpdateEditLog(val servingsText: String? = null, val mealType: MealType? = null) : NutritionAction
    data object SubmitEditLog : NutritionAction

    data class DeleteLog(val log: NutritionLog) : NutritionAction
    data class UndoDeleteLog(val log: NutritionLog) : NutritionAction

    data object DismissFoodDetail : NutritionAction
    data class SelectFoodDetailServing(val index: Int) : NutritionAction
    data class UpdateFoodDetailQuantity(val text: String) : NutritionAction
    data class StepFoodDetailQuantity(val delta: Double) : NutritionAction
    data class SelectFoodDetailMeal(val mealType: MealType) : NutritionAction
    data object ToggleFoodDetailFavorite : NutritionAction
    data object ConfirmLogFoodDetail : NutritionAction

    data object OpenSettings : NutritionAction
    data object DismissSettings : NutritionAction
    data class UpdateSettings(val update: NutritionSettingsSheetState) : NutritionAction
    data object SubmitSettings : NutritionAction
    data class IpCopied(val ip: String) : NutritionAction
}

sealed interface FoodSearchAction {
    data class UpdateQuery(val query: String) : FoodSearchAction
    data object ClearQuery : FoodSearchAction
    data class ToggleIdLookupMode(val enabled: Boolean) : FoodSearchAction
    data object SubmitSearchOrLookup : FoodSearchAction
    data class SelectFilter(val filter: FoodSearchFilter) : FoodSearchAction
    data class SelectPreferredMeal(val mealType: MealType) : FoodSearchAction
    data class ToggleFavorite(val food: FoodItem) : FoodSearchAction
    data class SelectFood(val food: FoodItem) : FoodSearchAction
    data object RetryApi : FoodSearchAction
    data class IpCopied(val ip: String) : FoodSearchAction

    data object DismissFoodDetail : FoodSearchAction
    data class SelectFoodDetailServing(val index: Int) : FoodSearchAction
    data class UpdateFoodDetailQuantity(val text: String) : FoodSearchAction
    data class StepFoodDetailQuantity(val delta: Double) : FoodSearchAction
    data class SelectFoodDetailMeal(val mealType: MealType) : FoodSearchAction
    data object ToggleFoodDetailFavorite : FoodSearchAction
    data object ConfirmLogFoodDetail : FoodSearchAction

    data object OpenCustomFood : FoodSearchAction
    data object DismissCustomFood : FoodSearchAction
    data class UpdateCustomFood(val update: CustomFoodSheetState) : FoodSearchAction
    data object SubmitCustomFood : FoodSearchAction
}

sealed interface NutritionSnackbarEvent {
    data class LogDeleted(val deletedLog: NutritionLog, val message: String) : NutritionSnackbarEvent
    data class Info(val message: String) : NutritionSnackbarEvent
}
