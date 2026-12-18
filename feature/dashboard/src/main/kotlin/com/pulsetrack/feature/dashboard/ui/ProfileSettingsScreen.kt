package com.pulsetrack.feature.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.PulseTrackBrandMark
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.Gender
import com.pulsetrack.core.model.PrivacyZone
import com.pulsetrack.core.model.ThemeMode
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import com.pulsetrack.feature.dashboard.model.HealthConnectAvailabilityUi
import com.pulsetrack.feature.dashboard.model.ProfileAction
import com.pulsetrack.feature.dashboard.model.ProfileSettingsContent
import com.pulsetrack.feature.dashboard.ui.components.CardHeaderRow
import com.pulsetrack.feature.dashboard.ui.components.PrivacyZoneDialog
import com.pulsetrack.feature.dashboard.ui.components.StatusPill
import com.pulsetrack.feature.dashboard.ui.components.WeightSparklineCanvas

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    state: UiState<ProfileSettingsContent>,
    onAction: (ProfileAction) -> Unit,
    onRequestHealthConnectPermissions: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTutorial: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Profile & Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Navigate back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state) {
                UiState.Loading -> PulseLoadingState(
                    message = "Loading biometric profile...",
                    modifier = Modifier.fillMaxSize(),
                )

                is UiState.Error -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(PulseSpacing.md),
                ) {
                    PulseErrorState(
                        message = state.message,
                        onRetry = if (state.retryable) {
                            { onAction(ProfileAction.Retry) }
                        } else {
                            null
                        },
                    )
                }

                is UiState.Success -> {
                    ProfileSettingsBody(
                        content = state.data,
                        onAction = onAction,
                        onRequestHealthConnectPermissions = onRequestHealthConnectPermissions,
                        onOpenTutorial = onOpenTutorial,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSettingsBody(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
    onRequestHealthConnectPermissions: () -> Unit,
    onOpenTutorial: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_settings_list"),
        contentPadding = PaddingValues(
            horizontal = PulseSpacing.md,
            vertical = PulseSpacing.sm,
        ),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        if (!content.statusBannerMessage.isNullOrBlank()) {
            item(key = "status_banner", contentType = "status_banner") {
                StatusFeedbackBanner(
                    message = content.statusBannerMessage,
                    onDismiss = { onAction(ProfileAction.DismissStatusBanner) },
                )
            }
        }

        item(key = "biometric_live_summary", contentType = "biometric_live_summary") {
            BiometricLiveSummaryCard(content = content)
        }

        item(key = "profile_editor", contentType = "profile_editor") {
            BiometricProfileEditorCard(content = content, onAction = onAction)
        }

        item(key = "weight_history", contentType = "weight_history") {
            WeightHistoryCard(content = content, onAction = onAction)
        }

        item(key = "appearance_preferences", contentType = "appearance_preferences") {
            AppearancePreferencesCard(content = content, onAction = onAction)
        }

        item(key = "privacy_zones", contentType = "privacy_zones") {
            PrivacyZonesCard(content = content, onAction = onAction)
        }

        item(key = "data_export", contentType = "data_export") {
            DataExportCard(content = content, onAction = onAction)
        }

        item(key = "health_connect", contentType = "health_connect") {
            HealthConnectCard(
                content = content,
                onRequestPermissions = onRequestHealthConnectPermissions,
                onSyncNow = { onAction(ProfileAction.SyncHealthConnectNow) },
                onRefresh = { onAction(ProfileAction.RefreshHealthConnect) },
            )
        }

        item(key = "tutorial_permissions", contentType = "tutorial_permissions") {
            TutorialPermissionsEntryCard(onOpenTutorial = onOpenTutorial)
        }

        item(key = "about_pulsetrack", contentType = "about_pulsetrack") {
            AboutPulseTrackCard()
        }
    }

    if (content.isPrivacyZoneDialogOpen) {
        PrivacyZoneDialog(
            initialZone = content.editingPrivacyZone,
            onDismiss = { onAction(ProfileAction.DismissPrivacyZoneDialog) },
            onSave = { id, label, lat, lng, radius, enabled ->
                onAction(
                    ProfileAction.SavePrivacyZone(
                        id = id,
                        label = label,
                        latitude = lat,
                        longitude = lng,
                        radiusMeters = radius,
                        isEnabled = enabled,
                    ),
                )
            },
        )
    }
}

@Composable
private fun StatusFeedbackBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    PulseCard(
        containerColor = PulseTheme.colors.elevation.copy(alpha = 0.14f),
        borderColor = PulseTheme.colors.elevation.copy(alpha = 0.5f),
        contentPadding = PaddingValues(horizontal = PulseSpacing.md, vertical = PulseSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss notification",
                )
            }
        }
    }
}

