package com.pulsetrack.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pulsetrack.core.model.SessionKind

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val name: String,
    val ageYears: Int,
    val gender: String,
    val heightCm: Double,
    val weightKg: Double,
    val dailyStepGoal: Int,
    val dailyActiveCalorieGoal: Int,
    val dailyHydrationBaseOverrideMl: Int?,
    val unitSystem: String,
    val activityMultiplier: Double,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "weight_logs",
    indices = [Index(value = ["recordedAtEpochMs"])],
)
data class WeightLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val weightKg: Double,
    val recordedAtEpochMs: Long,
    val note: String,
)

@Entity(
    tableName = "tracking_sessions",
    indices = [Index(value = ["startedAtEpochMs"])],
)
data class TrackingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val activityType: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val activeDurationMs: Long,
    val distanceMeters: Double,
    val steps: Int,
    val elevationGainMeters: Double,
    val elevationLossMeters: Double,
    val activeCaloriesKcal: Double,
    val averagePaceSecPerKm: Double,
    val maxSpeedMps: Double,
    val elevationSource: String,
    val isCompleted: Boolean,
    val notes: String,
    @ColumnInfo(defaultValue = "") val title: String = "",
    @ColumnInfo(defaultValue = "'ACTIVITY_SESSION'") val sessionKind: String = SessionKind.ACTIVITY_SESSION.name,
    @ColumnInfo(defaultValue = "0") val movingDurationMs: Long = 0L,
    @ColumnInfo(defaultValue = "NULL") val perceivedEffort: Int? = null,
)

@Entity(
    tableName = "location_points",
    foreignKeys = [
        ForeignKey(
            entity = TrackingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["recordedAtEpochMs"]),
    ],
)
data class LocationPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val barometricAltitudeMeters: Double?,
    val accuracyMeters: Float,
    val speedMps: Float,
    val recordedAtEpochMs: Long,
    val isMaskedByPrivacyZone: Boolean,
)

@Entity(
    tableName = "hydration_logs",
    indices = [Index(value = ["loggedAtEpochMs"])],
)
data class HydrationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val amountMl: Int,
    val effectiveMl: Int,
    val drinkType: String,
    val vesselName: String?,
    val loggedAtEpochMs: Long,
)

@Entity(tableName = "vessel_presets")
data class VesselPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val volumeMl: Int,
    val defaultDrinkType: String,
    val iconKey: String,
    val sortOrder: Int,
)

@Entity(tableName = "utility_profiles")
data class UtilityProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String,
    val sortOrder: Int,
    val isDefault: Boolean,
)

@Entity(
    tableName = "utility_items",
    foreignKeys = [
        ForeignKey(
            entity = UtilityProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profileId"])],
)
data class UtilityItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: Long,
    val name: String,
    val type: String,
    val sortOrder: Int,
    val configJson: String,
    val isPinned: Boolean,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "counter_tap_logs",
    foreignKeys = [
        ForeignKey(
            entity = UtilityItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["utilityItemId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["utilityItemId"]),
        Index(value = ["tappedAtEpochMs"]),
    ],
)
data class CounterTapLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val utilityItemId: Long,
    val delta: Int,
    val resultingValue: Int,
    val tappedAtEpochMs: Long,
)

@Entity(tableName = "privacy_zones")
data class PrivacyZoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val radiusMeters: Double,
    val isEnabled: Boolean,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "nutrition_logs",
    indices = [Index(value = ["loggedAtEpochMs"])],
)
data class NutritionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val foodId: String,
    val foodName: String,
    val brandName: String?,
    val mealType: String,
    val servingDescription: String,
    val servingsCount: Double,
    val caloriesKcal: Double,
    val proteinGrams: Double,
    val carbsGrams: Double,
    val fatGrams: Double,
    val saturatedFatGrams: Double,
    val polyunsaturatedFatGrams: Double,
    val monounsaturatedFatGrams: Double,
    val transFatGrams: Double,
    val cholesterolMg: Double,
    val sodiumMg: Double,
    val potassiumMg: Double,
    val fiberGrams: Double,
    val sugarGrams: Double,
    val addedSugarsGrams: Double,
    val vitaminAMcg: Double,
    val vitaminCMg: Double,
    val vitaminDMcg: Double,
    val calciumMg: Double,
    val ironMg: Double,
    val source: String,
    val loggedAtEpochMs: Long,
)

@Entity(tableName = "cached_foods")
data class CachedFoodEntity(
    @PrimaryKey val foodId: String,
    val name: String,
    val brandName: String?,
    val foodType: String,
    val source: String,
    val servingsJson: String,
    val allergensJson: String,
    val preferencesJson: String,
    val foodUrl: String?,
    val isFavorite: Boolean,
    val lastUsedEpochMs: Long,
)
