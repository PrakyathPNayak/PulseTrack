package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.StopwatchLap
import com.pulsetrack.feature.utility.domain.UtilityFormatters
import com.pulsetrack.feature.utility.model.StopwatchCardUiModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StopwatchCard(
    item: StopwatchCardUiModel,
    isReorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragHandleModifier: Modifier,
    onToggle: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    onToggleLapsExpanded: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = item.accentColor.resolveColor()
    val pulseColors = PulseTheme.colors
    val statusText = when {
        item.isRunning -> "RUNNING"
        item.elapsedMs > 0L -> "PAUSED"
        else -> "READY"
    }
    val statusColor = if (item.isRunning) pulseColors.elevation else pulseColors.mutedText

    UtilityBoardCardFrame(
        title = item.name,
        badgeLabel = "STOPWATCH",
        accentColor = accentColor,
        isHighlightedActive = item.isRunning,
        isReorderMode = isReorderMode,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        dragHandleModifier = dragHandleModifier,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onEdit = onEdit,
        onDelete = onDelete,
        modifier = modifier,
        trailingBadge = {
            UtilityCompactPill(
                text = statusText,
                accentColor = statusColor,
            )
        },
    ) {
        Text(
            text = UtilityFormatters.formatStopwatchMs(item.elapsedMs),
            style = PulseTheme.metricTypography.metricDisplayMedium.copy(
                fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp),
                lineHeight = androidx.compose.ui.unit.TextUnit(38f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        val neutralOutlinedColors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Button(
                onClick = onToggle,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = readableContentColor(accentColor),
                ),
            ) {
                Icon(
                    imageVector = if (item.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (item.isRunning) "Pause" else if (item.elapsedMs > 0L) "Resume" else "Start",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = onLap,
                enabled = item.isRunning || item.elapsedMs > 0L,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralOutlinedColors,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Flag,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Lap",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = onReset,
                enabled = item.elapsedMs > 0L || item.laps.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralOutlinedColors,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        if (item.laps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            HorizontalDivider(color = pulseColors.cardBorder)
            Spacer(modifier = Modifier.height(PulseSpacing.xxs))

            val visibleLaps = if (item.isLapsExpanded) {
                item.laps
            } else {
                item.laps.take(DEFAULT_VISIBLE_LAPS)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Laps (${item.laps.size})",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                )
                if (item.laps.size > DEFAULT_VISIBLE_LAPS) {
                    TextButton(
                        onClick = onToggleLapsExpanded,
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                    ) {
                        Text(
                            text = if (item.isLapsExpanded) "Show Less" else "All ${item.laps.size}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Icon(
                            imageVector = if (item.isLapsExpanded) {
                                Icons.Outlined.ExpandLess
                            } else {
                                Icons.Outlined.ExpandMore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                visibleLaps.forEach { lap ->
                    StopwatchLapRow(
                        lap = lap,
                        isFastest = lap.lapNumber == item.fastestLapNumber,
                        isSlowest = lap.lapNumber == item.slowestLapNumber,
                    )
                }
            }
        }
    }
}

@Composable
private fun StopwatchLapRow(
    lap: StopwatchLap,
    isFastest: Boolean,
    isSlowest: Boolean,
) {
    val pulseColors = PulseTheme.colors
    val rowBg = when {
        isFastest -> pulseColors.elevation.copy(alpha = 0.12f)
        isSlowest -> pulseColors.calories.copy(alpha = 0.12f)
        else -> pulseColors.elevatedSurface
    }
    val splitColor = when {
        isFastest -> pulseColors.elevation
        isSlowest -> pulseColors.calories
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = "#${lap.lapNumber}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = pulseColors.mutedText,
                maxLines = 1,
            )
            if (isFastest) {
                UtilityCompactPill(
                    text = "FASTEST",
                    accentColor = pulseColors.elevation,
                )
            } else if (isSlowest) {
                UtilityCompactPill(
                    text = "SLOWEST",
                    accentColor = pulseColors.calories,
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = UtilityFormatters.formatStopwatchMs(lap.lapDurationMs),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = splitColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "Total ${UtilityFormatters.formatStopwatchMs(lap.totalElapsedMs)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = pulseColors.mutedText,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

internal fun readableContentColor(background: Color): Color =
    if (background.luminance() > 0.42f) Color(0xFF0B0F14) else Color.White

private const val DEFAULT_VISIBLE_LAPS = 2
