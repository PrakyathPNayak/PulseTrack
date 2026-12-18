package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.feature.utility.UtilityStudioViewModel
import com.pulsetrack.feature.utility.model.CounterCardUiModel
import com.pulsetrack.feature.utility.model.StopwatchCardUiModel
import com.pulsetrack.feature.utility.model.TimerCardUiModel
import com.pulsetrack.feature.utility.model.UtilityDialogState
import com.pulsetrack.feature.utility.model.UtilityStudioAction
import com.pulsetrack.feature.utility.model.UtilityStudioUiState

@Composable
fun UtilityStudioRouteScreen(
    modifier: Modifier = Modifier,
    viewModel: UtilityStudioViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    UtilityStudioScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@Composable
fun UtilityStudioScreen(
    uiState: UiState<UtilityStudioUiState>,
    onAction: (UtilityStudioAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val successState = (uiState as? UiState.Success)?.data
    val userMessage = successState?.userMessage

    LaunchedEffect(userMessage) {
        if (!userMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(userMessage)
            onAction(UtilityStudioAction.DismissMessage)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when (uiState) {
            UiState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(PulseSpacing.md),
                    verticalArrangement = Arrangement.Center,
                ) {
                    PulseLoadingState(message = "Loading Utility Studio...")
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(PulseSpacing.md),
                    verticalArrangement = Arrangement.Center,
                ) {
                    PulseErrorState(
                        message = uiState.message,
                        onRetry = if (uiState.retryable) {
                            { onAction(UtilityStudioAction.Retry) }
                        } else {
                            null
                        },
                    )
                }
            }

            is UiState.Success -> {
                UtilityStudioBoardContent(
                    state = uiState.data,
                    onAction = onAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }

    if (successState != null) {
        UtilityStudioDialogHost(
            dialogState = successState.dialogState,
            onAction = onAction,
        )
    }
}

@Composable
private fun UtilityStudioBoardContent(
    state: UtilityStudioUiState,
    onAction: (UtilityStudioAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    val listState = rememberLazyListState()
    val dragState = rememberBoardDragDropState(
        listState = listState,
        headerItemCount = 1,
        onMove = { from, to ->
            onAction(UtilityStudioAction.MoveItemByDrag(from, to))
        },
        onDragEnd = {
            onAction(UtilityStudioAction.CommitDragReorder)
        },
    )

    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    ) {
        // Screen Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = PulseSpacing.md,
                    end = PulseSpacing.md,
                    top = PulseSpacing.md,
                    bottom = PulseSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Utility Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val summary = buildString {
                    if (state.activeProfileName.isNotBlank()) {
                        append(state.activeProfileName)
                        append(" • ")
                    }
                    append("${state.items.size} ")
                    append(if (state.items.size == 1) "tool" else "tools")
                    if (state.runningToolCount > 0) {
                        append(" • ${state.runningToolCount} running")
                    }
                }
                Text(
                    text = summary,
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(PulseSpacing.xs))

            Button(
                onClick = { onAction(UtilityStudioAction.OpenAddItem(UtilityItemType.STOPWATCH)) },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pulseColors.utilityViolet,
                    contentColor = readableContentColor(pulseColors.utilityViolet),
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Add",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        // Saved Profiles Bar
        ProfilesBar(
            profiles = state.profiles,
            activeProfileId = state.activeProfileId,
            onSelectProfile = { onAction(UtilityStudioAction.SelectProfile(it)) },
            onCreateProfileClick = { onAction(UtilityStudioAction.OpenCreateProfile) },
            onRenameProfileClick = { onAction(UtilityStudioAction.OpenRenameProfile(it)) },
            onDeleteProfileClick = { onAction(UtilityStudioAction.OpenDeleteProfile(it)) },
        )

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = PulseSpacing.md,
                end = PulseSpacing.md,
                top = PulseSpacing.xs,
                bottom = PulseSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            item(key = "board_section_header", contentType = "section_header") {
                SectionHeader(
                    title = if (state.activeProfileName.isNotBlank()) {
                        "${state.activeProfileName} Board"
                    } else {
                        "Active Board"
                    },
                    subtitle = if (state.isReorderMode) {
                        "Drag handle or tap arrows to reorder"
                    } else {
                        "Drag handle to reorder • Tap menu to edit"
                    },
                    actionLabel = if (state.items.size > 1) {
                        if (state.isReorderMode) "Done" else "Reorder"
                    } else {
                        null
                    },
                    onActionClick = if (state.items.size > 1) {
                        { onAction(UtilityStudioAction.ToggleReorderMode) }
                    } else {
                        null
                    },
                )
            }

            if (state.items.isEmpty()) {
                item(key = "board_empty_state", contentType = "empty_state") {
                    PulseEmptyState(
                        title = "Your board is empty",
                        description = "Add stopwatches, countdown or HIIT/chained timers, and tally counters to customize this profile.",
                        icon = Icons.Outlined.Timer,
                        actionLabel = "Add First Tool",
                        onAction = {
                            onAction(UtilityStudioAction.OpenAddItem(UtilityItemType.STOPWATCH))
                        },
                    )
                }
            } else {
                itemsIndexed(
                    items = state.items,
                    key = { _, item -> item.id },
                    contentType = { _, item -> item.type },
                ) { index, item ->
                    val canMoveUp = index > 0
                    val canMoveDown = index < state.items.lastIndex
                    val dragHandleModifier = Modifier.boardDragHandle(
                        dragState = dragState,
                        itemId = item.id,
                        boardIndex = index,
                        totalBoardItems = state.items.size,
                    )
                    val cardModifier = Modifier.draggableBoardCard(
                        dragState = dragState,
                        itemId = item.id,
                    )

                    when (item) {
                        is StopwatchCardUiModel -> StopwatchCard(
                            item = item,
                            isReorderMode = state.isReorderMode,
                            canMoveUp = canMoveUp,
                            canMoveDown = canMoveDown,
                            dragHandleModifier = dragHandleModifier,
                            onToggle = { onAction(UtilityStudioAction.ToggleStopwatch(item.id)) },
                            onLap = { onAction(UtilityStudioAction.RecordStopwatchLap(item.id)) },
                            onReset = { onAction(UtilityStudioAction.ResetStopwatch(item.id)) },
                            onToggleLapsExpanded = {
                                onAction(UtilityStudioAction.ToggleStopwatchLapsExpanded(item.id))
                            },
                            onMoveUp = { onAction(UtilityStudioAction.MoveItemUp(item.id)) },
                            onMoveDown = { onAction(UtilityStudioAction.MoveItemDown(item.id)) },
                            onEdit = { onAction(UtilityStudioAction.OpenEditItem(item.id)) },
                            onDelete = { onAction(UtilityStudioAction.DeleteItem(item.id)) },
                            modifier = cardModifier,
                        )

                        is TimerCardUiModel -> TimerCard(
                            item = item,
                            isReorderMode = state.isReorderMode,
                            canMoveUp = canMoveUp,
                            canMoveDown = canMoveDown,
                            dragHandleModifier = dragHandleModifier,
                            onToggle = { onAction(UtilityStudioAction.ToggleTimer(item.id)) },
                            onSkipStage = { onAction(UtilityStudioAction.SkipTimerStage(item.id)) },
                            onReset = { onAction(UtilityStudioAction.ResetTimer(item.id)) },
                            onToggleStagesExpanded = {
                                onAction(UtilityStudioAction.ToggleTimerStagesExpanded(item.id))
                            },
                            onMoveUp = { onAction(UtilityStudioAction.MoveItemUp(item.id)) },
                            onMoveDown = { onAction(UtilityStudioAction.MoveItemDown(item.id)) },
                            onEdit = { onAction(UtilityStudioAction.OpenEditItem(item.id)) },
                            onDelete = { onAction(UtilityStudioAction.DeleteItem(item.id)) },
                            modifier = cardModifier,
                        )

                        is CounterCardUiModel -> CounterCard(
                            item = item,
                            isReorderMode = state.isReorderMode,
                            canMoveUp = canMoveUp,
                            canMoveDown = canMoveDown,
                            dragHandleModifier = dragHandleModifier,
                            onAdjust = { delta ->
                                onAction(UtilityStudioAction.AdjustCounter(item.id, delta))
                            },
                            onUndo = { onAction(UtilityStudioAction.UndoCounterTap(item.id)) },
                            onReset = { onAction(UtilityStudioAction.ResetCounter(item.id)) },
                            onToggleHistoryExpanded = {
                                onAction(UtilityStudioAction.ToggleCounterHistoryExpanded(item.id))
                            },
                            onMoveUp = { onAction(UtilityStudioAction.MoveItemUp(item.id)) },
                            onMoveDown = { onAction(UtilityStudioAction.MoveItemDown(item.id)) },
                            onEdit = { onAction(UtilityStudioAction.OpenEditItem(item.id)) },
                            onDelete = { onAction(UtilityStudioAction.DeleteItem(item.id)) },
                            modifier = cardModifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UtilityStudioDialogHost(
    dialogState: UtilityDialogState,
    onAction: (UtilityStudioAction) -> Unit,
) {
    when (dialogState) {
        UtilityDialogState.None -> Unit

        UtilityDialogState.CreateProfile -> {
            ProfileEditorDialog(
                title = "Create Board",
                confirmLabel = "Create",
                initialName = "",
                initialIconKey = "fitness_center",
                onDismiss = { onAction(UtilityStudioAction.DismissDialog) },
                onConfirm = { name, iconKey ->
                    onAction(UtilityStudioAction.CreateProfile(name, iconKey))
                },
            )
        }

        is UtilityDialogState.RenameProfile -> {
            ProfileEditorDialog(
                title = "Rename Board",
                confirmLabel = "Save",
                initialName = dialogState.profile.name,
                initialIconKey = dialogState.profile.iconKey,
                onDismiss = { onAction(UtilityStudioAction.DismissDialog) },
                onConfirm = { name, iconKey ->
                    onAction(UtilityStudioAction.RenameProfile(dialogState.profile.id, name, iconKey))
                },
            )
        }

        is UtilityDialogState.DeleteProfile -> {
            DeleteProfileDialog(
                profile = dialogState.profile,
                onDismiss = { onAction(UtilityStudioAction.DismissDialog) },
                onConfirmDelete = {
                    onAction(UtilityStudioAction.ConfirmDeleteProfile(dialogState.profile.id))
                },
            )
        }

        is UtilityDialogState.ItemEditor -> {
            UtilityItemEditorDialog(
                initialDraft = dialogState.draft,
                onDismiss = { onAction(UtilityStudioAction.DismissDialog) },
                onSave = { draft -> onAction(UtilityStudioAction.SaveItem(draft)) },
            )
        }
    }
}
