package com.pulsetrack.feature.tracking.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.PendingSessionDraft
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.RouteColorMode

/**
 * Strava-style Save Activity modal bottom sheet driven by [PendingSessionDraft].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSessionModalSheet(
    draft: PendingSessionDraft,
    unitSystem: UnitSystem,
    mapLayerStyle: MapLayerStyle,
    onMapLayerStyleChange: (MapLayerStyle) -> Unit,
    onSave: (
        title: String,
        activityType: ActivityType,
        notes: String,
        perceivedEffort: Int?,
        applyPrivacyTrimOnSave: Boolean,
    ) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { /* Keep explicit Save / Discard so data isn't accidentally lost. */ },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        SaveSessionSheetContent(
            draft = draft,
            unitSystem = unitSystem,
            mapLayerStyle = mapLayerStyle,
            onMapLayerStyleChange = onMapLayerStyleChange,
            onSave = onSave,
            onDiscard = onDiscard,
        )
    }
}

/**
 * Reusable Save Activity sheet body (also rendered directly in Roborazzi visual tests).
 */
@Composable
fun SaveSessionSheetContent(
    draft: PendingSessionDraft,
    unitSystem: UnitSystem,
    mapLayerStyle: MapLayerStyle,
    onMapLayerStyleChange: (MapLayerStyle) -> Unit,
    onSave: (
        title: String,
        activityType: ActivityType,
        notes: String,
        perceivedEffort: Int?,
        applyPrivacyTrimOnSave: Boolean,
    ) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    var title by remember(draft.startedAtEpochMs) { mutableStateOf(draft.suggestedTitle) }
    var selectedActivity by remember(draft.startedAtEpochMs) { mutableStateOf(draft.activityType) }
    var perceivedEffort by remember(draft.startedAtEpochMs) { mutableStateOf(draft.perceivedEffort ?: 6) }
    var notes by remember(draft.startedAtEpochMs) { mutableStateOf(draft.notes) }
    var applyPrivacyTrim by remember(draft.startedAtEpochMs) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val (distVal, distUnit) = TrackingFormatters.formatDistanceValueAndUnit(draft.distanceMeters, unitSystem)
    val (paceVal, paceUnit) = TrackingFormatters.formatPaceValueAndUnit(draft.averagePaceSecPerKm, unitSystem)
    val (elevVal, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = draft.elevationGainMeters,
        unitSystem = unitSystem,
        signed = true,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.md)
                .padding(top = PulseSpacing.md, bottom = PulseSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Save Activity",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (draft.sessionKind == SessionKind.LOCATION_HISTORY) {
                            "Overall Location History recording ready"
                        } else {
                            "Review route, effort & details before saving"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = pulseColors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SessionKindBadge(sessionKind = draft.sessionKind)
            }

            // Route map preview
            PulseTrackMapView(
                mapLayerStyle = mapLayerStyle,
                onMapLayerStyleChange = onMapLayerStyleChange,
                unitSystem = unitSystem,
                routePoints = draft.routePoints,
                colorMode = RouteColorMode.SPEED,
                mapHeight = 136.dp,
                emptyLabel = "No GPS points captured for this recording",
                showLayerSwitcher = false,
            )

            // Final summary telemetry card (tabular numerals)
            PulseCard(
                containerColor = pulseColors.elevatedSurface,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(PulseSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    MetricReadout(
                        label = "DISTANCE",
                        value = distVal,
                        unit = distUnit,
                        accentColor = pulseColors.steps,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        supportingText = "$paceVal$paceUnit",
                        modifier = Modifier.weight(1f),
                    )
                    MetricReadout(
                        label = "MOVING TIME",
                        value = TrackingFormatters.formatDuration(draft.movingDurationMs),
                        accentColor = pulseColors.hydration,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        supportingText = "Elapsed ${TrackingFormatters.formatDuration(draft.activeDurationMs)}",
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(PulseSpacing.xs))
                HorizontalDivider(color = pulseColors.cardBorder)
                Spacer(modifier = Modifier.height(PulseSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    MetricReadout(
                        label = "ELEV GAIN",
                        value = elevVal,
                        unit = elevUnit,
                        accentColor = pulseColors.elevation,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        modifier = Modifier.weight(1f),
                    )
                    MetricReadout(
                        label = "CALORIES",
                        value = TrackingFormatters.formatCalories(draft.activeCaloriesKcal),
                        unit = "kcal",
                        accentColor = pulseColors.calories,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        supportingText = "${draft.laps.size} laps",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Session Title
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Activity Title") },
                placeholder = { Text(draft.suggestedTitle) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Activity Type chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ACTIVITY TYPE",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ActivityType.entries.forEach { activity ->
                        val selected = activity == selectedActivity
                        FilterChip(
                            selected = selected,
                            onClick = { selectedActivity = activity },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text(activity.displayName, maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = activityIcon(activity),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }

            // Perceived Effort (RPE 1-10)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "PERCEIVED EFFORT (RPE)",
                        style = PulseTheme.metricTypography.metricLabel,
                        color = pulseColors.mutedText,
                    )
                    Text(
                        text = "$perceivedEffort / 10 • ${TrackingFormatters.rpeLabel(perceivedEffort)}",
                        style = PulseTheme.metricTypography.metricLabel,
                        fontWeight = FontWeight.Bold,
                        color = rpeAccentColor(perceivedEffort),
                        maxLines = 1,
                    )
                }
                RpeSelectorStrip(
                    selectedEffort = perceivedEffort,
                    onSelect = { perceivedEffort = it },
                )
            }

            // Privacy Zone Trim toggle
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = pulseColors.elevatedSurface,
                border = BorderStroke(1.dp, pulseColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.sm, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = pulseColors.elevation,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Trim Privacy Zones on Save",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Strip start/end points inside saved privacy zones",
                            style = MaterialTheme.typography.bodySmall,
                            color = pulseColors.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = applyPrivacyTrim,
                        onCheckedChange = { applyPrivacyTrim = it },
                    )
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Workout Notes") },
                placeholder = { Text("How did it feel? Terrain, weather, splits...") },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Pinned Save + Discard action dock (>= 48dp touch targets)
        HorizontalDivider(color = pulseColors.cardBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            OutlinedButton(
                onClick = { showDiscardDialog = true },
                modifier = Modifier
                    .weight(0.42f)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Discard",
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = {
                    onSave(
                        title.trim().ifBlank { draft.suggestedTitle },
                        selectedActivity,
                        notes.trim(),
                        perceivedEffort,
                        applyPrivacyTrim,
                    )
                },
                modifier = Modifier
                    .weight(0.58f)
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pulseColors.calories,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Save Activity",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard Recording?") },
            text = {
                Text("This recorded activity and its GPS points will be permanently discarded without saving.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDiscard()
                    },
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            },
        )
    }
}

@Composable
fun RpeSelectorStrip(
    selectedEffort: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (level in 1..10) {
            val selected = selectedEffort == level
            val accent = rpeAccentColor(level)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (selected) accent else pulseColors.elevatedSurface,
                    )
                    .clickable(role = Role.RadioButton, onClick = { onSelect(level) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = level.toString(),
                    style = PulseTheme.metricTypography.metricTitle,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun rpeAccentColor(effort: Int): androidx.compose.ui.graphics.Color {
    val pulseColors = PulseTheme.colors
    return when (effort.coerceIn(1, 10)) {
        in 1..3 -> pulseColors.hydration
        in 4..6 -> pulseColors.elevation
        in 7..8 -> pulseColors.utilityAmber
        else -> pulseColors.calories
    }
}

@Composable
fun SessionKindBadge(
    sessionKind: SessionKind,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    val isHistory = sessionKind == SessionKind.LOCATION_HISTORY
    val accent = if (isHistory) pulseColors.hydration else pulseColors.calories
    val label = if (isHistory) "History" else "Activity"

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
