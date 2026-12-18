package com.pulsetrack.feature.hydration

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

interface HydrationReminderScheduling {
    fun syncReminderSchedule(enabled: Boolean, intervalMinutes: Int)
    fun schedulePeriodicInactivityCheck(intervalMinutes: Int)
    fun cancelPeriodicReminders()
    fun schedulePostExertionReminder(
        workoutCaloriesKcal: Double,
        workoutElevationGainMeters: Double,
        delayMinutes: Long = HydrationReminderPolicy.POST_EXERTION_DELAY_MINUTES,
    )
}

/**
 * Schedules periodic inactivity checks and one-shot post-exertion hydration reminders
 * via Jetpack WorkManager.
 */
@Singleton
class HydrationReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : HydrationReminderScheduling {

    override fun syncReminderSchedule(enabled: Boolean, intervalMinutes: Int) {
        if (enabled) {
            schedulePeriodicInactivityCheck(intervalMinutes)
        } else {
            cancelPeriodicReminders()
        }
    }

    override fun schedulePeriodicInactivityCheck(intervalMinutes: Int) {
        val safeMinutes = intervalMinutes
            .coerceAtLeast(HydrationReminderPolicy.MIN_INTERVAL_MINUTES)
            .toLong()
        val request = PeriodicWorkRequestBuilder<HydrationReminderWorker>(
            repeatInterval = safeMinutes,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
        )
            .setInputData(
                workDataOf(
                    HydrationReminderWorker.KEY_TRIGGER_TYPE to HydrationReminderWorker.TRIGGER_INACTIVITY,
                ),
            )
            .build()

        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }

    override fun cancelPeriodicReminders() {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }

    override fun schedulePostExertionReminder(
        workoutCaloriesKcal: Double,
        workoutElevationGainMeters: Double,
        delayMinutes: Long,
    ) {
        if (!HydrationReminderPolicy.isHighExertionWorkout(workoutCaloriesKcal, workoutElevationGainMeters)) {
            return
        }

        val request = OneTimeWorkRequestBuilder<HydrationReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(
                workDataOf(
                    HydrationReminderWorker.KEY_TRIGGER_TYPE to HydrationReminderWorker.TRIGGER_POST_EXERTION,
                    HydrationReminderWorker.KEY_WORKOUT_KCAL to workoutCaloriesKcal,
                    HydrationReminderWorker.KEY_WORKOUT_ELEVATION_M to workoutElevationGainMeters,
                ),
            )
            .build()

        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                POST_EXERTION_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME: String = "pulsetrack_hydration_periodic_reminder"
        const val POST_EXERTION_WORK_NAME: String = "pulsetrack_hydration_post_exertion_reminder"
    }
}
