package com.pulsetrack.feature.utility

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.CounterTapLogEntity
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.model.TimerConfig
import com.pulsetrack.core.model.TimerState
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.UtilityTimerController
import com.pulsetrack.feature.utility.data.TimerServiceGateway
import com.pulsetrack.feature.utility.worker.DailyCounterResetScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeClock(
    var elapsedMs: Long = 100_000L,
    var wallMs: Long = 1_735_000_000_000L,
) : Clock {
    override fun elapsedRealtimeMs(): Long = elapsedMs
    override fun currentTimeMs(): Long = wallMs

    fun advanceBy(deltaMs: Long) {
        elapsedMs += deltaMs
        wallMs += deltaMs
    }

    fun simulateReboot(newBootElapsedMs: Long, wallTimePassedMs: Long) {
        elapsedMs = newBootElapsedMs
        wallMs += wallTimePassedMs
    }
}

class FakeUtilityDao : UtilityDao {
    private var nextProfileId = 1L
    private var nextItemId = 1L
    private var nextLogId = 1L

    private val profilesFlow = MutableStateFlow<List<UtilityProfileEntity>>(emptyList())
    private val itemsFlow = MutableStateFlow<List<UtilityItemEntity>>(emptyList())
    private val logsFlow = MutableStateFlow<List<CounterTapLogEntity>>(emptyList())

    override fun observeProfiles(): Flow<List<UtilityProfileEntity>> =
        profilesFlow.map { list -> list.sortedWith(compareBy<UtilityProfileEntity> { it.sortOrder }.thenBy { it.id }) }

    override suspend fun getProfiles(): List<UtilityProfileEntity> =
        profilesFlow.value.sortedWith(compareBy<UtilityProfileEntity> { it.sortOrder }.thenBy { it.id })

    override suspend fun insertProfile(profile: UtilityProfileEntity): Long {
        val assignedId = if (profile.id == 0L) nextProfileId++ else profile.id
        val stored = profile.copy(id = assignedId)
        profilesFlow.update { current -> current.filterNot { it.id == assignedId } + stored }
        return assignedId
    }

    override suspend fun updateProfile(profile: UtilityProfileEntity) {
        profilesFlow.update { current -> current.map { if (it.id == profile.id) profile else it } }
    }

    override suspend fun deleteProfile(id: Long) {
        profilesFlow.update { current -> current.filterNot { it.id == id } }
        val removedItemIds = itemsFlow.value.filter { it.profileId == id }.map { it.id }.toSet()
        itemsFlow.update { current -> current.filterNot { it.profileId == id } }
        logsFlow.update { current -> current.filterNot { it.utilityItemId in removedItemIds } }
    }

    override fun observeItemsForProfile(profileId: Long): Flow<List<UtilityItemEntity>> =
        itemsFlow.map { list ->
            list.filter { it.profileId == profileId }
                .sortedWith(compareBy<UtilityItemEntity> { it.sortOrder }.thenBy { it.id })
        }

    override fun observeAllItems(): Flow<List<UtilityItemEntity>> =
        itemsFlow.map { list ->
            list.sortedWith(compareBy<UtilityItemEntity> { it.sortOrder }.thenBy { it.id })
        }

    override fun observePinnedItems(): Flow<List<UtilityItemEntity>> =
        itemsFlow.map { list ->
            list.filter { it.isPinned }
                .sortedWith(compareBy<UtilityItemEntity> { it.sortOrder }.thenBy { it.id })
        }

    override suspend fun getItemById(id: Long): UtilityItemEntity? =
        itemsFlow.value.firstOrNull { it.id == id }

    override suspend fun insertItem(item: UtilityItemEntity): Long {
        val assignedId = if (item.id == 0L) nextItemId++ else item.id
        val stored = item.copy(id = assignedId)
        itemsFlow.update { current -> current.filterNot { it.id == assignedId } + stored }
        return assignedId
    }

    override suspend fun updateItem(item: UtilityItemEntity) {
        itemsFlow.update { current -> current.map { if (it.id == item.id) item else it } }
    }

    override suspend fun deleteItem(id: Long) {
        itemsFlow.update { current -> current.filterNot { it.id == id } }
        logsFlow.update { current -> current.filterNot { it.utilityItemId == id } }
    }

    override fun observeTapLogsForItem(utilityItemId: Long): Flow<List<CounterTapLogEntity>> =
        logsFlow.map { list ->
            list.filter { it.utilityItemId == utilityItemId }
                .sortedWith(compareByDescending<CounterTapLogEntity> { it.tappedAtEpochMs }.thenByDescending { it.id })
        }

