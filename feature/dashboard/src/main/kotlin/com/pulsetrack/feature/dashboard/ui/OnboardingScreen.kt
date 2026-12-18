package com.pulsetrack.feature.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import com.pulsetrack.feature.dashboard.model.OnboardingAction
import com.pulsetrack.feature.dashboard.model.OnboardingUiState
import com.pulsetrack.feature.dashboard.ui.components.CardHeaderRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "PulseTrack Setup",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    TextButton(
                        onClick = { onAction(OnboardingAction.SkipOnboarding) },
                        enabled = !state.isSaving,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Skip")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = PulseSpacing.md,
                vertical = PulseSpacing.sm,
            ),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            item(key = "onboarding_intro", contentType = "onboarding_intro") {
                Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs)) {
                    Text(
                        text = "Calibrate Your Biometrics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Personalize your stride length, resting metabolic rate, and dynamic daily hydration goals. All data stays offline on your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseTheme.colors.mutedText,
                    )
                }
            }

            item(key = "onboarding_form", contentType = "onboarding_form") {
                PulseCard {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = { onAction(OnboardingAction.UpdateName(it)) },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))

                    Text(
                        text = "Unit System",
                        style = MaterialTheme.typography.labelLarge,
                        color = PulseTheme.colors.mutedText,
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.xxs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                    ) {
                        UnitSystem.entries.forEach { unit ->
                            FilterChip(
                                selected = state.unitSystem == unit,
                                onClick = { onAction(OnboardingAction.UpdateUnitSystem(unit)) },
                                label = { Text(unit.displayName) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    ) {
                        OutlinedTextField(
                            value = state.heightInput,
                            onValueChange = { onAction(OnboardingAction.UpdateHeight(it)) },
                            label = { Text("Height (${DashboardFormatters.heightUnit(state.unitSystem)})", maxLines = 1) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = state.weightInput,
                            onValueChange = { onAction(OnboardingAction.UpdateWeight(it)) },
                            label = { Text("Weight (${DashboardFormatters.weightUnit(state.unitSystem)})", maxLines = 1) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(PulseSpacing.xs))
                    OutlinedTextField(
                        value = state.ageInput,
                        onValueChange = { onAction(OnboardingAction.UpdateAge(it)) },
                        label = { Text("Age (years)", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Text(
                        text = "Gender",
                        style = MaterialTheme.typography.labelLarge,
                        color = PulseTheme.colors.mutedText,
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.xxs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                    ) {
                        Gender.entries.forEach { gender ->
                            FilterChip(
                                selected = state.gender == gender,
                                onClick = { onAction(OnboardingAction.UpdateGender(gender)) },
                                label = { Text(gender.displayName) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }

                    if (!state.validationError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(PulseSpacing.xs))
                        Text(
                            text = state.validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            item(key = "onboarding_preview", contentType = "onboarding_preview") {
                PulseCard {
                    CardHeaderRow(
                        title = "Computed Baseline",
                        icon = Icons.Outlined.AutoAwesome,
                        accentColor = PulseTheme.colors.elevation,
                        trailingText = "LIVE PREVIEW",
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
                    ) {
                        MetricReadout(
                            label = "Default Stride",
                            value = DashboardFormatters.formatStride(state.previewStrideCm, state.unitSystem),
                            accentColor = PulseTheme.colors.steps,
                            valueStyle = PulseTheme.metricTypography.metricTitle,
                            modifier = Modifier.weight(1f),
                        )
                        MetricReadout(
                            label = "Resting BMR",
                            value = DashboardFormatters.formatKcal(state.previewBmrKcal),
                            unit = "kcal/d",
                            accentColor = PulseTheme.colors.calories,
                            valueStyle = PulseTheme.metricTypography.metricTitle,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    MetricReadout(
                        label = "Daily Base Hydration",
                        value = DashboardFormatters.formatVolume(state.previewHydrationMl, state.unitSystem),
                        accentColor = PulseTheme.colors.hydration,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                    )
                }
            }

            item(key = "onboarding_cta", contentType = "onboarding_cta") {
                Button(
                    onClick = { onAction(OnboardingAction.CompleteOnboarding) },
                    enabled = !state.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(if (state.isSaving) "Saving..." else "Start Tracking with PulseTrack")
                }
            }
        }
    }
}
