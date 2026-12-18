package com.pulsetrack.feature.tracking.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulsePalette
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ElevationSamplePoint
import com.pulsetrack.feature.tracking.model.ReplayMarkerState
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.max

@Composable
fun ElevationProfileCard(
    samples: ImmutableList<ElevationSamplePoint>,
    minAltitudeMeters: Double,
    maxAltitudeMeters: Double,
    elevationGainMeters: Double,
    elevationLossMeters: Double,
    unitSystem: UnitSystem,
    scrubProgress: Float,
    replayMarker: ReplayMarkerState?,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 156.dp,
) {
    val pulseColors = PulseTheme.colors
    val elevationAccent = pulseColors.elevation

    val (gainText, elevUnit) = TrackingFormatters.formatElevationValueAndUnit(
        meters = elevationGainMeters,
        unitSystem = unitSystem,
        signed = true,
    )
    val (lossText, _) = TrackingFormatters.formatElevationValueAndUnit(
        meters = -elevationLossMeters,
        unitSystem = unitSystem,
        signed = true,
    )

    PulseCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Elevation Profile",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$gainText $elevUnit gain • $lossText $elevUnit loss",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = elevationAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (replayMarker != null) {
                val (altVal, altUnit) = TrackingFormatters.formatElevationValueAndUnit(
                    meters = replayMarker.altitudeMeters,
                    unitSystem = unitSystem,
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$altVal $altUnit",
                        style = PulseTheme.metricTypography.metricTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = TrackingFormatters.formatGrade(replayMarker.gradePercent),
                        style = PulseTheme.metricTypography.metricLabel,
                        color = pulseColors.mutedText,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (samples.size < 2) {
            Text(
                text = "Elevation profile requires at least 2 recorded points.",
                style = MaterialTheme.typography.bodySmall,
                color = pulseColors.mutedText,
                modifier = Modifier.padding(vertical = PulseSpacing.md),
            )
            return@PulseCard
        }

        val altSpan = max(maxAltitudeMeters - minAltitudeMeters, 10.0)
        val paddedMin = minAltitudeMeters - altSpan * 0.08
        val paddedMax = maxAltitudeMeters + altSpan * 0.12
        val midAlt = (paddedMin + paddedMax) / 2.0

        val (maxLabel, _) = TrackingFormatters.formatElevationValueAndUnit(paddedMax, unitSystem)
        val (midLabel, _) = TrackingFormatters.formatElevationValueAndUnit(midAlt, unitSystem)
        val (minLabel, unitLabel) = TrackingFormatters.formatElevationValueAndUnit(paddedMin, unitSystem)

        var canvasWidthPx by remember { mutableFloatStateOf(1f) }
        val gridLineColor = pulseColors.cardBorder
        val surfaceColor = pulseColors.cardSurface

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Dedicated Y-Axis labels column so text never overlaps the topographic curve.
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(52.dp)
                    .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "$maxLabel$unitLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
                Text(
                    text = "$midLabel$unitLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
                Text(
                    text = "$minLabel$unitLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                )
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        canvasWidthPx = size.width.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(samples) {
                        detectTapGestures { offset ->
                            onScrub((offset.x / canvasWidthPx).coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(samples) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onScrub((change.position.x / canvasWidthPx).coerceIn(0f, 1f))
                        }
                    },
            ) {
                val width = size.width
                val height = size.height
                val topInset = 8.dp.toPx()
                val bottomInset = 8.dp.toPx()
                val usableHeight = (height - topInset - bottomInset).coerceAtLeast(1f)

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                for (step in 0..2) {
                    val y = topInset + usableHeight * (step / 2f)
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect,
                    )
                }

                val totalDistance = samples.last().distanceMeters.coerceAtLeast(1.0)
                val altRange = (paddedMax - paddedMin).coerceAtLeast(1.0)

                val linePath = Path()
                val fillPath = Path()

                samples.forEachIndexed { index, sample ->
                    val x = ((sample.distanceMeters / totalDistance).toFloat().coerceIn(0f, 1f)) * width
                    val yNorm = ((sample.altitudeMeters - paddedMin) / altRange).toFloat().coerceIn(0f, 1f)
                    val y = topInset + (1f - yNorm) * usableHeight

                    if (index == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, height - bottomInset)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }

                val lastX = ((samples.last().distanceMeters / totalDistance).toFloat().coerceIn(0f, 1f)) * width
                fillPath.lineTo(lastX, height - bottomInset)
                fillPath.close()

                // Topographic Emerald Teal filled contour area.
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            elevationAccent.copy(alpha = 0.42f),
                            elevationAccent.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        startY = topInset,
                        endY = height - bottomInset,
                    ),
                )

                // Crisp elevation ridge line.
                drawPath(
                    path = linePath,
                    color = elevationAccent,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                // Synced scrubber indicator vertical line + highlighted elevation point.
                val clampedScrub = scrubProgress.coerceIn(0f, 1f)
                val scrubX = clampedScrub * width
                drawLine(
                    color = PulsePalette.StepsLime.copy(alpha = 0.75f),
                    start = Offset(scrubX, topInset),
                    end = Offset(scrubX, height - bottomInset),
                    strokeWidth = 1.75.dp.toPx(),
                )

                val markerAlt = replayMarker?.altitudeMeters ?: samples.first().altitudeMeters
                val markerYNorm = ((markerAlt - paddedMin) / altRange).toFloat().coerceIn(0f, 1f)
                val markerY = topInset + (1f - markerYNorm) * usableHeight

                drawCircle(
                    color = PulsePalette.StepsLime.copy(alpha = 0.28f),
                    radius = 10.dp.toPx(),
                    center = Offset(scrubX, markerY),
                )
                drawCircle(
                    color = surfaceColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(scrubX, markerY),
                )
                drawCircle(
                    color = PulsePalette.StepsLime,
                    radius = 4.dp.toPx(),
                    center = Offset(scrubX, markerY),
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xxs))

        // X-Axis Distance labels aligned with the chart region.
        val totalDistance = samples.last().distanceMeters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = TrackingFormatters.formatCompactDistance(0.0, unitSystem),
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.mutedText,
                maxLines = 1,
            )
            Text(
                text = TrackingFormatters.formatCompactDistance(totalDistance / 2.0, unitSystem),
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.mutedText,
                maxLines = 1,
            )
            Text(
                text = TrackingFormatters.formatCompactDistance(totalDistance, unitSystem),
                style = MaterialTheme.typography.labelSmall,
                color = pulseColors.mutedText,
                maxLines = 1,
            )
        }
    }
}
