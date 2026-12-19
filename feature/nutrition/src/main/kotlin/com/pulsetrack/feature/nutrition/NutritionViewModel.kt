package com.pulsetrack.feature.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.biometrics.NutritionCalculator
import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import com.pulsetrack.feature.nutrition.data.FatSecretBuildConfigCredentials
import com.pulsetrack.feature.nutrition.data.FatSecretResult
import com.pulsetrack.feature.nutrition.data.NutritionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class NutritionLocalState(
    val quickAddSheet: QuickAddSheetState? = null,
    val customFoodSheet: CustomFoodSheetState? = null,
    val editingLogSheet: EditNutritionLogState? = null,
    val foodDetailSheet: FoodDetailSheetState? = null,
    val idLookupDialog: IdLookupDialogState? = null,
    val settingsSheet: NutritionSettingsSheetState? = null,
)

private data class NutritionDataBundle(
    val profile: UserProfile,
    val preferences: UserPreferences,
    val dayLogs: List<NutritionLog>,
    val weekLogs: List<NutritionLog>,
    val activeCaloriesBurned: Double,
    val apiStatus: FatSecretApiStatus,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NutritionViewModel @Inject constructor(
    private val repository: NutritionRepository,
    private val preferencesRepository: NutritionPreferencesRepository,
    private val contextRepository: NutritionContextRepository,
    private val buildConfigCredentials: FatSecretBuildConfigCredentials,
    private val clock: Clock,
) : ViewModel() {

    private val zoneId: ZoneId = ZoneId.systemDefault()
    private val selectedEpochDay = MutableStateFlow(todayEpochDay())
    private val retryTrigger = MutableStateFlow(0)
    private val localState = MutableStateFlow(NutritionLocalState())

    private val _snackbarEvents = Channel<NutritionSnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<NutritionSnackbarEvent> = _snackbarEvents.receiveAsFlow()

    val uiState: StateFlow<UiState<NutritionContentState>> = combine(
        selectedEpochDay,
        retryTrigger,
    ) { epochDay, _ -> epochDay }
        .flatMapLatest { epochDay ->
            val todayDay = todayEpochDay()
            val (dayStartMs, dayEndMs) = epochDayRange(epochDay)
            val weekStartMs = LocalDate.ofEpochDay(epochDay - 6L)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()

            val dayBundleFlow = combine(
                contextRepository.observeProfile(),
                preferencesRepository.preferences,
                repository.observeLogsForDay(epochDay, zoneId),
                repository.observeLogsInRange(weekStartMs, dayEndMs),
                contextRepository.observeSessionsInRange(dayStartMs, dayEndMs),
            ) { profile, prefs, dayLogs, weekLogs, sessions ->
                val activeBurned = sessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
                NutritionDataBundle(
                    profile = profile ?: UserProfile(),
                    preferences = prefs,
                    dayLogs = dayLogs,
                    weekLogs = weekLogs,
                    activeCaloriesBurned = activeBurned,
                    apiStatus = FatSecretApiStatus.Ready,
                )
            }

            combine(
                dayBundleFlow,
                repository.lastApiStatus,
                localState,
            ) { bundle, apiStatus, locals ->
                val prefs = bundle.preferences
                val macroSplit = MacroSplit(
                    proteinPct = prefs.macroProteinPct,
                    carbsPct = prefs.macroCarbsPct,
                    fatPct = prefs.macroFatPct,
                )
                val breakdown = NutritionCalculator.calculateDailyGoal(
                    profile = bundle.profile,
                    goalMode = prefs.calorieGoalMode,
                    activeCaloriesBurned = bundle.activeCaloriesBurned,
                    logs = bundle.dayLogs,
                    activityMultiplier = bundle.profile.activityMultiplier,
                    customDailyGoalOverride = prefs.customDailyCalorieGoal,
                    macroSplit = macroSplit,
                )
                val mealSections = buildMealSections(bundle.dayLogs)
                val weeklySummaries = NutritionCalculator.buildDailySummaries(
                    logs = bundle.weekLogs,
                    zoneId = zoneId,
                    days = 7,
                    todayEpochDay = epochDay,
                )
                val loggedDays = weeklySummaries.filter { it.logCount > 0 }
                val weeklyAvg = if (loggedDays.isEmpty()) {
                    0.0
                } else {
                    loggedDays.sumOf { it.totalCaloriesKcal } / loggedDays.size.toDouble()
                }

                UiState.Success(
                    NutritionContentState(
                        selectedEpochDay = epochDay,
                        todayEpochDay = todayDay,
                        dateLabel = NutritionFormatters.formatDateLabel(epochDay, todayDay),
                        isToday = epochDay == todayDay,
                        breakdown = breakdown,
                        macroSplit = macroSplit,
                        mealSections = mealSections.toImmutableList(),
                        weeklySummaries = weeklySummaries.toImmutableList(),
                        weeklyAverageKcal = weeklyAvg,
                        apiStatus = apiStatus,
                        quickAddSheet = locals.quickAddSheet,
                        customFoodSheet = locals.customFoodSheet,
                        editingLogSheet = locals.editingLogSheet,
                        foodDetailSheet = locals.foodDetailSheet,
                        idLookupDialog = locals.idLookupDialog,
                        settingsSheet = locals.settingsSheet,
                    ),
                ) as UiState<NutritionContentState>
            }.catch { error ->
                emit(
                    UiState.Error(
                        message = error.message ?: "Unable to load nutrition data.",
                        retryable = true,
                    ),
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState.Loading,
        )

    fun onAction(action: NutritionAction) {
        when (action) {
            NutritionAction.PreviousDay -> selectedEpochDay.update { it - 1L }
            NutritionAction.NextDay -> selectedEpochDay.update { current ->
                (current + 1L).coerceAtMost(todayEpochDay() + 1L)
            }
            NutritionAction.GoToToday -> selectedEpochDay.value = todayEpochDay()
            NutritionAction.Retry -> retryTrigger.update { it + 1 }
            NutritionAction.RetryApiConnection -> viewModelScope.launch {
                repository.resetApiStatus()
                _snackbarEvents.trySend(NutritionSnackbarEvent.Info("FatSecret connection reset. Ready to retry."))
            }

            is NutritionAction.OpenSearch -> Unit // Handled at route layer.

            NutritionAction.OpenIdLookup -> localState.update {
                it.copy(idLookupDialog = IdLookupDialogState())
            }
            NutritionAction.DismissIdLookup -> localState.update {
                it.copy(idLookupDialog = null)
            }
            is NutritionAction.UpdateIdLookupText -> localState.update {
                it.copy(
                    idLookupDialog = it.idLookupDialog?.copy(
                        foodIdText = action.value,
                        errorMessage = null,
                    ),
                )
            }
            NutritionAction.SubmitIdLookup -> submitIdLookup()

            is NutritionAction.OpenQuickAdd -> localState.update {
                it.copy(quickAddSheet = QuickAddSheetState(mealType = action.mealType))
            }
            NutritionAction.DismissQuickAdd -> localState.update {
                it.copy(quickAddSheet = null)
            }
            is NutritionAction.UpdateQuickAdd -> localState.update {
                it.copy(quickAddSheet = action.update.copy(errorMessage = null))
            }
            NutritionAction.SubmitQuickAdd -> submitQuickAdd()

            is NutritionAction.OpenCustomFood -> localState.update {
                it.copy(customFoodSheet = CustomFoodSheetState(mealType = action.mealType))
            }
            NutritionAction.DismissCustomFood -> localState.update {
                it.copy(customFoodSheet = null)
            }
            is NutritionAction.UpdateCustomFood -> localState.update {
                it.copy(customFoodSheet = action.update.copy(errorMessage = null))
            }
            NutritionAction.SubmitCustomFood -> submitCustomFood()

            is NutritionAction.OpenEditLog -> localState.update {
                it.copy(
                    editingLogSheet = EditNutritionLogState(
                        log = action.log,
                        servingsCountText = trimDecimal(action.log.servingsCount),
                        servingsCount = action.log.servingsCount,
                        mealType = action.log.mealType,
                    ),
                )
            }
            NutritionAction.DismissEditLog -> localState.update {
                it.copy(editingLogSheet = null)
            }
            is NutritionAction.UpdateEditLog -> localState.update { current ->
                val sheet = current.editingLogSheet ?: return@update current
                val nextText = action.servingsText ?: sheet.servingsCountText
                val parsed = nextText.toDoubleOrNull()?.takeIf { it > 0.0 && it <= 50.0 }
                    ?: sheet.servingsCount
                current.copy(
                    editingLogSheet = sheet.copy(
                        servingsCountText = nextText,
                        servingsCount = parsed,
                        mealType = action.mealType ?: sheet.mealType,
                        errorMessage = null,
                    ),
                )
            }
            NutritionAction.SubmitEditLog -> submitEditLog()

            is NutritionAction.DeleteLog -> deleteLog(action.log)
            is NutritionAction.UndoDeleteLog -> viewModelScope.launch {
                repository.restoreLog(action.log)
            }

            NutritionAction.DismissFoodDetail -> localState.update {
                it.copy(foodDetailSheet = null)
            }
            is NutritionAction.SelectFoodDetailServing -> localState.update {
                val sheet = it.foodDetailSheet ?: return@update it
                it.copy(
                    foodDetailSheet = sheet.copy(
                        selectedServingIndex = action.index.coerceIn(0, (sheet.food.servings.size - 1).coerceAtLeast(0)),
                    ),
                )
            }
            is NutritionAction.UpdateFoodDetailQuantity -> localState.update {
                val sheet = it.foodDetailSheet ?: return@update it
                val parsed = action.text.toDoubleOrNull()?.takeIf { q -> q > 0.0 && q <= 50.0 }
                    ?: sheet.quantity
                it.copy(foodDetailSheet = sheet.copy(quantityText = action.text, quantity = parsed))
            }
            is NutritionAction.StepFoodDetailQuantity -> localState.update {
                val sheet = it.foodDetailSheet ?: return@update it
                val next = (sheet.quantity + action.delta).coerceIn(0.25, 50.0)
                it.copy(
                    foodDetailSheet = sheet.copy(
                        quantity = next,
                        quantityText = trimDecimal(next),
                    ),
                )
            }
            is NutritionAction.SelectFoodDetailMeal -> localState.update {
                val sheet = it.foodDetailSheet ?: return@update it
                it.copy(foodDetailSheet = sheet.copy(mealType = action.mealType))
            }
            NutritionAction.ToggleFoodDetailFavorite -> toggleFoodDetailFavorite()
            NutritionAction.ConfirmLogFoodDetail -> confirmLogFoodDetail()

            NutritionAction.OpenSettings -> openSettings()
            NutritionAction.DismissSettings -> localState.update {
                it.copy(settingsSheet = null)
            }
            is NutritionAction.UpdateSettings -> localState.update {
                it.copy(settingsSheet = action.update.copy(errorMessage = null))
            }
            NutritionAction.SubmitSettings -> submitSettings()
            is NutritionAction.IpCopied -> {
                _snackbarEvents.trySend(
                    NutritionSnackbarEvent.Info("Copied IP ${action.ip} to clipboard."),
                )
            }
        }
    }

    private fun submitIdLookup() {
        val dialog = localState.value.idLookupDialog ?: return
        val cleanId = dialog.foodIdText.trim()
        if (cleanId.isEmpty()) {
            localState.update {
                it.copy(idLookupDialog = dialog.copy(errorMessage = "Enter a FatSecret food ID (e.g. 33691)."))
            }
            return
        }
        localState.update { it.copy(idLookupDialog = dialog.copy(isLoading = true, errorMessage = null)) }
        viewModelScope.launch {
            when (val result = repository.lookupFoodById(cleanId)) {
                is FatSecretResult.Success -> {
                    val food = result.data
                    val defaultIndex = food.servings.indexOfFirst { it.isDefault }.coerceAtLeast(0)
                    localState.update {
                        it.copy(
                            idLookupDialog = null,
                            foodDetailSheet = FoodDetailSheetState(
                                food = food,
                                selectedServingIndex = defaultIndex,
                                mealType = inferCurrentMealType(),
                                isFavorite = food.isFavorite,
                                statusNote = "Loaded live from FatSecret v5 and cached offline.",
                            ),
                        )
                    }
                }
                is FatSecretResult.IpNotAllowlisted -> {
                    val ipLabel = result.detectedIp?.let { " ($it)" }.orEmpty()
                    localState.update {
                        it.copy(
                            idLookupDialog = dialog.copy(
                                isLoading = false,
                                errorMessage = "IP not allowlisted in FatSecret$ipLabel. Copy IP from the banner and whitelist it, or configure a proxy.",
                            ),
                        )
                    }
                }
                FatSecretResult.NotConfigured -> {
                    localState.update {
                        it.copy(
                            idLookupDialog = dialog.copy(
                                isLoading = false,
                                errorMessage = "Add FatSecret API credentials or a proxy URL in Nutrition Settings.",
                            ),
                        )
                    }
                }
                is FatSecretResult.InvalidCredentials -> {
                    localState.update {
                        it.copy(idLookupDialog = dialog.copy(isLoading = false, errorMessage = result.message))
                    }
                }
                is FatSecretResult.RateLimited -> {
                    localState.update {
                        it.copy(idLookupDialog = dialog.copy(isLoading = false, errorMessage = result.message))
                    }
                }
                is FatSecretResult.NetworkError -> {
                    localState.update {
                        it.copy(idLookupDialog = dialog.copy(isLoading = false, errorMessage = result.message))
                    }
                }
                is FatSecretResult.ApiError -> {
                    localState.update {
                        it.copy(idLookupDialog = dialog.copy(isLoading = false, errorMessage = result.message))
                    }
                }
            }
        }
    }

    private fun submitQuickAdd() {
        val sheet = localState.value.quickAddSheet ?: return
        val calories = sheet.caloriesText.trim().toDoubleOrNull()
        if (calories == null || calories <= 0.0 || calories > 15_000.0) {
            localState.update {
                it.copy(quickAddSheet = sheet.copy(errorMessage = "Enter valid calories between 1 and 15,000."))
            }
            return
        }
        val protein = sheet.proteinText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val carbs = sheet.carbsText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val fat = sheet.fatText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val logName = sheet.name.trim().ifBlank { "Quick Add (${sheet.mealType.displayName})" }
        val logTime = timestampForSelectedDay()

        viewModelScope.launch {
            repository.quickAddCalories(
                name = logName,
                caloriesKcal = calories,
                proteinGrams = protein,
                carbsGrams = carbs,
                fatGrams = fat,
                mealType = sheet.mealType,
                loggedAtEpochMs = logTime,
            )
            localState.update { it.copy(quickAddSheet = null) }
            _snackbarEvents.trySend(
                NutritionSnackbarEvent.Info(
                    "Added ${NutritionFormatters.formatKcal(calories)} kcal to ${sheet.mealType.displayName}.",
                ),
            )
        }
    }

    private fun submitCustomFood() {
        val sheet = localState.value.customFoodSheet ?: return
        val cleanName = sheet.name.trim()
        if (cleanName.isEmpty()) {
            localState.update {
                it.copy(customFoodSheet = sheet.copy(errorMessage = "Food name is required."))
            }
            return
        }
        val calories = sheet.caloriesText.trim().toDoubleOrNull()
        if (calories == null || calories < 0.0 || calories > 15_000.0) {
            localState.update {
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
        val metricAmount = sheet.metricAmountText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
        val logTime = timestampForSelectedDay()

        viewModelScope.launch {
            val saved: FoodItem = repository.saveCustomFood(
                name = cleanName,
                brandName = sheet.brandName.trim().takeIf { it.isNotBlank() },
                servingDescription = sheet.servingDescription.trim().ifBlank { "1 serving" },
                metricAmount = metricAmount,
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
                        loggedAtEpochMs = logTime,
                    )
                }
            }
            localState.update { it.copy(customFoodSheet = null) }
            val msg = if (sheet.logImmediately) {
                "Saved & logged $cleanName."
            } else {
                "Saved custom food $cleanName."
            }
            _snackbarEvents.trySend(NutritionSnackbarEvent.Info(msg))
        }
    }

    private fun submitEditLog() {
        val sheet = localState.value.editingLogSheet ?: return
        val newServings = sheet.servingsCountText.trim().toDoubleOrNull()
        if (newServings == null || newServings <= 0.0 || newServings > 50.0) {
            localState.update {
                it.copy(editingLogSheet = sheet.copy(errorMessage = "Servings must be between 0.1 and 50."))
            }
            return
        }
        val baseFactor = if (sheet.log.servingsCount > 0.0) sheet.log.servingsCount else 1.0
        val updatedLog = sheet.log.copy(
            servingsCount = newServings,
            mealType = sheet.mealType,
            nutrition = sheet.log.nutrition.scale(newServings / baseFactor),
        )
        viewModelScope.launch {
            repository.updateLog(updatedLog)
            localState.update { it.copy(editingLogSheet = null) }
            _snackbarEvents.trySend(NutritionSnackbarEvent.Info("Updated ${updatedLog.foodName}."))
        }
    }

    private fun deleteLog(log: NutritionLog) {
        viewModelScope.launch {
            repository.deleteLog(log.id)
            _snackbarEvents.trySend(
                NutritionSnackbarEvent.LogDeleted(
                    deletedLog = log,
                    message = "Removed ${log.foodName} (${NutritionFormatters.formatKcal(log.nutrition.caloriesKcal)} kcal)",
                ),
            )
        }
    }

    private fun toggleFoodDetailFavorite() {
        val sheet = localState.value.foodDetailSheet ?: return
        viewModelScope.launch {
            val next = repository.toggleFavorite(sheet.food)
            localState.update { current ->
                current.copy(
                    foodDetailSheet = current.foodDetailSheet?.copy(
                        isFavorite = next,
                        food = current.foodDetailSheet.food.copy(isFavorite = next),
                    ),
                )
            }
        }
    }

    private fun confirmLogFoodDetail() {
        val sheet = localState.value.foodDetailSheet ?: return
        val serving = sheet.selectedServing ?: return
        val qty = sheet.quantityText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: sheet.quantity
        val logTime = timestampForSelectedDay()
        viewModelScope.launch {
            repository.logFood(
                food = sheet.food,
                serving = serving,
                servingsCount = qty,
                mealType = sheet.mealType,
                loggedAtEpochMs = logTime,
            )
            localState.update { it.copy(foodDetailSheet = null) }
            _snackbarEvents.trySend(
                NutritionSnackbarEvent.Info(
                    "Logged ${sheet.food.name} to ${sheet.mealType.displayName}.",
                ),
            )
        }
    }

    private fun openSettings() {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            localState.update {
                it.copy(
                    settingsSheet = NutritionSettingsSheetState(
                        goalMode = prefs.calorieGoalMode,
                        customCalorieOverrideText = prefs.customDailyCalorieGoal?.toString().orEmpty(),
                        proteinPct = prefs.macroProteinPct,
                        carbsPct = prefs.macroCarbsPct,
                        fatPct = prefs.macroFatPct,
                        fatSecretClientId = prefs.fatSecretClientId,
                        fatSecretClientSecret = prefs.fatSecretClientSecret,
                        fatSecretProxyBaseUrl = prefs.fatSecretProxyBaseUrl,
                        hasBuildConfigCredentials = buildConfigCredentials.clientId.isNotBlank() &&
                            buildConfigCredentials.clientSecret.isNotBlank(),
                    ),
                )
            }
        }
    }

    private fun submitSettings() {
        val sheet = localState.value.settingsSheet ?: return
        val customOverride = if (sheet.customCalorieOverrideText.isBlank()) {
            null
        } else {
            val parsed = sheet.customCalorieOverrideText.trim().toIntOrNull()
            if (parsed == null || parsed !in 1200..10_000) {
                localState.update {
                    it.copy(settingsSheet = sheet.copy(errorMessage = "Custom calorie goal must be 1,200–10,000 kcal."))
                }
                return
            }
            parsed
        }
        val pctSum = sheet.proteinPct + sheet.carbsPct + sheet.fatPct
        if (pctSum != 100) {
            localState.update {
                it.copy(settingsSheet = sheet.copy(errorMessage = "Macro percentages must total 100% (currently $pctSum%)."))
            }
            return
        }
        val cleanProxy = sheet.fatSecretProxyBaseUrl.trim()
        if (cleanProxy.isNotEmpty() &&
            !cleanProxy.startsWith("https://") &&
            !cleanProxy.startsWith("http://")
        ) {
            localState.update {
                it.copy(settingsSheet = sheet.copy(errorMessage = "Proxy URL must start with https:// or http://."))
            }
            return
        }

        viewModelScope.launch {
            preferencesRepository.setCalorieGoalMode(sheet.goalMode)
            preferencesRepository.setCustomDailyCalorieGoal(customOverride)
            preferencesRepository.setMacroSplit(sheet.proteinPct, sheet.carbsPct, sheet.fatPct)
            preferencesRepository.setFatSecretCredentials(
                clientId = sheet.fatSecretClientId,
                clientSecret = sheet.fatSecretClientSecret,
                proxyBaseUrl = cleanProxy,
            )
            repository.resetApiStatus()
            localState.update { it.copy(settingsSheet = null) }
            _snackbarEvents.trySend(NutritionSnackbarEvent.Info("Nutrition settings saved."))
        }
    }

    private fun buildMealSections(logs: List<NutritionLog>): List<MealSectionUiModel> {
        val grouped = logs.groupBy { it.mealType }
        return MealType.entries
            .sortedBy { it.sortOrder }
            .map { mealType ->
                val mealLogs = grouped[mealType].orEmpty().sortedByDescending { it.loggedAtEpochMs }
                val totals = NutritionCalculator.sumNutrition(mealLogs)
                MealSectionUiModel(
                    mealType = mealType,
                    logs = mealLogs.toImmutableList(),
                    totalCaloriesKcal = totals.caloriesKcal,
                    proteinGrams = totals.proteinGrams,
                    carbsGrams = totals.carbsGrams,
                    fatGrams = totals.fatGrams,
                )
            }
    }

    private fun todayEpochDay(): Long =
        Instant.ofEpochMilli(clock.currentTimeMs()).atZone(zoneId).toLocalDate().toEpochDay()

    private fun epochDayRange(epochDay: Long): Pair<Long, Long> {
        val date = LocalDate.ofEpochDay(epochDay)
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return start to end
    }

    private fun timestampForSelectedDay(): Long {
        val nowMs = clock.currentTimeMs()
        val today = todayEpochDay()
        val selected = selectedEpochDay.value
        return if (selected == today) {
            nowMs
        } else {
            val nowTime = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalTime()
            LocalDate.ofEpochDay(selected).atTime(nowTime).atZone(zoneId).toInstant().toEpochMilli()
        }
    }

    private fun inferCurrentMealType(): MealType {
        val hour = Instant.ofEpochMilli(clock.currentTimeMs()).atZone(zoneId).hour
        return when (hour) {
            in 4..10 -> MealType.BREAKFAST
            in 11..15 -> MealType.LUNCH
            in 17..22 -> MealType.DINNER
            else -> MealType.SNACKS
        }
    }

    private fun trimDecimal(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else "%.2f".format(value).trimEnd('0').trimEnd('.')
}
