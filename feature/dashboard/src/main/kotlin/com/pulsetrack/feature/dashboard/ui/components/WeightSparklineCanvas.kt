package com.pulsetrack.feature.dashboard.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.WeightLog
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import kotlinx.collections.immutable.ImmutableList

/**
 * Mini Canvas trend sparkline visualizing chronological body weight history.
 */
@Composable
fun WeightSparklineCanvas(
    weightLogs: ImmutableList<WeightLog>,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
    lineColor: Color = PulseTheme.colors.hydration,
) {
    val chronological = remember(weightLogs) {
        weightLogs.sortedBy { it.recordedAtEpochMs }.takeLast(14)
    }
    if (chronological.isEmpty()) return

    val minKg = remember(chronological) { chronological.minOf { it.weightKg } }
    val maxKg = remember(chronological) { chronological.maxOf { it.weightKg } }
    val latestKg = chronological.last().weightKg
    val gridColor = PulseTheme.colors.cardBorder
    val dotHaloColor = PulseTheme.colors.cardSurface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
        ) {
            val padX = 10.dp.toPx()
            val padY = 10.dp.toPx()
            val chartWidth = (size.width - padX * 2f).coerceAtLeast(1f)
            val chartHeight = (size.height - padY * 2f).coerceAtLeast(1f)

            // Subtle baseline & midpoint guides
            drawLine(
                color = gridColor,
                start = Offset(padX, padY + chartHeight * 0.5f),
                end = Offset(size.width - padX, padY + chartHeight * 0.5f),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = gridColor,
                start = Offset(padX, size.height - padY),
                end = Offset(size.width - padX, size.height - padY),
                strokeWidth = 1.dp.toPx(),
            )

            val spanKg = (maxKg - minKg).let { if (it < 0.2) 1.0 else it }
            val count = chronological.size
            val points = chronological.mapIndexed { index, log ->
                val x = if (count == 1) {
                    padX + chartWidth * 0.5f
                } else {
                    padX + (index.toFloat() / (count - 1).toFloat()) * chartWidth
                }
                val normalized = ((log.weightKg - minKg) / spanKg).toFloat().coerceIn(0f, 1f)
                val y = if (maxKg - minKg < 0.2) {
                    padY + chartHeight * 0.5f
                } else {
                    padY + chartHeight * (1f - normalized)
                }
                Offset(x, y)
            }

            if (points.size >= 2) {
                val strokePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x, points[i].y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(points.last().x, size.height - padY)
                    lineTo(points.first().x, size.height - padY)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.28f),
                            lineColor.copy(alpha = 0.0f),
                        ),
                        startY = padY,
                        endY = size.height - padY,
                    ),
                )
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            for (pt in points) {
                drawCircle(
                    color = dotHaloColor,
                    radius = 5.dp.toPx(),
                    center = pt,
                )
                drawCircle(
                    color = lineColor,
                    radius = 3.2.dp.toPx(),
                    center = pt,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Min ${DashboardFormatters.formatWeight(minKg, unitSystem)}",
                style = PulseTheme.metricTypography.metricLabel,
                color = PulseTheme.colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Latest ${DashboardFormatters.formatWeight(latestKg, unitSystem)}",
                style = PulseTheme.metricTypography.metricLabel,
                color = lineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Max ${DashboardFormatters.formatWeight(maxKg, unitSystem)}",
                style = PulseTheme.metricTypography.metricLabel,
                color = PulseTheme.colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
