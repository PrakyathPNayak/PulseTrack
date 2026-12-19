package com.pulsetrack.feature.nutrition

import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.UserPreferences
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.CalorieGoalMode
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UserProfile
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface NutritionPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setCalorieGoalMode(mode: CalorieGoalMode)
    suspend fun setCustomDailyCalorieGoal(goalKcal: Int?)
    suspend fun setMacroSplit(proteinPct: Int, carbsPct: Int, fatPct: Int)
    suspend fun setFatSecretCredentials(
        clientId: String,
        clientSecret: String,
        proxyBaseUrl: String,
    )
}

@Singleton
class DataStoreNutritionPreferencesRepository @Inject constructor(
    private val dataStore: UserPreferencesDataStore,
) : NutritionPreferencesRepository {
    override val preferences: Flow<UserPreferences> = dataStore.preferences

    override suspend fun setCalorieGoalMode(mode: CalorieGoalMode) {
        dataStore.setCalorieGoalMode(mode)
    }

    override suspend fun setCustomDailyCalorieGoal(goalKcal: Int?) {
        dataStore.setCustomDailyCalorieGoal(goalKcal)
    }

    override suspend fun setMacroSplit(proteinPct: Int, carbsPct: Int, fatPct: Int) {
        dataStore.setMacroSplit(proteinPct, carbsPct, fatPct)
    }

    override suspend fun setFatSecretCredentials(
        clientId: String,
        clientSecret: String,
        proxyBaseUrl: String,
    ) {
        dataStore.setFatSecretCredentials(clientId, clientSecret, proxyBaseUrl)
    }
}

interface NutritionContextRepository {
    fun observeProfile(): Flow<UserProfile?>
    fun observeSessionsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TrackingSession>>
}

@Singleton
class RoomNutritionContextRepository @Inject constructor(
    private val userProfileDao: UserProfileDao,
    private val trackingDao: TrackingDao,
) : NutritionContextRepository {
    override fun observeProfile(): Flow<UserProfile?> =
        userProfileDao.observeProfile().map { it?.toModel() }

    override fun observeSessionsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<TrackingSession>> =
        trackingDao.observeSessionsInRange(startEpochMs, endEpochMs)
            .map { entities -> entities.map { it.toModel() } }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NutritionDependenciesModule {

    @Binds
    @Singleton
    abstract fun bindNutritionPreferencesRepository(
        impl: DataStoreNutritionPreferencesRepository,
    ): NutritionPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindNutritionContextRepository(
        impl: RoomNutritionContextRepository,
    ): NutritionContextRepository
}
