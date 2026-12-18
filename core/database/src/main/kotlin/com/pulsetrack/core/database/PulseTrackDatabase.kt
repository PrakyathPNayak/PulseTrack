package com.pulsetrack.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.database.entity.CounterTapLogEntity
import com.pulsetrack.core.database.entity.HydrationLogEntity
import com.pulsetrack.core.database.entity.LocationPointEntity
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
    ],
    version = 2,
    exportSchema = true,
)
abstract class PulseTrackDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun trackingDao(): TrackingDao
    abstract fun hydrationDao(): HydrationDao
    abstract fun utilityDao(): UtilityDao
    abstract fun privacyZoneDao(): PrivacyZoneDao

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
    }
}
