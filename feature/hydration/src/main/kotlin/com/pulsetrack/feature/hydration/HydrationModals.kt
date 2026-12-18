package com.pulsetrack.feature.hydration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.UnitSystem

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun VesselEditorBottomSheet(
    state: VesselEditorState,
    unitSystem: UnitSystem,
    onAction: (HydrationAction) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = PulseTheme.colors
    val unitSuffix = HydrationFormatters.volumeUnitSuffix(unitSystem)

    ModalBottomSheet(
        onDismissRequest = { onAction(HydrationAction.DismissVesselEditor) },
        sheetState = sheetState,
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = if (state.isEditing) "Edit Custom Vessel" else "Add Custom Vessel",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedTextField(
                value = state.name,
                onValueChange = { onAction(HydrationAction.UpdateVesselName(it)) },
                label = { Text("Vessel Name") },
                placeholder = { Text("e.g., Trail Flask") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.volumeInput,
                onValueChange = { onAction(HydrationAction.UpdateVesselVolume(it)) },
                label = { Text("Volume ($unitSuffix)") },
                placeholder = { Text(if (unitSystem == UnitSystem.METRIC) "500" else "16") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                suffix = {
                    Text(
                        text = unitSuffix,
                        style = PulseTheme.metricTypography.metricLabel,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Default Drink Type",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                DrinkType.entries.forEach { drinkType ->
                    val selected = state.defaultDrinkType == drinkType
                    FilterChip(
                        selected = selected,
                        onClick = { onAction(HydrationAction.UpdateVesselDrinkType(drinkType)) },
                        label = {
                            Text(
                                text = "${HydrationFormatters.formatDrinkShortLabel(drinkType)} · ${HydrationFormatters.formatMultiplier(drinkType)}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.hydration.copy(alpha = 0.2f),
                            selectedLabelColor = colors.hydration,
                        ),
                    )
                }
            }

            Text(
                text = "Vessel Icon",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                VesselIcons.options.forEach { option ->
                    val selected = state.iconKey == option.key
                    Surface(
                        onClick = { onAction(HydrationAction.UpdateVesselIcon(option.key)) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.hydration.copy(alpha = 0.2f) else colors.elevatedSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) colors.hydration else colors.cardBorder,
                        ),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.label,
                                tint = if (selected) colors.hydration else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            if (!state.validationError.isNullOrBlank()) {
                Text(
                    text = state.validationError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(PulseSpacing.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.editingVesselId != null) {
                    TextButton(
                        onClick = { onAction(HydrationAction.DeleteVessel(state.editingVesselId)) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Delete")
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = { onAction(HydrationAction.DismissVesselEditor) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onAction(HydrationAction.SaveVessel) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.hydration,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (state.isEditing) "Save" else "Add")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CustomLogBottomSheet(
    state: CustomLogModalState,
    unitSystem: UnitSystem,
    onAction: (HydrationAction) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = PulseTheme.colors
    val unitSuffix = HydrationFormatters.volumeUnitSuffix(unitSystem)
    val quickPresetsMl = remember { listOf(150, 250, 350, 500, 750) }

    val parsedMl = remember(state.volumeInput, unitSystem) {
        HydrationFormatters.parseUserVolumeToMl(state.volumeInput, unitSystem) ?: 0
    }
    val effectiveMl = remember(parsedMl, state.drinkType) {
        HydrationCalculator.calculateNetHydrationMl(parsedMl, state.drinkType)
    }

    ModalBottomSheet(
        onDismissRequest = { onAction(HydrationAction.DismissCustomLog) },
        sheetState = sheetState,
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Text(
                text = "Log Custom Drink",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                quickPresetsMl.forEach { presetMl ->
                    val inputVal = HydrationFormatters.formatVolumeForInput(presetMl, unitSystem)
                    FilterChip(
                        selected = parsedMl == presetMl,
                        onClick = { onAction(HydrationAction.UpdateCustomVolume(inputVal)) },
                        label = {
                            Text(
                                text = HydrationFormatters.formatVolume(presetMl, unitSystem),
                                style = PulseTheme.metricTypography.metricLabel,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.hydration.copy(alpha = 0.2f),
                            selectedLabelColor = colors.hydration,
                        ),
                    )
                }
            }

            OutlinedTextField(
                value = state.volumeInput,
                onValueChange = { onAction(HydrationAction.UpdateCustomVolume(it)) },
                label = { Text("Amount ($unitSuffix)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                suffix = {
                    Text(
                        text = unitSuffix,
                        style = PulseTheme.metricTypography.metricLabel,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Drink Type & Net Hydration Factor",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                DrinkType.entries.forEach { drinkType ->
                    val selected = state.drinkType == drinkType
                    FilterChip(
                        selected = selected,
                        onClick = { onAction(HydrationAction.UpdateCustomDrinkType(drinkType)) },
                        label = {
                            Text(
                                text = "${HydrationFormatters.formatDrinkShortLabel(drinkType)} · ${HydrationFormatters.formatMultiplier(drinkType)}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.hydration.copy(alpha = 0.2f),
                            selectedLabelColor = colors.hydration,
                        ),
                    )
                }
            }

            PulseCard(
                containerColor = colors.elevatedSurface,
                borderColor = colors.hydration.copy(alpha = 0.35f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "RAW VOLUME",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.mutedText,
                        )
                        Text(
                            text = HydrationFormatters.formatVolume(parsedMl, unitSystem),
                            style = PulseTheme.metricTypography.metricTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${state.drinkType.displayName} (${HydrationFormatters.formatMultiplier(state.drinkType)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedText,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "NET EFFECTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.hydration,
                        )
                        Text(
                            text = HydrationFormatters.formatVolume(effectiveMl, unitSystem),
                            style = PulseTheme.metricTypography.metricDisplayMedium,
                            color = colors.hydration,
                        )
                    }
                }
            }

            if (!state.validationError.isNullOrBlank()) {
                Text(
                    text = state.validationError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedButton(
                    onClick = { onAction(HydrationAction.DismissCustomLog) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onAction(HydrationAction.ConfirmCustomLog) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.hydration,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("Log Drink")
                }
            }
        }
    }
}
