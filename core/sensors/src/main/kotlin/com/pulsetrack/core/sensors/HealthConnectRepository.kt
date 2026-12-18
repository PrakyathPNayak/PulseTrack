package com.pulsetrack.core.sensors

import android.content.Context
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

sealed interface HealthConnectAvailability {
    data object Available : HealthConnectAvailability
    data object NotInstalled : HealthConnectAvailability
    data object NotSupported : HealthConnectAvailability
}

class HealthConnectUnavailableException(
    val availability: HealthConnectAvailability,
) : IllegalStateException("Health Connect is unavailable: $availability")

class HealthConnectPermissionDeniedException(
    val missingPermission: String,
) : SecurityException("Missing Health Connect permission: $missingPermission")

/**
 * Abstraction over [HealthConnectClient] enabling deterministic unit testing
 * without requiring an Android device or Health Connect APK.
 */
interface HealthConnectGateway {
    fun getAvailability(): HealthConnectAvailability

    suspend fun getGrantedPermissions(): Set<String>

    suspend fun aggregateSteps(start: Instant, end: Instant): Long

    suspend fun aggregateActiveCaloriesKcal(start: Instant, end: Instant): Double

    suspend fun aggregateHydrationMl(start: Instant, end: Instant): Double

    suspend fun readLatestWeightKg(start: Instant, end: Instant): Double?

    suspend fun insertSteps(count: Long, start: Instant, end: Instant)

    suspend fun insertActiveCalories(kcal: Double, start: Instant, end: Instant)

    suspend fun insertHydration(volumeMl: Double, start: Instant, end: Instant)

    suspend fun insertWeight(weightKg: Double, time: Instant)
}

@Singleton
class AndroidHealthConnectGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : HealthConnectGateway {

    private var cachedClient: HealthConnectClient? = null

    override fun getAvailability(): HealthConnectAvailability {
        val status = runCatching { HealthConnectClient.getSdkStatus(context) }
            .getOrElse { return HealthConnectAvailability.NotSupported }
        return when (status) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.Available
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.NotInstalled
            else -> HealthConnectAvailability.NotSupported
        }
    }

    private fun requireClient(): HealthConnectClient {
        val availability = getAvailability()
        if (availability != HealthConnectAvailability.Available) {
            throw HealthConnectUnavailableException(availability)
        }
        return cachedClient ?: HealthConnectClient.getOrCreate(context).also { cachedClient = it }
    }

    override suspend fun getGrantedPermissions(): Set<String> =
        requireClient().permissionController.getGrantedPermissions()

    override suspend fun aggregateSteps(start: Instant, end: Instant): Long {
        val response = requireClient().aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
            ),
        )
        return response[StepsRecord.COUNT_TOTAL] ?: 0L
    }

    override suspend fun aggregateActiveCaloriesKcal(start: Instant, end: Instant): Double {
        val response = requireClient().aggregate(
            AggregateRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
            ),
        )
        return response[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
    }

    override suspend fun aggregateHydrationMl(start: Instant, end: Instant): Double {
        val response = requireClient().aggregate(
            AggregateRequest(
                metrics = setOf(HydrationRecord.VOLUME_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
            ),
        )
        return response[HydrationRecord.VOLUME_TOTAL]?.inMilliliters ?: 0.0
    }

    override suspend fun readLatestWeightKg(start: Instant, end: Instant): Double? {
        val response = requireClient().readRecords(
            ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = false,
                pageSize = 1,
            ),
        )
        return response.records.firstOrNull()?.weight?.inKilograms
    }

    override suspend fun insertSteps(count: Long, start: Instant, end: Instant) {
        val zone = ZoneId.systemDefault().rules
        val record = StepsRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            count = count,
            metadata = Metadata(),
        )
        requireClient().insertRecords(listOf(record))
    }

    override suspend fun insertActiveCalories(kcal: Double, start: Instant, end: Instant) {
        val zone = ZoneId.systemDefault().rules
        val record = ActiveCaloriesBurnedRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            energy = Energy.kilocalories(kcal),
            metadata = Metadata(),
        )
        requireClient().insertRecords(listOf(record))
    }

    override suspend fun insertHydration(volumeMl: Double, start: Instant, end: Instant) {
        val zone = ZoneId.systemDefault().rules
        val record = HydrationRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            volume = Volume.milliliters(volumeMl),
            metadata = Metadata(),
        )
        requireClient().insertRecords(listOf(record))
    }

    override suspend fun insertWeight(weightKg: Double, time: Instant) {
        val zone = ZoneId.systemDefault().rules
        val record = WeightRecord(
            time = time,
            zoneOffset = zone.getOffset(time),
            weight = Mass.kilograms(weightKg),
            metadata = Metadata(),
        )
        requireClient().insertRecords(listOf(record))
    }
}

/**
 * Safe two-way Google Health Connect repository handling SDK availability checks,
 * permission verification, and graceful degradation when unavailable or denied.
 */
