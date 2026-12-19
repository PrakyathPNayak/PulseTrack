package com.pulsetrack.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = 1 LIMIT 1")
    suspend fun getProfile(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM weight_logs ORDER BY recordedAtEpochMs DESC")
    fun observeWeightLogs(): Flow<List<WeightLogEntity>>

    @Query("SELECT * FROM weight_logs WHERE recordedAtEpochMs BETWEEN :startMs AND :endMs ORDER BY recordedAtEpochMs ASC")
    fun observeWeightLogsInRange(startMs: Long, endMs: Long): Flow<List<WeightLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeightLog(log: WeightLogEntity): Long

    @Query("DELETE FROM weight_logs WHERE id = :id")
    suspend fun deleteWeightLog(id: Long)
}

@Dao
interface TrackingDao {
    @Query("SELECT * FROM tracking_sessions ORDER BY startedAtEpochMs DESC")
    fun observeAllSessions(): Flow<List<TrackingSessionEntity>>

    @Query("SELECT * FROM tracking_sessions WHERE startedAtEpochMs BETWEEN :startEpochMs AND :endEpochMs ORDER BY startedAtEpochMs DESC")
    fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSessionEntity>>

    @Query("SELECT * FROM tracking_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSessionById(sessionId: Long): Flow<TrackingSessionEntity?>

    @Query("SELECT * FROM tracking_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): TrackingSessionEntity?

    @Query("SELECT * FROM tracking_sessions WHERE isCompleted = 0 ORDER BY startedAtEpochMs DESC LIMIT 1")
    suspend fun getActiveSession(): TrackingSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TrackingSessionEntity): Long

    @Update
    suspend fun updateSession(session: TrackingSessionEntity)

    @Query(
        "UPDATE tracking_sessions SET title = :title, activityType = :activityType, notes = :notes, perceivedEffort = :perceivedEffort WHERE id = :sessionId",
    )
    suspend fun updateSessionMetadata(
        sessionId: Long,
        title: String,
        activityType: String,
        notes: String,
        perceivedEffort: Int?,
    )

    @Query("DELETE FROM tracking_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("SELECT * FROM location_points WHERE sessionId = :sessionId ORDER BY recordedAtEpochMs ASC")
    fun observeLocationPoints(sessionId: Long): Flow<List<LocationPointEntity>>

    @Query("SELECT * FROM location_points ORDER BY recordedAtEpochMs ASC")
    fun observeAllLocationPoints(): Flow<List<LocationPointEntity>>

    @Query("SELECT * FROM location_points WHERE recordedAtEpochMs BETWEEN :startEpochMs AND :endEpochMs ORDER BY recordedAtEpochMs ASC")
    fun observeLocationPointsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<LocationPointEntity>>

    @Query("SELECT * FROM location_points WHERE sessionId = :sessionId ORDER BY recordedAtEpochMs ASC")
    suspend fun getLocationPoints(sessionId: Long): List<LocationPointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocationPoint(point: LocationPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocationPoints(points: List<LocationPointEntity>)

    @Query("DELETE FROM location_points WHERE sessionId = :sessionId")
    suspend fun deleteLocationPointsForSession(sessionId: Long)
}

@Dao
interface HydrationDao {
    @Query("SELECT * FROM hydration_logs WHERE loggedAtEpochMs BETWEEN :startMs AND :endMs ORDER BY loggedAtEpochMs DESC")
    fun observeLogsInRange(startMs: Long, endMs: Long): Flow<List<HydrationLogEntity>>

    @Query("SELECT * FROM hydration_logs ORDER BY loggedAtEpochMs DESC")
    fun observeAllLogs(): Flow<List<HydrationLogEntity>>

    @Query("SELECT COALESCE(SUM(effectiveMl), 0) FROM hydration_logs WHERE loggedAtEpochMs BETWEEN :startMs AND :endMs")
    fun observeEffectiveMlInRange(startMs: Long, endMs: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HydrationLogEntity): Long

    @Query("DELETE FROM hydration_logs WHERE id = :id")
    suspend fun deleteLog(id: Long)

    @Query("SELECT * FROM vessel_presets ORDER BY sortOrder ASC, id ASC")
    fun observeVesselPresets(): Flow<List<VesselPresetEntity>>

    @Query("SELECT * FROM vessel_presets ORDER BY sortOrder ASC, id ASC")
    suspend fun getVesselPresets(): List<VesselPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVesselPreset(preset: VesselPresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVesselPresets(presets: List<VesselPresetEntity>)

    @Update
    suspend fun updateVesselPreset(preset: VesselPresetEntity)

    @Query("DELETE FROM vessel_presets WHERE id = :id")
    suspend fun deleteVesselPreset(id: Long)
}

@Dao
interface UtilityDao {
    @Query("SELECT * FROM utility_profiles ORDER BY sortOrder ASC, id ASC")
    fun observeProfiles(): Flow<List<UtilityProfileEntity>>

    @Query("SELECT * FROM utility_profiles ORDER BY sortOrder ASC, id ASC")
    suspend fun getProfiles(): List<UtilityProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: UtilityProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: UtilityProfileEntity)

    @Query("DELETE FROM utility_profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    @Query("SELECT * FROM utility_items WHERE profileId = :profileId ORDER BY sortOrder ASC, id ASC")
    fun observeItemsForProfile(profileId: Long): Flow<List<UtilityItemEntity>>

    @Query("SELECT * FROM utility_items ORDER BY sortOrder ASC, id ASC")
    fun observeAllItems(): Flow<List<UtilityItemEntity>>

    @Query("SELECT * FROM utility_items WHERE isPinned = 1 ORDER BY sortOrder ASC, id ASC")
    fun observePinnedItems(): Flow<List<UtilityItemEntity>>

    @Query("SELECT * FROM utility_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): UtilityItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: UtilityItemEntity): Long

    @Update
    suspend fun updateItem(item: UtilityItemEntity)

    @Query("DELETE FROM utility_items WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("SELECT * FROM counter_tap_logs WHERE utilityItemId = :utilityItemId ORDER BY tappedAtEpochMs DESC")
    fun observeTapLogsForItem(utilityItemId: Long): Flow<List<CounterTapLogEntity>>

    @Query("SELECT * FROM counter_tap_logs WHERE utilityItemId = :utilityItemId AND tappedAtEpochMs BETWEEN :startMs AND :endMs ORDER BY tappedAtEpochMs DESC")
    fun observeTapLogsInRange(utilityItemId: Long, startMs: Long, endMs: Long): Flow<List<CounterTapLogEntity>>

    @Query("SELECT * FROM counter_tap_logs WHERE utilityItemId = :utilityItemId ORDER BY tappedAtEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestTapLogForItem(utilityItemId: Long): CounterTapLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTapLog(log: CounterTapLogEntity): Long

    @Query("DELETE FROM counter_tap_logs WHERE utilityItemId = :utilityItemId")
    suspend fun deleteTapLogsForItem(utilityItemId: Long)
}

@Dao
interface PrivacyZoneDao {
    @Query("SELECT * FROM privacy_zones ORDER BY createdAtEpochMs DESC")
    fun observeAllZones(): Flow<List<PrivacyZoneEntity>>

    @Query("SELECT * FROM privacy_zones WHERE isEnabled = 1 ORDER BY createdAtEpochMs DESC")
    fun observeEnabledZones(): Flow<List<PrivacyZoneEntity>>

    @Query("SELECT * FROM privacy_zones WHERE isEnabled = 1")
    suspend fun getEnabledZones(): List<PrivacyZoneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertZone(zone: PrivacyZoneEntity): Long

    @Update
    suspend fun updateZone(zone: PrivacyZoneEntity)

    @Delete
    suspend fun deleteZone(zone: PrivacyZoneEntity)

    @Query("DELETE FROM privacy_zones WHERE id = :id")
    suspend fun deleteZoneById(id: Long)
}

@Dao
interface NutritionDao {
    @Query("SELECT * FROM nutrition_logs WHERE loggedAtEpochMs BETWEEN :startEpochMs AND :endEpochMs ORDER BY loggedAtEpochMs DESC, id DESC")
    fun observeLogsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<NutritionLogEntity>>

    @Query("SELECT * FROM nutrition_logs WHERE loggedAtEpochMs BETWEEN :startEpochMs AND :endEpochMs ORDER BY loggedAtEpochMs DESC, id DESC")
    suspend fun getLogsInRange(startEpochMs: Long, endEpochMs: Long): List<NutritionLogEntity>

    @Query("SELECT * FROM nutrition_logs ORDER BY loggedAtEpochMs DESC, id DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 30): Flow<List<NutritionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: NutritionLogEntity): Long

    @Update
    suspend fun updateLog(log: NutritionLogEntity)

    @Query("DELETE FROM nutrition_logs WHERE id = :id")
    suspend fun deleteLog(id: Long)

    @Query("SELECT * FROM cached_foods ORDER BY isFavorite DESC, lastUsedEpochMs DESC, name ASC")
    fun observeCachedFoods(): Flow<List<CachedFoodEntity>>

    @Query("SELECT * FROM cached_foods WHERE isFavorite = 1 ORDER BY lastUsedEpochMs DESC, name ASC")
    fun observeFavoriteFoods(): Flow<List<CachedFoodEntity>>

    @Query("SELECT * FROM cached_foods WHERE source = 'CUSTOM' ORDER BY lastUsedEpochMs DESC, name ASC")
    fun observeCustomFoods(): Flow<List<CachedFoodEntity>>

    @Query("SELECT * FROM cached_foods WHERE foodId = :foodId LIMIT 1")
    suspend fun getCachedFoodById(foodId: String): CachedFoodEntity?

    @Query(
        "SELECT * FROM cached_foods WHERE name LIKE '%' || :query || '%' OR COALESCE(brandName, '') LIKE '%' || :query || '%' ORDER BY isFavorite DESC, lastUsedEpochMs DESC, name ASC",
    )
    suspend fun searchCachedFoods(query: String): List<CachedFoodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedFood(food: CachedFoodEntity)

    @Query("UPDATE cached_foods SET isFavorite = :isFavorite WHERE foodId = :foodId")
    suspend fun setFavorite(foodId: String, isFavorite: Boolean)

    @Query("DELETE FROM cached_foods WHERE foodId = :foodId")
    suspend fun deleteCachedFood(foodId: String)
}
