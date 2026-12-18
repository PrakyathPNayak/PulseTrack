package com.pulsetrack.feature.utility.data

import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.CounterTapLogEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.UtilityItem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.model.UtilityProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.utility.domain.CounterLogic
import com.pulsetrack.feature.utility.domain.StopwatchEngine
import com.pulsetrack.feature.utility.worker.DailyCounterResetProcessor
import com.pulsetrack.feature.utility.worker.DailyCounterResetScheduler
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class UtilityRepository @Inject constructor(
    private val utilityDao: UtilityDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val clock: Clock,
    private val dailyCounterResetProcessor: DailyCounterResetProcessor,
    private val dailyCounterResetScheduler: DailyCounterResetScheduler,
) {
    fun observeProfiles(): Flow<List<UtilityProfile>> =
        utilityDao.observeProfiles().map { list -> list.map { it.toModel() } }

    fun observeActiveProfileId(): Flow<Long?> =
        preferencesDataStore.preferences.map { it.activeUtilityProfileId }

    fun observeItemsForProfile(profileId: Long): Flow<List<UtilityItem>> =
        utilityDao.observeItemsForProfile(profileId).map { list -> list.map { it.toModel() } }

    fun observeTapLogsForItem(itemId: Long): Flow<List<CounterTapLog>> =
        utilityDao.observeTapLogsForItem(itemId).map { list -> list.map { it.toModel() } }

    suspend fun selectProfile(profileId: Long) {
        preferencesDataStore.setActiveUtilityProfileId(profileId)
    }

    suspend fun createProfile(name: String, iconKey: String): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Profile name cannot be blank" }
        val existing = utilityDao.getProfiles()
        val nextSortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val newId = utilityDao.insertProfile(
            UtilityProfileEntity(
                name = trimmed,
                iconKey = iconKey,
                sortOrder = nextSortOrder,
                isDefault = existing.isEmpty(),
            ),
        )
        preferencesDataStore.setActiveUtilityProfileId(newId)
        return newId
    }

    suspend fun renameProfile(profileId: Long, newName: String, iconKey: String? = null) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "Profile name cannot be blank" }
        val existing = utilityDao.getProfiles().firstOrNull { it.id == profileId } ?: return
        utilityDao.updateProfile(
            existing.copy(
                name = trimmed,
                iconKey = iconKey ?: existing.iconKey,
            ),
        )
    }

    suspend fun deleteProfile(profileId: Long): Boolean {
        val existing = utilityDao.getProfiles()
        if (existing.size <= 1) return false
        utilityDao.deleteProfile(profileId)
        val remaining = existing.filter { it.id != profileId }
        remaining.firstOrNull()?.let { fallback ->
            preferencesDataStore.setActiveUtilityProfileId(fallback.id)
        }
        return true
    }

    suspend fun createItem(
        profileId: Long,
        name: String,
        type: UtilityItemType,
        configJson: String,
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Item name cannot be blank" }
        val currentItems = utilityDao.observeItemsForProfile(profileId).first()
        val nextSortOrder = (currentItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val id = utilityDao.insertItem(
            UtilityItemEntity(
                profileId = profileId,
                name = trimmed,
                type = type.name,
                sortOrder = nextSortOrder,
                configJson = configJson,
                isPinned = false,
                createdAtEpochMs = clock.currentTimeMs(),
            ),
        )
        syncDailyResetWorkSchedule()
        return id
    }

    suspend fun updateItemConfig(
        itemId: Long,
        name: String,
        configJson: String,
    ) {
        val existing = utilityDao.getItemById(itemId) ?: return
        val trimmed = name.trim().ifEmpty { existing.name }
        utilityDao.updateItem(
            existing.copy(
                name = trimmed,
                configJson = configJson,
            ),
        )
        syncDailyResetWorkSchedule()
    }

    suspend fun deleteItem(itemId: Long) {
        utilityDao.deleteItem(itemId)
        syncDailyResetWorkSchedule()
    }

    suspend fun persistItemOrder(profileId: Long, orderedItemIds: List<Long>) {
        val existingById = utilityDao.observeItemsForProfile(profileId)
            .first()
            .associateBy { it.id }

        orderedItemIds.forEachIndexed { index, id ->
            val entity = existingById[id] ?: return@forEachIndexed
            if (entity.sortOrder != index) {
                utilityDao.updateItem(entity.copy(sortOrder = index))
            }
        }
    }

    suspend fun toggleStopwatch(itemId: Long) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val current = UtilityItemPayloadCodec.decodeStopwatch(entity.configJson)
        val next = StopwatchEngine.toggle(current, clock)
        utilityDao.updateItem(
            entity.copy(configJson = UtilityItemPayloadCodec.encodeStopwatch(next)),
        )
    }

    suspend fun recordStopwatchLap(itemId: Long) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val current = UtilityItemPayloadCodec.decodeStopwatch(entity.configJson)
        val next = StopwatchEngine.recordLap(current, clock)
        if (next != current) {
            utilityDao.updateItem(
                entity.copy(configJson = UtilityItemPayloadCodec.encodeStopwatch(next)),
            )
        }
    }

    suspend fun resetStopwatch(itemId: Long) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val current = UtilityItemPayloadCodec.decodeStopwatch(entity.configJson)
        val next = StopwatchEngine.reset(current)
        utilityDao.updateItem(
            entity.copy(configJson = UtilityItemPayloadCodec.encodeStopwatch(next)),
        )
    }

    /**
     * Re-anchors any running stopwatch that survived a device reboot so live ticks remain monotonic.
     */
    suspend fun recoverRunningStopwatchesAfterReboot() {
        val items = utilityDao.observeAllItems().first()
        for (entity in items) {
            if (entity.type != UtilityItemType.STOPWATCH.name) continue
            val state = UtilityItemPayloadCodec.decodeStopwatch(entity.configJson)
            val recovered = StopwatchEngine.recoverAfterRebootIfNeeded(state, clock)
            if (recovered != state) {
                utilityDao.updateItem(
                    entity.copy(configJson = UtilityItemPayloadCodec.encodeStopwatch(recovered)),
                )
            }
        }
    }

    suspend fun adjustCounter(itemId: Long, requestedDelta: Int, zoneId: ZoneId = ZoneId.systemDefault()) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val current = UtilityItemPayloadCodec.decodeCounter(entity.configJson)
        val nowWall = clock.currentTimeMs()
        val todayDay = CounterLogic.epochDayFor(nowWall, zoneId)
        val result = CounterLogic.applyDelta(current, requestedDelta, todayDay)
        if (!result.didChange) return

        utilityDao.updateItem(
            entity.copy(configJson = UtilityItemPayloadCodec.encodeCounter(result.updatedPayload)),
        )
        utilityDao.insertTapLog(
            CounterTapLogEntity(
                utilityItemId = itemId,
                delta = result.appliedDelta,
                resultingValue = result.updatedPayload.currentCount,
                tappedAtEpochMs = nowWall,
            ),
        )
    }

    suspend fun resetCounter(itemId: Long, zoneId: ZoneId = ZoneId.systemDefault()) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val current = UtilityItemPayloadCodec.decodeCounter(entity.configJson)
        val nowWall = clock.currentTimeMs()
        val todayDay = CounterLogic.epochDayFor(nowWall, zoneId)
        val result = CounterLogic.resetCount(current, todayDay)
        if (!result.didChange) return

        utilityDao.updateItem(
            entity.copy(configJson = UtilityItemPayloadCodec.encodeCounter(result.updatedPayload)),
        )
        utilityDao.insertTapLog(
            CounterTapLogEntity(
                utilityItemId = itemId,
                delta = result.appliedDelta,
                resultingValue = 0,
                tappedAtEpochMs = nowWall,
            ),
        )
    }

    suspend fun undoLastCounterTap(itemId: Long) {
        val entity = utilityDao.getItemById(itemId) ?: return
        val logs = utilityDao.observeTapLogsForItem(itemId).first()
        val latest = logs.firstOrNull() ?: return
        val current = UtilityItemPayloadCodec.decodeCounter(entity.configJson)
        val restoredCount = (latest.resultingValue - latest.delta)
            .let { if (current.allowNegative) it else it.coerceAtLeast(0) }

        utilityDao.updateItem(
            entity.copy(
                configJson = UtilityItemPayloadCodec.encodeCounter(
                    current.copy(currentCount = restoredCount),
                ),
            ),
        )

        val remaining = logs.drop(1)
        utilityDao.deleteTapLogsForItem(itemId)
        remaining.asReversed().forEach { log ->
            utilityDao.insertTapLog(log.copy(id = 0L))
        }
    }

    suspend fun processDailyCounterResetsAndSchedule() {
        dailyCounterResetProcessor.resetDueCounters()
        syncDailyResetWorkSchedule()
    }

    suspend fun syncDailyResetWorkSchedule() {
        val items = utilityDao.observeAllItems().first()
        val hasDailyResetCounter = items.any { entity ->
            entity.type == UtilityItemType.COUNTER.name &&
                UtilityItemPayloadCodec.decodeCounter(entity.configJson).resetDaily
        }
        if (hasDailyResetCounter) {
            dailyCounterResetScheduler.scheduleDailyReset()
        } else {
            dailyCounterResetScheduler.cancelDailyReset()
        }
    }
}
