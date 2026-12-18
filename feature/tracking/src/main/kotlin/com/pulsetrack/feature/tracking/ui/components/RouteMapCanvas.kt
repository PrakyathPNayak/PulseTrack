package com.pulsetrack.feature.tracking.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.biometrics.ElevationSmoother
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulsePalette
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ReplayMarkerState
import com.pulsetrack.feature.tracking.model.RouteColorMode
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Tile-ready map background abstraction allowing MapLibre or OSMDroid raster/vector
 * tile overlays to plug in while defaulting to an offline topographic coordinate canvas.
 */
@Immutable
interface RouteMapBackgroundRenderer {
    fun DrawScope.drawBackground(
        isDark: Boolean,
        gridColor: Color,
        contourColor: Color,
    )
}

@Immutable
object OfflineTopographicRenderer : RouteMapBackgroundRenderer {
    override fun DrawScope.drawBackground(
        isDark: Boolean,
        gridColor: Color,
        contourColor: Color,
    ) {
        val cols = 6
        val rows = 4
        val colStep = size.width / cols
        val rowStep = size.height / rows

        for (i in 1 until cols) {
            val x = colStep * i
            drawLine(
                color = gridColor,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f,
            )
        }
        for (j in 1 until rows) {
            val y = rowStep * j
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
        }

        // Subtle topographic contour arcs for spatial depth without visual clutter.
        val contourStroke = Stroke(width = 1.25f)
        for (ring in 1..4) {
            val radius = (min(size.width, size.height) * 0.22f) * ring
            val topLeftPath = Path().apply {
                moveTo(0f, radius * 0.65f)
                quadraticTo(
                    radius * 0.55f,
                    radius * 0.55f,
                    radius * 0.72f,
                    0f,
                )
            }
            drawPath(path = topLeftPath, color = contourColor, style = contourStroke)

            val bottomRightPath = Path().apply {
                moveTo(size.width - radius * 0.75f, size.height)
                quadraticTo(
                    size.width - radius * 0.50f,
                    size.height - radius * 0.55f,
                    size.width,
                    size.height - radius * 0.60f,
                )
            }
            drawPath(path = bottomRightPath, color = contourColor, style = contourStroke)
        }
    }
}

@Immutable
private data class RouteSegmentVisual(
    val startNormX: Float,
    val startNormY: Float,
    val endNormX: Float,
    val endNormY: Float,
    val speedMps: Double,
    val gradePercent: Double,
)

@Immutable
private data class ProjectedRouteData(
    val segments: List<RouteSegmentVisual>,
    val startOffset: Offset?,
    val endOffset: Offset?,
    val replayNormOffset: Offset?,
    val spanMeters: Double,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
)

