package com.pulsetrack.feature.dashboard

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.NutritionDao
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.CachedFoodEntity
import com.pulsetrack.core.database.entity.CounterTapLogEntity
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
import com.pulsetrack.core.database.entity.NutritionLogEntity
import com.pulsetrack.core.database.entity.PrivacyZoneEntity
import com.pulsetrack.core.database.entity.TrackingSessionEntity
import com.pulsetrack.core.database.entity.UserProfileEntity
import com.pulsetrack.core.database.entity.UtilityItemEntity
import com.pulsetrack.core.database.entity.UtilityProfileEntity
import com.pulsetrack.core.database.entity.VesselPresetEntity
import com.pulsetrack.core.database.entity.WeightLogEntity
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.HealthConnectAvailability
import com.pulsetrack.core.sensors.HealthConnectGateway
import com.pulsetrack.feature.dashboard.domain.DataExportSharer
import com.pulsetrack.feature.dashboard.domain.ExportShareResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

internal class FakeClock(
    var nowMs: Long = 1_766_073_600_000L, // 2025-12-18T16:00:00Z
    var elapsedMs: Long = 10_000L,
) : Clock {
    override fun elapsedRealtimeMs(): Long = elapsedMs
    override fun currentTimeMs(): Long = nowMs
}

internal class InMemoryPreferencesDataStore(
    initial: Preferences = emptyPreferences(),
) : DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

internal fun createTestPreferencesDataStore(): UserPreferencesDataStore =
    UserPreferencesDataStore(InMemoryPreferencesDataStore())

internal class FakeUserProfileDao(
    initialProfile: UserProfileEntity? = null,
    initialWeights: List<WeightLogEntity> = emptyList(),
) : UserProfileDao {
    private val profileFlow = MutableStateFlow(initialProfile)
    private val weightsFlow = MutableStateFlow(initialWeights)
    private var nextWeightId = (initialWeights.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeProfile(): Flow<UserProfileEntity?> = profileFlow
    override suspend fun getProfile(): UserProfileEntity? = profileFlow.value
    override suspend fun upsertProfile(profile: UserProfileEntity) {
        profileFlow.value = profile
    }

    override fun observeWeightLogs(): Flow<List<WeightLogEntity>> =
        weightsFlow.map { list -> list.sortedByDescending { it.recordedAtEpochMs } }

    override fun observeWeightLogsInRange(startMs: Long, endMs: Long): Flow<List<WeightLogEntity>> =
        weightsFlow.map { list ->
            list.filter { it.recordedAtEpochMs in startMs..endMs }.sortedBy { it.recordedAtEpochMs }
        }

    override suspend fun insertWeightLog(log: WeightLogEntity): Long {
        val assignedId = if (log.id == 0L) nextWeightId++ else log.id
        val saved = log.copy(id = assignedId)
        weightsFlow.value = weightsFlow.value.filterNot { it.id == assignedId } + saved
        return assignedId
    }

    override suspend fun deleteWeightLog(id: Long) {
        weightsFlow.value = weightsFlow.value.filterNot { it.id == id }
    }
}

internal class FakeTrackingDao(
    initialSessions: List<TrackingSessionEntity> = emptyList(),
    initialPoints: Map<Long, List<LocationPointEntity>> = emptyMap(),
) : TrackingDao {
    private val sessionsFlow = MutableStateFlow(initialSessions)
    private val pointsMap = initialPoints.toMutableMap()
    private var nextSessionId = (initialSessions.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeAllSessions(): Flow<List<TrackingSessionEntity>> =
        sessionsFlow.map { it.sortedByDescending { s -> s.startedAtEpochMs } }

    override fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSessionEntity>> =
        sessionsFlow.map { list ->
            list.filter { it.startedAtEpochMs in startEpochMs..endEpochMs }.sortedByDescending { it.startedAtEpochMs }
        }

    override fun observeSessionById(sessionId: Long): Flow<TrackingSessionEntity?> =
        sessionsFlow.map { list -> list.firstOrNull { it.id == sessionId } }

    override suspend fun getSessionById(sessionId: Long): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { it.id == sessionId }

    override suspend fun getActiveSession(): TrackingSessionEntity? =
        sessionsFlow.value.firstOrNull { !it.isCompleted }

    override suspend fun insertSession(session: TrackingSessionEntity): Long {
        val id = if (session.id == 0L) nextSessionId++ else session.id
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == id } + session.copy(id = id)
        return id
    }

    override suspend fun updateSession(session: TrackingSessionEntity) {
        sessionsFlow.value = sessionsFlow.value.map { if (it.id == session.id) session else it }
    }

    override suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        activityType: String,
        notes: String,
        perceivedEffort: Int?,
    ) {
        sessionsFlow.value = sessionsFlow.value.map { session ->
            if (session.id == sessionId) {
                session.copy(
                    title = title,
                    activityType = activityType,
                    notes = notes,
                    perceivedEffort = perceivedEffort,
                )
            } else {
                session
            }
        }
    }

    override suspend fun deleteSession(sessionId: Long) {
        sessionsFlow.value = sessionsFlow.value.filterNot { it.id == sessionId }
        pointsMap.remove(sessionId)
    }

    override fun observeLocationPoints(sessionId: Long): Flow<List<LocationPointEntity>> =
        MutableStateFlow(pointsMap[sessionId].orEmpty())

    override fun observeAllLocationPoints(): Flow<List<LocationPointEntity>> =
        MutableStateFlow(pointsMap.values.flatten().sortedBy { it.recordedAtEpochMs })

    override fun observeLocationPointsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<LocationPointEntity>> =
        MutableStateFlow(
            pointsMap.values.flatten()
                .filter { it.recordedAtEpochMs in startEpochMs..endEpochMs }
                .sortedBy { it.recordedAtEpochMs },
        )

    override suspend fun getLocationPoints(sessionId: Long): List<LocationPointEntity> =
        pointsMap[sessionId].orEmpty()

    override suspend fun insertLocationPoint(point: LocationPointEntity): Long {
        val list = pointsMap[point.sessionId].orEmpty() + point
        pointsMap[point.sessionId] = list
        return list.size.toLong()
    }

    override suspend fun insertLocationPoints(points: List<LocationPointEntity>) {
        points.groupBy { it.sessionId }.forEach { (sid, pts) ->
            pointsMap[sid] = pointsMap[sid].orEmpty() + pts
        }
    }

    override suspend fun deleteLocationPointsForSession(sessionId: Long) {
        pointsMap.remove(sessionId)
    }
}

