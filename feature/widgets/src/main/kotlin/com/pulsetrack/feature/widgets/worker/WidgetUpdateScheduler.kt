package com.pulsetrack.feature.widgets.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules periodic background widget refreshes and immediate on-demand widget updates
 * via AndroidX WorkManager.
 */
@Singleton
class WidgetUpdateScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun schedulePeriodicRefresh(
        intervalMinutes: Long = DEFAULT_PERIODIC_INTERVAL_MINUTES,
    ) {
        val request = buildPeriodicWorkRequest(intervalMinutes = intervalMinutes)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun triggerImmediateRefresh() {
        val request = buildImmediateWorkRequest()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelPeriodicRefresh() {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    companion object {
        const val PERIODIC_WORK_NAME = "pulsetrack_widgets_periodic_refresh"
        const val IMMEDIATE_WORK_NAME = "pulsetrack_widgets_immediate_refresh"
        const val WORK_TAG = "pulsetrack_widget_refresh"
        const val MIN_PERIODIC_INTERVAL_MINUTES = 15L
        const val DEFAULT_PERIODIC_INTERVAL_MINUTES = 30L
        private const val BACKOFF_DELAY_SECONDS = 30L

        fun buildPeriodicWorkRequest(
            intervalMinutes: Long = DEFAULT_PERIODIC_INTERVAL_MINUTES,
        ): PeriodicWorkRequest {
            val clampedMinutes = intervalMinutes.coerceAtLeast(MIN_PERIODIC_INTERVAL_MINUTES)
            return PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                clampedMinutes,
                TimeUnit.MINUTES,
            )
                .addTag(WORK_TAG)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS,
                )
                .build()
        }

        fun buildImmediateWorkRequest(): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .addTag(WORK_TAG)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS,
                )
                .build()
    }
}
