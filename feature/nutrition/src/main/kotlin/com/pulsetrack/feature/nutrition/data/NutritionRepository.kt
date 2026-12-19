package com.pulsetrack.feature.nutrition.data

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.database.dao.NutritionDao
import com.pulsetrack.core.database.mapper.toEntity
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.database.preferences.UserPreferencesDataStore
import com.pulsetrack.core.model.FoodItem
import com.pulsetrack.core.model.FoodServing
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionFacts
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.feature.nutrition.BuildConfig
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Immutable
enum class FoodSearchFilter(val displayName: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    CUSTOM("Custom"),
    OFFLINE("Offline"),
}

@Immutable
sealed interface FatSecretApiStatus {
    @Immutable
    data object Ready : FatSecretApiStatus

    @Immutable
    data class Live(val message: String = "Connected to FatSecret v5") : FatSecretApiStatus

    @Immutable
    data class IpNotAllowlisted(
        val detectedIp: String?,
        val message: String,
    ) : FatSecretApiStatus

    @Immutable
    data class InvalidCredentials(val message: String) : FatSecretApiStatus

    @Immutable
    data class RateLimited(val message: String) : FatSecretApiStatus

    @Immutable
    data class Offline(val message: String) : FatSecretApiStatus

    @Immutable
    data object NotConfigured : FatSecretApiStatus

    @Immutable
    data class Error(val message: String) : FatSecretApiStatus
}

data class FoodSearchResult(
    val items: List<FoodItem>,
    val apiStatus: FatSecretApiStatus,
    val isLiveResult: Boolean,
)

data class FatSecretBuildConfigCredentials(
    val clientId: String = BuildConfig.FATSECRET_CLIENT_ID,
    val clientSecret: String = BuildConfig.FATSECRET_CLIENT_SECRET,
)

interface NutritionRepository {
    val lastApiStatus: StateFlow<FatSecretApiStatus>

