package com.pulsetrack.feature.hydration

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.UnitSystem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class ReminderReason {
    REMINDERS_DISABLED,
    GOAL_MET,
    QUIET_HOURS,
    RECENT_INTAKE,
    BELOW_EXERTION_THRESHOLD,
    INACTIVITY_DUE,
    POST_EXERTION_RECOVERY,
}

@Immutable
data class ReminderDecision(
    val shouldNotify: Boolean,
    val reason: ReminderReason,
    val title: String = "",
    val message: String = "",
)

/**
 * Pure policy rules governing inactivity and post-exertion hydration reminders.
 */
object HydrationReminderPolicy {
    const val DEFAULT_INTERVAL_MINUTES: Int = 90
    const val MIN_INTERVAL_MINUTES: Int = 15
    const val QUIET_HOURS_START: Int = 22
    const val QUIET_HOURS_END: Int = 7
    const val HIGH_EXERTION_KCAL_THRESHOLD: Double = 250.0
    const val HIGH_EXERTION_ELEVATION_METERS: Double = 150.0
    const val POST_EXERTION_DELAY_MINUTES: Long = 15L

    val supportedIntervalsMinutes: ImmutableList<Int> = persistentListOf(60, 90, 120)

    fun isHighExertionWorkout(
        activeCaloriesKcal: Double,
        elevationGainMeters: Double,
    ): Boolean {
        val caloriesHit = activeCaloriesKcal.isFinite() && activeCaloriesKcal >= HIGH_EXERTION_KCAL_THRESHOLD
        val elevationHit = elevationGainMeters.isFinite() && elevationGainMeters >= HIGH_EXERTION_ELEVATION_METERS
        return caloriesHit || elevationHit
    }

    fun isQuietHour(hourOfDay: Int): Boolean {
        val normalized = ((hourOfDay % 24) + 24) % 24
        return normalized >= QUIET_HOURS_START || normalized < QUIET_HOURS_END
    }

    fun evaluateInactivityReminder(
        enabled: Boolean,
        intervalMinutes: Int,
        nowEpochMs: Long,
        lastLoggedAtEpochMs: Long?,
        breakdown: HydrationGoalBreakdown,
        unitSystem: UnitSystem,
        currentHourOfDay: Int,
    ): ReminderDecision {
        if (!enabled) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.REMINDERS_DISABLED)
        }
        if (breakdown.remainingMl <= 0) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.GOAL_MET)
        }
        if (isQuietHour(currentHourOfDay)) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.QUIET_HOURS)
        }

        val intervalMs = intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES) * 60_000L
        if (lastLoggedAtEpochMs != null && (nowEpochMs - lastLoggedAtEpochMs) < intervalMs) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.RECENT_INTAKE)
        }

        val remainingFormatted = HydrationFormatters.formatVolume(breakdown.remainingMl, unitSystem)
        val consumedFormatted = HydrationFormatters.formatVolume(breakdown.consumedEffectiveMl, unitSystem)
        val targetFormatted = HydrationFormatters.formatVolume(breakdown.totalGoalMl, unitSystem)
        return ReminderDecision(
            shouldNotify = true,
            reason = ReminderReason.INACTIVITY_DUE,
            title = "Time to hydrate",
            message = "$remainingFormatted remaining today ($consumedFormatted / $targetFormatted net).",
        )
    }

    fun evaluatePostExertionReminder(
        enabled: Boolean,
        workoutCaloriesKcal: Double,
        workoutElevationGainMeters: Double,
        breakdown: HydrationGoalBreakdown,
        unitSystem: UnitSystem,
    ): ReminderDecision {
        if (!enabled) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.REMINDERS_DISABLED)
        }
        if (breakdown.remainingMl <= 0) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.GOAL_MET)
        }
        if (!isHighExertionWorkout(workoutCaloriesKcal, workoutElevationGainMeters)) {
            return ReminderDecision(shouldNotify = false, reason = ReminderReason.BELOW_EXERTION_THRESHOLD)
        }

        val remainingFormatted = HydrationFormatters.formatVolume(breakdown.remainingMl, unitSystem)
        val bonusTotal = breakdown.activityBonusMl + breakdown.altitudeBonusMl
        val bonusText = if (bonusTotal > 0) {
            " Exertion added +${HydrationFormatters.formatVolume(bonusTotal, unitSystem)}."
        } else {
            ""
        }
        return ReminderDecision(
            shouldNotify = true,
            reason = ReminderReason.POST_EXERTION_RECOVERY,
            title = "Rehydrate after your workout",
            message = "You're $remainingFormatted behind your live target.$bonusText Consider water or electrolytes.",
        )
    }
}
