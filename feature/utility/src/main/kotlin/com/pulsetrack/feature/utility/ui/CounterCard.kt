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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.feature.utility.domain.UtilityFormatters
import com.pulsetrack.feature.utility.model.CounterCardUiModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CounterCard(
    item: CounterCardUiModel,
    isReorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragHandleModifier: Modifier,
    onAdjust: (Int) -> Unit,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onToggleHistoryExpanded: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = item.accentColor.resolveColor()
    val pulseColors = PulseTheme.colors

    UtilityBoardCardFrame(
        title = item.name,
        badgeLabel = "COUNTER",
        accentColor = accentColor,
        isHighlightedActive = item.isGoalReached,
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
            when {
                item.isGoalReached -> UtilityCompactPill(
                    text = "GOAL REACHED",
                    accentColor = pulseColors.elevation,
                )

                item.resetDaily -> UtilityCompactPill(
                    text = "DAILY RESET",
                    accentColor = pulseColors.mutedText,
                )
            }
        },
    ) {
        // Count readout + unit + optional target
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Text(
                text = item.count.toString(),
                style = PulseTheme.metricTypography.metricDisplayMedium.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp),
                    lineHeight = androidx.compose.ui.unit.TextUnit(38f, androidx.compose.ui.unit.TextUnitType.Sp),
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                val unitAndGoal = if (item.targetCount != null) {
                    "/ ${item.targetCount} ${item.unitLabel}"
                } else {
                    item.unitLabel
                }
                Text(
                    text = unitAndGoal,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val progress = item.goalProgress
        if (progress != null) {
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                val barColor = if (item.isGoalReached) pulseColors.elevation else accentColor
                val trackColor = pulseColors.elevatedSurface
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp),
                ) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = radius,
                    )
                    if (progress > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset.Zero,
                            size = Size(size.width * progress, size.height),
                            cornerRadius = radius,
                        )
                    }
                }
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        val neutralOutlinedColors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        val neutralTextColors = ButtonDefaults.textButtonColors(
            contentColor = pulseColors.mutedText,
        )

        // Quick-step buttons (-1, +1, +5, +10, plus custom step if distinct)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            OutlinedButton(
                onClick = { onAdjust(-1) },
                enabled = item.allowNegative || item.count > 0,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralOutlinedColors,
            ) {
                Text(
                    text = "-1",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }

            item.quickSteps.forEach { step ->
                val isPrimaryStep = step == item.stepSize
                if (isPrimaryStep) {
                    Button(
                        onClick = { onAdjust(step) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = readableContentColor(accentColor),
                        ),
                    ) {
                        Text(
                            text = "+$step",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onAdjust(step) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = neutralOutlinedColors,
                    ) {
                        Text(
                            text = "+$step",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Secondary controls: History toggle, Undo, Reset
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
        ) {
            TextButton(
                onClick = onToggleHistoryExpanded,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "History (${item.tapHistory.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (item.isHistoryExpanded) {
                        Icons.Outlined.ExpandLess
                    } else {
                        Icons.Outlined.ExpandMore
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }

            TextButton(
                onClick = onUndo,
                enabled = item.tapHistory.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralTextColors,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Undo",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            TextButton(
                onClick = onReset,
                enabled = item.count != 0,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = neutralTextColors,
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

        if (item.isHistoryExpanded) {
            HorizontalDivider(color = pulseColors.cardBorder)
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            if (item.tapHistory.isEmpty()) {
                Text(
                    text = "No taps recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = pulseColors.mutedText,
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
                ) {
                    item.tapHistory.take(8).forEach { log ->
                        val deltaColor = if (log.delta >= 0) {
                            pulseColors.elevation
                        } else {
                            pulseColors.calories
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(pulseColors.elevatedSurface)
                                .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                            ) {
                                Text(
                                    text = UtilityFormatters.formatDelta(log.delta),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = deltaColor,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "→ ${log.resultingValue} ${item.unitLabel}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = UtilityFormatters.formatTapTimestamp(log.tappedAtEpochMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = pulseColors.mutedText,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
