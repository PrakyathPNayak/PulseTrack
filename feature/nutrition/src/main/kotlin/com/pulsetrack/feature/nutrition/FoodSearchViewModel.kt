package com.pulsetrack.feature.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FatSecretResult
import com.pulsetrack.feature.nutrition.data.FoodSearchFilter
import com.pulsetrack.feature.nutrition.data.NutritionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class FoodSearchViewModel @Inject constructor(
    private val repository: NutritionRepository,
    private val clock: Clock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val initialMealType: MealType = savedStateHandle.get<String>("mealType")
        ?.let { raw -> runCatching { MealType.valueOf(raw) }.getOrNull() }
        ?: MealType.SNACKS

    private val _uiState = MutableStateFlow(
        FoodSearchContentState(
            preferredMealType = initialMealType,
            apiStatus = repository.lastApiStatus.value,
        ),
    )
    val uiState: StateFlow<FoodSearchContentState> = _uiState.asStateFlow()

    private val _snackbarEvents = Channel<NutritionSnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<NutritionSnackbarEvent> = _snackbarEvents.receiveAsFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeFavoriteFoods().collect { favs ->
                val favIds = favs.map { it.foodId }.toImmutableSet()
                _uiState.update { state ->
                    state.copy(
                        favoriteIds = favIds,
                        results = state.results.map { food ->
                            food.copy(isFavorite = favIds.contains(food.foodId))
                        }.toImmutableList(),
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.lastApiStatus.collect { status ->
                _uiState.update { it.copy(apiStatus = status) }
            }
        }
        executeSearch(immediate = true)
    }

    fun onAction(action: FoodSearchAction) {
        when (action) {
            is FoodSearchAction.UpdateQuery -> {
                _uiState.update { it.copy(query = action.query, infoMessage = null) }
                if (!_uiState.value.isIdLookupMode) {
                    executeSearch(immediate = false)
                }
            }
            FoodSearchAction.ClearQuery -> {
                _uiState.update { it.copy(query = "", infoMessage = null) }
                if (!_uiState.value.isIdLookupMode) {
                    executeSearch(immediate = true)
                }
            }
            is FoodSearchAction.ToggleIdLookupMode -> {
                _uiState.update {
                    it.copy(
                        isIdLookupMode = action.enabled,
                        infoMessage = if (action.enabled) {
                            "Enter a FatSecret food ID (e.g. 33691) to query /rest/food/v5 directly."
                        } else {
                            null
                        },
                    )
                }
                if (!action.enabled) {
                    executeSearch(immediate = true)
                }
            }
            FoodSearchAction.SubmitSearchOrLookup -> {
                if (_uiState.value.isIdLookupMode) {
                    performIdLookup()
                } else {
                    executeSearch(immediate = true)
                }
            }
            is FoodSearchAction.SelectFilter -> {
                _uiState.update {
                    it.copy(
                        selectedFilter = action.filter,
                        isIdLookupMode = false,
                        infoMessage = null,
                    )
                }
                executeSearch(immediate = true)
            }
            is FoodSearchAction.SelectPreferredMeal -> {
                _uiState.update { it.copy(preferredMealType = action.mealType) }
            }
            is FoodSearchAction.ToggleFavorite -> toggleFavorite(action.food)
            is FoodSearchAction.SelectFood -> openFoodDetail(action.food)
            FoodSearchAction.RetryApi -> viewModelScope.launch {
                repository.resetApiStatus()
                if (_uiState.value.isIdLookupMode && _uiState.value.query.isNotBlank()) {
                    performIdLookup()
                } else {
                    executeSearch(immediate = true)
                }
            }
            is FoodSearchAction.IpCopied -> {
                _snackbarEvents.trySend(
                    NutritionSnackbarEvent.Info("Copied IP ${action.ip} to clipboard."),
                )
            }

            FoodSearchAction.DismissFoodDetail -> _uiState.update {
                it.copy(selectedFoodDetail = null)
            }
            is FoodSearchAction.SelectFoodDetailServing -> _uiState.update { state ->
                val sheet = state.selectedFoodDetail ?: return@update state
                val clamped = action.index.coerceIn(0, (sheet.food.servings.size - 1).coerceAtLeast(0))
                state.copy(selectedFoodDetail = sheet.copy(selectedServingIndex = clamped))
            }
            is FoodSearchAction.UpdateFoodDetailQuantity -> _uiState.update { state ->
                val sheet = state.selectedFoodDetail ?: return@update state
                val parsed = action.text.toDoubleOrNull()?.takeIf { it > 0.0 && it <= 50.0 }
                    ?: sheet.quantity
                state.copy(selectedFoodDetail = sheet.copy(quantityText = action.text, quantity = parsed))
            }
            is FoodSearchAction.StepFoodDetailQuantity -> _uiState.update { state ->
                val sheet = state.selectedFoodDetail ?: return@update state
                val next = (sheet.quantity + action.delta).coerceIn(0.25, 50.0)
                val formatted = if (next % 1.0 == 0.0) next.toInt().toString()
                else "%.2f".format(next).trimEnd('0').trimEnd('.')
                state.copy(selectedFoodDetail = sheet.copy(quantity = next, quantityText = formatted))
            }
            is FoodSearchAction.SelectFoodDetailMeal -> _uiState.update { state ->
                val sheet = state.selectedFoodDetail ?: return@update state
                state.copy(selectedFoodDetail = sheet.copy(mealType = action.mealType))
            }
            FoodSearchAction.ToggleFoodDetailFavorite -> toggleDetailFavorite()
            FoodSearchAction.ConfirmLogFoodDetail -> confirmLogDetail()

            FoodSearchAction.OpenCustomFood -> _uiState.update {
                it.copy(customFoodSheet = CustomFoodSheetState(mealType = it.preferredMealType))
            }
            FoodSearchAction.DismissCustomFood -> _uiState.update {
                it.copy(customFoodSheet = null)
            }
            is FoodSearchAction.UpdateCustomFood -> _uiState.update {
                it.copy(customFoodSheet = action.update.copy(errorMessage = null))
            }
            FoodSearchAction.SubmitCustomFood -> submitCustomFood()
        }
    }

    private fun executeSearch(immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) {
                delay(DEBOUNCE_MS)
            }
            val current = _uiState.value
            _uiState.update { it.copy(isSearching = true) }
            val result = repository.searchFoods(
                query = current.query,
                filter = current.selectedFilter,
            )
            val favIds = _uiState.value.favoriteIds
            val mergedItems = result.items.map { item ->
                if (favIds.contains(item.foodId)) item.copy(isFavorite = true) else item
            }
            _uiState.update {
                it.copy(
                    isSearching = false,
                    results = mergedItems.toImmutableList(),
                    apiStatus = result.apiStatus,
                    isLiveResult = result.isLiveResult,
                )
            }
        }
    }

    private fun performIdLookup() {
        val foodId = _uiState.value.query.trim()
        if (foodId.isEmpty()) {
            _uiState.update { it.copy(infoMessage = "Enter a FatSecret food ID such as 33691.") }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, infoMessage = null) }
            when (val result = repository.lookupFoodById(foodId)) {
                is FatSecretResult.Success -> {
                    val food = result.data
                    val defaultIdx = food.servings.indexOfFirst { it.isDefault }.coerceAtLeast(0)
                    _uiState.update { state ->
                        state.copy(
                            isSearching = false,
                            results = listOf(food).toImmutableList(),
                            apiStatus = FatSecretApiStatus.Live(),
                            isLiveResult = true,
                            infoMessage = "Loaded food #$foodId live from FatSecret v5.",
                            selectedFoodDetail = FoodDetailSheetState(
                                food = food,
                                selectedServingIndex = defaultIdx,
                                mealType = state.preferredMealType,
                                isFavorite = state.favoriteIds.contains(food.foodId) || food.isFavorite,
                                statusNote = "Loaded live from FatSecret v5 and cached offline.",
                            ),
                        )
                    }
                }
                is FatSecretResult.IpNotAllowlisted -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.IpNotAllowlisted(result.detectedIp, result.message),
                            infoMessage = "IP blocked by FatSecret allowlist. Copy your IP from the banner above.",
                        )
                    }
                }
                FatSecretResult.NotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.NotConfigured,
                            infoMessage = "Configure FatSecret credentials or a proxy URL in Nutrition Settings.",
                        )
                    }
                }
                is FatSecretResult.InvalidCredentials -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.InvalidCredentials(result.message),
                            infoMessage = result.message,
                        )
                    }
                }
                is FatSecretResult.RateLimited -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.RateLimited(result.message),
                            infoMessage = result.message,
                        )
                    }
                }
                is FatSecretResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.Offline(result.message),
                            infoMessage = result.message,
                        )
                    }
                }
                is FatSecretResult.ApiError -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            apiStatus = FatSecretApiStatus.Error(result.message),
                            infoMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    private fun openFoodDetail(food: FoodItem) {
        val defaultIdx = food.servings.indexOfFirst { it.isDefault }.coerceAtLeast(0)
        val shouldFetchLiveDetail = food.source == com.pulsetrack.core.model.FoodSource.FATSECRET
        _uiState.update { state ->
            state.copy(
                selectedFoodDetail = FoodDetailSheetState(
                    food = food,
                    selectedServingIndex = defaultIdx,
                    mealType = state.preferredMealType,
                    isFavorite = state.favoriteIds.contains(food.foodId) || food.isFavorite,
                    isLoadingDetail = shouldFetchLiveDetail,
                ),
            )
        }
        if (!shouldFetchLiveDetail) return

        viewModelScope.launch {
            when (val result = repository.fetchFoodDetail(food)) {
                is FatSecretResult.Success -> {
                    val detailed = result.data
                    val detailDefaultIdx = detailed.servings.indexOfFirst { it.isDefault }.coerceAtLeast(0)
                    _uiState.update { state ->
                        val active = state.selectedFoodDetail ?: return@update state
                        if (active.food.foodId != food.foodId) return@update state
                        state.copy(
                            selectedFoodDetail = active.copy(
                                food = detailed,
                                selectedServingIndex = detailDefaultIdx,
                                isLoadingDetail = false,
                                isFavorite = state.favoriteIds.contains(detailed.foodId) || detailed.isFavorite,
                            ),
                        )
                    }
                }
                else -> {
                    val note = when (result) {
                        is FatSecretResult.IpNotAllowlisted ->
                            "Showing cached preview (FatSecret IP ${result.detectedIp ?: ""} not allowlisted)."
                        is FatSecretResult.NetworkError ->
                            "Offline — showing cached serving details."
                        else ->
                            "Showing cached serving details."
                    }
                    _uiState.update { state ->
                        val active = state.selectedFoodDetail ?: return@update state
                        if (active.food.foodId != food.foodId) return@update state
                        state.copy(
                            selectedFoodDetail = active.copy(
                                isLoadingDetail = false,
                                statusNote = note,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun toggleFavorite(food: FoodItem) {
        viewModelScope.launch {
            repository.toggleFavorite(food)
        }
    }

    private fun toggleDetailFavorite() {
        val sheet = _uiState.value.selectedFoodDetail ?: return
        viewModelScope.launch {
            val next = repository.toggleFavorite(sheet.food)
            _uiState.update { state ->
                val active = state.selectedFoodDetail ?: return@update state
                state.copy(
                    selectedFoodDetail = active.copy(
                        isFavorite = next,
                        food = active.food.copy(isFavorite = next),
                    ),
                )
            }
        }
    }

    private fun confirmLogDetail() {
        val sheet = _uiState.value.selectedFoodDetail ?: return
        val serving = sheet.selectedServing ?: return
        val qty = sheet.quantityText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: sheet.quantity
        viewModelScope.launch {
            repository.logFood(
                food = sheet.food,
                serving = serving,
                servingsCount = qty,
                mealType = sheet.mealType,
                loggedAtEpochMs = clock.currentTimeMs(),
            )
            _uiState.update { it.copy(selectedFoodDetail = null) }
            _snackbarEvents.trySend(
                NutritionSnackbarEvent.Info(
                    "Added ${sheet.food.name} to ${sheet.mealType.displayName}.",
                ),
            )
        }
    }

    private fun submitCustomFood() {
        val sheet = _uiState.value.customFoodSheet ?: return
        val cleanName = sheet.name.trim()
        if (cleanName.isEmpty()) {
            _uiState.update { it.copy(customFoodSheet = sheet.copy(errorMessage = "Food name is required.")) }
            return
        }
        val calories = sheet.caloriesText.trim().toDoubleOrNull()
        if (calories == null || calories < 0.0 || calories > 15_000.0) {
            _uiState.update {
                it.copy(customFoodSheet = sheet.copy(errorMessage = "Enter valid calories (0–15,000)."))
            }
            return
        }
        val nutrition = NutritionFacts(
            caloriesKcal = calories,
            proteinGrams = sheet.proteinText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            carbsGrams = sheet.carbsText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            fatGrams = sheet.fatText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            fiberGrams = sheet.fiberText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            sugarGrams = sheet.sugarText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            sodiumMg = sheet.sodiumText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
        )
        viewModelScope.launch {
            val saved = repository.saveCustomFood(
                name = cleanName,
                brandName = sheet.brandName.trim().takeIf { it.isNotBlank() },
                servingDescription = sheet.servingDescription.trim().ifBlank { "1 serving" },
                metricAmount = sheet.metricAmountText.trim().toDoubleOrNull()?.takeIf { it > 0.0 },
                metricUnit = sheet.metricUnit,
                nutrition = nutrition,
            )
            if (sheet.logImmediately) {
                saved.servings.firstOrNull()?.let { serving ->
                    repository.logFood(
                        food = saved,
                        serving = serving,
                        servingsCount = 1.0,
                        mealType = sheet.mealType,
                        loggedAtEpochMs = clock.currentTimeMs(),
                    )
                }
            }
            _uiState.update { it.copy(customFoodSheet = null) }
            executeSearch(immediate = true)
            _snackbarEvents.trySend(
                NutritionSnackbarEvent.Info("Saved custom food $cleanName."),
            )
        }
    }

    companion object {
        private const val DEBOUNCE_MS = 300L
    }
}
