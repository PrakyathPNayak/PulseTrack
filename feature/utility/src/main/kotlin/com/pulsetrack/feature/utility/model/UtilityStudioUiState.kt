package com.pulsetrack.feature.utility.model

import androidx.compose.runtime.Immutable
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.StopwatchLap
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.model.UtilityProfile
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class UtilityStudioUiState(
    val profiles: ImmutableList<UtilityProfile> = persistentListOf(),
    val activeProfileId: Long? = null,
    val activeProfileName: String = "",
    val items: ImmutableList<UtilityBoardItemUiModel> = persistentListOf(),
    val runningToolCount: Int = 0,
    val isReorderMode: Boolean = false,
    val dialogState: UtilityDialogState = UtilityDialogState.None,
    val userMessage: String? = null,
) {
    val activeProfile: UtilityProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId }
}

@Immutable
sealed interface UtilityBoardItemUiModel {
    val id: Long
    val profileId: Long
    val name: String
    val type: UtilityItemType
    val sortOrder: Int
    val accentColor: UtilityAccentColor
}

@Immutable
data class StopwatchCardUiModel(
    override val id: Long,
    override val profileId: Long,
    override val name: String,
    override val sortOrder: Int,
    override val accentColor: UtilityAccentColor,
    val elapsedMs: Long,
    val isRunning: Boolean,
    val laps: ImmutableList<StopwatchLap> = persistentListOf(),
    val fastestLapNumber: Int? = null,
    val slowestLapNumber: Int? = null,
    val isLapsExpanded: Boolean = false,
) : UtilityBoardItemUiModel {
    override val type: UtilityItemType = UtilityItemType.STOPWATCH
}

@Immutable
data class TimerCardUiModel(
    override val id: Long,
    override val profileId: Long,
    override val name: String,
    override val sortOrder: Int,
    override val accentColor: UtilityAccentColor,
    val mode: TimerMode,
    val durationSeconds: Int,
    val workSeconds: Int,
    val restSeconds: Int,
    val rounds: Int,
    val warmupSeconds: Int,
    val cooldownSeconds: Int,
    val stages: ImmutableList<TimerStage> = persistentListOf(),
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val remainingMs: Long,
    val totalStageMs: Long,
    val currentStageIndex: Int,
    val totalStages: Int,
    val currentStageLabel: String,
    val isRestStage: Boolean,
    val isRunning: Boolean,
    val isCompleted: Boolean,
    val isActiveInService: Boolean,
    val isStagesExpanded: Boolean = false,
) : UtilityBoardItemUiModel {
    override val type: UtilityItemType = UtilityItemType.TIMER

    val stageProgress: Float
        get() = if (totalStageMs <= 0L) {
            0f
        } else {
            (1f - remainingMs.toFloat() / totalStageMs.toFloat()).coerceIn(0f, 1f)
        }
}

