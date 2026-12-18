package com.pulsetrack.feature.widgets.data

import android.os.SystemClock
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.widgets.model.ActiveUtilityWidgetState
import com.pulsetrack.feature.widgets.model.AllWidgetSnapshots
import com.pulsetrack.feature.widgets.model.DailyTelemetryWidgetState
import com.pulsetrack.feature.widgets.model.QuickWaterWidgetState
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/**
 * Loads deterministic, immutable widget snapshots from Room and DataStore and executes
 * interactive widget mutations (quick water logging & monotonic utility play/pause).
 *
 * Safely handles empty databases with sensible defaults so Glance widgets never crash.
 */
@Singleton
class WidgetSnapshotLoader @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val hydrationDao: HydrationDao,
    private val trackingDao: TrackingDao,
    private val utilityDao: UtilityDao,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) {

    suspend fun loadQuickWaterSnapshot(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): QuickWaterWidgetState {
        val (dayStartMs, dayEndMs) = dayBoundsEpochMs(nowEpochMs, zoneId)
        val profile = userProfileDao.getProfile()?.toModel() ?: UserProfile()
        val todayLogs = hydrationDao.observeLogsInRange(dayStartMs, dayEndMs).first()
        val todaySessions = trackingDao.observeSessionsInRange(dayStartMs, dayEndMs).first()

        val consumedEffectiveMl = todayLogs.sumOf { it.effectiveMl.coerceAtLeast(0) }
        val consumedRawMl = todayLogs.sumOf { it.amountMl.coerceAtLeast(0) }
        val todayActiveKcal = todaySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
        val todayElevationGainMeters = todaySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }

        val calculated = HydrationCalculator.calculateDynamicGoal(
            weightKg = profile.weightKg,
            gender = profile.gender,
            activeKcalBurned = todayActiveKcal,
            elevationGainMeters = todayElevationGainMeters,
            consumedEffectiveMl = consumedEffectiveMl,
            consumedRawMl = consumedRawMl,
        )

        val breakdown: HydrationGoalBreakdown = profile.dailyHydrationBaseOverrideMl
            ?.takeIf { it > 0 }
            ?.let { overrideMl -> calculated.copy(baseGoalMl = overrideMl.coerceAtLeast(500)) }
            ?: calculated

        val targetMl = breakdown.totalGoalMl
        val rawFraction = if (targetMl <= 0) 0f else breakdown.consumedEffectiveMl.toFloat() / targetMl.toFloat()

        return QuickWaterWidgetState(
            consumedEffectiveMl = breakdown.consumedEffectiveMl,
            consumedRawMl = breakdown.consumedRawMl,
            targetMl = targetMl,
            remainingMl = breakdown.remainingMl,
            activityBonusMl = breakdown.activityBonusMl,
            altitudeBonusMl = breakdown.altitudeBonusMl,
            progressFraction = rawFraction.coerceIn(0f, 1f),
            progressPercent = (rawFraction * 100f).roundToInt().coerceAtLeast(0),
            unitSystem = profile.unitSystem,
        )
    }

    suspend fun loadDailyTelemetrySnapshot(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): DailyTelemetryWidgetState {
        val (dayStartMs, dayEndMs) = dayBoundsEpochMs(nowEpochMs, zoneId)
        val profile = userProfileDao.getProfile()?.toModel() ?: UserProfile()
        val todaySessions = trackingDao.observeSessionsInRange(dayStartMs, dayEndMs).first()

        val totalSteps = todaySessions.sumOf { it.steps.coerceAtLeast(0) }
        val totalCalories = todaySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }.roundToInt()
        val totalElevationGain = todaySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }

        return DailyTelemetryWidgetState(
            steps = totalSteps,
            stepGoal = profile.dailyStepGoal.coerceAtLeast(1),
            activeCaloriesKcal = totalCalories,
            activeCalorieGoal = profile.dailyActiveCalorieGoal.coerceAtLeast(1),
            elevationGainMeters = totalElevationGain,
            workoutCountToday = todaySessions.size,
            unitSystem = profile.unitSystem,
        )
    }

    suspend fun loadActiveUtilitySnapshot(
        nowElapsedRealtimeMs: Long = safeElapsedRealtimeMs(),
    ): ActiveUtilityWidgetState {
        val prefs = runCatching { userPreferencesDataStore.preferences.first() }.getOrNull()
        val profiles = utilityDao.getProfiles()
        val activeProfile = profiles.firstOrNull { it.id == prefs?.activeUtilityProfileId }
            ?: profiles.firstOrNull { it.isDefault }
            ?: profiles.firstOrNull()

        val profileItems = activeProfile?.let { profile ->
            utilityDao.observeItemsForProfile(profile.id).first()
        }.orEmpty()

        val candidateFromProfile = selectPrimaryPlayableItem(
            items = profileItems,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
        )

        val selectedEntity = candidateFromProfile ?: run {
            val allItems = utilityDao.observeAllItems().first()
            selectPrimaryPlayableItem(
                items = allItems,
                nowElapsedRealtimeMs = nowElapsedRealtimeMs,
            )
        }

        if (selectedEntity == null) {
            return ActiveUtilityWidgetState(
                hasItem = false,
                profileName = activeProfile?.name ?: "Utilities",
            )
        }

        val resolvedProfileName = profiles.firstOrNull { it.id == selectedEntity.profileId }?.name
            ?: activeProfile?.name
            ?: "Utilities"

        val itemModel = selectedEntity.toModel()
        val evaluated = UtilityWidgetStateCodec.evaluateState(
            type = itemModel.type,
            configJson = itemModel.configJson,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
        )

        return ActiveUtilityWidgetState(
            hasItem = true,
            itemId = itemModel.id,
            profileName = resolvedProfileName,
            itemName = itemModel.name,
            itemType = itemModel.type,
            subtitle = evaluated.stageSubtitle,
            displayTimeMs = evaluated.displayTimeMs,
            totalDurationMs = evaluated.totalDurationMs,
            isRunning = evaluated.isRunning,
            isCompleted = evaluated.isCompleted,
        )
    }

    suspend fun loadAllSnapshots(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowElapsedRealtimeMs: Long = safeElapsedRealtimeMs(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): AllWidgetSnapshots = AllWidgetSnapshots(
        quickWater = loadQuickWaterSnapshot(nowEpochMs = nowEpochMs, zoneId = zoneId),
        dailyTelemetry = loadDailyTelemetrySnapshot(nowEpochMs = nowEpochMs, zoneId = zoneId),
        activeUtility = loadActiveUtilitySnapshot(nowElapsedRealtimeMs = nowElapsedRealtimeMs),
    )

    /**
     * Persists a quick water intake entry into Room using [HydrationCalculator.calculateNetHydrationMl].
     */
    suspend fun logQuickWater(
        amountMl: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        val safeAmountMl = amountMl.coerceAtLeast(1)
        val effectiveMl = HydrationCalculator.calculateNetHydrationMl(
            volumeMl = safeAmountMl,
            drinkType = DrinkType.WATER,
        )
        return hydrationDao.insertLog(
            HydrationLogEntity(
                amountMl = safeAmountMl,
                effectiveMl = effectiveMl,
                drinkType = DrinkType.WATER.name,
                vesselName = "Quick +${safeAmountMl}mL",
                loggedAtEpochMs = nowEpochMs,
            ),
        )
    }

    /**
     * Toggles Play/Pause on the target utility timer/stopwatch item (or the primary active item
     * if [itemId] is <= 0), updating its persisted monotonic `"stateJson"` in Room.
     */
    suspend fun toggleUtilityPlayPause(
        itemId: Long,
        nowElapsedRealtimeMs: Long = safeElapsedRealtimeMs(),
    ): Boolean {
        val target = if (itemId > 0L) {
            utilityDao.getItemById(itemId)
        } else {
            val activeSnapshot = loadActiveUtilitySnapshot(nowElapsedRealtimeMs = nowElapsedRealtimeMs)
            if (activeSnapshot.hasItem) utilityDao.getItemById(activeSnapshot.itemId) else null
        } ?: return false

        val type = target.toModel().type
        if (type != UtilityItemType.TIMER && type != UtilityItemType.STOPWATCH) {
            return false
        }

        val updatedConfigJson = UtilityWidgetStateCodec.togglePlayPause(
            type = type,
            configJson = target.configJson,
            nowElapsedRealtimeMs = nowElapsedRealtimeMs,
        )
        utilityDao.updateItem(target.copy(configJson = updatedConfigJson))
        return true
    }

    private fun selectPrimaryPlayableItem(
        items: List<UtilityItemEntity>,
        nowElapsedRealtimeMs: Long,
    ): UtilityItemEntity? {
        val playable = items.filter { entity ->
            val type = entity.toModel().type
            type == UtilityItemType.TIMER || type == UtilityItemType.STOPWATCH
        }
        if (playable.isEmpty()) return null

        // Priority 1: currently running timer/stopwatch
        val running = playable.firstOrNull { entity ->
            UtilityWidgetStateCodec.evaluateState(
                type = entity.toModel().type,
                configJson = entity.configJson,
                nowElapsedRealtimeMs = nowElapsedRealtimeMs,
            ).isRunning
        }
        if (running != null) return running

        // Priority 2: pinned timer/stopwatch (lowest sortOrder first, preserved from DAO query)
        val pinned = playable.firstOrNull { it.isPinned }
        if (pinned != null) return pinned

        // Priority 3: first timer/stopwatch
        return playable.first()
    }

    companion object {
        fun dayBoundsEpochMs(
            nowEpochMs: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): Pair<Long, Long> {
            val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            val startOfDay = localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endOfDay = localDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
            return startOfDay to endOfDay
        }

        fun safeElapsedRealtimeMs(): Long =
            runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)
    }
}
