package com.pulsetrack.feature.utility.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.pulsetrack.core.sensors.Clock
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

interface DailyCounterResetScheduler {
    fun scheduleDailyReset()
    fun cancelDailyReset()
}

@Singleton
class WorkManagerDailyCounterResetScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : DailyCounterResetScheduler {

    override fun scheduleDailyReset() {
        runCatching {
            val initialDelayMs = computeInitialDelayToNextMidnightMs(
                nowEpochMs = clock.currentTimeMs(),
                zoneId = ZoneId.systemDefault(),
            )
            val request = PeriodicWorkRequestBuilder<DailyCounterResetWorker>(
                repeatInterval = 24L,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            )
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .addTag(WORK_TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }

    override fun cancelDailyReset() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "pulsetrack_daily_counter_reset"
        const val WORK_TAG = "daily_counter_reset"

        /**
         * Computes milliseconds remaining until the next local midnight (+1 minute grace buffer)
         * so daily counters reset cleanly right after midnight.
         */
        fun computeInitialDelayToNextMidnightMs(
            nowEpochMs: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): Long {
            val nowZoned = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
            val nextMidnight = nowZoned
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zoneId)
                .plusMinutes(1)
            return Duration.between(nowZoned, nextMidnight)
                .toMillis()
                .coerceAtLeast(60_000L)
        }
    }
}