internal class FakeHydrationDao(
    initialLogs: List<HydrationLogEntity> = emptyList(),
) : HydrationDao {
    private val logsFlow = MutableStateFlow(initialLogs)
    private val presetsFlow = MutableStateFlow<List<VesselPresetEntity>>(emptyList())

    override fun observeLogsInRange(startMs: Long, endMs: Long): Flow<List<HydrationLogEntity>> =
        logsFlow.map { list -> list.filter { it.loggedAtEpochMs in startMs..endMs } }

    override fun observeAllLogs(): Flow<List<HydrationLogEntity>> =
        logsFlow.map { it.sortedByDescending { log -> log.loggedAtEpochMs } }

    override fun observeEffectiveMlInRange(startMs: Long, endMs: Long): Flow<Int> =
        logsFlow.map { list -> list.filter { it.loggedAtEpochMs in startMs..endMs }.sumOf { it.effectiveMl } }

    override suspend fun insertLog(log: HydrationLogEntity): Long {
        val id = if (log.id == 0L) (logsFlow.value.size + 1L) else log.id
        logsFlow.value = logsFlow.value + log.copy(id = id)
        return id
    }

    override suspend fun deleteLog(id: Long) {
        logsFlow.value = logsFlow.value.filterNot { it.id == id }
    }

    override fun observeVesselPresets(): Flow<List<VesselPresetEntity>> = presetsFlow
    override suspend fun getVesselPresets(): List<VesselPresetEntity> = presetsFlow.value
    override suspend fun insertVesselPreset(preset: VesselPresetEntity): Long = 1L
    override suspend fun insertVesselPresets(presets: List<VesselPresetEntity>) {}
    override suspend fun updateVesselPreset(preset: VesselPresetEntity) {}
    override suspend fun deleteVesselPreset(id: Long) {}
}

