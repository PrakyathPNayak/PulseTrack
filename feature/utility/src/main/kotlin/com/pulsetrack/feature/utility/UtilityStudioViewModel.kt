package com.pulsetrack.feature.utility

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulsetrack.core.database.DatabaseSeeder
import com.pulsetrack.core.model.CounterTapLog
import com.pulsetrack.core.model.TimerState
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UtilityItem
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.model.UtilityProfile
import com.pulsetrack.core.sensors.Clock
import com.pulsetrack.core.sensors.UtilityTimerEngine
import com.pulsetrack.feature.utility.data.PersistedCounterPayload
import com.pulsetrack.feature.utility.data.PersistedStopwatchState
import com.pulsetrack.feature.utility.data.PersistedTimerPayload
import com.pulsetrack.feature.utility.data.TimerServiceGateway
import com.pulsetrack.feature.utility.data.UtilityItemPayloadCodec
import com.pulsetrack.feature.utility.data.UtilityRepository
import com.pulsetrack.feature.utility.domain.CounterLogic
import com.pulsetrack.feature.utility.domain.StopwatchEngine
import com.pulsetrack.feature.utility.domain.StopwatchEngine.toDomain
import com.pulsetrack.feature.utility.model.CounterCardUiModel
import com.pulsetrack.feature.utility.model.StopwatchCardUiModel
import com.pulsetrack.feature.utility.model.TimerCardUiModel
import com.pulsetrack.feature.utility.model.UtilityAccentColor
import com.pulsetrack.feature.utility.model.UtilityBoardItemUiModel
import com.pulsetrack.feature.utility.model.UtilityDialogState
import com.pulsetrack.feature.utility.model.UtilityItemDraft
import com.pulsetrack.feature.utility.model.UtilityStudioAction
import com.pulsetrack.feature.utility.model.UtilityStudioUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UtilityStudioViewModel @Inject constructor(
    private val repository: UtilityRepository,
    private val timerGateway: TimerServiceGateway,
    private val clock: Clock,
    private val databaseSeeder: DatabaseSeeder,
) : ViewModel() {

    private data class TransientUiControls(
        val isReorderMode: Boolean = false,
        val dialogState: UtilityDialogState = UtilityDialogState.None,
        val expandedLapIds: Set<Long> = emptySet(),
        val expandedStageIds: Set<Long> = emptySet(),
        val expandedHistoryIds: Set<Long> = emptySet(),
        val pendingOrderIds: List<Long>? = null,
        val userMessage: String? = null,
    )

    private val controls = MutableStateFlow(TransientUiControls())
    private val retryTrigger = MutableStateFlow(0)

    private val profilesFlow: Flow<List<UtilityProfile>> = retryTrigger.flatMapLatest {
        repository.observeProfiles()
    }

    private val activeProfileFlow: Flow<Pair<List<UtilityProfile>, Long?>> =
        combine(
            profilesFlow,
            repository.observeActiveProfileId(),
        ) { profiles, storedId ->
            val resolvedId = when {
                profiles.isEmpty() -> null
                storedId != null && profiles.any { it.id == storedId } -> storedId
                else -> profiles.firstOrNull { it.isDefault }?.id ?: profiles.first().id
            }
            profiles to resolvedId
        }

    private val rawItemsFlow: Flow<List<UtilityItem>> = activeProfileFlow
        .map { it.second }
        .distinctUntilChanged()
        .flatMapLatest { profileId ->
            if (profileId == null) flowOf(emptyList()) else repository.observeItemsForProfile(profileId)
        }

    private val tapLogsByItemFlow: Flow<Map<Long, List<CounterTapLog>>> = rawItemsFlow
        .map { items -> items.filter { it.type == UtilityItemType.COUNTER }.map { it.id } }
        .distinctUntilChanged()
        .flatMapLatest { counterIds ->
            if (counterIds.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val perCounterFlows = counterIds.map { id ->
                    repository.observeTapLogsForItem(id).map { logs -> id to logs }
                }
                combine(perCounterFlows) { pairs -> pairs.toMap() }
            }
        }

    private val hasRunningStopwatchFlow: Flow<Boolean> = rawItemsFlow
        .map { items ->
            items.any { item ->
                item.type == UtilityItemType.STOPWATCH &&
                    UtilityItemPayloadCodec.decodeStopwatch(item.configJson).isRunning
            }
        }
        .distinctUntilChanged()

    private val stopwatchTickerMsFlow: Flow<Long> = hasRunningStopwatchFlow.flatMapLatest { hasRunning ->
        if (!hasRunning) {
            flowOf(clock.elapsedRealtimeMs())
        } else {
            flow {
                while (currentCoroutineContext().isActive) {
                    emit(clock.elapsedRealtimeMs())
                    delay(STOPWATCH_TICK_MS)
                }
            }
        }
    }

    private val baseDataFlow = combine(
        activeProfileFlow,
        rawItemsFlow,
        tapLogsByItemFlow,
    ) { activeProfilePair, rawItems, tapLogsByItem ->
        Triple(activeProfilePair, rawItems, tapLogsByItem)
    }

    val uiState: StateFlow<UiState<UtilityStudioUiState>> = combine(
        baseDataFlow,
        timerGateway.timerState,
        stopwatchTickerMsFlow,
        controls,
    ) { (activeProfilePair, rawItems, tapLogsByItem), activeTimerState, nowElapsedMs, uiControls ->
        val (profiles, activeProfileId) = activeProfilePair

        val orderedItems = applyPendingOrder(rawItems, uiControls.pendingOrderIds)
        val nowWallMs = clock.currentTimeMs()

        val boardItems = orderedItems.mapIndexed { index, item ->
            mapToBoardCard(
                item = item,
                displayOrder = index,
                nowElapsedMs = nowElapsedMs,
                nowWallMs = nowWallMs,
                activeTimerState = activeTimerState,
                tapLogs = tapLogsByItem[item.id].orEmpty(),
                uiControls = uiControls,
            )
        }

        val runningCount = boardItems.count { card ->
            when (card) {
                is StopwatchCardUiModel -> card.isRunning
                is TimerCardUiModel -> card.isRunning
                is CounterCardUiModel -> false
            }
        }

        val activeName = profiles.firstOrNull { it.id == activeProfileId }?.name.orEmpty()

        UiState.Success(
            UtilityStudioUiState(
                profiles = profiles.toImmutableList(),
                activeProfileId = activeProfileId,
                activeProfileName = activeName,
                items = boardItems.toImmutableList(),
                runningToolCount = runningCount,
                isReorderMode = uiControls.isReorderMode,
                dialogState = uiControls.dialogState,
                userMessage = uiControls.userMessage,
            ),
        ) as UiState<UtilityStudioUiState>
    }
        .catch { throwable ->
            emit(UiState.Error(message = throwable.message ?: "Unable to load Utility Studio"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    init {
        viewModelScope.launch {
            runCatching {
                databaseSeeder.seedIfEmpty(clock.currentTimeMs())
                repository.recoverRunningStopwatchesAfterReboot()
                repository.processDailyCounterResetsAndSchedule()
            }
        }
    }

    fun onAction(action: UtilityStudioAction) {
        when (action) {
            is UtilityStudioAction.SelectProfile -> selectProfile(action.profileId)
            UtilityStudioAction.OpenCreateProfile ->
                controls.update { it.copy(dialogState = UtilityDialogState.CreateProfile) }

            is UtilityStudioAction.CreateProfile -> createProfile(action.name, action.iconKey)
            is UtilityStudioAction.OpenRenameProfile ->
                controls.update { it.copy(dialogState = UtilityDialogState.RenameProfile(action.profile)) }

            is UtilityStudioAction.RenameProfile ->
                renameProfile(action.profileId, action.newName, action.iconKey)

            is UtilityStudioAction.OpenDeleteProfile ->
                controls.update { it.copy(dialogState = UtilityDialogState.DeleteProfile(action.profile)) }

            is UtilityStudioAction.ConfirmDeleteProfile -> deleteProfile(action.profileId)

            is UtilityStudioAction.OpenAddItem -> openAddItem(action.initialType)
            is UtilityStudioAction.OpenEditItem -> openEditItem(action.itemId)
            is UtilityStudioAction.SaveItem -> saveItem(action.draft)
            is UtilityStudioAction.DeleteItem -> deleteItem(action.itemId)

            UtilityStudioAction.ToggleReorderMode ->
                controls.update { it.copy(isReorderMode = !it.isReorderMode) }

            is UtilityStudioAction.MoveItemByDrag -> moveItemOptimistically(action.fromIndex, action.toIndex)
            UtilityStudioAction.CommitDragReorder -> commitPendingOrder()
            is UtilityStudioAction.MoveItemUp -> moveItemByDelta(action.itemId, -1)
            is UtilityStudioAction.MoveItemDown -> moveItemByDelta(action.itemId, +1)

            is UtilityStudioAction.ToggleStopwatch -> viewModelScope.launch {
                repository.toggleStopwatch(action.itemId)
            }

            is UtilityStudioAction.RecordStopwatchLap -> viewModelScope.launch {
                repository.recordStopwatchLap(action.itemId)
            }

            is UtilityStudioAction.ResetStopwatch -> viewModelScope.launch {
                repository.resetStopwatch(action.itemId)
            }

            is UtilityStudioAction.ToggleStopwatchLapsExpanded ->
                controls.update { it.copy(expandedLapIds = it.expandedLapIds.toggle(action.itemId)) }

            is UtilityStudioAction.ToggleTimer -> toggleTimer(action.itemId)
            is UtilityStudioAction.SkipTimerStage -> skipTimerStage(action.itemId)
            is UtilityStudioAction.ResetTimer -> resetTimer(action.itemId)
            is UtilityStudioAction.ToggleTimerStagesExpanded ->
                controls.update { it.copy(expandedStageIds = it.expandedStageIds.toggle(action.itemId)) }

            is UtilityStudioAction.AdjustCounter -> viewModelScope.launch {
                repository.adjustCounter(action.itemId, action.delta)
            }

            is UtilityStudioAction.UndoCounterTap -> viewModelScope.launch {
                repository.undoLastCounterTap(action.itemId)
            }

            is UtilityStudioAction.ResetCounter -> viewModelScope.launch {
                repository.resetCounter(action.itemId)
            }

            is UtilityStudioAction.ToggleCounterHistoryExpanded ->
                controls.update { it.copy(expandedHistoryIds = it.expandedHistoryIds.toggle(action.itemId)) }

            UtilityStudioAction.DismissDialog ->
                controls.update { it.copy(dialogState = UtilityDialogState.None) }

            UtilityStudioAction.DismissMessage ->
                controls.update { it.copy(userMessage = null) }

            UtilityStudioAction.Retry -> retryTrigger.update { it + 1 }
        }
    }

    private fun selectProfile(profileId: Long) {
        controls.update { it.copy(pendingOrderIds = null, isReorderMode = false) }
        viewModelScope.launch {
            repository.selectProfile(profileId)
        }
    }

    private fun createProfile(name: String, iconKey: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.createProfile(trimmed, iconKey)
            controls.update {
                it.copy(
                    dialogState = UtilityDialogState.None,
                    pendingOrderIds = null,
                    userMessage = "Created board \"$trimmed\"",
                )
            }
        }
    }

    private fun renameProfile(profileId: Long, newName: String, iconKey: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.renameProfile(profileId, trimmed, iconKey)
            controls.update {
                it.copy(
                    dialogState = UtilityDialogState.None,
                    userMessage = "Renamed board to \"$trimmed\"",
                )
            }
        }
    }

    private fun deleteProfile(profileId: Long) {
        viewModelScope.launch {
            val deleted = repository.deleteProfile(profileId)
            controls.update {
                it.copy(
                    dialogState = UtilityDialogState.None,
                    pendingOrderIds = null,
                    userMessage = if (deleted) {
                        "Board deleted"
                    } else {
                        "Keep at least one board"
                    },
                )
            }
        }
    }

    private fun openAddItem(initialType: UtilityItemType) {
        val defaultAccent = when (initialType) {
            UtilityItemType.STOPWATCH -> UtilityAccentColor.VIOLET
            UtilityItemType.TIMER -> UtilityAccentColor.AMBER
            UtilityItemType.COUNTER -> UtilityAccentColor.CYAN
        }
        controls.update {
            it.copy(
                dialogState = UtilityDialogState.ItemEditor(
                    draft = UtilityItemDraft(
                        type = initialType,
                        accentColor = defaultAccent,
                    ),
                ),
            )
        }
    }

    private fun openEditItem(itemId: Long) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val card = currentState.items.firstOrNull { it.id == itemId } ?: return
        val draft = when (card) {
            is StopwatchCardUiModel -> UtilityItemDraft(
                editingItemId = card.id,
                name = card.name,
                type = UtilityItemType.STOPWATCH,
                accentColor = card.accentColor,
            )

            is TimerCardUiModel -> UtilityItemDraft(
                editingItemId = card.id,
                name = card.name,
                type = UtilityItemType.TIMER,
                accentColor = card.accentColor,
                timerMode = card.mode,
                durationSeconds = card.durationSeconds,
                workSeconds = card.workSeconds,
                restSeconds = card.restSeconds,
                rounds = card.rounds,
                warmupSeconds = card.warmupSeconds,
                cooldownSeconds = card.cooldownSeconds,
                stages = card.stages.ifEmpty {
                    UtilityItemDraft().stages
                },
                soundEnabled = card.soundEnabled,
                vibrationEnabled = card.vibrationEnabled,
            )

            is CounterCardUiModel -> UtilityItemDraft(
                editingItemId = card.id,
                name = card.name,
                type = UtilityItemType.COUNTER,
                accentColor = card.accentColor,
                stepSize = card.stepSize,
                targetCount = card.targetCount,
                allowNegative = card.allowNegative,
                resetDaily = card.resetDaily,
                unitLabel = card.unitLabel,
            )
        }
        controls.update { it.copy(dialogState = UtilityDialogState.ItemEditor(draft)) }
    }

    private fun saveItem(draft: UtilityItemDraft) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val activeProfileId = currentState.activeProfileId ?: return
        val safeName = draft.name.trim().ifEmpty {
            when (draft.type) {
                UtilityItemType.STOPWATCH -> "Stopwatch"
                UtilityItemType.TIMER -> "${draft.timerMode.displayName} Timer"
                UtilityItemType.COUNTER -> "Counter"
            }
        }

        viewModelScope.launch {
            val editingId = draft.editingItemId
            val existingCard = editingId?.let { id ->
                currentState.items.firstOrNull { it.id == id }
            }

            val configJson = when (draft.type) {
                UtilityItemType.STOPWATCH -> {
                    val existing = existingCard as? StopwatchCardUiModel
                    val preserved = if (existing != null) {
                        // Preserve running/elapsed state when changing name or accent color.
                        PersistedStopwatchState(
                            accentColorKey = draft.accentColor.name,
                            accumulatedElapsedMs = if (existing.isRunning) existing.elapsedMs else existing.elapsedMs,
                            isRunning = existing.isRunning,
                            anchorElapsedRealtimeMs = if (existing.isRunning) clock.elapsedRealtimeMs() else null,
                            anchorWallClockEpochMs = if (existing.isRunning) clock.currentTimeMs() else null,
                            laps = existing.laps.map {
                                com.pulsetrack.feature.utility.data.PersistedStopwatchLap(
                                    lapNumber = it.lapNumber,
                                    lapDurationMs = it.lapDurationMs,
                                    totalElapsedMs = it.totalElapsedMs,
                                    recordedAtEpochMs = it.recordedAtEpochMs,
                                )
                            },
                        )
                    } else {
                        PersistedStopwatchState(accentColorKey = draft.accentColor.name)
                    }
                    UtilityItemPayloadCodec.encodeStopwatch(preserved)
                }

                UtilityItemType.TIMER -> {
                    val payload = PersistedTimerPayload(
                        mode = draft.timerMode,
                        durationSeconds = draft.durationSeconds.coerceAtLeast(1),
                        workSeconds = draft.workSeconds.coerceAtLeast(1),
                        restSeconds = draft.restSeconds.coerceAtLeast(0),
                        rounds = draft.rounds.coerceAtLeast(1),
                        warmupSeconds = draft.warmupSeconds.coerceAtLeast(0),
                        cooldownSeconds = draft.cooldownSeconds.coerceAtLeast(0),
                        stages = draft.stages.filter { it.durationSeconds > 0 },
                        soundEnabled = draft.soundEnabled,
                        vibrationEnabled = draft.vibrationEnabled,
                        accentColorKey = draft.accentColor.name,
                    )
                    if (editingId != null && timerGateway.timerState.value.itemId == editingId) {
                        timerGateway.resetTimer(editingId, payload.toTimerConfig())
                    }
                    UtilityItemPayloadCodec.encodeTimer(payload)
                }

                UtilityItemType.COUNTER -> {
                    val existing = existingCard as? CounterCardUiModel
                    val todayDay = CounterLogic.epochDayFor(clock.currentTimeMs())
                    val preservedCount = (existing?.count ?: 0).let { count ->
                        if (draft.allowNegative) count else count.coerceAtLeast(0)
                    }
                    val payload = PersistedCounterPayload(
                        stepSize = draft.stepSize.coerceAtLeast(1),
                        targetCount = draft.targetCount?.takeIf { it > 0 },
                        allowNegative = draft.allowNegative,
                        resetDaily = draft.resetDaily,
                        unitLabel = draft.unitLabel.trim().ifEmpty { "reps" },
                        currentCount = preservedCount,
                        lastResetEpochDay = todayDay,
                        accentColorKey = draft.accentColor.name,
                    )
                    UtilityItemPayloadCodec.encodeCounter(payload)
                }
            }

            if (editingId != null) {
                repository.updateItemConfig(
                    itemId = editingId,
                    name = safeName,
                    configJson = configJson,
                )
            } else {
                repository.createItem(
                    profileId = activeProfileId,
                    name = safeName,
                    type = draft.type,
                    configJson = configJson,
                )
            }

            controls.update { it.copy(dialogState = UtilityDialogState.None) }
        }
    }

    private fun deleteItem(itemId: Long) {
        if (timerGateway.timerState.value.itemId == itemId) {
            timerGateway.stopTimer()
        }
        controls.update { it.copy(pendingOrderIds = null) }
        viewModelScope.launch {
            repository.deleteItem(itemId)
        }
    }

    private fun moveItemOptimistically(fromIndex: Int, toIndex: Int) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val ids = currentState.items.map { it.id }.toMutableList()
        if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return
        val moved = ids.removeAt(fromIndex)
        ids.add(toIndex, moved)
        controls.update { it.copy(pendingOrderIds = ids) }
    }

    private fun commitPendingOrder() {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val profileId = currentState.activeProfileId ?: return
        val orderToPersist = controls.value.pendingOrderIds ?: return
        viewModelScope.launch {
            repository.persistItemOrder(profileId, orderToPersist)
            controls.update { it.copy(pendingOrderIds = null) }
        }
    }

    private fun moveItemByDelta(itemId: Long, delta: Int) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val profileId = currentState.activeProfileId ?: return
        val ids = currentState.items.map { it.id }.toMutableList()
        val index = ids.indexOf(itemId)
        val targetIndex = index + delta
        if (index < 0 || targetIndex !in ids.indices) return

        val moved = ids.removeAt(index)
        ids.add(targetIndex, moved)
        controls.update { it.copy(pendingOrderIds = ids) }
        viewModelScope.launch {
            repository.persistItemOrder(profileId, ids)
            controls.update { it.copy(pendingOrderIds = null) }
        }
    }

    private fun toggleTimer(itemId: Long) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val card = currentState.items.firstOrNull { it.id == itemId } as? TimerCardUiModel ?: return
        val live = timerGateway.timerState.value

        when {
            live.itemId == itemId && live.isRunning -> {
                timerGateway.pauseTimer()
            }

            live.itemId == itemId && !live.isRunning && !live.isCompleted && live.remainingMs < live.totalStageMs -> {
                timerGateway.resumeTimer()
            }

            else -> {
                val payload = PersistedTimerPayload(
                    mode = card.mode,
                    durationSeconds = card.durationSeconds,
                    workSeconds = card.workSeconds,
                    restSeconds = card.restSeconds,
                    rounds = card.rounds,
                    warmupSeconds = card.warmupSeconds,
                    cooldownSeconds = card.cooldownSeconds,
                    stages = card.stages,
                    soundEnabled = card.soundEnabled,
                    vibrationEnabled = card.vibrationEnabled,
                    accentColorKey = card.accentColor.name,
                )
                timerGateway.startTimer(itemId = itemId, config = payload.toTimerConfig())
            }
        }
    }

    private fun skipTimerStage(itemId: Long) {
        if (timerGateway.timerState.value.itemId == itemId) {
            timerGateway.skipStage()
        }
    }

    private fun resetTimer(itemId: Long) {
        val currentState = (uiState.value as? UiState.Success)?.data ?: return
        val card = currentState.items.firstOrNull { it.id == itemId } as? TimerCardUiModel ?: return
        val payload = PersistedTimerPayload(
            mode = card.mode,
            durationSeconds = card.durationSeconds,
            workSeconds = card.workSeconds,
            restSeconds = card.restSeconds,
            rounds = card.rounds,
            warmupSeconds = card.warmupSeconds,
            cooldownSeconds = card.cooldownSeconds,
            stages = card.stages,
            soundEnabled = card.soundEnabled,
            vibrationEnabled = card.vibrationEnabled,
            accentColorKey = card.accentColor.name,
        )
        timerGateway.resetTimer(itemId = itemId, config = payload.toTimerConfig())
    }

    private fun applyPendingOrder(
        rawItems: List<UtilityItem>,
        pendingOrderIds: List<Long>?,
    ): List<UtilityItem> {
        if (pendingOrderIds.isNullOrEmpty()) return rawItems
        val byId = rawItems.associateBy { it.id }
        val ordered = pendingOrderIds.mapNotNull { byId[it] }
        val remainder = rawItems.filter { it.id !in pendingOrderIds }
        return ordered + remainder
    }

    private fun mapToBoardCard(
        item: UtilityItem,
        displayOrder: Int,
        nowElapsedMs: Long,
        nowWallMs: Long,
        activeTimerState: TimerState,
        tapLogs: List<CounterTapLog>,
        uiControls: TransientUiControls,
    ): UtilityBoardItemUiModel = when (item.type) {
        UtilityItemType.STOPWATCH -> {
            val payload = UtilityItemPayloadCodec.decodeStopwatch(item.configJson)
            val elapsedMs = StopwatchEngine.computeElapsedMs(
                state = payload,
                nowElapsedRealtimeMs = nowElapsedMs,
                nowWallClockEpochMs = nowWallMs,
            )
            val domainLaps = payload.laps
                .map { it.toDomain() }
                .sortedByDescending { it.lapNumber }
            val extrema = StopwatchEngine.analyzeLaps(domainLaps)
            StopwatchCardUiModel(
                id = item.id,
                profileId = item.profileId,
                name = item.name,
                sortOrder = displayOrder,
                accentColor = UtilityAccentColor.fromKey(
                    payload.accentColorKey,
                    fallback = UtilityAccentColor.VIOLET,
                ),
                elapsedMs = elapsedMs,
                isRunning = payload.isRunning,
                laps = domainLaps.toImmutableList(),
                fastestLapNumber = extrema.fastestLapNumber,
                slowestLapNumber = extrema.slowestLapNumber,
                isLapsExpanded = item.id in uiControls.expandedLapIds,
            )
        }

        UtilityItemType.TIMER -> {
            val payload = UtilityItemPayloadCodec.decodeTimer(item.configJson)
            val timerConfig = payload.toTimerConfig()
            val resolvedStages = UtilityTimerEngine.resolveStages(timerConfig)
            val isActive = activeTimerState.itemId == item.id
            val firstStage = resolvedStages.first()
            val firstStageMs = firstStage.durationSeconds * 1_000L

            TimerCardUiModel(
                id = item.id,
                profileId = item.profileId,
                name = item.name,
                sortOrder = displayOrder,
                accentColor = UtilityAccentColor.fromKey(
                    payload.accentColorKey,
                    fallback = UtilityAccentColor.AMBER,
                ),
                mode = payload.mode,
                durationSeconds = payload.durationSeconds,
                workSeconds = payload.workSeconds,
                restSeconds = payload.restSeconds,
                rounds = payload.rounds,
                warmupSeconds = payload.warmupSeconds,
                cooldownSeconds = payload.cooldownSeconds,
                stages = resolvedStages.toImmutableList(),
                soundEnabled = payload.soundEnabled,
                vibrationEnabled = payload.vibrationEnabled,
                remainingMs = if (isActive) activeTimerState.remainingMs else firstStageMs,
                totalStageMs = if (isActive) activeTimerState.totalStageMs else firstStageMs,
                currentStageIndex = if (isActive) activeTimerState.currentStageIndex else 0,
                totalStages = if (isActive) activeTimerState.totalStages else resolvedStages.size,
                currentStageLabel = if (isActive) activeTimerState.currentStageLabel else firstStage.label,
                isRestStage = if (isActive) activeTimerState.isRestStage else firstStage.isRest,
                isRunning = isActive && activeTimerState.isRunning,
                isCompleted = isActive && activeTimerState.isCompleted,
                isActiveInService = isActive,
                isStagesExpanded = item.id in uiControls.expandedStageIds,
            )
        }

        UtilityItemType.COUNTER -> {
            val payload = UtilityItemPayloadCodec.decodeCounter(item.configJson)
            CounterCardUiModel(
                id = item.id,
                profileId = item.profileId,
                name = item.name,
                sortOrder = displayOrder,
                accentColor = UtilityAccentColor.fromKey(
                    payload.accentColorKey,
                    fallback = UtilityAccentColor.CYAN,
                ),
                count = payload.currentCount,
                stepSize = payload.stepSize.coerceAtLeast(1),
                targetCount = payload.targetCount,
                allowNegative = payload.allowNegative,
                resetDaily = payload.resetDaily,
                unitLabel = payload.unitLabel.ifBlank { "reps" },
                quickSteps = CounterLogic.quickStepValues(payload.stepSize).toImmutableList(),
                tapHistory = tapLogs.take(MAX_VISIBLE_TAP_HISTORY).toImmutableList(),
                isHistoryExpanded = item.id in uiControls.expandedHistoryIds,
            )
        }
    }

    private fun Set<Long>.toggle(id: Long): Set<Long> =
        if (id in this) this - id else this + id

    companion object {
        private const val STOPWATCH_TICK_MS = 50L
        private const val MAX_VISIBLE_TAP_HISTORY = 25
    }
}
