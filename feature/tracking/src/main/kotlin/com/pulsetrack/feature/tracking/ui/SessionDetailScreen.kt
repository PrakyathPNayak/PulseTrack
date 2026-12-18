package com.pulsetrack.feature.tracking.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ReplayMarkerState
import com.pulsetrack.feature.tracking.model.SessionDetailAction
import com.pulsetrack.feature.tracking.model.SessionDetailData
import com.pulsetrack.feature.tracking.model.TrackingSplit
import com.pulsetrack.feature.tracking.ui.components.ElevationProfileCard
import com.pulsetrack.feature.tracking.ui.components.RouteMapCard

@Composable
fun SessionDetailScreen(
    state: UiState<SessionDetailData>,
    onAction: (SessionDetailAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val headerTitle = (state as? UiState.Success)?.data?.session?.activityType?.displayName
                ?: "Session Detail"
            val headerSubtitle = (state as? UiState.Success)?.data?.session?.startedAtEpochMs
                ?.let(TrackingFormatters::formatSessionDate)

            SessionDetailTopBar(
                title = headerTitle,
                subtitle = headerSubtitle,
                onNavigateBack = onNavigateBack,
            )

            when (state) {
                UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PulseLoadingState(message = "Loading route telemetry & splits...")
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
                            message = state.message,
                            onRetry = if (state.retryable) {
                                { onAction(SessionDetailAction.Retry) }
                            } else {
                                null
                            },
                        )
                    }
                }

                is UiState.Success -> {
                    SessionDetailContent(
                        data = state.data,
                        onAction = onAction,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDetailTopBar(
    title: String,
    subtitle: String?,
    onNavigateBack: () -> Unit,
) {
    val pulseColors = PulseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.xs, vertical = PulseSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Navigate back",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = PulseSpacing.md),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SessionDetailContent(
    data: SessionDetailData,
    onAction: (SessionDetailAction) -> Unit,
) {
    val pulseColors = PulseTheme.colors
    val session = data.session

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
        item(key = "route_map", contentType = "route_map") {
            RouteMapCard(
                routePoints = data.routePoints,
                colorMode = data.routeColorMode,
                unitSystem = data.unitSystem,
                onColorModeChange = { onAction(SessionDetailAction.SelectRouteColorMode(it)) },
                title = "Route Map & Replay",
                replayMarker = data.replayMarker,
                mapHeight = 204.dp,
                emptyLabel = "No GPS route points stored for this workout",
            )
        }

        if (data.elevationSamples.size >= 2) {
            item(key = "replay_scrubber", contentType = "replay_scrubber") {
                RouteReplayScrubberCard(
                    replayProgress = data.replayProgress,
                    isReplaying = data.isReplaying,
                    replayMarker = data.replayMarker,
                    unitSystem = data.unitSystem,
                    onScrub = { onAction(SessionDetailAction.ScrubReplay(it)) },
                    onTogglePlayback = { onAction(SessionDetailAction.ToggleReplayPlayback) },
                    onReset = { onAction(SessionDetailAction.ResetReplay) },
                )
            }

            item(key = "elevation_profile", contentType = "elevation_profile") {
                ElevationProfileCard(
                    samples = data.elevationSamples,
                    minAltitudeMeters = data.minAltitudeMeters,
                    maxAltitudeMeters = data.maxAltitudeMeters,
                    elevationGainMeters = session.elevationGainMeters,
                    elevationLossMeters = session.elevationLossMeters,
                    unitSystem = data.unitSystem,
                    scrubProgress = data.replayProgress,
                    replayMarker = data.replayMarker,
                    onScrub = { onAction(SessionDetailAction.ScrubReplay(it)) },
                )
            }
        }

        if (data.privacyTrimmedCount > 0) {
            item(key = "privacy_notice", contentType = "privacy_notice") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pulseColors.elevation.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, pulseColors.elevation.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = pulseColors.elevation,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Privacy Zone masked ${data.privacyTrimmedCount} start/end route points.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item(key = "session_summary", contentType = "session_summary") {
            SessionSummaryMetricsCard(data = data)
        }

        item(key = "splits_header", contentType = "section_header") {
            val splitUnit = TrackingFormatters.splitDistanceUnitLabel(data.unitSystem)
            SectionHeader(
                title = "Per-$splitUnit Splits",
                subtitle = if (data.splits.isNotEmpty()) {
                    "Fastest split highlighted • Tabular pace alignment"
                } else {
                    "Not enough GPS distance for splits"
                },
            )
        }

        if (data.splits.isNotEmpty()) {
            item(key = "splits_table_header", contentType = "split_header") {
                SplitTableHeaderRow(unitSystem = data.unitSystem)
            }

            items(
                items = data.splits,
                key = { split -> "split_${split.splitIndex}" },
                contentType = { "tracking_split" },
            ) { split ->
                SplitRowCard(
                    split = split,
                    unitSystem = data.unitSystem,
                )
            }
        }
    }
}

@Composable
private fun RouteReplayScrubberCard(
    replayProgress: Float,
    isReplaying: Boolean,
    replayMarker: ReplayMarkerState?,
    unitSystem: UnitSystem,
    onScrub: (Float) -> Unit,
    onTogglePlayback: () -> Unit,
    onReset: () -> Unit,
) {
    val pulseColors = PulseTheme.colors

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            FilledIconButton(
                onClick = onTogglePlayback,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = pulseColors.steps,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isReplaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isReplaying) "Pause route replay" else "Play route replay",
                )
            }

            Slider(
                value = replayProgress.coerceIn(0f, 1f),
                onValueChange = onScrub,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = pulseColors.steps,
                    activeTrackColor = pulseColors.steps,
                    inactiveTrackColor = pulseColors.cardBorder,
                ),
            )

            IconButton(
                onClick = onReset,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Replay,
                    contentDescription = "Reset replay",
                    tint = pulseColors.mutedText,
                )
            }
        }

        if (replayMarker != null) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            HorizontalDivider(color = pulseColors.cardBorder)
            Spacer(modifier = Modifier.height(PulseSpacing.xs))

            val (speedVal, speedUnit) = TrackingFormatters.formatSpeedValueAndUnit(
                speedMps = replayMarker.speedMps,
                unitSystem = unitSystem,
            )
            val (altVal, altUnit) = TrackingFormatters.formatElevationValueAndUnit(
                meters = replayMarker.altitudeMeters,
                unitSystem = unitSystem,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                ReplayMiniStat(
                    label = "AT TIME",
                    value = TrackingFormatters.formatDuration(replayMarker.elapsedMs),
                    accent = pulseColors.hydration,
                    modifier = Modifier.weight(1f),
                )
                ReplayMiniStat(
                    label = "SPEED",
                    value = "$speedVal $speedUnit",
                    accent = pulseColors.steps,
                    modifier = Modifier.weight(1f),
                )
                ReplayMiniStat(
                    label = "ALTITUDE",
                    value = "$altVal $altUnit",
                    accent = pulseColors.elevation,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReplayMiniStat(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = PulseTheme.metricTypography.metricLabel,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionSummaryMetricsCard(data: SessionDetailData) {
    val session = data.session
    val pulseColors = PulseTheme.colors

    val (distVal, distUnit) = TrackingFormatters.formatDistanceValueAndUnit(
        distanceMeters = session.distanceMeters,
        unitSystem = data.unitSystem,
    )
    val (paceVal, paceUnit) = TrackingFormatters.formatPaceValueAndUnit(
        paceSecPerKm = session.averagePaceSecPerKm,
        unitSystem = data.unitSystem,
    )
    val (avgSpeedVal, speedUnit) = TrackingFormatters.formatSpeedValueAndUnit(
        speedMps = data.averageSpeedMps,
        unitSystem = data.unitSystem,
    )
    val (maxSpeedVal, _) = TrackingFormatters.formatSpeedValueAndUnit(
        speedMps = session.maxSpeedMps,
        unitSystem = data.unitSystem,
    )
    val (gainVal, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = session.elevationGainMeters,
        unitSystem = data.unitSystem,
        signed = true,
    )

    PulseCard {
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
                supportingText = "Avg $paceVal$paceUnit",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "DURATION",
                value = TrackingFormatters.formatDuration(session.activeDurationMs),
                accentColor = pulseColors.hydration,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "${TrackingFormatters.formatSteps(session.steps)} steps",
                modifier = Modifier.weight(1f),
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
                label = "CALORIES",
                value = TrackingFormatters.formatCalories(session.activeCaloriesKcal),
                unit = "kcal",
                accentColor = pulseColors.calories,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "Max $maxSpeedVal $speedUnit",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "ELEV GAIN",
                value = gainVal,
                unit = elevUnit,
                accentColor = pulseColors.elevation,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "Avg $avgSpeedVal $speedUnit",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SplitTableHeaderRow(unitSystem: UnitSystem) {
    val pulseColors = PulseTheme.colors
    val splitUnit = TrackingFormatters.splitDistanceUnitLabel(unitSystem).uppercase()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.md, vertical = PulseSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = splitUnit,
            style = MaterialTheme.typography.labelSmall,
            color = pulseColors.mutedText,
            modifier = Modifier.weight(0.20f),
            maxLines = 1,
        )
        Text(
            text = "PACE",
            style = MaterialTheme.typography.labelSmall,
            color = pulseColors.mutedText,
            modifier = Modifier.weight(0.30f),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        Text(
            text = "SPLIT",
            style = MaterialTheme.typography.labelSmall,
            color = pulseColors.mutedText,
            modifier = Modifier.weight(0.26f),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        Text(
            text = "ELEV",
            style = MaterialTheme.typography.labelSmall,
            color = pulseColors.mutedText,
            modifier = Modifier.weight(0.24f),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
private fun SplitRowCard(
    split: TrackingSplit,
    unitSystem: UnitSystem,
) {
    val pulseColors = PulseTheme.colors
    val paceUnit = if (unitSystem == UnitSystem.METRIC) "/km" else "/mi"
    val (elevVal, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = split.elevationDeltaMeters,
        unitSystem = unitSystem,
        signed = true,
    )

    val borderColor = if (split.isFastest) {
        pulseColors.steps.copy(alpha = 0.65f)
    } else {
        pulseColors.cardBorder
    }
    val containerColor = if (split.isFastest) {
        pulseColors.steps.copy(alpha = 0.10f)
    } else {
        pulseColors.cardSurface
    }

    PulseCard(
        containerColor = containerColor,
        borderColor = borderColor,
        contentPadding = PaddingValues(horizontal = PulseSpacing.md, vertical = PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(0.20f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (split.isPartial) "${split.splitIndex}*" else "${split.splitIndex}",
                    style = PulseTheme.metricTypography.metricLabel,
                    fontWeight = FontWeight.Bold,
                    color = if (split.isFastest) pulseColors.steps else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                if (split.isFastest) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = "Fastest split",
                        tint = pulseColors.steps,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Text(
                text = "${TrackingFormatters.formatPaceSeconds(split.paceSecPerUnit)}$paceUnit",
                style = PulseTheme.metricTypography.metricLabel,
                fontWeight = if (split.isFastest) FontWeight.Bold else FontWeight.Medium,
                color = if (split.isFastest) pulseColors.steps else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.30f),
            )

            Text(
                text = TrackingFormatters.formatDuration(split.durationMs),
                style = PulseTheme.metricTypography.metricLabel,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.26f),
            )

            Text(
                text = "$elevVal$elevUnit",
                style = PulseTheme.metricTypography.metricLabel,
                color = if (split.elevationDeltaMeters >= 0.0) {
                    pulseColors.elevation
                } else {
                    pulseColors.hydration
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.24f),
            )
        }

        if (split.isFastest) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(pulseColors.steps),
                )
                Text(
                    text = "Fastest split",
                    style = MaterialTheme.typography.labelSmall,
                    color = pulseColors.steps,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
