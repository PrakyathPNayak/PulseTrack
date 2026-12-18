package com.pulsetrack.feature.hydration

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.database.dao.HydrationDao
import com.pulsetrack.core.database.dao.TrackingDao
import com.pulsetrack.core.database.dao.UserProfileDao
import com.pulsetrack.core.database.mapper.toModel
import com.pulsetrack.core.model.UserProfile
import com.pulsetrack.core.sensors.Clock
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/**
 * WorkManager worker that evaluates today's net hydration against the user's dynamic goal
 * and dispatches a safe reminder notification when intake lags behind target.
 */
@HiltWorker
class HydrationReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val userProfileDao: UserProfileDao,
    private val hydrationDao: HydrationDao,
    private val trackingDao: TrackingDao,
    private val preferencesRepository: HydrationPreferencesRepository,
    private val notificationPoster: HydrationNotificationPoster,
    private val clock: Clock,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val nowMs = clock.currentTimeMs()
        val zoneId = ZoneId.systemDefault()
        val (startOfDayMs, endOfDayMs) = HydrationFormatters.todayEpochRange(nowMs, zoneId)

        val prefs = preferencesRepository.preferences.first()
        val profile = userProfileDao.getProfile()?.toModel() ?: UserProfile()
        val todayLogs = hydrationDao.observeLogsInRange(startOfDayMs, endOfDayMs).first()
        val todaySessions = trackingDao.observeSessionsInRange(startOfDayMs, endOfDayMs).first()

        val activeKcal = todaySessions.sumOf { it.activeCaloriesKcal.coerceAtLeast(0.0) }
        val elevationGainMeters = todaySessions.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }
        val consumedEffectiveMl = todayLogs.sumOf { it.effectiveMl.coerceAtLeast(0) }
        val consumedRawMl = todayLogs.sumOf { it.amountMl.coerceAtLeast(0) }

        val computed = HydrationCalculator.calculateDynamicGoal(
            weightKg = profile.weightKg,
            gender = profile.gender,
            activeKcalBurned = activeKcal,
            elevationGainMeters = elevationGainMeters,
            consumedEffectiveMl = consumedEffectiveMl,
            consumedRawMl = consumedRawMl,
        )
        val breakdown = profile.dailyHydrationBaseOverrideMl
            ?.takeIf { it >= MIN_BASE_OVERRIDE_ML }
            ?.let { overrideMl -> computed.copy(baseGoalMl = overrideMl) }
            ?: computed

        val triggerType = inputData.getString(KEY_TRIGGER_TYPE) ?: TRIGGER_INACTIVITY
        val decision = if (triggerType == TRIGGER_POST_EXERTION) {
            val workoutKcal = inputData.getDouble(KEY_WORKOUT_KCAL, activeKcal)
            val workoutElevation = inputData.getDouble(KEY_WORKOUT_ELEVATION_M, elevationGainMeters)
            HydrationReminderPolicy.evaluatePostExertionReminder(
                enabled = prefs.hydrationReminderEnabled,
                workoutCaloriesKcal = workoutKcal,
                workoutElevationGainMeters = workoutElevation,
                breakdown = breakdown,
                unitSystem = profile.unitSystem,
            )
        } else {
            val currentHour = Instant.ofEpochMilli(nowMs).atZone(zoneId).hour
            val lastLoggedAtMs = todayLogs.maxOfOrNull { it.loggedAtEpochMs }
            HydrationReminderPolicy.evaluateInactivityReminder(
                enabled = prefs.hydrationReminderEnabled,
                intervalMinutes = prefs.hydrationReminderIntervalMinutes,
                nowEpochMs = nowMs,
                lastLoggedAtEpochMs = lastLoggedAtMs,
                breakdown = breakdown,
                unitSystem = profile.unitSystem,
                currentHourOfDay = currentHour,
            )
        }

        if (decision.shouldNotify) {
            notificationPoster.postHydrationReminder(
                title = decision.title,
                message = decision.message,
            )
        }

        return Result.success()
    }

    companion object {
        const val KEY_TRIGGER_TYPE: String = "trigger_type"
        const val KEY_WORKOUT_KCAL: String = "workout_kcal"
        const val KEY_WORKOUT_ELEVATION_M: String = "workout_elevation_m"
        const val TRIGGER_INACTIVITY: String = "inactivity"
        const val TRIGGER_POST_EXERTION: String = "post_exertion"
        private const val MIN_BASE_OVERRIDE_ML: Int = 500
    }
}
