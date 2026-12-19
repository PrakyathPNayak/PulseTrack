package com.pulsetrack.feature.tracking.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.pulsetrack.core.designsystem.theme.PulsePalette
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.ElevationSource
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.SessionKind
import com.pulsetrack.core.model.TrackingLap
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.TrackingStatus
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.sensors.GpsSignalState
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ExploreMapState
import com.pulsetrack.feature.tracking.model.ExploreOverlayMode
import com.pulsetrack.feature.tracking.model.ExplorePathColorMode
import com.pulsetrack.feature.tracking.model.ExploreTimeframe
import com.pulsetrack.feature.tracking.model.HistoricalRoutePath
import com.pulsetrack.feature.tracking.model.SessionKindFilter
import com.pulsetrack.feature.tracking.model.TrackingAction
import com.pulsetrack.feature.tracking.model.TrackingLiveContent
import com.pulsetrack.feature.tracking.model.TrackingTab
import com.pulsetrack.feature.tracking.ui.components.ActivitySelectorStrip
import com.pulsetrack.feature.tracking.ui.components.PermissionStatusBanner
import com.pulsetrack.feature.tracking.ui.components.PulseTrackMapCard
import com.pulsetrack.feature.tracking.ui.components.PulseTrackMapView
import com.pulsetrack.feature.tracking.ui.components.RouteThumbnailCanvas
import com.pulsetrack.feature.tracking.ui.components.SaveSessionModalSheet
import com.pulsetrack.feature.tracking.ui.components.SessionKindBadge
import com.pulsetrack.feature.tracking.ui.components.SessionKindToggleBanner
import com.pulsetrack.feature.tracking.ui.components.TrackingControlDock
import com.pulsetrack.feature.tracking.ui.components.activityColor
import com.pulsetrack.feature.tracking.ui.components.activityIcon
import com.pulsetrack.feature.tracking.ui.components.rpeAccentColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf

@Composable
fun TrackingScreen(
    state: TrackingLiveContent,
    onAction: (TrackingAction) -> Unit,
    onNavigateToSessionDetail: (Long) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestPreciseLocation: () -> Unit = onRequestPermissions,
    onOpenLocationSettings: () -> Unit = onOpenAppSettings,
) {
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
                    onStop = { onAction(TrackingAction.FinishForReview) },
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
                isAutoPaused = state.liveMetrics.isAutoPaused,
                onSelectTab = { onAction(TrackingAction.SelectTab(it)) },
            )

            when (state.selectedTab) {
                TrackingTab.LIVE -> {
                    LiveTrackingContentList(
                        state = state,
                        onAction = onAction,
                        onRequestPermissions = onRequestPermissions,
                        onRequestPreciseLocation = onRequestPreciseLocation,
                        onOpenLocationSettings = onOpenLocationSettings,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }

                TrackingTab.EXPLORE -> {
                    ExploreMapContent(
                        exploreState = state.exploreState,
                        mapLayerStyle = state.mapLayerStyle,
                        unitSystem = state.unitSystem,
                        previewLocation = state.previewLocation,
                        onAction = onAction,
                        onOpenSessionDetail = onNavigateToSessionDetail,
                    )
                }

                TrackingTab.HISTORY -> {
                    TrackingHistoryContent(
                        historyState = state.historyState,
                        routePointsBySession = state.routePointsBySession,
                        kindFilter = state.historyKindFilter,
                        activityFilter = state.historyActivityFilter,
                        unitSystem = state.unitSystem,
                        hasBarometer = state.sensorCapabilities.hasBarometer,
                        onKindFilterChange = { onAction(TrackingAction.SelectHistoryKindFilter(it)) },
                        onActivityFilterChange = { onAction(TrackingAction.SelectHistoryActivityFilter(it)) },
                        onSessionClick = onNavigateToSessionDetail,
                        onRetry = { onAction(TrackingAction.RetryHistory) },
                        onStartNewWorkout = { onAction(TrackingAction.SelectTab(TrackingTab.LIVE)) },
                    )
                }
            }
        }
    }

    state.pendingDraft?.let { draft ->
        SaveSessionModalSheet(
            draft = draft,
            unitSystem = state.unitSystem,
            mapLayerStyle = state.mapLayerStyle,
            onMapLayerStyleChange = { onAction(TrackingAction.SelectMapLayerStyle(it)) },
            onSave = { title, activityType, notes, effort, trimPrivacy ->
                onAction(
                    TrackingAction.SavePendingDraft(
                        title = title,
                        activityType = activityType,
                        notes = notes,
                        perceivedEffort = effort,
                        applyPrivacyTrimOnSave = trimPrivacy,
                    ),
                )
            },
            onDiscard = { onAction(TrackingAction.DiscardPendingDraft) },
        )
    }
}