@Composable
private fun BiometricLiveSummaryCard(
    content: ProfileSettingsContent,
) {
    val activeUnit = content.form.unitSystem
    val isLargeFont = LocalDensity.current.fontScale >= 1.3f
    PulseCard {
        CardHeaderRow(
            title = "Live Biometric Targets",
            icon = Icons.Outlined.Person,
            accentColor = PulseTheme.colors.calories,
            trailingText = "RECALCULATED",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        if (isLargeFont) {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
                MetricReadout(
                    label = "Basal Metabolic Rate",
                    value = DashboardFormatters.formatKcal(content.bmrKcal),
                    unit = "kcal/d",
                    accentColor = PulseTheme.colors.calories,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "TDEE ${DashboardFormatters.formatKcal(content.tdeeKcal)} kcal/d",
                )
                MetricReadout(
                    label = "Base Hydration",
                    value = DashboardFormatters.formatVolume(content.baseHydrationTargetMl, activeUnit),
                    accentColor = PulseTheme.colors.hydration,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "+exertion & climb bonus",
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
            ) {
                MetricReadout(
                    label = "Basal Metabolic Rate",
                    value = DashboardFormatters.formatKcal(content.bmrKcal),
                    unit = "kcal/d",
                    accentColor = PulseTheme.colors.calories,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "TDEE ${DashboardFormatters.formatKcal(content.tdeeKcal)} kcal/d",
                    modifier = Modifier.weight(1f),
                )
                MetricReadout(
                    label = "Base Hydration",
                    value = DashboardFormatters.formatVolume(content.baseHydrationTargetMl, activeUnit),
                    accentColor = PulseTheme.colors.hydration,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "+exertion & climb bonus",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        HorizontalDivider(color = PulseTheme.colors.cardBorder)
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        MetricReadout(
            label = "Adaptive Stride Length",
            value = DashboardFormatters.formatStride(content.adaptiveStrideCm, activeUnit),
            accentColor = PulseTheme.colors.steps,
            valueStyle = PulseTheme.metricTypography.metricTitle,
            supportingText = if (content.isStrideGpsCalibrated) {
                "Auto-calibrated from GPS sessions (EMA)"
            } else {
                "Estimated from height & gender"
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BiometricProfileEditorCard(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
) {
    val form = content.form
    val isLargeFont = LocalDensity.current.fontScale >= 1.3f
    PulseCard {
        CardHeaderRow(
            title = "Biometric Profile",
            icon = Icons.Outlined.Edit,
            accentColor = PulseTheme.colors.steps,
            trailingText = if (form.unitSystem == UnitSystem.METRIC) "METRIC" else "IMPERIAL",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        OutlinedTextField(
            value = form.name,
            onValueChange = { onAction(ProfileAction.UpdateName(it)) },
            label = { Text("Display Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            OutlinedTextField(
                value = form.heightInput,
                onValueChange = { onAction(ProfileAction.UpdateHeight(it)) },
                label = { Text("Height (${DashboardFormatters.heightUnit(form.unitSystem)})", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = form.weightInput,
                onValueChange = { onAction(ProfileAction.UpdateWeight(it)) },
                label = { Text("Weight (${DashboardFormatters.weightUnit(form.unitSystem)})", maxLines = 1) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        if (isLargeFont) {
            OutlinedTextField(
                value = form.ageInput,
                onValueChange = { onAction(ProfileAction.UpdateAge(it)) },
                label = { Text("Age (yr)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = form.dailyStepGoalInput,
                    onValueChange = { onAction(ProfileAction.UpdateStepGoal(it)) },
                    label = { Text("Step Goal", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = form.dailyActiveCalorieGoalInput,
                    onValueChange = { onAction(ProfileAction.UpdateCalorieGoal(it)) },
                    label = { Text("kcal Goal", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                OutlinedTextField(
                    value = form.ageInput,
                    onValueChange = { onAction(ProfileAction.UpdateAge(it)) },
                    label = { Text("Age (yr)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.8f),
                )
                OutlinedTextField(
                    value = form.dailyStepGoalInput,
                    onValueChange = { onAction(ProfileAction.UpdateStepGoal(it)) },
                    label = { Text("Step Goal", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.1f),
                )
                OutlinedTextField(
                    value = form.dailyActiveCalorieGoalInput,
                    onValueChange = { onAction(ProfileAction.UpdateCalorieGoal(it)) },
                    label = { Text("kcal Goal", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.1f),
                )
            }
        }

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
                    selected = form.gender == gender,
                    onClick = { onAction(ProfileAction.UpdateGender(gender)) },
                    label = { Text(gender.displayName, maxLines = 1) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }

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
                    selected = form.unitSystem == unit,
                    onClick = { onAction(ProfileAction.UpdateUnitSystem(unit)) },
                    label = { Text(unit.displayName, maxLines = 1) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }

        if (!form.validationError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Text(
                text = form.validationError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.md))
        Button(
            onClick = { onAction(ProfileAction.SaveProfile) },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            Text("Save Biometric Profile")
        }
    }
}

@Composable
private fun WeightHistoryCard(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
) {
    val activeUnit = content.form.unitSystem
    PulseCard {
        CardHeaderRow(
            title = "Weight History Log",
            icon = Icons.Outlined.MonitorWeight,
            accentColor = PulseTheme.colors.hydration,
            trailingText = "${content.weightLogs.size} LOGS",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = "Logging a new weight automatically updates your profile so calorie and hydration targets recalculate immediately.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = content.newWeightInput,
                onValueChange = { onAction(ProfileAction.UpdateNewWeightInput(it)) },
                label = { Text("Weight (${DashboardFormatters.weightUnit(activeUnit)})") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = content.newWeightNoteInput,
                onValueChange = { onAction(ProfileAction.UpdateNewWeightNote(it)) },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { onAction(ProfileAction.LogWeightEntry) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Log")
            }
        }

        if (content.weightLogs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(PulseSpacing.md))
            WeightSparklineCanvas(
                weightLogs = content.weightLogs,
                unitSystem = activeUnit,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                content.weightLogs.take(5).forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PulseTheme.colors.elevatedSurface)
                            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DashboardFormatters.formatWeight(entry.weightKg, activeUnit),
                                style = PulseTheme.metricTypography.metricTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            val subtitle = buildString {
                                append(DashboardFormatters.formatDateTime(entry.recordedAtEpochMs))
                                if (entry.note.isNotBlank()) {
                                    append(" · ")
                                    append(entry.note)
                                }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = PulseTheme.colors.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onAction(ProfileAction.DeleteWeightEntry(entry.id)) }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete weight log",
                                tint = PulseTheme.colors.mutedText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearancePreferencesCard(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
) {
    PulseCard {
        CardHeaderRow(
            title = "Appearance & Theme",
            icon = Icons.Outlined.Palette,
            accentColor = PulseTheme.colors.utilityViolet,
            trailingText = content.themeMode.displayName.uppercase(),
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
        ) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = content.themeMode == mode,
                    onClick = { onAction(ProfileAction.UpdateThemeMode(mode)) },
                    label = { Text(mode.displayName, maxLines = 1) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Dynamic Color (Material You)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Adapt accents from wallpaper while preserving OLED black surfaces.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
            }
            Switch(
                checked = content.dynamicColor,
                onCheckedChange = { onAction(ProfileAction.ToggleDynamicColor(it)) },
            )
        }
    }
}

@Composable
private fun PrivacyZonesCard(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
) {
    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOff,
                    contentDescription = null,
                    tint = PulseTheme.colors.utilityAmber,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Privacy Zones",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = { onAction(ProfileAction.OpenAddPrivacyZoneDialog) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                Text("Add")
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = "Enabled circular zones automatically trim route start and end coordinates when exporting GPX tracks.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (content.privacyZones.isEmpty()) {
            Text(
                text = "No privacy zones configured yet. Add a home or office zone to protect sensitive start/finish points.",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.mutedText,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                content.privacyZones.forEach { zone ->
                    PrivacyZoneRow(
                        zone = zone,
                        unitSystem = content.form.unitSystem,
                        onToggle = { enabled -> onAction(ProfileAction.TogglePrivacyZone(zone, enabled)) },
                        onEdit = { onAction(ProfileAction.OpenEditPrivacyZoneDialog(zone)) },
                        onDelete = { onAction(ProfileAction.DeletePrivacyZone(zone.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyZoneRow(
    zone: PrivacyZone,
    unitSystem: UnitSystem,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PulseTheme.colors.elevatedSurface)
            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(PulseSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = zone.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${DashboardFormatters.formatElevation(zone.radiusMeters, unitSystem)} radius · ${
                        DashboardFormatters.formatCoordinates(zone.centerLatitude, zone.centerLongitude)
                    }",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = PulseTheme.colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = zone.isEnabled, onCheckedChange = onToggle)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit ${zone.label}",
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete ${zone.label}",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataExportCard(
    content: ProfileSettingsContent,
    onAction: (ProfileAction) -> Unit,
) {
    val activeUnit = content.form.unitSystem
    PulseCard {
        CardHeaderRow(
            title = "Data Export (GPX & CSV)",
            icon = Icons.Outlined.FileDownload,
            accentColor = PulseTheme.colors.elevation,
            trailingText = "${content.privacyZones.count { it.isEnabled }} ZONES",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = "Export routes as GPX 1.1 with automatic privacy-zone trimming, or share all workouts, hydration, and weight logs as CSV.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (content.exportableSessions.isNotEmpty()) {
            Text(
                text = "Select Route for GPX Export",
                style = MaterialTheme.typography.labelLarge,
                color = PulseTheme.colors.mutedText,
            )
            Spacer(modifier = Modifier.height(PulseSpacing.xxs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                content.exportableSessions.take(4).forEach { session ->
                    FilterChip(
                        selected = session.id == content.selectedExportSessionId,
                        onClick = { onAction(ProfileAction.SelectExportSession(session.id)) },
                        label = {
                            Text(
                                text = "${session.activityType.displayName} · ${
                                    DashboardFormatters.formatDistance(session.distanceMeters, activeUnit)
                                }",
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Button(
                onClick = { onAction(ProfileAction.ExportSelectedSessionGpx) },
                enabled = !content.isExporting && content.exportableSessions.isNotEmpty(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.Outlined.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(PulseSpacing.xs))
                Text("Share GPX 1.1")
            }
            OutlinedButton(
                onClick = { onAction(ProfileAction.ExportAllLogsCsv) },
                enabled = !content.isExporting,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(PulseSpacing.xs))
                Text("Share CSV Logs")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HealthConnectCard(
    content: ProfileSettingsContent,
    onRequestPermissions: () -> Unit,
    onSyncNow: () -> Unit,
    onRefresh: () -> Unit,
) {
    val hc = content.healthConnect
    val (statusLabel, statusColor, statusDescription) = when (hc.availability) {
        HealthConnectAvailabilityUi.AVAILABLE -> Triple(
            "AVAILABLE",
            PulseTheme.colors.elevation,
            "Permissions granted: ${hc.grantedPermissionsCount} / ${hc.requiredPermissionsCount} (steps, calories, hydration, weight).",
        )
        HealthConnectAvailabilityUi.NOT_INSTALLED -> Triple(
            "NOT INSTALLED",
            PulseTheme.colors.utilityAmber,
            "Install or update Health Connect from Google Play to enable two-way sync.",
        )
        HealthConnectAvailabilityUi.NOT_SUPPORTED -> Triple(
            "NOT SUPPORTED",
            PulseTheme.colors.mutedText,
            "Health Connect is unavailable on this device. All PulseTrack data remains safely stored offline.",
        )
    }

    PulseCard {
        CardHeaderRow(
            title = "Health Connect",
            icon = Icons.Outlined.FavoriteBorder,
            accentColor = statusColor,
            trailingText = statusLabel,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = statusDescription,
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )

        if (!hc.lastSyncSummary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            StatusPill(text = hc.lastSyncSummary, color = PulseTheme.colors.elevation)
        }
        if (!hc.lastSyncError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Text(
                text = hc.lastSyncError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            if (hc.availability == HealthConnectAvailabilityUi.AVAILABLE) {
                if (!hc.hasAllPermissions) {
                    OutlinedButton(
                        onClick = onRequestPermissions,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Grant Permissions")
                    }
                }
                Button(
                    onClick = onSyncNow,
                    enabled = !hc.isSyncing,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(PulseSpacing.xs))
                    Text(if (hc.isSyncing) "Syncing..." else "Sync Two-Way")
                }
            } else {
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Recheck Availability")
                }
            }
        }
    }
}

@Composable
private fun TutorialPermissionsEntryCard(
    onOpenTutorial: () -> Unit,
) {
    PulseCard {
        CardHeaderRow(
            title = "App Tutorial & Permissions",
            icon = Icons.Outlined.Shield,
            accentColor = PulseTheme.colors.elevation,
            trailingText = "GUIDE",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = "Review PulseTrack's feature walkthrough or manage optional location, activity, notification, and Health Connect permissions.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        OutlinedButton(
            onClick = onOpenTutorial,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            Text("Open Tutorial & Permissions Hub", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutPulseTrackCard() {
    val isLargeFont = LocalDensity.current.fontScale >= 1.3f

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            PulseTrackBrandMark(
                size = if (isLargeFont) 48.dp else 54.dp,
                contentDescription = "PulseTrack brand emblem",
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                ) {
                    Text(
                        text = "PulseTrack",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusPill(
                        text = "v1.0.0",
                        color = PulseTheme.colors.elevation,
                    )
                }
                Text(
                    text = "Offline-first telemetry, fitness & utility studio",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        HorizontalDivider(color = PulseTheme.colors.cardBorder)
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
            AboutSpecRow(
                label = "Version",
                value = "v1.0.0",
                accentColor = PulseTheme.colors.calories,
                useTabularNumerals = true,
            )
            AboutSpecRow(
                label = "Architecture",
                value = "100% Local SQLite & DataStore • Privacy-First",
                accentColor = PulseTheme.colors.steps,
            )
            AboutSpecRow(
                label = "Telemetry Engine",
                value = "ACSM • Mifflin-St Jeor • 2.5m Barometric Hysteresis",
                accentColor = PulseTheme.colors.elevation,
                useTabularNumerals = true,
            )
            AboutSpecRow(
                label = "Maps & Sync",
                value = "OpenStreetMap / Offline Tiles • Health Connect",
                accentColor = PulseTheme.colors.hydration,
            )
        }
    }
}

@Composable
private fun AboutSpecRow(
    label: String,
    value: String,
    accentColor: Color,
    useTabularNumerals: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PulseTheme.colors.elevatedSurface)
            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Text(
                text = label,
                style = PulseTheme.metricTypography.metricLabel,
                color = PulseTheme.colors.mutedText,
            )
        }
        Text(
            text = value,
            style = if (useTabularNumerals) {
                MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
