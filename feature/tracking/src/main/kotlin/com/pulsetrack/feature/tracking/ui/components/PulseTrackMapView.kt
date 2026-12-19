package com.pulsetrack.feature.tracking.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulsetrack.core.biometrics.ElevationSmoother
import com.pulsetrack.core.biometrics.TelemetryMath
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulsePalette
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.ActivityType
import com.pulsetrack.core.model.LocationPoint
import com.pulsetrack.core.model.MapLayerStyle
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.tracking.domain.SplitAndReplayCalculator
import com.pulsetrack.feature.tracking.domain.TrackingFormatters
import com.pulsetrack.feature.tracking.model.ExplorePathColorMode
import com.pulsetrack.feature.tracking.model.HeatmapCell
import com.pulsetrack.feature.tracking.model.HistoricalRoutePath
import com.pulsetrack.feature.tracking.model.ReplayMarkerState
import com.pulsetrack.feature.tracking.model.RouteColorMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

private val CARTO_DARK_MATTER_SOURCE: ITileSource = XYTileSource(
    "CartoDarkMatter",
    0,
    20,
    256,
    ".png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/dark_all/",
        "https://b.basemaps.cartocdn.com/dark_all/",
        "https://c.basemaps.cartocdn.com/dark_all/",
    ),
    "© OpenStreetMap contributors © CARTO",
)

private val OPEN_TOPO_MAP_SOURCE: ITileSource = XYTileSource(
    "OpenTopoMap",
    0,
    17,
    256,
    ".png",
    arrayOf(
        "https://a.tile.opentopomap.org/",
        "https://b.tile.opentopomap.org/",
        "https://c.tile.opentopomap.org/",
    ),
    "© OpenStreetMap contributors © OpenTopoMap",
)

private fun isRobolectricEnvironment(): Boolean =
    Build.FINGERPRINT.contains("robolectric", ignoreCase = true)

private fun ensureOsmConfigured(context: Context) {
    runCatching {
        val config = Configuration.getInstance()
        val pkg = context.packageName.ifBlank { "com.pulsetrack.app" }
        config.userAgentValue = "PulseTrack/1.0.1 ($pkg)"
        val basePath = File(context.cacheDir, "osmdroid")
        val tileCache = File(basePath, "tiles")
        if (!tileCache.exists()) tileCache.mkdirs()
        config.osmdroidBasePath = basePath
        config.osmdroidTileCache = tileCache
    }
}

