package com.pulsetrack.feature.tracking.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.TrackingLap
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.ui.components.ActivitySelectorStrip
import com.pulsetrack.feature.tracking.ui.components.PermissionStatusBanner
import com.pulsetrack.feature.tracking.ui.components.RouteMapCard
import com.pulsetrack.feature.tracking.ui.components.TrackingControlDock
import com.pulsetrack.feature.tracking.ui.components.activityIcon
import kotlinx.collections.immutable.ImmutableList

@Composable
fun TrackingScreen(
    state: TrackingLiveContent,
    onAction: (TrackingAction) -> Unit,
    onNavigateToSessionDetail: (Long) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (state.selectedTab == TrackingTab.LIVE) {
                TrackingControlDock(
                    status = state.liveMetrics.status,
                    onStart = { onAction(TrackingAction.StartTracking) },
                    onPause = { onAction(TrackingAction.PauseTracking) },
                    onResume = { onAction(TrackingAction.ResumeTracking) },
                    onLap = { onAction(TrackingAction.RecordLap) },
                    onStop = { onAction(TrackingAction.StopTracking) },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TrackingTopHeader(
                selectedTab = state.selectedTab,
                status = state.liveMetrics.status,
                onSelectTab = { onAction(TrackingAction.SelectTab(it)) },
            )

            when (state.selectedTab) {
                TrackingTab.LIVE -> {
                    LiveTrackingContentList(
                        state = state,
                        onAction = onAction,
                        onRequestPermissions = onRequestPermissions,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }

                TrackingTab.HISTORY -> {
                    TrackingHistoryContent(
                        historyState = state.historyState,
                        unitSystem = state.unitSystem,
                        hasBarometer = state.sensorCapabilities.hasBarometer,
                        onSessionClick = onNavigateToSessionDetail,
                        onRetry = { onAction(TrackingAction.RetryHistory) },
                        onStartNewWorkout = { onAction(TrackingAction.SelectTab(TrackingTab.LIVE)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackingTopHeader(
    selectedTab: TrackingTab,
    status: TrackingStatus,
    onSelectTab: (TrackingTab) -> Unit,
) {
    val pulseColors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Activity Tracking",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Spacer(modifier = Modifier.width(PulseSpacing.xs))

            StatusPill(status = status)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = pulseColors.cardSurface,
            border = BorderStroke(1.dp, pulseColors.cardBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TrackingTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            )
                            .clickable(role = Role.Tab, onClick = { onSelectTab(tab) })
                            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                pulseColors.mutedText
                            },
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
private fun StatusPill(status: TrackingStatus) {
    val pulseColors = PulseTheme.colors
    val (label, dotColor) = when (status) {
        TrackingStatus.ACTIVE -> "LIVE" to pulseColors.calories
        TrackingStatus.PAUSED -> "PAUSED" to pulseColors.utilityAmber
        TrackingStatus.IDLE -> "READY" to pulseColors.elevation
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = dotColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.50f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = dotColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LiveTrackingContentList(
    state: TrackingLiveContent,
    onAction: (TrackingAction) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val metrics = state.liveMetrics
    val pulseColors = PulseTheme.colors
    val isTrackingActive = metrics.status != TrackingStatus.IDLE

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PulseSpacing.md,
            end = PulseSpacing.md,
            top = PulseSpacing.xxs,
            bottom = PulseSpacing.lg,
        ),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        if (!state.permissionStatus.allGranted) {
            item(key = "permission_banner", contentType = "permission_banner") {
                PermissionStatusBanner(
                    permissionStatus = state.permissionStatus,
                    onRequestPermissions = onRequestPermissions,
                    onOpenSettings = onOpenAppSettings,
                )
            }
        }

        item(key = "hero_hud", contentType = "hero_hud") {
            LiveHeroHudCard(
                state = state,
            )
        }

        item(key = "route_map", contentType = "route_map") {
            RouteMapCard(
                routePoints = metrics.routePoints,
                colorMode = state.routeColorMode,
                unitSystem = state.unitSystem,
                onColorModeChange = { onAction(TrackingAction.SelectRouteColorMode(it)) },
                title = "Live Route Map",
                mapHeight = 196.dp,
                emptyLabel = if (state.permissionStatus.hasLocationPermission) {
                    "Waiting for GPS lock • Offline topo grid active"
                } else {
                    "Location off • Step-only tracking mode"
                },
            )
        }

        item(key = "telemetry_grid", contentType = "telemetry_grid") {
            LiveTelemetryGrid(state = state)
        }

        item(key = "activity_selector", contentType = "activity_selector") {
            PulseCard {
                ActivitySelectorStrip(
                    selectedActivity = state.selectedActivityType,
                    autoTagEnabled = state.autoTagActivity,
                    isTrackingActive = isTrackingActive,
                    onSelectActivity = { onAction(TrackingAction.SelectActivityType(it)) },
                    onToggleAutoTag = { onAction(TrackingAction.ToggleAutoTag(it)) },
                )
            }
        }

        if (state.laps.isNotEmpty()) {
            item(key = "laps_header", contentType = "section_header") {
                SectionHeader(
                    title = "Live Laps (${state.laps.size})",
                    subtitle = "Recorded split intervals",
                )
            }

            items(
                items = state.laps,
                key = { lap -> "lap_${lap.lapNumber}" },
                contentType = { "tracking_lap" },
            ) { lap ->
                LiveLapRowCard(
                    lap = lap,
                    unitSystem = state.unitSystem,
                )
            }
        }
    }
}

@Composable
private fun LiveHeroHudCard(state: TrackingLiveContent) {
    val metrics = state.liveMetrics
    val pulseColors = PulseTheme.colors
    val (distanceValue, distanceUnit) = TrackingFormatters.formatDistanceValueAndUnit(
        distanceMeters = metrics.distanceMeters,
        unitSystem = state.unitSystem,
    )
    val (paceValue, paceUnit) = TrackingFormatters.formatPaceValueAndUnit(
        paceSecPerKm = metrics.currentPaceSecPerKm,
        unitSystem = state.unitSystem,
    )
    val elevSourceLabel = TrackingFormatters.elevationSourceLabel(
        source = metrics.elevationSource,
        hasBarometer = state.sensorCapabilities.hasBarometer,
    )

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "ELAPSED TIME",
                style = PulseTheme.metricTypography.metricLabel,
                color = pulseColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Spacer(modifier = Modifier.width(PulseSpacing.xs))

            ElevationSourceBadge(
                label = elevSourceLabel,
                isBarometer = metrics.elevationSource == ElevationSource.BAROMETER ||
                    (metrics.elevationSource == ElevationSource.NONE && state.sensorCapabilities.hasBarometer),
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xxs))

        Text(
            text = TrackingFormatters.formatDuration(metrics.elapsedActiveMs),
            style = PulseTheme.metricTypography.metricDisplayLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        HorizontalDivider(color = pulseColors.cardBorder)
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            MetricReadout(
                label = "DISTANCE",
                value = distanceValue,
                unit = distanceUnit,
                accentColor = pulseColors.steps,
                valueStyle = PulseTheme.metricTypography.metricDisplayMedium,
                supportingText = "Pace $paceValue$paceUnit",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "CALORIES",
                value = TrackingFormatters.formatCalories(metrics.activeCaloriesKcal),
                unit = "kcal",
                accentColor = pulseColors.calories,
                valueStyle = PulseTheme.metricTypography.metricDisplayMedium,
                supportingText = metrics.gpsAccuracyMeters?.let { "GPS ±${it.toInt()}m" }
                    ?: state.selectedActivityType.displayName,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ElevationSourceBadge(
    label: String,
    isBarometer: Boolean,
) {
    val pulseColors = PulseTheme.colors
    val badgeColor = if (isBarometer) pulseColors.elevation else pulseColors.hydration

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = badgeColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Terrain,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LiveTelemetryGrid(state: TrackingLiveContent) {
    val metrics = state.liveMetrics
    val pulseColors = PulseTheme.colors

    val (curSpeedVal, speedUnit) = TrackingFormatters.formatSpeedValueAndUnit(
        speedMps = metrics.currentSpeedMps,
        unitSystem = state.unitSystem,
    )
    val (avgSpeedVal, _) = TrackingFormatters.formatSpeedValueAndUnit(
        speedMps = state.averageSpeedMps,
        unitSystem = state.unitSystem,
    )
    val (maxSpeedVal, _) = TrackingFormatters.formatSpeedValueAndUnit(
        speedMps = state.maxSpeedMps,
        unitSystem = state.unitSystem,
    )
    val (gainVal, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = metrics.elevationGainMeters,
        unitSystem = state.unitSystem,
        signed = true,
    )
    val (lossVal, _) = TrackingFormatters.formatElevationValueAndUnit(
        meters = -metrics.elevationLossMeters,
        unitSystem = state.unitSystem,
        signed = true,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "CUR SPEED",
                    value = curSpeedVal,
                    unit = speedUnit,
                    accentColor = pulseColors.steps,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "Avg $avgSpeedVal $speedUnit",
                )
            }
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "MAX SPEED",
                    value = maxSpeedVal,
                    unit = speedUnit,
                    accentColor = pulseColors.calories,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "Grade ${TrackingFormatters.formatGrade(state.currentGradePercent)}",
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "ELEVATION",
                    value = gainVal,
                    unit = elevUnit,
                    accentColor = pulseColors.elevation,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "Loss $lossVal $elevUnit",
                )
            }
            PulseCard(modifier = Modifier.weight(1f)) {
                MetricReadout(
                    label = "CADENCE",
                    value = TrackingFormatters.formatCadence(state.currentCadenceSpm),
                    unit = "spm",
                    accentColor = pulseColors.steps,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "${TrackingFormatters.formatSteps(metrics.steps)} steps",
                )
            }
        }
    }
}

@Composable
private fun LiveLapRowCard(
    lap: TrackingLap,
    unitSystem: UnitSystem,
) {
    val pulseColors = PulseTheme.colors
    val (paceVal, paceUnit) = TrackingFormatters.formatPaceValueAndUnit(
        paceSecPerKm = lap.lapPaceSecPerKm,
        unitSystem = unitSystem,
    )
    PulseCard(
        contentPadding = PaddingValues(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lap ${lap.lapNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = TrackingFormatters.formatCompactDistance(lap.lapDistanceMeters, unitSystem),
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = TrackingFormatters.formatDuration(lap.lapDurationMs),
                    style = PulseTheme.metricTypography.metricTitle,
                    color = pulseColors.steps,
                    maxLines = 1,
                )
                Text(
                    text = "$paceVal$paceUnit",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TrackingHistoryContent(
    historyState: UiState<ImmutableList<TrackingSession>>,
    unitSystem: UnitSystem,
    hasBarometer: Boolean,
    onSessionClick: (Long) -> Unit,
    onRetry: () -> Unit,
    onStartNewWorkout: () -> Unit,
) {
    when (historyState) {
        UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                PulseLoadingState(message = "Loading workout sessions...")
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(PulseSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                PulseErrorState(
                    message = historyState.message,
                    onRetry = if (historyState.retryable) onRetry else null,
                )
            }
        }

        is UiState.Success -> {
            val sessions = historyState.data
            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(PulseSpacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    PulseEmptyState(
                        title = "No Recorded Workouts",
                        description = "Start a live workout to record GPS routes, elevation contours, and per-kilometer splits.",
                        icon = Icons.Outlined.History,
                        actionLabel = "Go to Live Track",
                        onAction = onStartNewWorkout,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = PulseSpacing.md,
                        end = PulseSpacing.md,
                        top = PulseSpacing.xxs,
                        bottom = PulseSpacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    item(key = "history_summary_header", contentType = "section_header") {
                        SectionHeader(
                            title = "Recorded Sessions (${sessions.size})",
                            subtitle = "Tap any workout for route map, elevation chart & splits",
                        )
                    }

                    items(
                        items = sessions,
                        key = { session -> session.id },
                        contentType = { "tracking_session" },
                    ) { session ->
                        SessionHistoryCard(
                            session = session,
                            unitSystem = unitSystem,
                            hasBarometer = hasBarometer,
                            onClick = { onSessionClick(session.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: TrackingSession,
    unitSystem: UnitSystem,
    hasBarometer: Boolean,
    onClick: () -> Unit,
) {
    val pulseColors = PulseTheme.colors
    val (distVal, distUnit) = TrackingFormatters.formatDistanceValueAndUnit(
        distanceMeters = session.distanceMeters,
        unitSystem = unitSystem,
    )
    val (elevVal, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = session.elevationGainMeters,
        unitSystem = unitSystem,
        signed = true,
    )
    val (paceVal, paceUnit) = TrackingFormatters.formatPaceValueAndUnit(
        paceSecPerKm = session.averagePaceSecPerKm,
        unitSystem = unitSystem,
    )

    PulseCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    shape = CircleShape,
                    color = pulseColors.calories.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = activityIcon(session.activityType),
                            contentDescription = null,
                            tint = pulseColors.calories,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.activityType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = TrackingFormatters.formatSessionDate(session.startedAtEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = pulseColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open workout detail",
                tint = pulseColors.mutedText,
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        HorizontalDivider(color = pulseColors.cardBorder)
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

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
                label = "TIME",
                value = TrackingFormatters.formatDuration(session.activeDurationMs),
                accentColor = pulseColors.hydration,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "${TrackingFormatters.formatCalories(session.activeCaloriesKcal)} kcal",
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Elev $elevVal $elevUnit • ${TrackingFormatters.formatSteps(session.steps)} steps",
                style = PulseTheme.metricTypography.metricLabel,
                color = pulseColors.elevation,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            ElevationSourceBadge(
                label = TrackingFormatters.elevationSourceLabel(session.elevationSource, hasBarometer),
                isBarometer = session.elevationSource == ElevationSource.BAROMETER,
            )
        }
    }
}
