package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Vibration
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.TimerMode
import com.pulsetrack.core.model.TimerStage
import com.pulsetrack.feature.utility.domain.UtilityFormatters
import com.pulsetrack.feature.utility.model.TimerCardUiModel
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerCard(
    item: TimerCardUiModel,
    isReorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragHandleModifier: Modifier,
    onToggle: () -> Unit,
    onSkipStage: () -> Unit,
    onReset: () -> Unit,
    onToggleStagesExpanded: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = item.accentColor.resolveColor()
    val pulseColors = PulseTheme.colors
    val stageAccent = when {
        item.isCompleted -> pulseColors.elevation
        item.isRestStage -> pulseColors.elevation
        else -> accentColor
    }

    val modeBadge = when (item.mode) {
        TimerMode.COUNTDOWN -> "COUNTDOWN"
        TimerMode.HIIT -> "HIIT • ${item.rounds} RDS"
        TimerMode.CHAINED -> "CHAINED • ${item.totalStages} STAGES"
    }

    val statusText = when {
        item.isCompleted -> "DONE"
        item.isRunning -> "LIVE"
        item.isActiveInService && item.remainingMs < item.totalStageMs -> "PAUSED"
        else -> "READY"
    }
    val statusColor = when {
        item.isCompleted || item.isRunning -> pulseColors.elevation
        else -> pulseColors.mutedText
    }

    UtilityBoardCardFrame(
        title = item.name,
        badgeLabel = modeBadge,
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
        // Readout + stage info & cue indicators on one balanced band
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = UtilityFormatters.formatTimerRemainingMs(item.remainingMs),
                style = PulseTheme.metricTypography.metricDisplayMedium.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp),
                    lineHeight = androidx.compose.ui.unit.TextUnit(38f, androidx.compose.ui.unit.TextUnitType.Sp),
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = PulseSpacing.sm),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = if (item.isCompleted) "Complete" else item.currentStageLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = stageAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.totalStages > 1) {
                        Text(
                            text = "${item.currentStageIndex + 1}/${item.totalStages}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = pulseColors.mutedText,
                            maxLines = 1,
                        )
                    }
                    Icon(
                        imageVector = if (item.soundEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = if (item.soundEnabled) "Voice cues enabled" else "Voice cues muted",
                        tint = if (item.soundEnabled) stageAccent else pulseColors.mutedText.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp),
                    )
                    Icon(
                        imageVector = Icons.Outlined.Vibration,
                        contentDescription = if (item.vibrationEnabled) "Vibration enabled" else "Vibration off",
                        tint = if (item.vibrationEnabled) stageAccent else pulseColors.mutedText.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        SegmentedStageProgressBar(
            stages = item.stages,
            currentStageIndex = item.currentStageIndex,
            currentStageProgress = item.stageProgress,
            isCompleted = item.isCompleted,
            workColor = accentColor,
            restColor = pulseColors.elevation,
            trackColor = pulseColors.elevatedSurface,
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
            val primaryLabel = when {
                item.isRunning -> "Pause"
                item.isCompleted -> "Restart"
                item.isActiveInService && item.remainingMs < item.totalStageMs -> "Resume"
                else -> "Start"
            }

            Button(
                onClick = onToggle,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = stageAccent,
                    contentColor = readableContentColor(stageAccent),
                ),
            ) {
                Icon(
                    imageVector = if (item.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            if (item.totalStages > 1) {
                OutlinedButton(
                    onClick = onSkipStage,
                    enabled = item.isActiveInService && !item.isCompleted,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = neutralOutlinedColors,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }

            OutlinedButton(
                onClick = onReset,
                enabled = item.isActiveInService && (item.isRunning || item.isCompleted || item.remainingMs < item.totalStageMs),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralOutlinedColors,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        if (item.stages.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val totalSeconds = item.stages.sumOf { it.durationSeconds }
                Text(
                    text = "Total ${UtilityFormatters.formatDurationSeconds(totalSeconds)}",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                )
                TextButton(
                    onClick = onToggleStagesExpanded,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                ) {
                    Text(
                        text = if (item.isStagesExpanded) "Hide Stages" else "Stages (${item.stages.size})",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Icon(
                        imageVector = if (item.isStagesExpanded) {
                            Icons.Outlined.ExpandLess
                        } else {
                            Icons.Outlined.ExpandMore
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (item.isStagesExpanded) {
                HorizontalDivider(color = pulseColors.cardBorder)
                Spacer(modifier = Modifier.height(PulseSpacing.xs))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                ) {
                    item.stages.forEachIndexed { index, stage ->
                        val isCurrent = index == item.currentStageIndex && !item.isCompleted
                        val rowTint = if (isCurrent) {
                            (if (stage.isRest) pulseColors.elevation else accentColor).copy(alpha = 0.16f)
                        } else {
                            pulseColors.elevatedSurface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(rowTint)
                                .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${index + 1}. ${stage.label}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = UtilityFormatters.formatDurationSeconds(stage.durationSeconds),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (stage.isRest) pulseColors.elevation else accentColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedStageProgressBar(
    stages: ImmutableList<TimerStage>,
    currentStageIndex: Int,
    currentStageProgress: Float,
    isCompleted: Boolean,
    workColor: Color,
    restColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val count = stages.size.coerceAtLeast(1)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp),
    ) {
        val gapPx = if (count > 1) 4.dp.toPx() else 0f
        val maxSegments = count.coerceAtMost(20)
        val segmentWidth = ((size.width - gapPx * (maxSegments - 1)) / maxSegments).coerceAtLeast(2f)
        val radius = CornerRadius(size.height / 2f, size.height / 2f)

        for (i in 0 until maxSegments) {
            val mappedStageIdx = if (count <= maxSegments) {
                i
            } else {
                (i * count) / maxSegments
            }
            val stage = stages.getOrNull(mappedStageIdx)
            val fillColor = if (stage?.isRest == true) restColor else workColor
            val left = i * (segmentWidth + gapPx)

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, 0f),
                size = Size(segmentWidth, size.height),
                cornerRadius = radius,
            )

            val fraction = when {
                isCompleted -> 1f
                mappedStageIdx < currentStageIndex -> 1f
                mappedStageIdx == currentStageIndex -> currentStageProgress.coerceIn(0f, 1f)
                else -> 0f
            }
            if (fraction > 0f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(left, 0f),
                    size = Size(segmentWidth * fraction, size.height),
                    cornerRadius = radius,
                )
            }
        }
    }
}
