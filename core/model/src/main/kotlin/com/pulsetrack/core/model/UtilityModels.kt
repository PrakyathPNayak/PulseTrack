package com.pulsetrack.core.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable

@Immutable
data class UtilityProfile(
    val id: Long = 0L,
    val name: String,
    val iconKey: String = "fitness_center",
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
)

@Immutable
data class UtilityItem(
    val id: Long = 0L,
    val profileId: Long,
    val name: String,
    val type: UtilityItemType,
    val sortOrder: Int = 0,
    val configJson: String = "{}",
    val isPinned: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

@Immutable
data class StopwatchLap(
    val lapNumber: Int,
    val lapDurationMs: Long,
    val totalElapsedMs: Long,
    val recordedAtEpochMs: Long = 0L,
)

@Immutable
data class StopwatchState(
    val itemId: Long = 0L,
    val elapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val anchorElapsedRealtimeMs: Long? = null,
    val laps: ImmutableList<StopwatchLap> = persistentListOf(),
)

@Immutable
@Serializable
data class TimerStage(
    val label: String,
    val durationSeconds: Int,
    val isRest: Boolean = false,
)

@Immutable
@Serializable
data class TimerConfig(
    val mode: TimerMode = TimerMode.COUNTDOWN,
    val durationSeconds: Int = 60,
    val workSeconds: Int = 40,
    val restSeconds: Int = 20,
    val rounds: Int = 8,
    val stages: List<TimerStage> = emptyList(),
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
)

@Immutable
data class TimerState(
    val itemId: Long = 0L,
    val mode: TimerMode = TimerMode.COUNTDOWN,
    val remainingMs: Long = 0L,
    val totalStageMs: Long = 0L,
    val currentStageIndex: Int = 0,
    val totalStages: Int = 1,
    val currentStageLabel: String = "Timer",
    val isRestStage: Boolean = false,
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val anchorEndElapsedRealtimeMs: Long? = null,
)

@Immutable
@Serializable
data class CounterConfig(
    val stepSize: Int = 1,
    val targetCount: Int? = null,
    val allowNegative: Boolean = false,
    val resetDaily: Boolean = false,
    val unitLabel: String = "reps",
)

@Immutable
data class CounterState(
    val itemId: Long = 0L,
    val count: Int = 0,
    val stepSize: Int = 1,
    val targetCount: Int? = null,
    val unitLabel: String = "reps",
    val todayLogCount: Int = 0,
)

@Immutable
data class CounterTapLog(
    val id: Long = 0L,
    val utilityItemId: Long,
    val delta: Int,
    val resultingValue: Int,
    val tappedAtEpochMs: Long,
)