@Composable
private fun TrackingTopHeader(
    selectedTab: TrackingTab,
    status: TrackingStatus,
    isAutoPaused: Boolean,
    onSelectTab: (TrackingTab) -> Unit,
) {
    val pulseColors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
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

            StatusPill(status = status, isAutoPaused = isAutoPaused)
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
                            .padding(horizontal = 6.dp, vertical = PulseSpacing.xs),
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
private fun StatusPill(
    status: TrackingStatus,
    isAutoPaused: Boolean,
) {
    val pulseColors = PulseTheme.colors
    val (label, dotColor) = when {
        status == TrackingStatus.ACTIVE && isAutoPaused -> "AUTO-PAUSED" to pulseColors.utilityAmber
        status == TrackingStatus.ACTIVE -> "LIVE" to pulseColors.calories
        status == TrackingStatus.PAUSED -> "PAUSED" to pulseColors.utilityAmber
        else -> "READY" to pulseColors.elevation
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
    onRequestPreciseLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val metrics = state.liveMetrics
    val isTrackingActive = metrics.status != TrackingStatus.IDLE
    val hasGpsError = state.permissionStatus.hasLocationPermission &&
        state.permissionStatus.isSystemLocationEnabled &&
        state.gpsSignal.state == GpsSignalState.ERROR
    val gpsStatusText = TrackingFormatters.formatGpsSignalPill(
        signal = state.gpsSignal,
        hasLocationPermission = state.permissionStatus.hasLocationPermission,
        hasFineLocationPermission = state.permissionStatus.hasFineLocationPermission,
        isSystemLocationEnabled = state.permissionStatus.isSystemLocationEnabled,
    )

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
        if (!state.permissionStatus.allGranted || hasGpsError) {
            item(key = "permission_banner", contentType = "permission_banner") {
                PermissionStatusBanner(
                    permissionStatus = state.permissionStatus,
                    gpsSignal = state.gpsSignal,
                    onRequestPermissions = onRequestPermissions,
                    onRequestPreciseLocation = onRequestPreciseLocation,
                    onOpenLocationSettings = onOpenLocationSettings,
                    onOpenSettings = onOpenAppSettings,
                    onRetryGps = {
                        if (isTrackingActive) {
                            onAction(TrackingAction.RefreshLocationUpdates)
                        } else {
                            onAction(TrackingAction.RefreshLocation)
                        }
                    },
                )
            }
        }

        item(key = "mode_and_autopause", contentType = "mode_banner") {
            SessionKindToggleBanner(
                selectedKind = state.selectedSessionKind,
                isTrackingActive = isTrackingActive,
                autoPauseEnabled = metrics.autoPauseEnabled,
                isAutoPaused = metrics.isAutoPaused,
                onSelectKind = { onAction(TrackingAction.SelectSessionKind(it)) },
                onToggleAutoPause = { onAction(TrackingAction.ToggleAutoPause(it)) },
            )
        }

        item(key = "hero_hud", contentType = "hero_hud") {
            LiveHeroHudCard(state = state)
        }

        item(key = "route_map", contentType = "route_map") {
            PulseTrackMapCard(
                routePoints = metrics.routePoints,
                colorMode = state.routeColorMode,
                mapLayerStyle = state.mapLayerStyle,
                unitSystem = state.unitSystem,
                onColorModeChange = { onAction(TrackingAction.SelectRouteColorMode(it)) },
                onMapLayerStyleChange = { onAction(TrackingAction.SelectMapLayerStyle(it)) },
                title = if (state.selectedSessionKind == SessionKind.LOCATION_HISTORY) {
                    "Live Location History Map"
                } else {
                    "Live Route Map"
                },
                mapHeight = 200.dp,
                emptyLabel = gpsStatusText,
                previewLocation = state.previewLocation,
                gpsStatusLabel = gpsStatusText,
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
    val movingMs = metrics.movingDurationMs.coerceAtLeast(0L)
    val displayMovingMs = if (movingMs > 0L) movingMs else metrics.elapsedActiveMs

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (metrics.isAutoPaused) "MOVING TIME • AUTO-PAUSED" else "MOVING TIME",
                style = PulseTheme.metricTypography.metricLabel,
                color = if (metrics.isAutoPaused) pulseColors.utilityAmber else pulseColors.mutedText,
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = TrackingFormatters.formatDuration(displayMovingMs),
                style = PulseTheme.metricTypography.metricDisplayLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "ELAPSED",
                    style = MaterialTheme.typography.labelSmall,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
                Text(
                    text = TrackingFormatters.formatDuration(metrics.elapsedActiveMs),
                    style = PulseTheme.metricTypography.metricTitle,
                    color = pulseColors.hydration,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
                supportingText = metrics.gpsAccuracyMeters?.let { "GPS ±${TrackingFormatters.formatAccuracy(it)}" }
                    ?: state.selectedActivityType.displayName,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreMapContent(
    exploreState: ExploreMapState,
    mapLayerStyle: MapLayerStyle,
    unitSystem: UnitSystem,
    previewLocation: LocationPoint?,
    onAction: (TrackingAction) -> Unit,
    onOpenSessionDetail: (Long) -> Unit,
) {
    val pulseColors = PulseTheme.colors
    val stats = exploreState.stats
    val (totalDistVal, totalDistUnit) = TrackingFormatters.formatDistanceValueAndUnit(
        distanceMeters = stats.totalDistanceMeters,
        unitSystem = unitSystem,
    )
    val (totalElevVal, totalElevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = stats.totalElevationGainMeters,
        unitSystem = unitSystem,
        signed = true,
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PulseSpacing.md,
            end = PulseSpacing.md,
            top = PulseSpacing.xxs,
            bottom = PulseSpacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        // Timeframe Filter Row
        item(key = "explore_timeframes", contentType = "filter_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ExploreTimeframe.entries.forEach { timeframe ->
                    val selected = timeframe == exploreState.timeframe
                    FilterChip(
                        selected = selected,
                        onClick = { onAction(TrackingAction.SelectExploreTimeframe(timeframe)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = { Text(timeframe.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }

        // Full-width Interactive Multi-Session / Heatmap Map Card
        item(key = "explore_map_card", contentType = "explore_map") {
            PulseCard {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    Column(
                        modifier = Modifier.padding(end = PulseSpacing.xs),
                    ) {
                        Text(
                            text = "Location History Explorer",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${stats.totalSessions} sessions • ${exploreState.paths.size} routes",
                            style = PulseTheme.metricTypography.metricLabel,
                            color = pulseColors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OverlayModeToggle(
                        selectedMode = exploreState.overlayMode,
                        onSelect = { onAction(TrackingAction.SelectExploreOverlayMode(it)) },
                    )
                }

                Spacer(modifier = Modifier.height(PulseSpacing.xs))

                PulseTrackMapView(
                    mapLayerStyle = mapLayerStyle,
                    onMapLayerStyleChange = { onAction(TrackingAction.SelectMapLayerStyle(it)) },
                    unitSystem = unitSystem,
                    multiPaths = exploreState.paths,
                    selectedSessionId = exploreState.selectedSessionId,
                    heatmapCells = exploreState.heatmapCells,
                    showHeatmap = exploreState.overlayMode == ExploreOverlayMode.HEATMAP,
                    exploreColorMode = exploreState.pathColorMode,
                    onPathClick = { sid -> onAction(TrackingAction.SelectExploreSession(sid)) },
                    mapHeight = 256.dp,
                    emptyLabel = "No GPS routes recorded in ${exploreState.timeframe.label.lowercase()}",
                    showLayerSwitcher = true,
                    previewLocation = if (exploreState.paths.isEmpty()) previewLocation else null,
                )

                Spacer(modifier = Modifier.height(PulseSpacing.xs))

                if (exploreState.overlayMode == ExploreOverlayMode.HEATMAP) {
                    HeatmapLegendRow(cellCount = stats.exploredCellCount)
                } else {
                    ExplorePathColorRow(
                        selectedMode = exploreState.pathColorMode,
                        onSelect = { onAction(TrackingAction.SelectExplorePathColorMode(it)) },
                    )
                }
            }
        }

        // Session Kind + Activity Filter Bar
        item(key = "explore_kind_activity_filters", contentType = "filter_row") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SessionKindFilter.entries.forEach { kindFilter ->
                        val selected = kindFilter == exploreState.sessionKindFilter
                        FilterChip(
                            selected = selected,
                            onClick = { onAction(TrackingAction.SelectExploreKindFilter(kindFilter)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = { Text(kindFilter.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pulseColors.hydration.copy(alpha = 0.20f),
                                selectedLabelColor = pulseColors.hydration,
                            ),
                        )
                    }
                    ActivityFilterChips(
                        selectedActivity = exploreState.activityFilter,
                        onSelect = { onAction(TrackingAction.SelectExploreActivityFilter(it)) },
                    )
                }
            }
        }

        // Aggregate History Summary Strip (tnum)
        item(key = "explore_stats_strip", contentType = "stats_strip") {
            PulseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    MetricReadout(
                        label = "DISTANCE",
                        value = totalDistVal,
                        unit = totalDistUnit,
                        accentColor = pulseColors.steps,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        supportingText = "${stats.totalSessions} sessions",
                        modifier = Modifier.weight(1f),
                    )
                    MetricReadout(
                        label = "ELEV GAIN",
                        value = totalElevVal,
                        unit = totalElevUnit,
                        accentColor = pulseColors.elevation,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        supportingText = "${stats.exploredCellCount} corridors",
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
                        label = "MOVING TIME",
                        value = TrackingFormatters.formatCompactDuration(stats.totalMovingDurationMs),
                        accentColor = pulseColors.hydration,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        modifier = Modifier.weight(1f),
                    )
                    MetricReadout(
                        label = "CORRIDORS",
                        value = stats.exploredCellCount.toString(),
                        unit = "cells",
                        accentColor = pulseColors.utilityAmber,
                        valueStyle = PulseTheme.metricTypography.metricTitle,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Selectable Routes Carousel
        item(key = "explore_carousel_header", contentType = "section_header") {
            SectionHeader(
                title = "Mapped Paths (${exploreState.paths.size})",
                subtitle = if (exploreState.selectedSessionId != null) {
                    "Tap selected route to clear focus or open detail"
                } else {
                    "Tap a path to highlight it on the map"
                },
            )
        }

        if (exploreState.paths.isEmpty()) {
            item(key = "explore_empty", contentType = "empty_state") {
                PulseEmptyState(
                    title = "No Paths in View",
                    description = "Try widening the timeframe filter or start recording an activity or location history session.",
                    icon = Icons.Outlined.Map,
                )
            }
        } else {
            item(key = "explore_paths_carousel", contentType = "paths_carousel") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                ) {
                    items(
                        items = exploreState.paths,
                        key = { path -> "explore_path_${path.session.id}" },
                        contentType = { "explore_path_card" },
                    ) { path ->
                        val isSelected = path.session.id == exploreState.selectedSessionId
                        ExplorePathCarouselCard(
                            path = path,
                            isSelected = isSelected,
                            unitSystem = unitSystem,
                            onSelect = {
                                val next = if (isSelected) null else path.session.id
                                onAction(TrackingAction.SelectExploreSession(next))
                            },
                            onOpenDetail = { onOpenSessionDetail(path.session.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayModeToggle(
    selectedMode: ExploreOverlayMode,
    onSelect: (ExploreOverlayMode) -> Unit,
) {
    val pulseColors = PulseTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = pulseColors.elevatedSurface,
        border = BorderStroke(1.dp, pulseColors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ExploreOverlayMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val icon = if (mode == ExploreOverlayMode.HEATMAP) {
                    Icons.Outlined.Whatshot
                } else {
                    Icons.Outlined.Layers
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        )
                        .clickable(role = Role.Tab, onClick = { onSelect(mode) })
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else pulseColors.mutedText,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (mode == ExploreOverlayMode.HEATMAP) "Heat" else "Paths",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else pulseColors.mutedText,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapLegendRow(cellCount: Int) {
    val pulseColors = PulseTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            PulsePalette.HydrationCyan,
                            PulsePalette.StepsLime,
                            PulsePalette.UtilityAmber,
                            PulsePalette.CaloriesCoral,
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Rarely Visited",
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.mutedText,
            )
            Text(
                text = "$cellCount hot cells",
                style = PulseTheme.metricTypography.metricLabel,
                color = pulseColors.utilityAmber,
            )
            Text(
                text = "High Traffic",
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.mutedText,
            )
        }
    }
}

@Composable
private fun ExplorePathColorRow(
    selectedMode: ExplorePathColorMode,
    onSelect: (ExplorePathColorMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Color:",
            style = MaterialTheme.typography.labelSmall,
            color = PulseTheme.colors.mutedText,
        )
        ExplorePathColorMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            FilterChip(
                selected = selected,
                onClick = { onSelect(mode) },
                modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(mode.label, maxLines = 1) },
            )
        }
    }
}

@Composable
private fun ExplorePathCarouselCard(
    path: HistoricalRoutePath,
    isSelected: Boolean,
    unitSystem: UnitSystem,
    onSelect: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val pulseColors = PulseTheme.colors
    val session = path.session
    val accent = activityColor(session.activityType)
    val (distVal, distUnit) = TrackingFormatters.formatDistanceValueAndUnit(session.distanceMeters, unitSystem)

    PulseCard(
        modifier = Modifier.width(216.dp),
        containerColor = if (isSelected) accent.copy(alpha = 0.12f) else pulseColors.cardSurface,
        borderColor = if (isSelected) accent else pulseColors.cardBorder,
        onClick = onSelect,
        contentPadding = PaddingValues(PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RouteThumbnailCanvas(
                points = path.points,
                accentColor = accent,
                modifier = Modifier.size(56.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = TrackingFormatters.formatSessionTitle(session),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$distVal $distUnit • ${TrackingFormatters.formatCompactDuration(session.movingDurationMs)}",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SessionKindBadge(sessionKind = session.sessionKind)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = pulseColors.elevatedSurface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenDetail),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Open Detail",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Open workout detail",
                    tint = pulseColors.mutedText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ActivityFilterChips(
    selectedActivity: ActivityType?,
    onSelect: (ActivityType?) -> Unit,
) {
    val shortLabels = mapOf(
        ActivityType.RUNNING to "Run",
        ActivityType.WALKING to "Walk",
        ActivityType.HIKING to "Hike",
        ActivityType.CYCLING to "Ride",
    )
    ActivityType.entries.forEach { activity ->
        val selected = selectedActivity == activity
        FilterChip(
            selected = selected,
            onClick = { onSelect(if (selected) null else activity) },
            modifier = Modifier.heightIn(min = 48.dp),
            label = { Text(shortLabels[activity] ?: activity.displayName, maxLines = 1) },
            leadingIcon = {
                Icon(
                    imageVector = activityIcon(activity),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
        )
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
    routePointsBySession: ImmutableMap<Long, ImmutableList<LocationPoint>>,
    kindFilter: SessionKindFilter,
    activityFilter: ActivityType?,
    unitSystem: UnitSystem,
    hasBarometer: Boolean,
    onKindFilterChange: (SessionKindFilter) -> Unit,
    onActivityFilterChange: (ActivityType?) -> Unit,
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
            val filtered = remember(historyState.data, kindFilter, activityFilter) {
                historyState.data.filter { session ->
                    val matchesKind = when (kindFilter) {
                        SessionKindFilter.ALL -> true
                        SessionKindFilter.ACTIVITY -> session.sessionKind == SessionKind.ACTIVITY_SESSION
                        SessionKindFilter.LOCATION_HISTORY -> session.sessionKind == SessionKind.LOCATION_HISTORY
                    }
                    matchesKind && (activityFilter == null || session.activityType == activityFilter)
                }
            }

            if (historyState.data.isEmpty()) {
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
                        actionLabel = "Go to Record",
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
                    item(key = "history_filters", contentType = "filter_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SessionKindFilter.entries.forEach { filter ->
                                val selected = filter == kindFilter
                                FilterChip(
                                    selected = selected,
                                    onClick = { onKindFilterChange(filter) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    label = { Text(filter.label, maxLines = 1) },
                                )
                            }
                            ActivityFilterChips(
                                selectedActivity = activityFilter,
                                onSelect = onActivityFilterChange,
                            )
                        }
                    }

                    item(key = "history_summary_header", contentType = "section_header") {
                        SectionHeader(
                            title = "Activity Feed (${filtered.size})",
                            subtitle = "Tap any session for OSM map, replay & edit",
                        )
                    }

                    if (filtered.isEmpty()) {
                        item(key = "history_filtered_empty", contentType = "empty_state") {
                            PulseEmptyState(
                                title = "No Matching Sessions",
                                description = "Adjust the activity or kind filters above to see your recorded history.",
                                icon = Icons.Outlined.History,
                            )
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { session -> session.id },
                            contentType = { "tracking_session" },
                        ) { session ->
                            SessionHistoryCard(
                                session = session,
                                routePoints = routePointsBySession[session.id] ?: persistentListOf(),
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
}

@Composable
private fun SessionHistoryCard(
    session: TrackingSession,
    routePoints: ImmutableList<LocationPoint>,
    unitSystem: UnitSystem,
    hasBarometer: Boolean,
    onClick: () -> Unit,
) {
    val pulseColors = PulseTheme.colors
    val accent = activityColor(session.activityType)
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
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            RouteThumbnailCanvas(
                points = routePoints,
                accentColor = accent,
                modifier = Modifier.size(64.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = TrackingFormatters.formatSessionTitle(session),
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SessionKindBadge(sessionKind = session.sessionKind)
                    session.perceivedEffort?.let { rpe ->
                        val rpeColor = rpeAccentColor(rpe)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = rpeColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, rpeColor.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "RPE $rpe",
                                style = PulseTheme.metricTypography.metricLabel,
                                color = rpeColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open workout detail",
                tint = pulseColors.mutedText,
            )
        }

        if (session.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = session.notes,
                style = MaterialTheme.typography.bodySmall,
                color = pulseColors.mutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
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
                label = "MOVING TIME",
                value = TrackingFormatters.formatDuration(
                    session.movingDurationMs.coerceAtLeast(session.activeDurationMs),
                ),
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