    fun observeLogsForDay(
        epochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Flow<List<NutritionLog>>

    fun observeLogsInRange(startEpochMs: Long, endEpochMs: Long): Flow<List<NutritionLog>>
    fun observeFavoriteFoods(): Flow<List<FoodItem>>
    fun observeCustomFoods(): Flow<List<FoodItem>>
    fun observeRecentFoods(): Flow<List<FoodItem>>

    suspend fun searchFoods(
        query: String,
        filter: FoodSearchFilter = FoodSearchFilter.ALL,
    ): FoodSearchResult

    suspend fun lookupFoodById(foodId: String): FatSecretResult<FoodItem>
    suspend fun fetchFoodDetail(food: FoodItem): FatSecretResult<FoodItem>

    suspend fun logFood(
        food: FoodItem,
        serving: FoodServing,
        servingsCount: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long

    suspend fun quickAddCalories(
        name: String,
        caloriesKcal: Double,
        proteinGrams: Double,
        carbsGrams: Double,
        fatGrams: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long

    suspend fun updateLog(log: NutritionLog)
    suspend fun deleteLog(id: Long)
    suspend fun restoreLog(log: NutritionLog): Long

    suspend fun saveCustomFood(
        name: String,
        brandName: String?,
        servingDescription: String,
        metricAmount: Double?,
        metricUnit: String?,
        nutrition: NutritionFacts,
    ): FoodItem

    suspend fun toggleFavorite(food: FoodItem): Boolean
    suspend fun resetApiStatus()
}

@Singleton
class DefaultNutritionRepository @Inject constructor(
    private val nutritionDao: NutritionDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val apiClient: FatSecretApiClient,
    private val buildConfigCredentials: FatSecretBuildConfigCredentials,
) : NutritionRepository {

    private val _lastApiStatus = MutableStateFlow<FatSecretApiStatus>(FatSecretApiStatus.Ready)
    override val lastApiStatus: StateFlow<FatSecretApiStatus> = _lastApiStatus.asStateFlow()

    override fun observeLogsForDay(
        epochDay: Long,
        zoneId: ZoneId,
    ): Flow<List<NutritionLog>> {
        val date = LocalDate.ofEpochDay(epochDay)
        val startMs = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return observeLogsInRange(startMs, endMs)
    }

    override fun observeLogsInRange(
        startEpochMs: Long,
        endEpochMs: Long,
    ): Flow<List<NutritionLog>> = nutritionDao.observeLogsInRange(startEpochMs, endEpochMs)
        .map { entities -> entities.map { it.toModel() } }

    override fun observeFavoriteFoods(): Flow<List<FoodItem>> = nutritionDao.observeFavoriteFoods()
        .map { entities -> entities.map { it.toModel() } }

    override fun observeCustomFoods(): Flow<List<FoodItem>> = nutritionDao.observeCustomFoods()
        .map { entities -> entities.map { it.toModel() } }

    override fun observeRecentFoods(): Flow<List<FoodItem>> = nutritionDao.observeCachedFoods()
        .map { entities ->
            entities
                .filter { it.lastUsedEpochMs > 0L }
                .sortedByDescending { it.lastUsedEpochMs }
                .take(30)
                .map { it.toModel() }
        }

    override suspend fun searchFoods(
        query: String,
        filter: FoodSearchFilter,
    ): FoodSearchResult {
        val cleanQuery = query.trim()
        val cachedEntities = nutritionDao.observeCachedFoods().first()
        val favoriteIds = cachedEntities.filter { it.isFavorite }.map { it.foodId }.toSet()

        fun applyFavorite(item: FoodItem): FoodItem =
            if (favoriteIds.contains(item.foodId)) item.copy(isFavorite = true) else item

        val localCachedMatches = if (cleanQuery.isEmpty()) {
            cachedEntities.map { it.toModel() }
        } else {
            nutritionDao.searchCachedFoods(cleanQuery).map { it.toModel() }
        }
        val offlineMatches = OfflineFoodCatalog.search(cleanQuery).map(::applyFavorite)

        val localResults: List<FoodItem> = when (filter) {
            FoodSearchFilter.FAVORITES -> localCachedMatches.filter { it.isFavorite }
            FoodSearchFilter.RECENT -> localCachedMatches.filter { cachedEntities.any { c -> c.foodId == it.foodId && c.lastUsedEpochMs > 0L } }
            FoodSearchFilter.CUSTOM -> localCachedMatches.filter { it.source == FoodSource.CUSTOM }
            FoodSearchFilter.OFFLINE -> offlineMatches
            FoodSearchFilter.ALL -> mergeFoods(localCachedMatches, offlineMatches)
        }

        // Only hit live FatSecret API when filter is ALL and query has at least 2 characters.
        if (filter != FoodSearchFilter.ALL || cleanQuery.length < 2) {
            val credentials = resolveActiveCredentials()
            if (!credentials.isConfigured && _lastApiStatus.value == FatSecretApiStatus.Ready) {
                _lastApiStatus.value = FatSecretApiStatus.NotConfigured
            }
            return FoodSearchResult(
                items = localResults,
                apiStatus = _lastApiStatus.value,
                isLiveResult = false,
            )
        }

        val credentials = resolveActiveCredentials()
        return when (val result = apiClient.searchFoods(query = cleanQuery, credentials = credentials)) {
            is FatSecretResult.Success -> {
                val now = System.currentTimeMillis()
                val liveFoods = result.data.map { food ->
                    val existing = cachedEntities.firstOrNull { it.foodId == food.foodId }
                    val merged = food.copy(isFavorite = existing?.isFavorite ?: false)
                    // Only overwrite cached detail if existing doesn't already have richer servings.
                    val existingServingsCount = existing?.toModel()?.servings?.size ?: 0
                    if (existing == null || merged.servings.size >= existingServingsCount) {
                        nutritionDao.upsertCachedFood(
                            merged.toEntity(lastUsedEpochMs = existing?.lastUsedEpochMs ?: now),
                        )
                    }
                    merged
                }
                val status = FatSecretApiStatus.Live()
                _lastApiStatus.value = status
                FoodSearchResult(
                    items = mergeFoods(liveFoods, localResults),
                    apiStatus = status,
                    isLiveResult = true,
                )
            }
            else -> {
                val status = result.toApiStatus()
                _lastApiStatus.value = status
                FoodSearchResult(
                    items = localResults,
                    apiStatus = status,
                    isLiveResult = false,
                )
            }
        }
    }

    override suspend fun lookupFoodById(foodId: String): FatSecretResult<FoodItem> {
        val cleanId = foodId.trim()
        val credentials = resolveActiveCredentials()
        val result = apiClient.getFoodById(cleanId, credentials)
        return when (result) {
            is FatSecretResult.Success -> {
                val existing = nutritionDao.getCachedFoodById(result.data.foodId)
                val merged = result.data.copy(isFavorite = existing?.isFavorite ?: false)
                nutritionDao.upsertCachedFood(
                    merged.toEntity(lastUsedEpochMs = System.currentTimeMillis()),
                )
                _lastApiStatus.value = FatSecretApiStatus.Live()
                FatSecretResult.Success(merged)
            }
            else -> {
                _lastApiStatus.value = result.toApiStatus()
                result
            }
        }
    }

    override suspend fun fetchFoodDetail(food: FoodItem): FatSecretResult<FoodItem> {
        if (food.source != FoodSource.FATSECRET) {
            val existing = nutritionDao.getCachedFoodById(food.foodId)
            return FatSecretResult.Success(
                existing?.toModel() ?: food,
            )
        }
        val credentials = resolveActiveCredentials()
        if (!credentials.isConfigured) {
            _lastApiStatus.value = FatSecretApiStatus.NotConfigured
            return FatSecretResult.NotConfigured
        }
        val result = apiClient.getFoodById(food.foodId, credentials)
        return when (result) {
            is FatSecretResult.Success -> {
                val existing = nutritionDao.getCachedFoodById(food.foodId)
                val merged = result.data.copy(isFavorite = existing?.isFavorite ?: food.isFavorite)
                nutritionDao.upsertCachedFood(
                    merged.toEntity(lastUsedEpochMs = System.currentTimeMillis()),
                )
                _lastApiStatus.value = FatSecretApiStatus.Live()
                FatSecretResult.Success(merged)
            }
            else -> {
                _lastApiStatus.value = result.toApiStatus()
                result
            }
        }
    }

    override suspend fun logFood(
        food: FoodItem,
        serving: FoodServing,
        servingsCount: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long {
        val safeCount = if (servingsCount.isFinite() && servingsCount > 0.0) servingsCount else 1.0
        val existing = nutritionDao.getCachedFoodById(food.foodId)
        val foodToCache = food.copy(isFavorite = existing?.isFavorite ?: food.isFavorite)
        nutritionDao.upsertCachedFood(foodToCache.toEntity(lastUsedEpochMs = loggedAtEpochMs))

        val log = NutritionLog(
            foodId = food.foodId,
            foodName = food.name,
            brandName = food.brandName,
            mealType = mealType,
            servingDescription = serving.description,
            servingsCount = safeCount,
            nutrition = serving.nutrition.scale(safeCount),
            source = food.source,
            loggedAtEpochMs = loggedAtEpochMs,
        )
        return nutritionDao.insertLog(log.toEntity())
    }

    override suspend fun quickAddCalories(
        name: String,
        caloriesKcal: Double,
        proteinGrams: Double,
        carbsGrams: Double,
        fatGrams: Double,
        mealType: MealType,
        loggedAtEpochMs: Long,
    ): Long {
        val cleanName = name.trim().ifBlank { "Quick Add" }
        val log = NutritionLog(
            foodId = "quick_${UUID.randomUUID()}",
            foodName = cleanName,
            brandName = null,
            mealType = mealType,
            servingDescription = "1 quick entry",
            servingsCount = 1.0,
            nutrition = NutritionFacts(
                caloriesKcal = caloriesKcal.coerceAtLeast(0.0),
                proteinGrams = proteinGrams.coerceAtLeast(0.0),
                carbsGrams = carbsGrams.coerceAtLeast(0.0),
                fatGrams = fatGrams.coerceAtLeast(0.0),
            ),
            source = FoodSource.CUSTOM,
            loggedAtEpochMs = loggedAtEpochMs,
        )
        return nutritionDao.insertLog(log.toEntity())
    }

    override suspend fun updateLog(log: NutritionLog) {
        nutritionDao.updateLog(log.toEntity())
    }

    override suspend fun deleteLog(id: Long) {
        nutritionDao.deleteLog(id)
    }

    override suspend fun restoreLog(log: NutritionLog): Long =
        nutritionDao.insertLog(log.toEntity())

    override suspend fun saveCustomFood(
        name: String,
        brandName: String?,
        servingDescription: String,
        metricAmount: Double?,
        metricUnit: String?,
        nutrition: NutritionFacts,
    ): FoodItem {
        val foodId = "custom_${UUID.randomUUID()}"
        val cleanServingDesc = servingDescription.trim().ifBlank { "1 serving" }
        val serving = FoodServing(
            servingId = "${foodId}_default",
            description = cleanServingDesc,
            metricAmount = metricAmount,
            metricUnit = metricUnit?.trim()?.takeIf { it.isNotBlank() },
            numberOfUnits = 1.0,
            measurementDescription = cleanServingDesc,
            nutrition = nutrition,
            isDefault = true,
        )
        val food = FoodItem(
            foodId = foodId,
            name = name.trim(),
            brandName = brandName?.trim()?.takeIf { it.isNotBlank() },
            foodType = "Custom",
            source = FoodSource.CUSTOM,
            servings = persistentListOf(serving),
            isFavorite = false,
        )
        nutritionDao.upsertCachedFood(food.toEntity(lastUsedEpochMs = System.currentTimeMillis()))
        return food
    }

    override suspend fun toggleFavorite(food: FoodItem): Boolean {
        val existing = nutritionDao.getCachedFoodById(food.foodId)
        val nextFavorite = !(existing?.isFavorite ?: food.isFavorite)
        if (existing != null) {
            nutritionDao.setFavorite(food.foodId, nextFavorite)
        } else {
            nutritionDao.upsertCachedFood(
                food.copy(isFavorite = nextFavorite)
                    .toEntity(lastUsedEpochMs = 0L),
            )
        }
        return nextFavorite
    }

    override suspend fun resetApiStatus() {
        val credentials = resolveActiveCredentials()
        _lastApiStatus.value = if (credentials.isConfigured) {
            FatSecretApiStatus.Ready
        } else {
            FatSecretApiStatus.NotConfigured
        }
        apiClient.clearTokenCache()
    }

    private suspend fun resolveActiveCredentials(): FatSecretCredentials {
        val prefs = preferencesDataStore.preferences.first()
        val clientId = prefs.fatSecretClientId.ifBlank { buildConfigCredentials.clientId }
        val clientSecret = prefs.fatSecretClientSecret.ifBlank { buildConfigCredentials.clientSecret }
        return FatSecretCredentials(
            clientId = clientId,
            clientSecret = clientSecret,
            proxyBaseUrl = prefs.fatSecretProxyBaseUrl,
        )
    }

    private fun mergeFoods(primary: List<FoodItem>, secondary: List<FoodItem>): List<FoodItem> {
        val seen = HashSet<String>(primary.size + secondary.size)
        val merged = ArrayList<FoodItem>(primary.size + secondary.size)
        primary.forEach {
            if (seen.add(it.foodId)) merged.add(it)
        }
        secondary.forEach {
            if (seen.add(it.foodId)) merged.add(it)
        }
        return merged
    }

    private fun FatSecretResult<*>.toApiStatus(): FatSecretApiStatus = when (this) {
        is FatSecretResult.Success -> FatSecretApiStatus.Live()
        FatSecretResult.NotConfigured -> FatSecretApiStatus.NotConfigured
        is FatSecretResult.IpNotAllowlisted -> FatSecretApiStatus.IpNotAllowlisted(detectedIp, message)
        is FatSecretResult.InvalidCredentials -> FatSecretApiStatus.InvalidCredentials(message)
        is FatSecretResult.RateLimited -> FatSecretApiStatus.RateLimited(message)
        is FatSecretResult.NetworkError -> FatSecretApiStatus.Offline(message)
        is FatSecretResult.ApiError -> FatSecretApiStatus.Error(message)
    }
}