internal class FakeUtilityDao(
    initialPinned: List<UtilityItemEntity> = emptyList(),
) : UtilityDao {
    private val itemsFlow = MutableStateFlow(initialPinned)
    private val profilesFlow = MutableStateFlow<List<UtilityProfileEntity>>(emptyList())

    override fun observeProfiles(): Flow<List<UtilityProfileEntity>> = profilesFlow
    override suspend fun getProfiles(): List<UtilityProfileEntity> = profilesFlow.value
    override suspend fun insertProfile(profile: UtilityProfileEntity): Long = 1L
    override suspend fun updateProfile(profile: UtilityProfileEntity) {}
    override suspend fun deleteProfile(id: Long) {}
    override fun observeItemsForProfile(profileId: Long): Flow<List<UtilityItemEntity>> = itemsFlow
    override fun observeAllItems(): Flow<List<UtilityItemEntity>> = itemsFlow
    override fun observePinnedItems(): Flow<List<UtilityItemEntity>> =
        itemsFlow.map { list -> list.filter { it.isPinned } }
    override suspend fun getItemById(id: Long): UtilityItemEntity? = itemsFlow.value.firstOrNull { it.id == id }
    override suspend fun insertItem(item: UtilityItemEntity): Long = 1L
    override suspend fun updateItem(item: UtilityItemEntity) {}
    override suspend fun deleteItem(id: Long) {}
    override fun observeTapLogsForItem(utilityItemId: Long): Flow<List<CounterTapLogEntity>> = MutableStateFlow(emptyList())
    override fun observeTapLogsInRange(utilityItemId: Long, startMs: Long, endMs: Long): Flow<List<CounterTapLogEntity>> = MutableStateFlow(emptyList())
    override suspend fun getLatestTapLogForItem(utilityItemId: Long): CounterTapLogEntity? = null
    override suspend fun insertTapLog(log: CounterTapLogEntity): Long = 1L
    override suspend fun deleteTapLogsForItem(utilityItemId: Long) {}
}