@Composable
fun RouteMapCard(
    routePoints: ImmutableList<LocationPoint>,
    colorMode: RouteColorMode,
    unitSystem: UnitSystem,
    onColorModeChange: (RouteColorMode) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Route Telemetry Map",
    replayMarker: ReplayMarkerState? = null,
    mapHeight: Dp = 216.dp,
    emptyLabel: String = "Waiting for GPS lock • Offline topo grid ready",
    backgroundRenderer: RouteMapBackgroundRenderer = OfflineTopographicRenderer,
) {
    val pulseColors = PulseTheme.colors
    val isDark = pulseColors.isOledDark || MaterialTheme.colorScheme.background.red < 0.2f

    val projected = remember(routePoints, replayMarker) {
        projectRoute(routePoints, replayMarker)
    }

    val canvasBgColor = if (isDark) Color(0xFF070A0D) else Color(0xFFE9F0F5)
    val gridColor = if (isDark) Color(0xFF172028) else Color(0xFFD0DCE6)
    val contourColor = if (isDark) {
        PulsePalette.ElevationEmerald.copy(alpha = 0.14f)
    } else {
        Color(0xFF059669).copy(alpha = 0.16f)
    }

    PulseCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (routePoints.size >= 2) {
                    val scaleLabel = TrackingFormatters.formatCompactDistance(projected.spanMeters, unitSystem)
                    "${routePoints.size} pts • Span $scaleLabel"
                } else {
                    "Offline Topographic Canvas"
                }
                Text(
                    text = subtitle,
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(PulseSpacing.xs))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pulseColors.elevatedSurface,
                border = BorderStroke(1.dp, pulseColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = "North indicator",
                        tint = pulseColors.elevation,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "N",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(mapHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(canvasBgColor)
                .border(
                    width = 1.dp,
                    color = pulseColors.cardBorder,
                    shape = RoundedCornerShape(12.dp),
                ),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                with(backgroundRenderer) {
                    drawBackground(
                        isDark = isDark,
                        gridColor = gridColor,
                        contourColor = contourColor,
                    )
                }

                val padX = size.width * 0.11f
                val padY = size.height * 0.14f
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

                fun toCanvas(normX: Float, normY: Float): Offset = Offset(
                    x = padX + normX * usableW,
                    y = padY + normY * usableH,
                )

                if (projected.segments.isNotEmpty()) {
                    val speedValues = projected.segments.map { it.speedMps }.filter { it > 0.0 }
                    val minSpeed = speedValues.minOrNull() ?: 0.5
                    val maxSpeed = max((speedValues.maxOrNull() ?: 4.0), minSpeed + 0.5)

                    // Soft glow pass under route polyline for crisp dark-mode visibility.
                    for (seg in projected.segments) {
                        val p1 = toCanvas(seg.startNormX, seg.startNormY)
                        val p2 = toCanvas(seg.endNormX, seg.endNormY)
                        val segColor = segmentColor(
                            mode = colorMode,
                            speedMps = seg.speedMps,
                            minSpeedMps = minSpeed,
                            maxSpeedMps = maxSpeed,
                            gradePercent = seg.gradePercent,
                        )
                        drawLine(
                            color = segColor.copy(alpha = if (isDark) 0.28f else 0.22f),
                            start = p1,
                            end = p2,
                            strokeWidth = 12.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Primary crisp color-coded polyline pass.
                    for (seg in projected.segments) {
                        val p1 = toCanvas(seg.startNormX, seg.startNormY)
                        val p2 = toCanvas(seg.endNormX, seg.endNormY)
                        val segColor = segmentColor(
                            mode = colorMode,
                            speedMps = seg.speedMps,
                            minSpeedMps = minSpeed,
                            maxSpeedMps = maxSpeed,
                            gradePercent = seg.gradePercent,
                        )
                        drawLine(
                            color = segColor,
                            start = p1,
                            end = p2,
                            strokeWidth = 4.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Start marker (Emerald Teal).
                    projected.startOffset?.let { normStart ->
                        val center = toCanvas(normStart.x, normStart.y)
                        drawCircle(
                            color = canvasBgColor,
                            radius = 7.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = PulsePalette.ElevationEmerald,
                            radius = 5.dp.toPx(),
                            center = center,
                        )
                    }

                    // End / Live current position marker (Coral Orange).
                    projected.endOffset?.let { normEnd ->
                        val center = toCanvas(normEnd.x, normEnd.y)
                        drawCircle(
                            color = PulsePalette.CaloriesCoral.copy(alpha = 0.28f),
                            radius = 12.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = canvasBgColor,
                            radius = 6.5.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = PulsePalette.CaloriesCoral,
                            radius = 4.5.dp.toPx(),
                            center = center,
                        )
                    }

                    // Replay Scrubber live animated marker.
                    projected.replayNormOffset?.let { normReplay ->
                        val center = toCanvas(normReplay.x, normReplay.y)
                        drawCircle(
                            color = PulsePalette.StepsLime.copy(alpha = 0.30f),
                            radius = 15.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 8.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round),
                        )
                        drawCircle(
                            color = PulsePalette.StepsLime,
                            radius = 5.5.dp.toPx(),
                            center = center,
                        )
                    }
                } else {
                    // Centered offline radar crosshair when waiting for GPS points.
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = pulseColors.elevation.copy(alpha = 0.22f),
                        radius = 36.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(
                        color = pulseColors.elevation.copy(alpha = 0.40f),
                        radius = 18.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(
                        color = pulseColors.elevation,
                        radius = 4.5.dp.toPx(),
                        center = center,
                    )
                }
            }

            if (routePoints.size < 2) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(PulseSpacing.sm),
                    shape = RoundedCornerShape(999.dp),
                    color = pulseColors.cardSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, pulseColors.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = pulseColors.elevation,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = emptyLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        // Color Mode Toggle + Color Gradient Legend cleanly stacked below canvas.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            RouteColorModeToggle(
                selectedMode = colorMode,
                onSelect = onColorModeChange,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val gradientColors = remember(colorMode) {
                    when (colorMode) {
                        RouteColorMode.SPEED -> listOf(
                            PulsePalette.HydrationCyan,
                            PulsePalette.ElevationEmerald,
                            PulsePalette.StepsLime,
                            PulsePalette.UtilityAmber,
                            PulsePalette.CaloriesCoral,
                        )

                        RouteColorMode.GRADE -> listOf(
                            PulsePalette.HydrationCyan,
                            PulsePalette.ElevationEmerald,
                            PulsePalette.UtilityAmber,
                            PulsePalette.CaloriesCoral,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(gradientColors)),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val (leftLabel, rightLabel) = when (colorMode) {
                        RouteColorMode.SPEED -> "Slow" to "Fast"
                        RouteColorMode.GRADE -> "-8% Down" to "+8% Climb"
                    }
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = pulseColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = pulseColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteColorModeToggle(
    selectedMode: RouteColorMode,
    onSelect: (RouteColorMode) -> Unit,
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
            RouteColorMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                val fg = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    pulseColors.mutedText
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .clickable(role = Role.Tab, onClick = { onSelect(mode) })
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun projectRoute(
    points: List<LocationPoint>,
    replayMarker: ReplayMarkerState?,
): ProjectedRouteData {
    if (points.size < 2) {
        return ProjectedRouteData(
            segments = emptyList(),
            startOffset = null,
            endOffset = null,
            replayNormOffset = null,
            spanMeters = 0.0,
            minLat = 0.0,
            maxLat = 0.0,
            minLon = 0.0,
            maxLon = 0.0,
        )
    }

    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLon = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    for (p in points) {
        if (p.latitude < minLat) minLat = p.latitude
        if (p.latitude > maxLat) maxLat = p.latitude
        if (p.longitude < minLon) minLon = p.longitude
        if (p.longitude > maxLon) maxLon = p.longitude
    }

    val meanLatRad = Math.toRadians((minLat + maxLat) / 2.0)
    val lonScale = cos(meanLatRad).coerceAtLeast(0.15)
    val rawSpanX = ((maxLon - minLon) * lonScale).coerceAtLeast(1e-6)
    val rawSpanY = (maxLat - minLat).coerceAtLeast(1e-6)
    val maxSpan = max(rawSpanX, rawSpanY)
    val offsetX = (maxSpan - rawSpanX) / 2.0
    val offsetY = (maxSpan - rawSpanY) / 2.0

    fun normalize(lat: Double, lon: Double): Offset {
        val x = (((lon - minLon) * lonScale + offsetX) / maxSpan).toFloat().coerceIn(0f, 1f)
        val y = (1.0 - (((lat - minLat) + offsetY) / maxSpan)).toFloat().coerceIn(0f, 1f)
        return Offset(x, y)
    }

    val segments = ArrayList<RouteSegmentVisual>(points.size - 1)
    var lastAlt = SplitAndReplayCalculator.resolvedAltitude(points.first()) ?: 0.0

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val p1 = normalize(prev.latitude, prev.longitude)
        val p2 = normalize(curr.latitude, curr.longitude)

        val segDist = TelemetryMath.haversineMeters(
            prev.latitude,
            prev.longitude,
            curr.latitude,
            curr.longitude,
        )
        val currAlt = SplitAndReplayCalculator.resolvedAltitude(curr) ?: lastAlt
        val gradePercent = ElevationSmoother.calculateFractionalGrade(
            deltaElevationMeters = currAlt - lastAlt,
            horizontalDistanceMeters = segDist,
        ) * 100.0
        lastAlt = currAlt

        val speedMps = if (curr.speedMps > 0.05f) {
            curr.speedMps.toDouble()
        } else {
            val dtSec = ((curr.recordedAtEpochMs - prev.recordedAtEpochMs).coerceAtLeast(1L)) / 1000.0
            (segDist / dtSec).coerceIn(0.0, 25.0)
        }

        segments.add(
            RouteSegmentVisual(
                startNormX = p1.x,
                startNormY = p1.y,
                endNormX = p2.x,
                endNormY = p2.y,
                speedMps = speedMps,
                gradePercent = gradePercent,
            ),
        )
    }

    val spanMeters = TelemetryMath.haversineMeters(minLat, minLon, maxLat, maxLon)
    val replayNorm = replayMarker?.let { normalize(it.latitude, it.longitude) }

    return ProjectedRouteData(
        segments = segments,
        startOffset = normalize(points.first().latitude, points.first().longitude),
        endOffset = normalize(points.last().latitude, points.last().longitude),
        replayNormOffset = replayNorm,
        spanMeters = spanMeters,
        minLat = minLat,
        maxLat = maxLat,
        minLon = minLon,
        maxLon = maxLon,
    )
}

internal fun segmentColor(
    mode: RouteColorMode,
    speedMps: Double,
    minSpeedMps: Double,
    maxSpeedMps: Double,
    gradePercent: Double,
): Color = when (mode) {
    RouteColorMode.SPEED -> {
        val t = ((speedMps - minSpeedMps) / (maxSpeedMps - minSpeedMps).coerceAtLeast(0.25))
            .toFloat()
            .coerceIn(0f, 1f)
        when {
            t < 0.33f -> lerpColor(PulsePalette.HydrationCyan, PulsePalette.ElevationEmerald, t / 0.33f)
            t < 0.66f -> lerpColor(PulsePalette.ElevationEmerald, PulsePalette.StepsLime, (t - 0.33f) / 0.33f)
            else -> lerpColor(PulsePalette.UtilityAmber, PulsePalette.CaloriesCoral, (t - 0.66f) / 0.34f)
        }
    }

    RouteColorMode.GRADE -> {
        val clamped = gradePercent.toFloat().coerceIn(-10f, 10f)
        when {
            clamped < -1.5f -> {
                val t = ((clamped + 10f) / 8.5f).coerceIn(0f, 1f)
                lerpColor(PulsePalette.HydrationCyan, PulsePalette.ElevationEmerald, t)
            }

            clamped <= 2.0f -> PulsePalette.ElevationEmerald

            clamped <= 6.0f -> {
                val t = ((clamped - 2.0f) / 4.0f).coerceIn(0f, 1f)
                lerpColor(PulsePalette.StepsLime, PulsePalette.UtilityAmber, t)
            }

            else -> {
                val t = ((clamped - 6.0f) / 4.0f).coerceIn(0f, 1f)
                lerpColor(PulsePalette.UtilityAmber, PulsePalette.CaloriesCoral, t)
            }
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t,
    )
}
