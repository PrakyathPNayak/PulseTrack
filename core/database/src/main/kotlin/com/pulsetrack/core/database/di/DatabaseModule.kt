package com.pulsetrack.core.database.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.pulsetrack.core.database.PulseTrackDatabase
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.NutritionDao
import com.pulsetrack.core.database.dao.PrivacyZoneDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.dao.UtilityDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePulseTrackDatabase(
        @ApplicationContext context: Context,
    ): PulseTrackDatabase = Room.databaseBuilder(
        context,
        PulseTrackDatabase::class.java,
        PulseTrackDatabase.DATABASE_NAME,
    )
        .addMigrations(
            PulseTrackDatabase.MIGRATION_1_2,
            PulseTrackDatabase.MIGRATION_2_3,
        )
        .fallbackToDestructiveMigrationOnDowngrade()
        .build()

    @Provides
    fun provideUserProfileDao(db: PulseTrackDatabase): UserProfileDao = db.userProfileDao()

    @Provides
    fun provideTrackingDao(db: PulseTrackDatabase): TrackingDao = db.trackingDao()

    @Provides
    fun provideHydrationDao(db: PulseTrackDatabase): HydrationDao = db.hydrationDao()

    @Provides
    fun provideUtilityDao(db: PulseTrackDatabase): UtilityDao = db.utilityDao()

    @Provides
    fun providePrivacyZoneDao(db: PulseTrackDatabase): PrivacyZoneDao = db.privacyZoneDao()

    @Provides
    fun provideNutritionDao(db: PulseTrackDatabase): NutritionDao = db.nutritionDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("pulsetrack_prefs") },
    )
}