internal class FakePrivacyZoneDao(
    initialZones: List<PrivacyZoneEntity> = emptyList(),
) : PrivacyZoneDao {
    private val zonesFlow = MutableStateFlow(initialZones)
    private var nextId = (initialZones.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeAllZones(): Flow<List<PrivacyZoneEntity>> =
        zonesFlow.map { it.sortedByDescending { z -> z.createdAtEpochMs } }

    override fun observeEnabledZones(): Flow<List<PrivacyZoneEntity>> =
        zonesFlow.map { list -> list.filter { it.isEnabled } }

    override suspend fun getEnabledZones(): List<PrivacyZoneEntity> =
        zonesFlow.value.filter { it.isEnabled }

    override suspend fun insertZone(zone: PrivacyZoneEntity): Long {
        val id = if (zone.id == 0L) nextId++ else zone.id
        zonesFlow.value = zonesFlow.value.filterNot { it.id == id } + zone.copy(id = id)
        return id
    }

    override suspend fun updateZone(zone: PrivacyZoneEntity) {
        zonesFlow.value = zonesFlow.value.map { if (it.id == zone.id) zone else it }
    }

    override suspend fun deleteZone(zone: PrivacyZoneEntity) {
        zonesFlow.value = zonesFlow.value.filterNot { it.id == zone.id }
    }

    override suspend fun deleteZoneById(id: Long) {
        zonesFlow.value = zonesFlow.value.filterNot { it.id == id }
    }
}

internal class FakeHealthConnectGateway(
    var currentAvailability: HealthConnectAvailability = HealthConnectAvailability.Available,
    var currentGrantedPermissions: Set<String> = emptySet(),
    var stepsTotal: Long = 6_420L,
    var activeCalories: Double = 385.0,
    var hydrationMl: Double = 1_750.0,
    var latestWeightKg: Double? = 71.5,
) : HealthConnectGateway {
    val insertedWeights = mutableListOf<Double>()
    val insertedHydrations = mutableListOf<Double>()
    val insertedSteps = mutableListOf<Long>()
    val insertedCalories = mutableListOf<Double>()

    override fun getAvailability(): HealthConnectAvailability = currentAvailability
    override suspend fun getGrantedPermissions(): Set<String> = currentGrantedPermissions
    override suspend fun aggregateSteps(start: Instant, end: Instant): Long = stepsTotal
    override suspend fun aggregateActiveCaloriesKcal(start: Instant, end: Instant): Double = activeCalories
    override suspend fun aggregateHydrationMl(start: Instant, end: Instant): Double = hydrationMl
    override suspend fun readLatestWeightKg(start: Instant, end: Instant): Double? = latestWeightKg

    override suspend fun insertSteps(count: Long, start: Instant, end: Instant) {
        insertedSteps += count
    }

    override suspend fun insertActiveCalories(kcal: Double, start: Instant, end: Instant) {
        insertedCalories += kcal
    }

    override suspend fun insertHydration(volumeMl: Double, start: Instant, end: Instant) {
        insertedHydrations += volumeMl
    }

    override suspend fun insertWeight(weightKg: Double, time: Instant) {
        insertedWeights += weightKg
    }
}

internal class FakeNutritionDao(
    initialLogs: List<NutritionLogEntity> = emptyList(),
) : NutritionDao {
    private val logsFlow = MutableStateFlow(initialLogs)
    private val cachedFoodsFlow = MutableStateFlow<List<CachedFoodEntity>>(emptyList())
    private var nextLogId = (initialLogs.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeLogsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<NutritionLogEntity>> =
        logsFlow.map { list ->
            list.filter { it.loggedAtEpochMs in startEpochMs..endEpochMs }
                .sortedByDescending { it.loggedAtEpochMs }
        }

    override suspend fun getLogsInRange(startEpochMs: Long, endEpochMs: Long): List<NutritionLogEntity> =
        logsFlow.value.filter { it.loggedAtEpochMs in startEpochMs..endEpochMs }
            .sortedByDescending { it.loggedAtEpochMs }

    override fun observeRecentLogs(limit: Int): Flow<List<NutritionLogEntity>> =
        logsFlow.map { list -> list.sortedByDescending { it.loggedAtEpochMs }.take(limit) }

    override suspend fun insertLog(log: NutritionLogEntity): Long {
        val id = if (log.id == 0L) nextLogId++ else log.id
        logsFlow.value = logsFlow.value.filterNot { it.id == id } + log.copy(id = id)
        return id
    }

    override suspend fun updateLog(log: NutritionLogEntity) {
        logsFlow.value = logsFlow.value.map { if (it.id == log.id) log else it }
    }

    override suspend fun deleteLog(id: Long) {
        logsFlow.value = logsFlow.value.filterNot { it.id == id }
    }

    override fun observeCachedFoods(): Flow<List<CachedFoodEntity>> = cachedFoodsFlow
    override fun observeFavoriteFoods(): Flow<List<CachedFoodEntity>> =
        cachedFoodsFlow.map { list -> list.filter { it.isFavorite } }
    override fun observeCustomFoods(): Flow<List<CachedFoodEntity>> =
        cachedFoodsFlow.map { list -> list.filter { it.source == "CUSTOM" } }
    override suspend fun getCachedFoodById(foodId: String): CachedFoodEntity? =
        cachedFoodsFlow.value.firstOrNull { it.foodId == foodId }
    override suspend fun searchCachedFoods(query: String): List<CachedFoodEntity> =
        cachedFoodsFlow.value.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.brandName.orEmpty().contains(query, ignoreCase = true)
        }
    override suspend fun upsertCachedFood(food: CachedFoodEntity) {
        cachedFoodsFlow.value = cachedFoodsFlow.value.filterNot { it.foodId == food.foodId } + food
    }
    override suspend fun setFavorite(foodId: String, isFavorite: Boolean) {
        cachedFoodsFlow.value = cachedFoodsFlow.value.map {
            if (it.foodId == foodId) it.copy(isFavorite = isFavorite) else it
        }
    }
    override suspend fun deleteCachedFood(foodId: String) {
        cachedFoodsFlow.value = cachedFoodsFlow.value.filterNot { it.foodId == foodId }
    }
}

internal class FakeDataExportSharer : DataExportSharer {
    data class CapturedShare(
        val fileName: String,
        val mimeType: String,
        val content: String,
        val trimmedPrivacyPoints: Int,
    )

    val shares = mutableListOf<CapturedShare>()

    override fun shareTextFile(
        fileName: String,
        mimeType: String,
        content: String,
        chooserTitle: String,
        trimmedPrivacyPoints: Int,
    ): ExportShareResult {
        shares += CapturedShare(fileName, mimeType, content, trimmedPrivacyPoints)
        return ExportShareResult.Shared(
            fileName = fileName,
            byteCount = content.toByteArray(Charsets.UTF_8).size,
            trimmedPrivacyPoints = trimmedPrivacyPoints,
        )
    }
}
