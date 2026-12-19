package com.pulsetrack.feature.tracking.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.pulsetrack.core.model.SessionKind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.sensors.GpsSignalInfo
import com.pulsetrack.core.sensors.GpsSignalState
import com.pulsetrack.feature.tracking.model.PermissionStatus

fun activityIcon(activityType: ActivityType): ImageVector = when (activityType) {
    ActivityType.WALKING -> Icons.AutoMirrored.Outlined.DirectionsWalk
    ActivityType.RUNNING -> Icons.AutoMirrored.Outlined.DirectionsRun
    ActivityType.HIKING -> Icons.Outlined.Hiking
    ActivityType.CYCLING -> Icons.AutoMirrored.Outlined.DirectionsBike
}

@Composable
fun ActivitySelectorStrip(
    selectedActivity: ActivityType,
    autoTagEnabled: Boolean,
    isTrackingActive: Boolean,
    onSelectActivity: (ActivityType) -> Unit,
    onToggleAutoTag: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActivityType.entries.forEach { activity ->
                val isSelected = activity == selectedActivity
                FilterChip(
                    selected = isSelected,
                    onClick = { if (!isTrackingActive) onSelectActivity(activity) },
                    enabled = !isTrackingActive || isSelected,
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = activity.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (autoTagEnabled) pulseColors.steps else pulseColors.mutedText,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isTrackingActive && autoTagEnabled) {
                        "Auto-tag active: ${selectedActivity.displayName}"
                    } else if (autoTagEnabled) {
                        "Auto-tag detects Walk / Run / Hike / Cycle"
                    } else {
                        "Manual activity tag: ${selectedActivity.displayName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.mutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(PulseSpacing.xs))

            FilterChip(
                selected = autoTagEnabled,
                onClick = { onToggleAutoTag(!autoTagEnabled) },
                modifier = Modifier.heightIn(min = 48.dp),
                label = {
                    Text(
                        text = if (autoTagEnabled) "Auto" else "Manual",
                        maxLines = 1,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = pulseColors.steps.copy(alpha = 0.18f),
                    selectedLabelColor = pulseColors.steps,
                ),
            )
        }
    }
}

@Composable
fun PermissionStatusBanner(
    permissionStatus: PermissionStatus,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    gpsSignal: GpsSignalInfo = GpsSignalInfo(),
    onRequestPreciseLocation: () -> Unit = onRequestPermissions,
    onOpenLocationSettings: () -> Unit = onOpenSettings,
    onRetryGps: () -> Unit = {},
) {
    val hasGpsError = permissionStatus.hasLocationPermission &&
        permissionStatus.isSystemLocationEnabled &&
        gpsSignal.state == GpsSignalState.ERROR
    if (permissionStatus.allGranted && !hasGpsError) return

    val pulseColors = PulseTheme.colors
    val title = when {
        !permissionStatus.hasLocationPermission -> "GPS Location Permission Needed"
        !permissionStatus.isSystemLocationEnabled -> "Location Is Turned Off"
        !permissionStatus.hasFineLocationPermission -> "Approximate Location Only"
        hasGpsError -> "GPS Provider Issue"
        !permissionStatus.hasActivityRecognitionPermission -> "Activity Sensor Permission Needed"
        else -> "Live Notification Permission Off"
    }
    val description = when {
        !permissionStatus.hasLocationPermission && !permissionStatus.hasActivityRecognitionPermission ->
            "GPS routes and step cadence are disabled. Tracking degrades cleanly to manual duration mode until granted."

        !permissionStatus.hasLocationPermission ->
            "GPS route mapping is unavailable. Workout tracking will gracefully fall back to step-based distance."

        !permissionStatus.isSystemLocationEnabled ->
            "Location is turned off in system settings. Enable Location services to acquire GPS fixes."

        !permissionStatus.hasFineLocationPermission ->
            "Approximate location only — grant Precise location for accurate GPS routes."

        hasGpsError ->
            gpsSignal.errorMessage?.takeIf { it.isNotBlank() }
                ?: "Location provider returned an error. Tap Retry to re-initialize GPS and network fallback."

        !permissionStatus.hasActivityRecognitionPermission ->
            "Hardware step cadence is unavailable. GPS tracking remains active without step counts."

        else ->
            "Allow notifications to view live pace and pause/lap controls from your lock screen."
    }

    val buttonLabel = when {
        !permissionStatus.hasLocationPermission -> if (permissionStatus.isPermanentlyDenied) "Open Settings" else "Grant Permissions"
        !permissionStatus.isSystemLocationEnabled -> "Open Location Settings"
        !permissionStatus.hasFineLocationPermission -> if (permissionStatus.isPermanentlyDenied) "Open Settings" else "Enable Precise"
        hasGpsError -> "Retry GPS"
        permissionStatus.isPermanentlyDenied -> "Open Settings"
        else -> "Grant Permissions"
    }
    val onActionClick = when {
        !permissionStatus.hasLocationPermission -> if (permissionStatus.isPermanentlyDenied) onOpenSettings else onRequestPermissions
        !permissionStatus.isSystemLocationEnabled -> onOpenLocationSettings
        !permissionStatus.hasFineLocationPermission -> if (permissionStatus.isPermanentlyDenied) onOpenSettings else onRequestPreciseLocation
        hasGpsError -> onRetryGps
        permissionStatus.isPermanentlyDenied -> onOpenSettings
        else -> onRequestPermissions
    }
    val useOutlined = permissionStatus.isPermanentlyDenied &&
        permissionStatus.isSystemLocationEnabled &&
        !hasGpsError

    PulseCard(
        modifier = modifier,
        containerColor = pulseColors.utilityAmber.copy(alpha = 0.12f),
        borderColor = pulseColors.utilityAmber.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = pulseColors.utilityAmber,
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.mutedText,
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (useOutlined) {
                OutlinedButton(
                    onClick = onActionClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(text = buttonLabel)
                }
            } else {
                Button(
                    onClick = onActionClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pulseColors.utilityAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(text = buttonLabel)
                }
            }
        }
    }
}