private fun createLivePositionDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val sizePx = (24f * density).toInt().coerceAtLeast(24)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PulsePalette.HydrationCyan.copy(alpha = 0.28f).toArgb()
        style = Paint.Style.FILL
    }
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PulsePalette.HydrationCyan.toArgb()
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, sizePx * 0.48f, haloPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.31f, ringPaint)
    canvas.drawCircle(cx, cy, sizePx * 0.22f, dotPaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun zoomForAccuracy(accuracyMeters: Float): Double = when {
    accuracyMeters > 1000f -> 12.5
    accuracyMeters > 500f -> 13.5
    accuracyMeters > 150f -> 15.0
    else -> 16.0
}

private fun tileSourceFor(style: MapLayerStyle): ITileSource = when (style) {
    MapLayerStyle.STREETS -> TileSourceFactory.MAPNIK
    MapLayerStyle.DARK_ROADS -> CARTO_DARK_MATTER_SOURCE
    MapLayerStyle.TOPO -> OPEN_TOPO_MAP_SOURCE
    MapLayerStyle.OFFLINE_CANVAS -> TileSourceFactory.MAPNIK
}

internal fun activityColor(activityType: ActivityType): Color = when (activityType) {
    ActivityType.RUNNING -> PulsePalette.CaloriesCoral
    ActivityType.WALKING -> PulsePalette.ElevationEmerald
    ActivityType.HIKING -> PulsePalette.UtilityAmber
    ActivityType.CYCLING -> PulsePalette.HydrationCyan
}

internal fun heatmapColor(intensity: Float): Color {
    val t = intensity.coerceIn(0f, 1f)
    return when {
        t < 0.35f -> lerpMapColor(PulsePalette.HydrationCyan, PulsePalette.StepsLime, t / 0.35f)
        t < 0.70f -> lerpMapColor(PulsePalette.StepsLime, PulsePalette.UtilityAmber, (t - 0.35f) / 0.35f)
        else -> lerpMapColor(PulsePalette.UtilityAmber, PulsePalette.CaloriesCoral, (t - 0.70f) / 0.30f)
    }
}

/**
 * Real interactive OSMDroid road & topographic map view with 4 selectable styles
 * (`Roads`, `Dark Roads`, `Topo & Trails`, `Offline Grid`) and a deterministic
 * high-craft offline vector canvas used for offline mode, previews, and Robolectric tests.
 */
@Composable
fun PulseTrackMapView(
    mapLayerStyle: MapLayerStyle,
    onMapLayerStyleChange: (MapLayerStyle) -> Unit,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
    routePoints: ImmutableList<LocationPoint> = persistentListOf(),
    colorMode: RouteColorMode = RouteColorMode.SPEED,
    replayMarker: ReplayMarkerState? = null,
    multiPaths: ImmutableList<HistoricalRoutePath> = persistentListOf(),
    selectedSessionId: Long? = null,
    heatmapCells: ImmutableList<HeatmapCell> = persistentListOf(),
    showHeatmap: Boolean = false,
    exploreColorMode: ExplorePathColorMode = ExplorePathColorMode.ACTIVITY,
    onPathClick: ((Long) -> Unit)? = null,
    mapHeight: Dp = 224.dp,
    emptyLabel: String = "Waiting for GPS lock • Offline grid ready",
    showLayerSwitcher: Boolean = true,
    previewLocation: LocationPoint? = null,
    gpsStatusLabel: String? = null,
) {
    val pulseColors = PulseTheme.colors
    val isDark = pulseColors.isOledDark || MaterialTheme.colorScheme.background.red < 0.2f
    val isInInspection = LocalInspectionMode.current
    val useOfflineCanvas = mapLayerStyle == MapLayerStyle.OFFLINE_CANVAS ||
        isInInspection ||
        isRobolectricEnvironment()

    var recenterSignal by remember { mutableIntStateOf(0) }

    val allPoints = remember(routePoints, multiPaths) {
        if (multiPaths.isNotEmpty()) {
            multiPaths.flatMap { it.points }
        } else {
            routePoints
        }
    }
    val focusPoint = remember(routePoints, multiPaths, previewLocation) {
        when {
            routePoints.size == 1 -> routePoints.first()
            routePoints.isEmpty() && multiPaths.isEmpty() && previewLocation != null -> previewLocation
            else -> null
        }
    }

    val spanMeters = remember(allPoints) { computeSpanMeters(allPoints) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(mapHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(mapSurfaceColor(mapLayerStyle, isDark))
                .border(
                    width = 1.dp,
                    color = pulseColors.cardBorder,
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            if (useOfflineCanvas) {
                OfflineVectorMapCanvas(
                    mapLayerStyle = mapLayerStyle,
                    isDark = isDark,
                    routePoints = routePoints,
                    colorMode = colorMode,
                    replayMarker = replayMarker,
                    multiPaths = multiPaths,
                    selectedSessionId = selectedSessionId,
                    heatmapCells = heatmapCells,
                    showHeatmap = showHeatmap,
                    exploreColorMode = exploreColorMode,
                    focusPoint = focusPoint,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                OsmAndroidMapContent(
                    mapLayerStyle = mapLayerStyle,
                    routePoints = routePoints,
                    colorMode = colorMode,
                    replayMarker = replayMarker,
                    multiPaths = multiPaths,
                    selectedSessionId = selectedSessionId,
                    heatmapCells = heatmapCells,
                    showHeatmap = showHeatmap,
                    exploreColorMode = exploreColorMode,
                    onPathClick = onPathClick,
                    recenterSignal = recenterSignal,
                    focusPoint = focusPoint,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Top-left active map source badge (compact, crisp contrast).
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(999.dp),
                color = pulseColors.cardSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, pulseColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = if (mapLayerStyle == MapLayerStyle.TOPO) {
                            pulseColors.elevation
                        } else {
                            pulseColors.hydration
                        },
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (useOfflineCanvas && mapLayerStyle != MapLayerStyle.OFFLINE_CANVAS) {
                            "${mapLayerStyle.displayName} (Offline)"
                        } else {
                            mapLayerStyle.displayName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Top-right compass badge.
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                shape = RoundedCornerShape(999.dp),
                color = pulseColors.cardSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, pulseColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = "North indicator",
                        tint = pulseColors.elevation,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "N",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Bottom-left scale legend pill.
            if (allPoints.size >= 2 && spanMeters > 1.0) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = pulseColors.cardSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, pulseColors.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.5.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)),
                        )
                        Text(
                            text = TrackingFormatters.formatCompactDistance(spanMeters * 0.25, unitSystem),
                            style = PulseTheme.metricTypography.metricLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Bottom-right recenter button (>= 48dp touch target).
            if (allPoints.size >= 2 || focusPoint != null) {
                SmallFloatingActionButton(
                    onClick = { recenterSignal += 1 },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(48.dp),
                    shape = CircleShape,
                    containerColor = pulseColors.cardSurface.copy(alpha = 0.92f),
                    contentColor = pulseColors.hydration,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = "Recenter map on location",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            val statusPillText = when {
                focusPoint != null && !gpsStatusLabel.isNullOrBlank() -> gpsStatusLabel
                focusPoint != null && allPoints.size == 1 ->
                    "GPS locked • ±${TrackingFormatters.formatAccuracy(focusPoint.accuracyMeters)}"
                allPoints.isEmpty() && heatmapCells.isEmpty() -> emptyLabel
                allPoints.size == 1 && !gpsStatusLabel.isNullOrBlank() -> gpsStatusLabel
                allPoints.size < 2 && heatmapCells.isEmpty() && previewLocation == null -> emptyLabel
                else -> null
            }

            if (statusPillText != null) {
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
                            tint = if (focusPoint != null) pulseColors.hydration else pulseColors.elevation,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = statusPillText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (showLayerSwitcher) {
            MapLayerSwitcherRow(
                selectedStyle = mapLayerStyle,
                onSelectStyle = onMapLayerStyleChange,
            )
        }
    }
}

@Composable
fun MapLayerSwitcherRow(
    selectedStyle: MapLayerStyle,
    onSelectStyle: (MapLayerStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapLayerStyle.entries.forEach { style ->
            val selected = style == selectedStyle
            val shortLabel = when (style) {
                MapLayerStyle.STREETS -> "Roads"
                MapLayerStyle.DARK_ROADS -> "Dark Roads"
                MapLayerStyle.TOPO -> "Topo"
                MapLayerStyle.OFFLINE_CANVAS -> "Offline"
            }
            val bg = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                pulseColors.elevatedSurface
            }
            val fg = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                pulseColors.mutedText
            }
            val borderColor = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                pulseColors.cardBorder
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = bg,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Tab, onClick = { onSelectStyle(style) }),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Drop-in upgraded card wrapper for Live Tracking and Session Detail screens
 * pairing [PulseTrackMapView] with the Speed/Grade color toggle and gradient legend.
 */
@Composable
fun PulseTrackMapCard(
    routePoints: ImmutableList<LocationPoint>,
    colorMode: RouteColorMode,
    mapLayerStyle: MapLayerStyle,
    unitSystem: UnitSystem,
    onColorModeChange: (RouteColorMode) -> Unit,
    onMapLayerStyleChange: (MapLayerStyle) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Route Map",
    replayMarker: ReplayMarkerState? = null,
    mapHeight: Dp = 216.dp,
    emptyLabel: String = "Waiting for GPS lock • Offline grid ready",
    previewLocation: LocationPoint? = null,
    gpsStatusLabel: String? = null,
) {
    val pulseColors = PulseTheme.colors
    val spanMeters = remember(routePoints) { computeSpanMeters(routePoints) }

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
                val subtitle = when {
                    routePoints.size >= 2 -> {
                        val scaleLabel = TrackingFormatters.formatCompactDistance(spanMeters, unitSystem)
                        "${routePoints.size} pts • Span $scaleLabel"
                    }
                    !gpsStatusLabel.isNullOrBlank() -> gpsStatusLabel
                    routePoints.size == 1 ->
                        "Live fix • ±${TrackingFormatters.formatAccuracy(routePoints.first().accuracyMeters)}"
                    previewLocation != null ->
                        "Current location • ±${TrackingFormatters.formatAccuracy(previewLocation.accuracyMeters)}"
                    else -> "OSMDroid + Offline Grid"
                }
                Text(
                    text = subtitle,
                    style = PulseTheme.metricTypography.metricLabel,
                    color = pulseColors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        PulseTrackMapView(
            mapLayerStyle = mapLayerStyle,
            onMapLayerStyleChange = onMapLayerStyleChange,
            unitSystem = unitSystem,
            routePoints = routePoints,
            colorMode = colorMode,
            replayMarker = replayMarker,
            mapHeight = mapHeight,
            emptyLabel = emptyLabel,
            showLayerSwitcher = true,
            previewLocation = previewLocation,
            gpsStatusLabel = gpsStatusLabel,
        )

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        // Color Mode Toggle + Color Gradient Legend cleanly stacked.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            MapColorModeToggle(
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
private fun MapColorModeToggle(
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

/**
 * Compact inline route thumbnail canvas for Strava-style History cards & Explore carousel cards.
 */
@Composable
fun RouteThumbnailCanvas(
    points: ImmutableList<LocationPoint>,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    val isDark = pulseColors.isOledDark || MaterialTheme.colorScheme.background.red < 0.2f
    val bgColor = if (isDark) Color(0xFF0A0F14) else Color(0xFFEAF0F6)
    val gridColor = if (isDark) Color(0xFF1A2630) else Color(0xFFD2DFE9)

    val normPoints = remember(points) {
        if (points.size < 2) emptyList() else normalizePointList(points)
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, pulseColors.cardBorder, RoundedCornerShape(10.dp)),
    ) {
        // Subtle 2x2 grid
        drawLine(
            color = gridColor,
            start = Offset(size.width / 2f, 0f),
            end = Offset(size.width / 2f, size.height),
            strokeWidth = 1f,
        )
        drawLine(
            color = gridColor,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1f,
        )

        if (normPoints.size < 2) {
            drawCircle(
                color = accentColor.copy(alpha = 0.25f),
                radius = min(size.width, size.height) * 0.22f,
                center = Offset(size.width / 2f, size.height / 2f),
                style = Stroke(width = 1.5.dp.toPx()),
            )
            return@Canvas
        }

        val pad = min(size.width, size.height) * 0.14f
        val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
        val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
        val path = Path().apply {
            normPoints.forEachIndexed { idx, pt ->
                val x = pad + pt.x * usableW
                val y = pad + pt.y * usableH
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = accentColor.copy(alpha = 0.26f),
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = accentColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val first = normPoints.first()
        val last = normPoints.last()
        drawCircle(
            color = PulsePalette.ElevationEmerald,
            radius = 2.8.dp.toPx(),
            center = Offset(pad + first.x * usableW, pad + first.y * usableH),
        )
        drawCircle(
            color = PulsePalette.CaloriesCoral,
            radius = 2.8.dp.toPx(),
            center = Offset(pad + last.x * usableW, pad + last.y * usableH),
        )
    }
}

@Composable
private fun OsmAndroidMapContent(
    mapLayerStyle: MapLayerStyle,
    routePoints: ImmutableList<LocationPoint>,
    colorMode: RouteColorMode,
    replayMarker: ReplayMarkerState?,
    multiPaths: ImmutableList<HistoricalRoutePath>,
    selectedSessionId: Long?,
    heatmapCells: ImmutableList<HeatmapCell>,
    showHeatmap: Boolean,
    exploreColorMode: ExplorePathColorMode,
    onPathClick: ((Long) -> Unit)?,
    recenterSignal: Int,
    focusPoint: LocationPoint?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val liveMarkerDrawable = remember(context) { createLivePositionDrawable(context) }

    val mapView = remember(context) {
        ensureOsmConfigured(context)
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 20.0
            if (focusPoint != null) {
                controller.setZoom(zoomForAccuracy(focusPoint.accuracyMeters))
                controller.setCenter(GeoPoint(focusPoint.latitude, focusPoint.longitude))
            } else {
                controller.setZoom(14.5)
                controller.setCenter(GeoPoint(37.7749, -122.4194))
            }
            post {
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    onResume()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        update = { view ->
            val desiredSource = tileSourceFor(mapLayerStyle)
            if (view.tileProvider.tileSource.name() != desiredSource.name()) {
                view.setTileSource(desiredSource)
            }

            view.overlays.clear()

            val allGeoPoints = ArrayList<GeoPoint>()

            if (multiPaths.isNotEmpty()) {
                if (showHeatmap && heatmapCells.isNotEmpty()) {
                    for (cell in heatmapCells) {
                        val center = GeoPoint(cell.latitude, cell.longitude)
                        allGeoPoints.add(center)
                        val color = heatmapColor(cell.intensity)
                        val radiusMeters = 28.0 + cell.intensity * 95.0
                        val circle = Polygon(view).apply {
                            points = Polygon.pointsAsCircle(center, radiusMeters)
                            fillPaint.color = color.copy(alpha = 0.18f + cell.intensity * 0.42f).toArgb()
                            outlinePaint.color = AndroidColor.TRANSPARENT
                            outlinePaint.strokeWidth = 0f
                        }
                        view.overlays.add(circle)
                    }
                } else {
                    for (path in multiPaths) {
                        val isSelected = selectedSessionId == null || path.session.id == selectedSessionId
                        val strokeAlpha = if (isSelected) 0.92f else 0.28f
                        val widthPx = if (path.session.id == selectedSessionId) 14f else 8f
                        val baseColor = when (exploreColorMode) {
                            ExplorePathColorMode.ACTIVITY -> activityColor(path.session.activityType)
                            ExplorePathColorMode.SPEED -> PulsePalette.StepsLime
                            ExplorePathColorMode.GRADE -> PulsePalette.ElevationEmerald
                        }
                        val geoPts = path.points.map { GeoPoint(it.latitude, it.longitude) }
                        allGeoPoints.addAll(geoPts)

                        if (exploreColorMode == ExplorePathColorMode.ACTIVITY) {
                            val polyline = Polyline(view).apply {
                                setPoints(geoPts)
                                outlinePaint.color = baseColor.copy(alpha = strokeAlpha).toArgb()
                                outlinePaint.strokeWidth = widthPx
                                outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                                outlinePaint.strokeJoin = android.graphics.Paint.Join.ROUND
                                setOnClickListener { _, _, _ ->
                                    onPathClick?.invoke(path.session.id)
                                    true
                                }
                            }
                            view.overlays.add(polyline)
                        } else {
                            val segMode = if (exploreColorMode == ExplorePathColorMode.SPEED) {
                                RouteColorMode.SPEED
                            } else {
                                RouteColorMode.GRADE
                            }
                            addColorCodedSegments(
                                mapView = view,
                                points = path.points,
                                colorMode = segMode,
                                alpha = strokeAlpha,
                                widthPx = widthPx,
                                onClick = { onPathClick?.invoke(path.session.id) },
                            )
                        }
                    }
                }
            } else if (routePoints.size >= 2) {
                routePoints.forEach { allGeoPoints.add(GeoPoint(it.latitude, it.longitude)) }
                addColorCodedSegments(
                    mapView = view,
                    points = routePoints,
                    colorMode = colorMode,
                    alpha = 0.95f,
                    widthPx = 11f,
                    onClick = null,
                )

                val startPoint = routePoints.first()
                view.overlays.add(
                    Marker(view).apply {
                        position = GeoPoint(startPoint.latitude, startPoint.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = "Start"
                    },
                )
                val endPoint = routePoints.last()
                view.overlays.add(
                    Marker(view).apply {
                        position = GeoPoint(endPoint.latitude, endPoint.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = "Finish"
                    },
                )
            }

            if (focusPoint != null && allGeoPoints.isEmpty()) {
                val liveGeoPoint = GeoPoint(focusPoint.latitude, focusPoint.longitude)
                val accuracyRadiusMeters = focusPoint.accuracyMeters.toDouble().coerceIn(6.0, 2_500.0)
                val accuracyCircle = Polygon(view).apply {
                    points = Polygon.pointsAsCircle(liveGeoPoint, accuracyRadiusMeters)
                    fillPaint.color = PulsePalette.HydrationCyan.copy(alpha = 0.16f).toArgb()
                    outlinePaint.color = PulsePalette.HydrationCyan.copy(alpha = 0.55f).toArgb()
                    outlinePaint.strokeWidth = 2.5f
                }
                view.overlays.add(accuracyCircle)

                view.overlays.add(
                    Marker(view).apply {
                        position = liveGeoPoint
                        icon = liveMarkerDrawable
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = "Current location (±${TrackingFormatters.formatAccuracy(focusPoint.accuracyMeters)})"
                    },
                )
            }

            if (replayMarker != null) {
                view.overlays.add(
                    Marker(view).apply {
                        position = GeoPoint(replayMarker.latitude, replayMarker.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = "Replay"
                    },
                )
            }

            val lastCameraTag = view.tag as? String
            if (allGeoPoints.size >= 2) {
                val targetTag = "bounds:$recenterSignal"
                if (lastCameraTag != targetTag) {
                    val animate = lastCameraTag != null && lastCameraTag.startsWith("bounds:")
                    view.tag = targetTag
                    val bounds = BoundingBox.fromGeoPointsSafe(allGeoPoints)
                    view.post {
                        runCatching { view.zoomToBoundingBox(bounds.increaseByScale(1.22f), animate, 48) }
                    }
                }
            } else if (focusPoint != null) {
                val targetTag = "focus:$recenterSignal"
                val shouldSnap = lastCameraTag == null || !lastCameraTag.startsWith("focus:") || lastCameraTag != targetTag
                if (shouldSnap) {
                    val animate = lastCameraTag != null
                    view.tag = targetTag
                    val targetGeo = GeoPoint(focusPoint.latitude, focusPoint.longitude)
                    val targetZoom = zoomForAccuracy(focusPoint.accuracyMeters)
                    view.post {
                        runCatching {
                            if (animate) {
                                view.controller.animateTo(targetGeo, targetZoom, 350L)
                            } else {
                                view.controller.setZoom(targetZoom)
                                view.controller.setCenter(targetGeo)
                            }
                        }
                    }
                }
            }

            view.invalidate()
        },
        modifier = modifier,
    )
}

private fun addColorCodedSegments(
    mapView: MapView,
    points: List<LocationPoint>,
    colorMode: RouteColorMode,
    alpha: Float,
    widthPx: Float,
    onClick: (() -> Unit)?,
) {
    if (points.size < 2) return
    val speedValues = points.map { it.speedMps.toDouble() }.filter { it > 0.05 }
    val minSpeed = speedValues.minOrNull() ?: 0.5
    val maxSpeed = max(speedValues.maxOrNull() ?: 4.0, minSpeed + 0.5)
    var lastAlt = SplitAndReplayCalculator.resolvedAltitude(points.first()) ?: 0.0

    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val segDist = TelemetryMath.haversineMeters(
            prev.latitude,
            prev.longitude,
            curr.latitude,
            curr.longitude,
        )
        val currAlt = SplitAndReplayCalculator.resolvedAltitude(curr) ?: lastAlt
        val grade = ElevationSmoother.calculateFractionalGrade(currAlt - lastAlt, segDist) * 100.0
        lastAlt = currAlt
        val color = segmentColor(
            mode = colorMode,
            speedMps = curr.speedMps.toDouble().coerceAtLeast(0.0),
            minSpeedMps = minSpeed,
            maxSpeedMps = maxSpeed,
            gradePercent = grade,
        )
        val segLine = Polyline(mapView).apply {
            setPoints(
                listOf(
                    GeoPoint(prev.latitude, prev.longitude),
                    GeoPoint(curr.latitude, curr.longitude),
                ),
            )
            outlinePaint.color = color.copy(alpha = alpha).toArgb()
            outlinePaint.strokeWidth = widthPx
            outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
            if (onClick != null) {
                setOnClickListener { _, _, _ ->
                    onClick()
                    true
                }
            }
        }
        mapView.overlays.add(segLine)
    }
}

private fun mapSurfaceColor(style: MapLayerStyle, isDark: Boolean): Color = when (style) {
    MapLayerStyle.DARK_ROADS -> Color(0xFF06090E)
    MapLayerStyle.TOPO -> if (isDark) Color(0xFF0B1310) else Color(0xFFECEFE4)
    MapLayerStyle.STREETS -> if (isDark) Color(0xFF090D12) else Color(0xFFEAF0F5)
    MapLayerStyle.OFFLINE_CANVAS -> if (isDark) Color(0xFF070A0E) else Color(0xFFE9F0F5)
}

@Composable
private fun OfflineVectorMapCanvas(
    mapLayerStyle: MapLayerStyle,
    isDark: Boolean,
    routePoints: ImmutableList<LocationPoint>,
    colorMode: RouteColorMode,
    replayMarker: ReplayMarkerState?,
    multiPaths: ImmutableList<HistoricalRoutePath>,
    selectedSessionId: Long?,
    heatmapCells: ImmutableList<HeatmapCell>,
    showHeatmap: Boolean,
    exploreColorMode: ExplorePathColorMode,
    focusPoint: LocationPoint?,
    modifier: Modifier = Modifier,
) {
    val bgColor = mapSurfaceColor(mapLayerStyle, isDark)
    val gridColor = when (mapLayerStyle) {
        MapLayerStyle.DARK_ROADS -> Color(0xFF141D29)
        MapLayerStyle.TOPO -> if (isDark) Color(0xFF182921) else Color(0xFFD2DCC9)
        else -> if (isDark) Color(0xFF16202A) else Color(0xFFD0DCE6)
    }
    val roadColor = when (mapLayerStyle) {
        MapLayerStyle.DARK_ROADS -> Color(0xFF1F2B3B)
        MapLayerStyle.TOPO -> if (isDark) Color(0xFF27382F) else Color(0xFFC2CEB9)
        else -> if (isDark) Color(0xFF24303D) else Color(0xFFFFFFFF).copy(alpha = 0.72f)
    }
    val contourColor = when (mapLayerStyle) {
        MapLayerStyle.TOPO -> PulsePalette.ElevationEmerald.copy(alpha = if (isDark) 0.24f else 0.28f)
        else -> PulsePalette.ElevationEmerald.copy(alpha = if (isDark) 0.12f else 0.15f)
    }

    val allPoints = remember(routePoints, multiPaths) {
        if (multiPaths.isNotEmpty()) multiPaths.flatMap { it.points } else routePoints
    }
    val projector = remember(allPoints) { GeoProjector.fromPoints(allPoints) }

    Canvas(modifier = modifier) {
        drawStylizedMapBackground(
            style = mapLayerStyle,
            gridColor = gridColor,
            roadColor = roadColor,
            contourColor = contourColor,
        )

        val padX = size.width * 0.11f
        val padY = size.height * 0.15f
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

        val activeProjector = projector
        if (activeProjector == null) {
            val center = Offset(size.width / 2f, size.height / 2f)
            if (focusPoint != null) {
                drawCircle(
                    color = PulsePalette.HydrationCyan.copy(alpha = 0.16f),
                    radius = 40.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = PulsePalette.HydrationCyan.copy(alpha = 0.55f),
                    radius = 40.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = Color.White,
                    radius = 8.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = PulsePalette.HydrationCyan,
                    radius = 5.5.dp.toPx(),
                    center = center,
                )
            } else {
                drawCircle(
                    color = PulsePalette.ElevationEmerald.copy(alpha = 0.22f),
                    radius = 36.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = PulsePalette.ElevationEmerald.copy(alpha = 0.42f),
                    radius = 18.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = PulsePalette.ElevationEmerald,
                    radius = 4.5.dp.toPx(),
                    center = center,
                )
            }
            return@Canvas
        }

        fun toCanvas(lat: Double, lon: Double): Offset {
            val norm = activeProjector.normalize(lat, lon)
            return Offset(
                x = padX + norm.x * usableW,
                y = padY + norm.y * usableH,
            )
        }

        if (multiPaths.isNotEmpty()) {
            if (showHeatmap && heatmapCells.isNotEmpty()) {
                for (cell in heatmapCells) {
                    val center = toCanvas(cell.latitude, cell.longitude)
                    val color = heatmapColor(cell.intensity)
                    val outerRadius = (16f + cell.intensity * 30f).dp.toPx()
                    val coreRadius = (7f + cell.intensity * 13f).dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                color.copy(alpha = 0.18f + cell.intensity * 0.42f),
                                color.copy(alpha = 0.08f + cell.intensity * 0.18f),
                                color.copy(alpha = 0.0f),
                            ),
                            center = center,
                            radius = outerRadius,
                        ),
                        radius = outerRadius,
                        center = center,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                color.copy(alpha = 0.25f + cell.intensity * 0.48f),
                                color.copy(alpha = 0.0f),
                            ),
                            center = center,
                            radius = coreRadius,
                        ),
                        radius = coreRadius,
                        center = center,
                    )
                }
            } else {
                // Draw unselected paths first, selected path on top.
                val ordered = multiPaths.sortedBy { it.session.id == selectedSessionId }
                for (path in ordered) {
                    val isSelected = selectedSessionId == null || path.session.id == selectedSessionId
                    val isHighlighted = path.session.id == selectedSessionId
                    val alpha = if (isSelected) 0.94f else 0.26f
                    val baseWidth = if (isHighlighted) 5.dp.toPx() else 3.2.dp.toPx()
                    val baseColor = activityColor(path.session.activityType)

                    if (exploreColorMode == ExplorePathColorMode.ACTIVITY) {
                        val polyPath = Path().apply {
                            path.points.forEachIndexed { idx, pt ->
                                val offset = toCanvas(pt.latitude, pt.longitude)
                                if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                            }
                        }
                        if (isSelected) {
                            drawPath(
                                path = polyPath,
                                color = baseColor.copy(alpha = if (isHighlighted) 0.34f else 0.20f),
                                style = Stroke(
                                    width = baseWidth * 2.5f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                        drawPath(
                            path = polyPath,
                            color = baseColor.copy(alpha = alpha),
                            style = Stroke(
                                width = baseWidth,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    } else {
                        val segMode = if (exploreColorMode == ExplorePathColorMode.SPEED) {
                            RouteColorMode.SPEED
                        } else {
                            RouteColorMode.GRADE
                        }
                        drawColorCodedPolyline(
                            points = path.points,
                            colorMode = segMode,
                            isDark = isDark,
                            alpha = alpha,
                            strokeWidthPx = baseWidth,
                            toCanvas = ::toCanvas,
                        )
                    }

                    if (isHighlighted && path.points.size >= 2) {
                        val start = toCanvas(path.points.first().latitude, path.points.first().longitude)
                        val end = toCanvas(path.points.last().latitude, path.points.last().longitude)
                        drawStartEndPins(bgColor, start, end)
                    }
                }
            }
        } else if (routePoints.size >= 2) {
            drawColorCodedPolyline(
                points = routePoints,
                colorMode = colorMode,
                isDark = isDark,
                alpha = 1f,
                strokeWidthPx = 4.5.dp.toPx(),
                toCanvas = ::toCanvas,
            )

            val start = toCanvas(routePoints.first().latitude, routePoints.first().longitude)
            val end = toCanvas(routePoints.last().latitude, routePoints.last().longitude)
            drawStartEndPins(bgColor, start, end)

            replayMarker?.let { marker ->
                val center = toCanvas(marker.latitude, marker.longitude)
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
        }
    }
}

private fun DrawScope.drawStartEndPins(
    canvasBgColor: Color,
    start: Offset,
    end: Offset,
) {
    drawCircle(color = canvasBgColor, radius = 7.dp.toPx(), center = start)
    drawCircle(color = PulsePalette.ElevationEmerald, radius = 5.dp.toPx(), center = start)

    drawCircle(
        color = PulsePalette.CaloriesCoral.copy(alpha = 0.28f),
        radius = 12.dp.toPx(),
        center = end,
    )
    drawCircle(color = canvasBgColor, radius = 6.5.dp.toPx(), center = end)
    drawCircle(color = PulsePalette.CaloriesCoral, radius = 4.5.dp.toPx(), center = end)
}

private fun DrawScope.drawStylizedMapBackground(
    style: MapLayerStyle,
    gridColor: Color,
    roadColor: Color,
    contourColor: Color,
) {
    val cols = 6
    val rows = 4
    val colStep = size.width / cols
    val rowStep = size.height / rows

    for (i in 1 until cols) {
        val x = colStep * i
        drawLine(color = gridColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 1f)
    }
    for (j in 1 until rows) {
        val y = rowStep * j
        drawLine(color = gridColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
    }

    // Stylized arterial streets for realistic road-map grounding offline.
    val roadWidth = if (style == MapLayerStyle.TOPO) 1.5.dp.toPx() else 2.2.dp.toPx()
    drawLine(
        color = roadColor,
        start = Offset(0f, size.height * 0.68f),
        end = Offset(size.width, size.height * 0.34f),
        strokeWidth = roadWidth,
    )
    drawLine(
        color = roadColor,
        start = Offset(size.width * 0.18f, 0f),
        end = Offset(size.width * 0.72f, size.height),
        strokeWidth = roadWidth * 0.8f,
    )
    drawLine(
        color = roadColor,
        start = Offset(size.width * 0.78f, 0f),
        end = Offset(size.width * 0.42f, size.height),
        strokeWidth = roadWidth * 0.7f,
    )

    // Topographic contour arcs (emphasized in Topo mode).
    val contourRings = if (style == MapLayerStyle.TOPO) 5 else 3
    val contourStroke = Stroke(width = if (style == MapLayerStyle.TOPO) 1.4f else 1.1f)
    for (ring in 1..contourRings) {
        val radius = (min(size.width, size.height) * 0.19f) * ring
        val topLeftPath = Path().apply {
            moveTo(0f, radius * 0.65f)
            quadraticTo(radius * 0.55f, radius * 0.55f, radius * 0.72f, 0f)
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

private fun DrawScope.drawColorCodedPolyline(
    points: List<LocationPoint>,
    colorMode: RouteColorMode,
    isDark: Boolean,
    alpha: Float,
    strokeWidthPx: Float,
    toCanvas: (Double, Double) -> Offset,
) {
    if (points.size < 2) return
    val speedValues = points.map { it.speedMps.toDouble() }.filter { it > 0.05 }
    val minSpeed = speedValues.minOrNull() ?: 0.5
    val maxSpeed = max(speedValues.maxOrNull() ?: 4.0, minSpeed + 0.5)

    var lastAlt = SplitAndReplayCalculator.resolvedAltitude(points.first()) ?: 0.0
    val grades = DoubleArray(points.size - 1)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val segDist = TelemetryMath.haversineMeters(
            prev.latitude,
            prev.longitude,
            curr.latitude,
            curr.longitude,
        )
        val currAlt = SplitAndReplayCalculator.resolvedAltitude(curr) ?: lastAlt
        grades[i - 1] = ElevationSmoother.calculateFractionalGrade(currAlt - lastAlt, segDist) * 100.0
        lastAlt = currAlt
    }

    // Soft glow under route.
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val segColor = segmentColor(
            mode = colorMode,
            speedMps = curr.speedMps.toDouble().coerceAtLeast(0.0),
            minSpeedMps = minSpeed,
            maxSpeedMps = maxSpeed,
            gradePercent = grades[i - 1],
        )
        drawLine(
            color = segColor.copy(alpha = (if (isDark) 0.28f else 0.20f) * alpha),
            start = toCanvas(prev.latitude, prev.longitude),
            end = toCanvas(curr.latitude, curr.longitude),
            strokeWidth = strokeWidthPx * 2.6f,
            cap = StrokeCap.Round,
        )
    }

    // Primary crisp stroke.
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val segColor = segmentColor(
            mode = colorMode,
            speedMps = curr.speedMps.toDouble().coerceAtLeast(0.0),
            minSpeedMps = minSpeed,
            maxSpeedMps = maxSpeed,
            gradePercent = grades[i - 1],
        )
        drawLine(
            color = segColor.copy(alpha = alpha),
            start = toCanvas(prev.latitude, prev.longitude),
            end = toCanvas(curr.latitude, curr.longitude),
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round,
        )
    }
}

@Immutable
private class GeoProjector(
    private val minLat: Double,
    private val minLon: Double,
    private val lonScale: Double,
    private val maxSpan: Double,
    private val offsetX: Double,
    private val offsetY: Double,
) {
    fun normalize(lat: Double, lon: Double): Offset {
        val x = (((lon - minLon) * lonScale + offsetX) / maxSpan).toFloat().coerceIn(0f, 1f)
        val y = (1.0 - (((lat - minLat) + offsetY) / maxSpan)).toFloat().coerceIn(0f, 1f)
        return Offset(x, y)
    }

    companion object {
        fun fromPoints(points: List<LocationPoint>): GeoProjector? {
            if (points.size < 2) return null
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
            return GeoProjector(
                minLat = minLat,
                minLon = minLon,
                lonScale = lonScale,
                maxSpan = maxSpan,
                offsetX = (maxSpan - rawSpanX) / 2.0,
                offsetY = (maxSpan - rawSpanY) / 2.0,
            )
        }
    }
}

private fun normalizePointList(points: List<LocationPoint>): List<Offset> {
    val projector = GeoProjector.fromPoints(points) ?: return emptyList()
    return points.map { projector.normalize(it.latitude, it.longitude) }
}

private fun computeSpanMeters(points: List<LocationPoint>): Double {
    if (points.size < 2) return 0.0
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
    return TelemetryMath.haversineMeters(minLat, minLon, maxLat, maxLon)
}

private fun lerpMapColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t,
    )
}