@Singleton
class HealthConnectRepository @Inject constructor(
    private val gateway: HealthConnectGateway,
    private val clock: Clock,
) {
    val requiredPermissions: Set<String> = REQUIRED_PERMISSIONS

    fun checkAvailability(): HealthConnectAvailability = gateway.getAvailability()

    fun createPermissionRequestContract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()

    suspend fun getGrantedPermissions(): Result<Set<String>> = executeWithAvailabilityCheck {
        gateway.getGrantedPermissions()
    }

    suspend fun hasAllRequiredPermissions(): Boolean =
        getGrantedPermissions()
            .map { granted -> granted.containsAll(REQUIRED_PERMISSIONS) }
            .getOrDefault(false)

    suspend fun readTodaySteps(): Result<Long> = executeAuthorized(PERM_READ_STEPS) {
        val (start, end) = todayRange()
        gateway.aggregateSteps(start, end).coerceAtLeast(0L)
    }

    suspend fun readTodayActiveCalories(): Result<Double> = executeAuthorized(PERM_READ_ACTIVE_CALORIES) {
        val (start, end) = todayRange()
        gateway.aggregateActiveCaloriesKcal(start, end).coerceAtLeast(0.0)
    }

    suspend fun readTodayHydrationMl(): Result<Int> = executeAuthorized(PERM_READ_HYDRATION) {
        val (start, end) = todayRange()
        gateway.aggregateHydrationMl(start, end).roundToInt().coerceAtLeast(0)
    }

    suspend fun readLatestWeightKg(): Result<Double?> = executeAuthorized(PERM_READ_WEIGHT) {
        val end = Instant.ofEpochMilli(clock.currentTimeMs())
        val start = end.minusSeconds(WEIGHT_LOOKBACK_DAYS * SECONDS_PER_DAY)
        gateway.readLatestWeightKg(start, end)?.takeIf { it > 0.0 }
    }

    suspend fun writeSteps(
        count: Long,
        startEpochMs: Long,
        endEpochMs: Long,
    ): Result<Unit> {
        if (count <= 0L) {
            return Result.failure(IllegalArgumentException("Step count must be positive"))
        }
        return executeAuthorized(PERM_WRITE_STEPS) {
            val (start, end) = normalizeInterval(startEpochMs, endEpochMs)
            gateway.insertSteps(count, start, end)
        }
    }

    suspend fun writeActiveCalories(
        kcal: Double,
        startEpochMs: Long,
        endEpochMs: Long,
    ): Result<Unit> {
        if (kcal <= 0.0) {
            return Result.failure(IllegalArgumentException("Active calories must be positive"))
        }
        return executeAuthorized(PERM_WRITE_ACTIVE_CALORIES) {
            val (start, end) = normalizeInterval(startEpochMs, endEpochMs)
            gateway.insertActiveCalories(kcal, start, end)
        }
    }

    suspend fun writeHydration(
        volumeMl: Int,
        startEpochMs: Long,
        endEpochMs: Long = startEpochMs + MIN_INTERVAL_MS,
    ): Result<Unit> {
        if (volumeMl <= 0) {
            return Result.failure(IllegalArgumentException("Hydration volume must be positive"))
        }
        return executeAuthorized(PERM_WRITE_HYDRATION) {
            val (start, end) = normalizeInterval(startEpochMs, endEpochMs)
            gateway.insertHydration(volumeMl.toDouble(), start, end)
        }
    }

    suspend fun writeWeight(
        weightKg: Double,
        recordedAtEpochMs: Long = clock.currentTimeMs(),
    ): Result<Unit> {
        if (weightKg <= 0.0) {
            return Result.failure(IllegalArgumentException("Weight must be positive"))
        }
        return executeAuthorized(PERM_WRITE_WEIGHT) {
            gateway.insertWeight(weightKg, Instant.ofEpochMilli(recordedAtEpochMs))
        }
    }

    private suspend inline fun <T> executeWithAvailabilityCheck(
        crossinline block: suspend () -> T,
    ): Result<T> {
        val availability = gateway.getAvailability()
        if (availability != HealthConnectAvailability.Available) {
            return Result.failure(HealthConnectUnavailableException(availability))
        }
        return try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            Result.failure(se)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend inline fun <T> executeAuthorized(
        requiredPermission: String,
        crossinline block: suspend () -> T,
    ): Result<T> = executeWithAvailabilityCheck {
        val granted = gateway.getGrantedPermissions()
        if (requiredPermission !in granted) {
            throw HealthConnectPermissionDeniedException(requiredPermission)
        }
        block()
    }

    private fun todayRange(): Pair<Instant, Instant> {
        val now = Instant.ofEpochMilli(clock.currentTimeMs())
        val zone = ZoneId.systemDefault()
        val startOfDay = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()
        val safeEnd = if (now.isAfter(startOfDay)) now else startOfDay.plusMillis(MIN_INTERVAL_MS)
        return startOfDay to safeEnd
    }

    private fun normalizeInterval(startEpochMs: Long, endEpochMs: Long): Pair<Instant, Instant> {
        val safeEndMs = if (endEpochMs > startEpochMs) endEpochMs else startEpochMs + MIN_INTERVAL_MS
        return Instant.ofEpochMilli(startEpochMs) to Instant.ofEpochMilli(safeEndMs)
    }

    companion object {
        private const val MIN_INTERVAL_MS = 1_000L
        private const val WEIGHT_LOOKBACK_DAYS = 365L
        private const val SECONDS_PER_DAY = 86_400L

        val PERM_READ_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
        val PERM_WRITE_STEPS: String = HealthPermission.getWritePermission(StepsRecord::class)
        val PERM_READ_ACTIVE_CALORIES: String =
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val PERM_WRITE_ACTIVE_CALORIES: String =
            HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class)
        val PERM_READ_HYDRATION: String = HealthPermission.getReadPermission(HydrationRecord::class)
        val PERM_WRITE_HYDRATION: String = HealthPermission.getWritePermission(HydrationRecord::class)
        val PERM_READ_WEIGHT: String = HealthPermission.getReadPermission(WeightRecord::class)
        val PERM_WRITE_WEIGHT: String = HealthPermission.getWritePermission(WeightRecord::class)

        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            PERM_READ_STEPS,
            PERM_WRITE_STEPS,
            PERM_READ_ACTIVE_CALORIES,
            PERM_WRITE_ACTIVE_CALORIES,
            PERM_READ_HYDRATION,
            PERM_WRITE_HYDRATION,
            PERM_READ_WEIGHT,
            PERM_WRITE_WEIGHT,
        )
    }
}
