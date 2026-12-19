package com.pulsetrack.feature.dashboard.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.biometrics.BmrCalculator
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.biometrics.NutritionCalculator
import com.pulsetrack.core.biometrics.StrideCalculator
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.NutritionDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.DefaultDashboardCards
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.MacroSplit
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.dashboard.domain.CrossMetricInsightsEngine
import com.pulsetrack.feature.dashboard.domain.PersonalRecordsCalculator
import com.pulsetrack.feature.dashboard.model.DashboardAction
import com.pulsetrack.feature.dashboard.model.DashboardContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val trackingDao: TrackingDao,
    private val hydrationDao: HydrationDao,
    private val utilityDao: UtilityDao,
    private val nutritionDao: NutritionDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val clock: Clock,
) : ViewModel() {

    private val isCustomizeSheetOpen = MutableStateFlow(false)
    private val retryTrigger = MutableStateFlow(0)
    private var latestCardConfigs: ImmutableList<DashboardCardConfig> = DefaultDashboardCards

    private val telemetryBaseFlow = combine(
        userProfileDao.observeProfile(),
        trackingDao.observeAllSessions(),
        hydrationDao.observeAllLogs(),
        utilityDao.observePinnedItems(),
        preferencesDataStore.preferences,
    ) { profileEntity, sessionEntities, hydrationEntities, pinnedUtilityEntities, prefs ->
        BaseDashboardData(
            profile = profileEntity?.toModel() ?: UserProfile(),
            sessions = sessionEntities.map { it.toModel() },
            hydrationLogs = hydrationEntities.map { it.toModel() },
            pinnedUtilityCount = pinnedUtilityEntities.size,
            cardConfigs = normalizeCardConfigs(prefs.dashboardCards),
            calorieGoalMode = prefs.calorieGoalMode,
            customDailyCalorieGoal = prefs.customDailyCalorieGoal,
            macroSplit = MacroSplit(
                proteinPct = prefs.macroProteinPct,
                carbsPct = prefs.macroCarbsPct,
                fatPct = prefs.macroFatPct,
            ),
        )
    }

    val uiState: StateFlow<UiState<DashboardContent>> = retryTrigger
        .flatMapLatest {
            val zoneId = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(clock.currentTimeMs()).atZone(zoneId).toLocalDate()
            val startOfTodayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endOfTodayMs = today.plusDays(1L).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

            combine(
                telemetryBaseFlow,
                nutritionDao.observeLogsInRange(startOfTodayMs, endOfTodayMs),
                isCustomizeSheetOpen,
            ) { base, nutritionEntities, sheetOpen ->
                val raw = RawDashboardData(
                    profile = base.profile,
                    sessions = base.sessions,
                    hydrationLogs = base.hydrationLogs,
                    todayNutritionLogs = nutritionEntities.map { it.toModel() },
                    pinnedUtilityCount = base.pinnedUtilityCount,
                    cardConfigs = base.cardConfigs,
                    calorieGoalMode = base.calorieGoalMode,
                    customDailyCalorieGoal = base.customDailyCalorieGoal,
                    macroSplit = base.macroSplit,
                )
                latestCardConfigs = raw.cardConfigs
                UiState.Success(buildDashboardContent(raw, sheetOpen)) as UiState<DashboardContent>
            }.catch { throwable ->
                emit(
                    UiState.Error(
                        message = throwable.message ?: "Unable to load dashboard telemetry.",
                        retryable = true,
                    ),
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    fun onAction(action: DashboardAction) {
        when (action) {
            DashboardAction.OpenCustomizeSheet -> isCustomizeSheetOpen.value = true
            DashboardAction.CloseCustomizeSheet -> isCustomizeSheetOpen.value = false
            is DashboardAction.ToggleCardVisibility -> updateCards { current ->
                current.map { card ->
                    if (card.type == action.type) card.copy(visible = action.visible) else card
                }
            }
            is DashboardAction.MoveCardUp -> reorderCard(action.type, delta = -1)
            is DashboardAction.MoveCardDown -> reorderCard(action.type, delta = 1)
            DashboardAction.ResetCardDefaults -> {
                viewModelScope.launch {
                    preferencesDataStore.setDashboardCards(DefaultDashboardCards)
                }
            }
            DashboardAction.Retry -> retryTrigger.value += 1
        }
    }

    private fun reorderCard(type: DashboardCardType, delta: Int) {
        updateCards { current ->
            val sorted = current.sortedBy { it.sortOrder }.toMutableList()
            val index = sorted.indexOfFirst { it.type == type }
            val targetIndex = index + delta
            if (index !in sorted.indices || targetIndex !in sorted.indices) {
                return@updateCards sorted
            }
            val item = sorted.removeAt(index)
            sorted.add(targetIndex, item)
            sorted.mapIndexed { i, card -> card.copy(sortOrder = i) }
        }
    }

    private fun updateCards(
        transform: (List<DashboardCardConfig>) -> List<DashboardCardConfig>,
    ) {
        val updated = transform(latestCardConfigs)
            .mapIndexed { index, card -> card.copy(sortOrder = index) }
        latestCardConfigs = updated.toImmutableList()
        viewModelScope.launch {
            preferencesDataStore.setDashboardCards(updated)
        }
    }

    private fun buildDashboardContent(
        raw: RawDashboardData,
        sheetOpen: Boolean,
    ): DashboardContent {
        val nowMs = clock.currentTimeMs()
        val zoneId = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val startOfTodayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endOfTodayMs = today.plusDays(1L).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        val startOfWeekMs = today.minusDays(6L).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val todaySessions = raw.sessions.filter { it.startedAtEpochMs in startOfTodayMs..endOfTodayMs }
        val weekSessions = raw.sessions.filter { it.startedAtEpochMs in startOfWeekMs..endOfTodayMs }
        val todayHydration = raw.hydrationLogs.filter { it.loggedAtEpochMs in startOfTodayMs..endOfTodayMs }

        val todayActiveKcal = todaySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
        val todaySteps = todaySessions.sumOf { it.steps.coerceAtLeast(0) }
        val todayDistance = todaySessions.sumOf { it.distanceMeters.coerceAtLeast(0.0) }
        val todayElevation = todaySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }
        val weekElevation = weekSessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }

        val consumedEffectiveMl = todayHydration.sumOf { it.effectiveMl.coerceAtLeast(0) }
        val consumedRawMl = todayHydration.sumOf { it.amountMl.coerceAtLeast(0) }

        val dynamicHydration = HydrationCalculator.calculateDynamicGoal(
            weightKg = raw.profile.weightKg,
            gender = raw.profile.gender,
            activeKcalBurned = todayActiveKcal,
            elevationGainMeters = todayElevation,
            consumedEffectiveMl = consumedEffectiveMl,
            consumedRawMl = consumedRawMl,
        )
        val hydrationBreakdown = raw.profile.dailyHydrationBaseOverrideMl
            ?.coerceAtLeast(500)
            ?.let { overrideBase ->
                HydrationGoalBreakdown(
                    baseGoalMl = overrideBase,
                    activityBonusMl = dynamicHydration.activityBonusMl,
                    climateBonusMl = dynamicHydration.climateBonusMl,
                    altitudeBonusMl = dynamicHydration.altitudeBonusMl,
                    consumedEffectiveMl = consumedEffectiveMl,
                    consumedRawMl = consumedRawMl,
                )
            }
            ?: dynamicHydration

        val bmr = BmrCalculator.calculateBmrKcal(raw.profile)
        val tdee = BmrCalculator.calculateTdeeKcal(bmr, raw.profile.activityMultiplier)
        val calorieBreakdown = NutritionCalculator.calculateDailyGoal(
            profile = raw.profile,
            goalMode = raw.calorieGoalMode,
            activeCaloriesBurned = todayActiveKcal,
            logs = raw.todayNutritionLogs,
            activityMultiplier = raw.profile.activityMultiplier,
            customDailyGoalOverride = raw.customDailyCalorieGoal,
            macroSplit = raw.macroSplit,
        )
        val strideCm = computeAdaptiveStride(raw.profile, raw.sessions)

        val personalRecords = PersonalRecordsCalculator.calculate(
            profile = raw.profile,
            sessions = raw.sessions,
            hydrationLogs = raw.hydrationLogs,
            nowEpochMs = nowMs,
            zoneId = zoneId,
        )
        val insights = CrossMetricInsightsEngine.generateInsights(
            profile = raw.profile,
            sessions = raw.sessions,
            hydrationLogs = raw.hydrationLogs,
            nowEpochMs = nowMs,
            zoneId = zoneId,
            nutritionLogs = raw.todayNutritionLogs,
            calorieGoalMode = raw.calorieGoalMode,
            customDailyCalorieGoal = raw.customDailyCalorieGoal,
            macroSplit = raw.macroSplit,
        )

        return DashboardContent(
            profile = raw.profile,
            unitSystem = raw.profile.unitSystem,
            todayActiveCaloriesKcal = todayActiveKcal,
            dailyBmrKcal = bmr,
            dailyTdeeKcal = tdee,
            todaySteps = todaySteps,
            todayDistanceMeters = todayDistance,
            todayElevationGainMeters = todayElevation,
            weekElevationGainMeters = weekElevation,
            adaptiveStrideCm = strideCm,
            hydrationBreakdown = hydrationBreakdown,
            calorieBreakdown = calorieBreakdown,
            recentSession = raw.sessions.firstOrNull(),
            pinnedUtilityCount = raw.pinnedUtilityCount,
            personalRecords = personalRecords,
            insights = insights,
            cardConfigs = raw.cardConfigs,
            isCustomizeSheetOpen = sheetOpen,
        )
    }

    private fun computeAdaptiveStride(
        profile: UserProfile,
        sessions: List<TrackingSession>,
    ): Double {
        var stride = StrideCalculator.defaultStrideCm(profile.heightCm, profile.gender)
        if (stride <= 0.0) return 72.5
        val chronological = sessions.sortedBy { it.startedAtEpochMs }
        for (session in chronological) {
            stride = StrideCalculator.calibrateStrideCm(
                currentStrideCm = stride,
                gpsDistanceMeters = session.distanceMeters,
                steps = session.steps,
            )
        }
        return stride
    }

    private fun normalizeCardConfigs(
        stored: ImmutableList<DashboardCardConfig>,
    ): ImmutableList<DashboardCardConfig> {
        val byType = stored.associateBy { it.type }
        val orderedExisting = stored.sortedBy { it.sortOrder }.distinctBy { it.type }
        val missing = DashboardCardType.entries
            .filter { it !in byType }
            .map { DashboardCardConfig(type = it, visible = true, sortOrder = Int.MAX_VALUE) }
        return (orderedExisting + missing)
            .mapIndexed { idx, card -> card.copy(sortOrder = idx) }
            .toImmutableList()
    }

    private data class BaseDashboardData(
        val profile: UserProfile,
        val sessions: List<TrackingSession>,
        val hydrationLogs: List<com.pulsetrack.core.model.HydrationLog>,
        val pinnedUtilityCount: Int,
        val cardConfigs: ImmutableList<DashboardCardConfig>,
        val calorieGoalMode: CalorieGoalMode,
        val customDailyCalorieGoal: Int?,
        val macroSplit: MacroSplit,
    )

    private data class RawDashboardData(
        val profile: UserProfile,
        val sessions: List<TrackingSession>,
        val hydrationLogs: List<com.pulsetrack.core.model.HydrationLog>,
        val todayNutritionLogs: List<NutritionLog>,
        val pinnedUtilityCount: Int,
        val cardConfigs: ImmutableList<DashboardCardConfig>,
        val calorieGoalMode: CalorieGoalMode,
        val customDailyCalorieGoal: Int?,
        val macroSplit: MacroSplit,
    )
}
