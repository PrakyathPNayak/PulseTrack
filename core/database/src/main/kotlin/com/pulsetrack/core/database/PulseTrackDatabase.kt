package com.pulsetrack.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Database(
    entities = [
        UserProfileEntity::class,
        WeightLogEntity::class,
        TrackingSessionEntity::class,
        LocationPointEntity::class,
        HydrationLogEntity::class,
        VesselPresetEntity::class,
        UtilityProfileEntity::class,
        UtilityItemEntity::class,
        CounterTapLogEntity::class,
        PrivacyZoneEntity::class,
        NutritionLogEntity::class,
        CachedFoodEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class PulseTrackDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun trackingDao(): TrackingDao
    abstract fun hydrationDao(): HydrationDao
    abstract fun utilityDao(): UtilityDao
    abstract fun privacyZoneDao(): PrivacyZoneDao
    abstract fun nutritionDao(): NutritionDao

    companion object {
        const val DATABASE_NAME = "pulsetrack.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE tracking_sessions ADD COLUMN title TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "ALTER TABLE tracking_sessions ADD COLUMN sessionKind TEXT NOT NULL DEFAULT 'ACTIVITY_SESSION'",
                )
                db.execSQL(
                    "ALTER TABLE tracking_sessions ADD COLUMN movingDurationMs INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE tracking_sessions ADD COLUMN perceivedEffort INTEGER DEFAULT NULL",
                )
                db.execSQL(
                    "UPDATE tracking_sessions SET movingDurationMs = activeDurationMs WHERE movingDurationMs = 0",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `nutrition_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `foodId` TEXT NOT NULL,
                        `foodName` TEXT NOT NULL,
                        `brandName` TEXT,
                        `mealType` TEXT NOT NULL,
                        `servingDescription` TEXT NOT NULL,
                        `servingsCount` REAL NOT NULL,
                        `caloriesKcal` REAL NOT NULL,
                        `proteinGrams` REAL NOT NULL,
                        `carbsGrams` REAL NOT NULL,
                        `fatGrams` REAL NOT NULL,
                        `saturatedFatGrams` REAL NOT NULL,
                        `polyunsaturatedFatGrams` REAL NOT NULL,
                        `monounsaturatedFatGrams` REAL NOT NULL,
                        `transFatGrams` REAL NOT NULL,
                        `cholesterolMg` REAL NOT NULL,
                        `sodiumMg` REAL NOT NULL,
                        `potassiumMg` REAL NOT NULL,
                        `fiberGrams` REAL NOT NULL,
                        `sugarGrams` REAL NOT NULL,
                        `addedSugarsGrams` REAL NOT NULL,
                        `vitaminAMcg` REAL NOT NULL,
                        `vitaminCMg` REAL NOT NULL,
                        `vitaminDMcg` REAL NOT NULL,
                        `calciumMg` REAL NOT NULL,
                        `ironMg` REAL NOT NULL,
                        `source` TEXT NOT NULL,
                        `loggedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_nutrition_logs_loggedAtEpochMs` ON `nutrition_logs` (`loggedAtEpochMs`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_foods` (
                        `foodId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `brandName` TEXT,
                        `foodType` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `servingsJson` TEXT NOT NULL,
                        `allergensJson` TEXT NOT NULL,
                        `preferencesJson` TEXT NOT NULL,
                        `foodUrl` TEXT,
                        `isFavorite` INTEGER NOT NULL,
                        `lastUsedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`foodId`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