@Composable
fun TrackingControlDock(
    status: TrackingStatus,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onLap: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = pulseColors.cardSurface,
        border = BorderStroke(1.dp, pulseColors.cardBorder),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (status) {
                TrackingStatus.IDLE -> {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pulseColors.calories,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Start Workout",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                TrackingStatus.ACTIVE -> {
                    Button(
                        onClick = onPause,
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pulseColors.utilityAmber,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Pause",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onLap,
                        modifier = Modifier
                            .weight(0.95f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        border = BorderStroke(1.5.dp, pulseColors.steps),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = pulseColors.steps,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Lap",
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.steps,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Button(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(0.95f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Finish",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                TrackingStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = pulseColors.elevation,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Resume",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onLap,
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        border = BorderStroke(1.5.dp, pulseColors.steps),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = pulseColors.steps,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Lap",
                            style = MaterialTheme.typography.labelLarge,
                            color = pulseColors.steps,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Button(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1.0f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Finish",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SessionKindToggleBanner(
    selectedKind: SessionKind,
    isTrackingActive: Boolean,
    autoPauseEnabled: Boolean,
    isAutoPaused: Boolean,
    onSelectKind: (SessionKind) -> Unit,
    onToggleAutoPause: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = pulseColors.cardSurface,
            border = BorderStroke(1.dp, pulseColors.cardBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SessionKind.entries.forEach { kind ->
                    val selected = kind == selectedKind
                    val label = if (kind == SessionKind.ACTIVITY_SESSION) {
                        "Record Activity"
                    } else {
                        "Location History"
                    }
                    val icon = if (kind == SessionKind.ACTIVITY_SESSION) {
                        Icons.Outlined.RadioButtonChecked
                    } else {
                        Icons.Outlined.History
                    }
                    val accent = if (kind == SessionKind.ACTIVITY_SESSION) {
                        pulseColors.calories
                    } else {
                        pulseColors.hydration
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable(
                                enabled = !isTrackingActive || selected,
                                role = Role.Tab,
                                onClick = { if (!isTrackingActive) onSelectKind(kind) },
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) accent else pulseColors.mutedText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent else pulseColors.mutedText,
                            maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedKind == SessionKind.LOCATION_HISTORY) {
                    "Balanced GPS logs your overall path history"
                } else {
                    "High-accuracy GPS with Strava save review"
                },
                style = MaterialTheme.typography.bodySmall,
                color = pulseColors.mutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            FilterChip(
                selected = autoPauseEnabled,
                onClick = { onToggleAutoPause(!autoPauseEnabled) },
                modifier = Modifier.heightIn(min = 48.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.PauseCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = if (isAutoPaused) "Auto-Paused" else if (autoPauseEnabled) "Auto-Pause" else "Manual Pause",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (isAutoPaused) {
                        pulseColors.utilityAmber.copy(alpha = 0.22f)
                    } else {
                        pulseColors.steps.copy(alpha = 0.16f)
                    },
                    selectedLabelColor = if (isAutoPaused) pulseColors.utilityAmber else pulseColors.steps,
                    selectedLeadingIconColor = if (isAutoPaused) pulseColors.utilityAmber else pulseColors.steps,
                ),
            )
        }
    }
}
