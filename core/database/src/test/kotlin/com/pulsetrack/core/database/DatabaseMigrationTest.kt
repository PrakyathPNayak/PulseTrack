package com.pulsetrack.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulsetrack.core.model.SessionKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    @Test
    fun `MIGRATION_1_2 preserves existing tracking sessions and points with schema validation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_1_2.db"
        context.deleteDatabase(dbName)

        // Create an authentic v1 SQLite database matching exported schema 1.json
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1Db ->
            V1_SCHEMA_STATEMENTS.forEach { sql -> v1Db.execSQL(sql) }
            v1Db.execSQL(
                """
                INSERT INTO tracking_sessions (
                    id, activityType, startedAtEpochMs, endedAtEpochMs, activeDurationMs,
                    distanceMeters, steps, elevationGainMeters, elevationLossMeters,
                    activeCaloriesKcal, averagePaceSecPerKm, maxSpeedMps,
                    elevationSource, isCompleted, notes
                ) VALUES (
                    7, 'HIKING', 1700000000000, 1700003600000, 3450000,
                    8200.5, 10400, 310.0, 295.0,
                    540.0, 420.7, 2.8,
                    'BAROMETER', 1, 'Summit loop'
                )
                """.trimIndent(),
            )
            v1Db.execSQL(
                """
                INSERT INTO location_points (
                    id, sessionId, latitude, longitude, altitudeMeters,
                    barometricAltitudeMeters, accuracyMeters, speedMps,
                    recordedAtEpochMs, isMaskedByPrivacyZone
                ) VALUES (
                    101, 7, 37.7749, -122.4194, 42.0,
                    41.5, 5.0, 2.1,
                    1700000060000, 0
                )
                """.trimIndent(),
            )
            v1Db.version = 1
        }

        // Open with Room v2 + MIGRATION_1_2: triggers full Room schema validation
        val migratedDb = Room.databaseBuilder(context, PulseTrackDatabase::class.java, dbName)
            .addMigrations(PulseTrackDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val session = migratedDb.trackingDao().getSessionById(7L)
            assertNotNull(session)
            assertEquals("HIKING", session!!.activityType)
            assertEquals(3_450_000L, session.activeDurationMs)
            assertEquals("", session.title)
            assertEquals(SessionKind.ACTIVITY_SESSION.name, session.sessionKind)
            assertEquals(3_450_000L, session.movingDurationMs)
            assertNull(session.perceivedEffort)
            assertEquals("Summit loop", session.notes)

            val points = migratedDb.trackingDao().observeAllLocationPoints().first()
            assertEquals(1, points.size)
            assertEquals(7L, points.first().sessionId)
            assertEquals(37.7749, points.first().latitude, 1e-6)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    private companion object {
        val V1_SCHEMA_STATEMENTS = listOf(
            "CREATE TABLE IF NOT EXISTS `user_profiles` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `ageYears` INTEGER NOT NULL, `gender` TEXT NOT NULL, `heightCm` REAL NOT NULL, `weightKg` REAL NOT NULL, `dailyStepGoal` INTEGER NOT NULL, `dailyActiveCalorieGoal` INTEGER NOT NULL, `dailyHydrationBaseOverrideMl` INTEGER, `unitSystem` TEXT NOT NULL, `activityMultiplier` REAL NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `weight_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `weightKg` REAL NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL, `note` TEXT NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_weight_logs_recordedAtEpochMs` ON `weight_logs` (`recordedAtEpochMs`)",
            "CREATE TABLE IF NOT EXISTS `tracking_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `activityType` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `endedAtEpochMs` INTEGER, `activeDurationMs` INTEGER NOT NULL, `distanceMeters` REAL NOT NULL, `steps` INTEGER NOT NULL, `elevationGainMeters` REAL NOT NULL, `elevationLossMeters` REAL NOT NULL, `activeCaloriesKcal` REAL NOT NULL, `averagePaceSecPerKm` REAL NOT NULL, `maxSpeedMps` REAL NOT NULL, `elevationSource` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `notes` TEXT NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_tracking_sessions_startedAtEpochMs` ON `tracking_sessions` (`startedAtEpochMs`)",
            "CREATE TABLE IF NOT EXISTS `location_points` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `altitudeMeters` REAL, `barometricAltitudeMeters` REAL, `accuracyMeters` REAL NOT NULL, `speedMps` REAL NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL, `isMaskedByPrivacyZone` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `tracking_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_location_points_sessionId` ON `location_points` (`sessionId`)",
            "CREATE INDEX IF NOT EXISTS `index_location_points_recordedAtEpochMs` ON `location_points` (`recordedAtEpochMs`)",
            "CREATE TABLE IF NOT EXISTS `hydration_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amountMl` INTEGER NOT NULL, `effectiveMl` INTEGER NOT NULL, `drinkType` TEXT NOT NULL, `vesselName` TEXT, `loggedAtEpochMs` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_hydration_logs_loggedAtEpochMs` ON `hydration_logs` (`loggedAtEpochMs`)",
            "CREATE TABLE IF NOT EXISTS `vessel_presets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `volumeMl` INTEGER NOT NULL, `defaultDrinkType` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `utility_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `iconKey` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isDefault` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `utility_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `configJson` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, FOREIGN KEY(`profileId`) REFERENCES `utility_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_utility_items_profileId` ON `utility_items` (`profileId`)",
            "CREATE TABLE IF NOT EXISTS `counter_tap_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `utilityItemId` INTEGER NOT NULL, `delta` INTEGER NOT NULL, `resultingValue` INTEGER NOT NULL, `tappedAtEpochMs` INTEGER NOT NULL, FOREIGN KEY(`utilityItemId`) REFERENCES `utility_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_counter_tap_logs_utilityItemId` ON `counter_tap_logs` (`utilityItemId`)",
            "CREATE INDEX IF NOT EXISTS `index_counter_tap_logs_tappedAtEpochMs` ON `counter_tap_logs` (`tappedAtEpochMs`)",
            "CREATE TABLE IF NOT EXISTS `privacy_zones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `centerLatitude` REAL NOT NULL, `centerLongitude` REAL NOT NULL, `radiusMeters` REAL NOT NULL, `isEnabled` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '090c4c6d394064337b87879cabde2036')",
        )
    }
}
