package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.core.model.UtilityItemType
import com.pulsetrack.core.model.UtilityProfile
import com.pulsetrack.feature.utility.model.UtilityAccentColor
import com.pulsetrack.feature.utility.model.UtilityItemDraft
import kotlinx.collections.immutable.toImmutableList

private val ProfileIconChoices = listOf(
    "fitness_center" to "Gym",
    "bolt" to "HIIT",
    "check_circle" to "Habits",
    "directions_run" to "Run",
    "timer" to "Timing",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialIconKey: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, iconKey: String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var iconKey by remember(initialIconKey) { mutableStateOf(initialIconKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Board Name") },
                    placeholder = { Text("e.g., Strength, Boxing, Mobility") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelLarge,
                    color = PulseTheme.colors.mutedText,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    ProfileIconChoices.forEach { (key, label) ->
                        FilterChip(
                            selected = iconKey == key,
                            onClick = { iconKey = key },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text(label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = profileIconForKey(key),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), iconKey) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun DeleteProfileDialog(
    profile: UtilityProfile,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"${profile.name}\"?") },
        text = {
            Text(
                text = "This removes the board and all stopwatches, timers, and counters saved inside it.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UtilityItemEditorDialog(
    initialDraft: UtilityItemDraft,
    onDismiss: () -> Unit,
    onSave: (UtilityItemDraft) -> Unit,
) {
    val isEditing = initialDraft.editingItemId != null
    var name by remember(initialDraft) { mutableStateOf(initialDraft.name) }
    var itemType by remember(initialDraft) { mutableStateOf(initialDraft.type) }
    var accentColor by remember(initialDraft) { mutableStateOf(initialDraft.accentColor) }

    // Timer fields
    var timerMode by remember(initialDraft) { mutableStateOf(initialDraft.timerMode) }
    var countdownMinutesText by remember(initialDraft) {
        mutableStateOf((initialDraft.durationSeconds / 60).toString())
    }
    var countdownSecondsText by remember(initialDraft) {
        mutableStateOf((initialDraft.durationSeconds % 60).toString())
    }
    var workSecondsText by remember(initialDraft) { mutableStateOf(initialDraft.workSeconds.toString()) }
    var restSecondsText by remember(initialDraft) { mutableStateOf(initialDraft.restSeconds.toString()) }
    var roundsText by remember(initialDraft) { mutableStateOf(initialDraft.rounds.toString()) }
    var warmupSecondsText by remember(initialDraft) { mutableStateOf(initialDraft.warmupSeconds.toString()) }
    var cooldownSecondsText by remember(initialDraft) { mutableStateOf(initialDraft.cooldownSeconds.toString()) }
    var soundEnabled by remember(initialDraft) { mutableStateOf(initialDraft.soundEnabled) }
    var vibrationEnabled by remember(initialDraft) { mutableStateOf(initialDraft.vibrationEnabled) }
    val chainedStages = remember(initialDraft) {
        mutableStateListOf<TimerStage>().apply {
            addAll(
                initialDraft.stages.ifEmpty {
                    listOf(
                        TimerStage(label = "Warmup", durationSeconds = 120, isRest = true),
                        TimerStage(label = "Sprint", durationSeconds = 60, isRest = false),
                        TimerStage(label = "Cooldown", durationSeconds = 90, isRest = true),
                    )
                },
            )
        }
    }

    // Counter fields
    var stepSizeText by remember(initialDraft) { mutableStateOf(initialDraft.stepSize.toString()) }
    var targetCountText by remember(initialDraft) { mutableStateOf(initialDraft.targetCount?.toString().orEmpty()) }
    var unitLabel by remember(initialDraft) { mutableStateOf(initialDraft.unitLabel) }
    var allowNegative by remember(initialDraft) { mutableStateOf(initialDraft.allowNegative) }
    var resetDaily by remember(initialDraft) { mutableStateOf(initialDraft.resetDaily) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Edit ${itemType.displayName}" else "Add Utility Tool",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                if (!isEditing) {
                    Text(
                        text = "Tool Type",
                        style = MaterialTheme.typography.labelLarge,
                        color = PulseTheme.colors.mutedText,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    ) {
                        UtilityItemType.entries.forEach { candidate ->
                            FilterChip(
                                selected = itemType == candidate,
                                onClick = {
                                    itemType = candidate
                                    accentColor = when (candidate) {
                                        UtilityItemType.STOPWATCH -> UtilityAccentColor.VIOLET
                                        UtilityItemType.TIMER -> UtilityAccentColor.AMBER
                                        UtilityItemType.COUNTER -> UtilityAccentColor.CYAN
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                                label = { Text(candidate.displayName) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Label") },
                    placeholder = {
                        Text(
                            when (itemType) {
                                UtilityItemType.STOPWATCH -> "e.g., Sprint Splits"
                                UtilityItemType.TIMER -> "e.g., Tabata 20/10"
                                UtilityItemType.COUNTER -> "e.g., Pull-ups"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Accent color picker
                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = PulseTheme.colors.mutedText,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    UtilityAccentColor.entries.forEach { option ->
                        val resolved = option.resolveColor()
                        val selected = option == accentColor
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.RadioButton) { accentColor = option }
                                .semantics { contentDescription = "${option.displayName} accent" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(resolved)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            PulseTheme.colors.cardBorder
                                        },
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = readableContentColor(resolved),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                when (itemType) {
                    UtilityItemType.STOPWATCH -> {
                        Text(
                            text = "Runs independently alongside other stopwatches with monotonic persistence and lap split analysis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PulseTheme.colors.mutedText,
                        )
                    }

                    UtilityItemType.TIMER -> {
                        HorizontalDivider(color = PulseTheme.colors.cardBorder)
                        Text(
                            text = "Timer Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = PulseTheme.colors.mutedText,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                        ) {
                            TimerMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = timerMode == mode,
                                    onClick = { timerMode = mode },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    label = { Text(mode.displayName) },
                                )
                            }
                        }

                        when (timerMode) {
                            TimerMode.COUNTDOWN -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                ) {
                                    NumericField(
                                        value = countdownMinutesText,
                                        onValueChange = { countdownMinutesText = it },
                                        label = "Minutes",
                                        modifier = Modifier.weight(1f),
                                    )
                                    NumericField(
                                        value = countdownSecondsText,
                                        onValueChange = { countdownSecondsText = it },
                                        label = "Seconds",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            TimerMode.HIIT -> {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            workSecondsText = "20"
                                            restSecondsText = "10"
                                            roundsText = "8"
                                            warmupSecondsText = "30"
                                            cooldownSecondsText = "30"
                                            if (name.isBlank()) name = "Tabata 20/10"
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Preset: Tabata")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            workSecondsText = "60"
                                            restSecondsText = "0"
                                            roundsText = "10"
                                            warmupSecondsText = "0"
                                            cooldownSecondsText = "0"
                                            if (name.isBlank()) name = "EMOM 10m"
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Preset: EMOM")
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                ) {
                                    NumericField(
                                        value = workSecondsText,
                                        onValueChange = { workSecondsText = it },
                                        label = "Work (s)",
                                        modifier = Modifier.weight(1f),
                                    )
                                    NumericField(
                                        value = restSecondsText,
                                        onValueChange = { restSecondsText = it },
                                        label = "Rest (s)",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                ) {
                                    NumericField(
                                        value = roundsText,
                                        onValueChange = { roundsText = it },
                                        label = "Rounds",
                                        modifier = Modifier.weight(1f),
                                    )
                                    NumericField(
                                        value = warmupSecondsText,
                                        onValueChange = { warmupSecondsText = it },
                                        label = "Warmup (s)",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                NumericField(
                                    value = cooldownSecondsText,
                                    onValueChange = { cooldownSecondsText = it },
                                    label = "Cooldown (s)",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            TimerMode.CHAINED -> {
                                Text(
                                    text = "Ordered Stages",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PulseTheme.colors.mutedText,
                                )
                                chainedStages.forEachIndexed { index, stage ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(PulseTheme.colors.elevatedSurface)
                                            .padding(PulseSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            OutlinedTextField(
                                                value = stage.label,
                                                onValueChange = { updatedLabel ->
                                                    chainedStages[index] = stage.copy(label = updatedLabel)
                                                },
                                                label = { Text("Stage ${index + 1}") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f),
                                            )
                                            NumericField(
                                                value = stage.durationSeconds.toString(),
                                                onValueChange = { raw ->
                                                    val parsed = raw.filter(Char::isDigit).toIntOrNull() ?: 0
                                                    chainedStages[index] = stage.copy(durationSeconds = parsed)
                                                },
                                                label = "Sec",
                                                modifier = Modifier.width(88.dp),
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            FilterChip(
                                                selected = stage.isRest,
                                                onClick = {
                                                    chainedStages[index] = stage.copy(isRest = !stage.isRest)
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                label = { Text(if (stage.isRest) "Rest Stage" else "Work Stage") },
                                            )
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        if (index > 0) {
                                                            val item = chainedStages.removeAt(index)
                                                            chainedStages.add(index - 1, item)
                                                        }
                                                    },
                                                    enabled = index > 0,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Move stage up")
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (index < chainedStages.lastIndex) {
                                                            val item = chainedStages.removeAt(index)
                                                            chainedStages.add(index + 1, item)
                                                        }
                                                    },
                                                    enabled = index < chainedStages.lastIndex,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Move stage down")
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (chainedStages.size > 1) {
                                                            chainedStages.removeAt(index)
                                                        }
                                                    },
                                                    enabled = chainedStages.size > 1,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Remove stage",
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        chainedStages.add(
                                            TimerStage(
                                                label = "Stage ${chainedStages.size + 1}",
                                                durationSeconds = 45,
                                                isRest = false,
                                            ),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Stage")
                                }
                            }
                        }

                        SwitchRow(
                            label = "Voice & Sound Cues (TTS)",
                            checked = soundEnabled,
                            onCheckedChange = { soundEnabled = it },
                        )
                        SwitchRow(
                            label = "Haptic Vibration Patterns",
                            checked = vibrationEnabled,
                            onCheckedChange = { vibrationEnabled = it },
                        )
                    }

                    UtilityItemType.COUNTER -> {
                        HorizontalDivider(color = PulseTheme.colors.cardBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                        ) {
                            NumericField(
                                value = stepSizeText,
                                onValueChange = { stepSizeText = it },
                                label = "Step Size",
                                modifier = Modifier.weight(1f),
                            )
                            NumericField(
                                value = targetCountText,
                                onValueChange = { targetCountText = it },
                                label = "Target (opt.)",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = unitLabel,
                            onValueChange = { unitLabel = it },
                            label = { Text("Unit Label") },
                            placeholder = { Text("reps, sets, laps") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SwitchRow(
                            label = "Daily Auto-Reset (Midnight)",
                            checked = resetDaily,
                            onCheckedChange = { resetDaily = it },
                        )
                        SwitchRow(
                            label = "Allow Negative Values",
                            checked = allowNegative,
                            onCheckedChange = { allowNegative = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val totalCountdown = ((countdownMinutesText.toIntOrNull() ?: 0) * 60 +
                        (countdownSecondsText.toIntOrNull() ?: 0)).coerceAtLeast(1)
                    val safeStages = chainedStages
                        .mapIndexed { idx, s ->
                            s.copy(
                                label = s.label.trim().ifEmpty { "Stage ${idx + 1}" },
                                durationSeconds = s.durationSeconds.coerceAtLeast(1),
                            )
                        }
                        .toImmutableList()

                    onSave(
                        UtilityItemDraft(
                            editingItemId = initialDraft.editingItemId,
                            name = name.trim(),
                            type = itemType,
                            accentColor = accentColor,
                            timerMode = timerMode,
                            durationSeconds = totalCountdown,
                            workSeconds = (workSecondsText.toIntOrNull() ?: 40).coerceAtLeast(1),
                            restSeconds = (restSecondsText.toIntOrNull() ?: 20).coerceAtLeast(0),
                            rounds = (roundsText.toIntOrNull() ?: 8).coerceAtLeast(1),
                            warmupSeconds = (warmupSecondsText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            cooldownSeconds = (cooldownSecondsText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            stages = safeStages,
                            soundEnabled = soundEnabled,
                            vibrationEnabled = vibrationEnabled,
                            stepSize = (stepSizeText.toIntOrNull() ?: 1).coerceAtLeast(1),
                            targetCount = targetCountText.toIntOrNull()?.takeIf { it > 0 },
                            allowNegative = allowNegative,
                            resetDaily = resetDaily,
                            unitLabel = unitLabel.trim().ifEmpty { "reps" },
                        ),
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(if (isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun NumericField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter(Char::isDigit)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
        modifier = modifier,
    )
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(PulseSpacing.xs))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