    override fun observeTapLogsInRange(
        utilityItemId: Long,
        startMs: Long,
        endMs: Long,
    ): Flow<List<CounterTapLogEntity>> =
        logsFlow.map { list ->
            list.filter { it.utilityItemId == utilityItemId && it.tappedAtEpochMs in startMs..endMs }
                .sortedByDescending { it.tappedAtEpochMs }
        }

    override suspend fun getLatestTapLogForItem(utilityItemId: Long): CounterTapLogEntity? =
        logsFlow.value
            .filter { it.utilityItemId == utilityItemId }
            .sortedWith(compareByDescending<CounterTapLogEntity> { it.tappedAtEpochMs }.thenByDescending { it.id })
            .firstOrNull()

    override suspend fun insertTapLog(log: CounterTapLogEntity): Long {
        val assignedId = if (log.id == 0L) nextLogId++ else log.id
        val stored = log.copy(id = assignedId)
        logsFlow.update { current -> current.filterNot { it.id == assignedId } + stored }
        return assignedId
    }

    override suspend fun deleteTapLogsForItem(utilityItemId: Long) {
        logsFlow.update { current -> current.filterNot { it.utilityItemId == utilityItemId } }
    }
}

class FakeTimerServiceGateway(
    val controller: UtilityTimerController,
) : TimerServiceGateway {
    override val timerState: StateFlow<TimerState> = controller.timerState
    override val currentConfig: StateFlow<TimerConfig> = controller.currentConfig

    var startCalls = 0
    var pauseCalls = 0
    var resumeCalls = 0
    var skipCalls = 0
    var resetCalls = 0
    var stopCalls = 0

    override fun startTimer(itemId: Long, config: TimerConfig) {
        startCalls += 1
        controller.configure(itemId = itemId, config = config)
        controller.start()
    }

    override fun pauseTimer() {
        pauseCalls += 1
        controller.pause()
    }

    override fun resumeTimer() {
        resumeCalls += 1
        controller.resume()
    }

    override fun skipStage() {
        skipCalls += 1
        controller.skipStage()
    }

    override fun resetTimer(itemId: Long, config: TimerConfig) {
        resetCalls += 1
        controller.configure(itemId = itemId, config = config)
    }

    override fun stopTimer() {
        stopCalls += 1
        controller.stop()
    }
}

class FakeDailyCounterResetScheduler : DailyCounterResetScheduler {
    var scheduleCalls = 0
    var cancelCalls = 0

    override fun scheduleDailyReset() {
        scheduleCalls += 1
    }

    override fun cancelDailyReset() {
        cancelCalls += 1
    }
}

class StubUserProfileDao : UserProfileDao {
    private val profile = MutableStateFlow<UserProfileEntity?>(null)
    override fun observeProfile(): Flow<UserProfileEntity?> = profile
    override suspend fun getProfile(): UserProfileEntity? = profile.value
    override suspend fun upsertProfile(profile: UserProfileEntity) {
        this.profile.value = profile
    }
    override fun observeWeightLogs(): Flow<List<WeightLogEntity>> = MutableStateFlow(emptyList())
    override fun observeWeightLogsInRange(startMs: Long, endMs: Long): Flow<List<WeightLogEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun insertWeightLog(log: WeightLogEntity): Long = 1L
    override suspend fun deleteWeightLog(id: Long) = Unit
}

class StubHydrationDao : HydrationDao {
    private val presets = MutableStateFlow<List<VesselPresetEntity>>(emptyList())
    override fun observeLogsInRange(startMs: Long, endMs: Long): Flow<List<HydrationLogEntity>> =
        MutableStateFlow(emptyList())
    override fun observeAllLogs(): Flow<List<HydrationLogEntity>> = MutableStateFlow(emptyList())
    override fun observeEffectiveMlInRange(startMs: Long, endMs: Long): Flow<Int> = MutableStateFlow(0)
    override suspend fun insertLog(log: HydrationLogEntity): Long = 1L
    override suspend fun deleteLog(id: Long) = Unit
    override fun observeVesselPresets(): Flow<List<VesselPresetEntity>> = presets
    override suspend fun getVesselPresets(): List<VesselPresetEntity> = presets.value
    override suspend fun insertVesselPreset(preset: VesselPresetEntity): Long = 1L
    override suspend fun insertVesselPresets(presets: List<VesselPresetEntity>) {
        this.presets.value = presets
    }
    override suspend fun updateVesselPreset(preset: VesselPresetEntity) = Unit
    override suspend fun deleteVesselPreset(id: Long) = Unit
}

class FakePreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}
