package com.pulsetrack.feature.utility.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pulsetrack.core.database.dao.UtilityDao
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.feature.utility.data.UtilityItemPayloadCodec
import com.pulsetrack.feature.utility.domain.CounterLogic
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Shared processor that evaluates all persisted counters for midnight daily auto-reset.
 */
@Singleton
class DailyCounterResetProcessor @Inject constructor(
    private val utilityDao: UtilityDao,
    private val clock: Clock,
) {
    /**
     * Checks all counter items and resets any with `resetDaily = true` whose last reset day
     * precedes today. Returns the number of counters that were reset to zero.
     */
    suspend fun resetDueCounters(zoneId: ZoneId = ZoneId.systemDefault()): Int {
        val todayEpochDay = CounterLogic.epochDayFor(clock.currentTimeMs(), zoneId)
        val items = utilityDao.observeAllItems().first()
        var resetCount = 0

        for (item in items) {
            if (item.type != UtilityItemType.COUNTER.name) continue
            val payload = UtilityItemPayloadCodec.decodeCounter(item.configJson)
            val updated = CounterLogic.applyDailyAutoResetIfNeeded(
                payload = payload,
                todayEpochDay = todayEpochDay,
            ) ?: continue

            val wasResetToZero = payload.lastResetEpochDay != null &&
                payload.lastResetEpochDay < todayEpochDay
            utilityDao.updateItem(
                item.copy(configJson = UtilityItemPayloadCodec.encodeCounter(updated)),
            )
            if (wasResetToZero) {
                resetCount += 1
            }
        }
        return resetCount
    }
}

/**
 * WorkManager worker scheduled around local midnight to auto-reset daily tally counters.
 */
@HiltWorker
class DailyCounterResetWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val processor: DailyCounterResetProcessor,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = runCatching {
        processor.resetDueCounters()
        Result.success()
    }.getOrElse {
        Result.retry()
    }
}