@Immutable
data class CounterCardUiModel(
    override val id: Long,
    override val profileId: Long,
    override val name: String,
    override val sortOrder: Int,
    override val accentColor: UtilityAccentColor,
    val count: Int,
    val stepSize: Int,
    val targetCount: Int?,
    val allowNegative: Boolean,
    val resetDaily: Boolean,
    val unitLabel: String,
    val quickSteps: ImmutableList<Int> = persistentListOf(1, 5, 10),
    val tapHistory: ImmutableList<CounterTapLog> = persistentListOf(),
    val isHistoryExpanded: Boolean = false,
) : UtilityBoardItemUiModel {
    override val type: UtilityItemType = UtilityItemType.COUNTER

    val goalProgress: Float?
        get() = targetCount?.takeIf { it > 0 }?.let { target ->
            (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        }

    val isGoalReached: Boolean
        get() = targetCount != null && targetCount > 0 && count >= targetCount
}

@Immutable
data class UtilityItemDraft(
    val editingItemId: Long? = null,
    val name: String = "",
    val type: UtilityItemType = UtilityItemType.STOPWATCH,
    val accentColor: UtilityAccentColor = UtilityAccentColor.VIOLET,
    // Timer settings
    val timerMode: TimerMode = TimerMode.COUNTDOWN,
    val durationSeconds: Int = 90,
    val workSeconds: Int = 40,
    val restSeconds: Int = 20,
    val rounds: Int = 8,
    val warmupSeconds: Int = 0,
    val cooldownSeconds: Int = 0,
    val stages: ImmutableList<TimerStage> = persistentListOf(
        TimerStage(label = "Warmup", durationSeconds = 120, isRest = true),
        TimerStage(label = "Sprint", durationSeconds = 60, isRest = false),
        TimerStage(label = "Recovery", durationSeconds = 45, isRest = true),
    ),
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    // Counter settings
    val stepSize: Int = 1,
    val targetCount: Int? = null,
    val allowNegative: Boolean = false,
    val resetDaily: Boolean = false,
    val unitLabel: String = "reps",
)

@Immutable
sealed interface UtilityDialogState {
    @Immutable
    data object None : UtilityDialogState

    @Immutable
    data object CreateProfile : UtilityDialogState

    @Immutable
    data class RenameProfile(val profile: UtilityProfile) : UtilityDialogState

    @Immutable
    data class DeleteProfile(val profile: UtilityProfile) : UtilityDialogState

    @Immutable
    data class ItemEditor(val draft: UtilityItemDraft) : UtilityDialogState
}

sealed interface UtilityStudioAction {
    // Profiles
    data class SelectProfile(val profileId: Long) : UtilityStudioAction
    data object OpenCreateProfile : UtilityStudioAction
    data class CreateProfile(val name: String, val iconKey: String) : UtilityStudioAction
    data class OpenRenameProfile(val profile: UtilityProfile) : UtilityStudioAction
    data class RenameProfile(val profileId: Long, val newName: String, val iconKey: String) : UtilityStudioAction
    data class OpenDeleteProfile(val profile: UtilityProfile) : UtilityStudioAction
    data class ConfirmDeleteProfile(val profileId: Long) : UtilityStudioAction

    // Board & Item CRUD
    data class OpenAddItem(val initialType: UtilityItemType = UtilityItemType.STOPWATCH) : UtilityStudioAction
    data class OpenEditItem(val itemId: Long) : UtilityStudioAction
    data class SaveItem(val draft: UtilityItemDraft) : UtilityStudioAction
    data class DeleteItem(val itemId: Long) : UtilityStudioAction
    data object ToggleReorderMode : UtilityStudioAction
    data class MoveItemByDrag(val fromIndex: Int, val toIndex: Int) : UtilityStudioAction
    data object CommitDragReorder : UtilityStudioAction
    data class MoveItemUp(val itemId: Long) : UtilityStudioAction
    data class MoveItemDown(val itemId: Long) : UtilityStudioAction

    // Stopwatch
    data class ToggleStopwatch(val itemId: Long) : UtilityStudioAction
    data class RecordStopwatchLap(val itemId: Long) : UtilityStudioAction
    data class ResetStopwatch(val itemId: Long) : UtilityStudioAction
    data class ToggleStopwatchLapsExpanded(val itemId: Long) : UtilityStudioAction

    // Timer
    data class ToggleTimer(val itemId: Long) : UtilityStudioAction
    data class SkipTimerStage(val itemId: Long) : UtilityStudioAction
    data class ResetTimer(val itemId: Long) : UtilityStudioAction
    data class ToggleTimerStagesExpanded(val itemId: Long) : UtilityStudioAction

    // Counter
    data class AdjustCounter(val itemId: Long, val delta: Int) : UtilityStudioAction
    data class UndoCounterTap(val itemId: Long) : UtilityStudioAction
    data class ResetCounter(val itemId: Long) : UtilityStudioAction
    data class ToggleCounterHistoryExpanded(val itemId: Long) : UtilityStudioAction

    // General
    data object DismissDialog : UtilityStudioAction
    data object DismissMessage : UtilityStudioAction
    data object Retry : UtilityStudioAction
}
