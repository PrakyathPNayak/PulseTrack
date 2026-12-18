package com.pulsetrack.feature.widgets.model

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.UtilityItemType
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure snapshot state for [com.pulsetrack.feature.widgets.QuickWaterWidget].
 */
@Immutable
data class QuickWaterWidgetState(
    val consumedEffectiveMl: Int = 0,
    val consumedRawMl: Int = 0,
    val targetMl: Int = 2_310,
    val remainingMl: Int = 2_310,
    val activityBonusMl: Int = 0,
    val altitudeBonusMl: Int = 0,
    val progressFraction: Float = 0f,
    val progressPercent: Int = 0,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
) {
    val primaryReadout: String
        get() = WidgetFormatters.formatHydrationRatio(
            consumedMl = consumedEffectiveMl,
            targetMl = targetMl,
            unitSystem = unitSystem,
        )

    val statusSubtitle: String
        get() = when {
            remainingMl <= 0 -> "Goal reached"
            activityBonusMl + altitudeBonusMl > 0 ->
                "${WidgetFormatters.formatVolume(remainingMl, unitSystem)} left • +${activityBonusMl + altitudeBonusMl} mL bonus"
            else -> "${WidgetFormatters.formatVolume(remainingMl, unitSystem)} remaining"
        }

    val percentLabel: String
        get() = "${progressPercent.coerceAtLeast(0)}%"
}

/**
 * Pure snapshot state for [com.pulsetrack.feature.widgets.DailyTelemetryWidget].
 */
@Immutable
data class DailyTelemetryWidgetState(
    val steps: Int = 0,
    val stepGoal: Int = 10_000,
    val activeCaloriesKcal: Int = 0,
    val activeCalorieGoal: Int = 500,
    val elevationGainMeters: Double = 0.0,
    val workoutCountToday: Int = 0,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
) {
    val stepsFormatted: String
        get() = WidgetFormatters.formatInteger(steps)

    val stepGoalFormatted: String
        get() = "/ ${WidgetFormatters.formatCompactGoal(stepGoal)}"

    val stepsProgress: Float
        get() = if (stepGoal <= 0) 0f else (steps.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1f)

    val caloriesFormatted: String
        get() = WidgetFormatters.formatInteger(activeCaloriesKcal)

    val calorieGoalFormatted: String
        get() = "/ ${WidgetFormatters.formatInteger(activeCalorieGoal)} kcal"

    val caloriesProgress: Float
        get() = if (activeCalorieGoal <= 0) 0f else (activeCaloriesKcal.toFloat() / activeCalorieGoal.toFloat()).coerceIn(0f, 1f)

    val elevationFormatted: String
        get() = WidgetFormatters.formatElevation(elevationGainMeters, unitSystem)

    val elevationSubtitle: String
        get() = if (unitSystem == UnitSystem.IMPERIAL) "Gain (ft)" else "Gain (m)"

    val elevationProgress: Float
        get() = (elevationGainMeters / ELEVATION_REFERENCE_METERS).toFloat().coerceIn(0f, 1f)

    val summaryBadge: String
        get() = when (workoutCountToday) {
            0 -> "Today"
            1 -> "1 session"
            else -> "$workoutCountToday sessions"
        }

    companion object {
        private const val ELEVATION_REFERENCE_METERS = 300.0
    }
}

/**
 * Pure snapshot state for [com.pulsetrack.feature.widgets.ActiveUtilityWidget].
 */
@Immutable
data class ActiveUtilityWidgetState(
    val hasItem: Boolean = false,
    val itemId: Long = 0L,
    val profileName: String = "Gym",
    val itemName: String = "No active timer",
    val itemType: UtilityItemType = UtilityItemType.TIMER,
    val subtitle: String = "Add a timer or stopwatch in Utilities",
    val displayTimeMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
) {
    val formattedTime: String
        get() = WidgetFormatters.formatUtilityDuration(
            durationMs = displayTimeMs,
            isCountdown = itemType == UtilityItemType.TIMER,
        )

    val statusLabel: String
        get() = when {
            !hasItem -> "EMPTY"
            isCompleted -> "DONE"
            isRunning -> "RUNNING"
            displayTimeMs > 0L && (itemType == UtilityItemType.STOPWATCH || displayTimeMs < totalDurationMs) -> "PAUSED"
            else -> "READY"
        }

    val actionLabel: String
        get() = when {
            !hasItem -> "Open"
            isRunning -> "Pause"
            isCompleted -> "Restart"
            else -> "Play"
        }

    val progressFraction: Float
        get() = when {
            !hasItem || itemType != UtilityItemType.TIMER || totalDurationMs <= 0L -> 0f
            isCompleted -> 1f
            else -> ((totalDurationMs - displayTimeMs).toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        }
}

/**
 * Aggregated bundle returned by [com.pulsetrack.feature.widgets.data.WidgetSnapshotLoader.loadAllSnapshots].
 */
@Immutable
data class AllWidgetSnapshots(
    val quickWater: QuickWaterWidgetState,
    val dailyTelemetry: DailyTelemetryWidgetState,
    val activeUtility: ActiveUtilityWidgetState,
)

/**
 * Deterministic locale-stable formatters shared across Glance UI, unit tests, and Roborazzi previews.
 */
object WidgetFormatters {
    private const val ML_PER_FL_OZ = 29.5735
    private const val FEET_PER_METER = 3.28084

    fun formatInteger(value: Int): String =
        NumberFormat.getIntegerInstance(Locale.US).format(value.coerceAtLeast(0))

    fun formatCompactGoal(value: Int): String = when {
        value >= 10_000 && value % 1_000 == 0 -> "${value / 1_000}k"
        else -> formatInteger(value)
    }

    fun formatVolume(volumeMl: Int, unitSystem: UnitSystem): String {
        val safeMl = volumeMl.coerceAtLeast(0)
        return when (unitSystem) {
            UnitSystem.METRIC -> "${formatInteger(safeMl)} mL"
            UnitSystem.IMPERIAL -> {
                val oz = (safeMl / ML_PER_FL_OZ).roundToInt()
                "${formatInteger(oz)} oz"
            }
        }
    }

    fun formatHydrationRatio(
        consumedMl: Int,
        targetMl: Int,
        unitSystem: UnitSystem,
    ): String {
        val safeConsumed = consumedMl.coerceAtLeast(0)
        val safeTarget = targetMl.coerceAtLeast(500)
        return when (unitSystem) {
            UnitSystem.METRIC -> "${formatInteger(safeConsumed)} / ${formatInteger(safeTarget)} mL"
            UnitSystem.IMPERIAL -> {
                val consumedOz = (safeConsumed / ML_PER_FL_OZ).roundToInt()
                val targetOz = (safeTarget / ML_PER_FL_OZ).roundToInt()
                "${formatInteger(consumedOz)} / ${formatInteger(targetOz)} oz"
            }
        }
    }

    fun formatElevation(elevationMeters: Double, unitSystem: UnitSystem): String {
        val safeMeters = if (elevationMeters.isFinite() && elevationMeters > 0.0) elevationMeters else 0.0
        return when (unitSystem) {
            UnitSystem.METRIC -> "${formatInteger(safeMeters.roundToInt())} m"
            UnitSystem.IMPERIAL -> "${formatInteger((safeMeters * FEET_PER_METER).roundToInt())} ft"
        }
    }

    fun formatUtilityDuration(
        durationMs: Long,
        isCountdown: Boolean,
    ): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        val totalSeconds = if (isCountdown && safeMs > 0L) {
            (safeMs + 999L) / 1_000L
        } else {
            safeMs / 1_000L
        }
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
