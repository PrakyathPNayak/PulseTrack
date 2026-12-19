package com.pulsetrack.feature.dashboard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.MetricReadout
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.TelemetryRing
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.CrossMetricInsight
import com.pulsetrack.core.model.DashboardCardConfig
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.InsightSeverity
import com.pulsetrack.core.model.TrackingSession
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.feature.dashboard.domain.DashboardFormatters
import com.pulsetrack.feature.dashboard.domain.PersonalRecordsSummary
import com.pulsetrack.feature.dashboard.model.DashboardContent
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyRingsHeroCard(
    content: DashboardContent,
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToUtility: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val ringSize = if (fontScale >= 1.3f) 74.dp else 88.dp

    PulseCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Today's Telemetry",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Welcome back, ${content.profile.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(
                text = if (content.unitSystem == UnitSystem.METRIC) "METRIC" else "IMPERIAL",
                color = PulseTheme.colors.mutedText,
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.md))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.md),
            maxItemsInEachRow = if (fontScale >= 1.35f) 2 else 3,
        ) {
            TelemetryRingItem(
                progress = content.caloriesProgress,
                color = PulseTheme.colors.calories,
                centerValue = DashboardFormatters.formatKcal(content.todayActiveCaloriesKcal),
                centerLabel = "kcal",
                caption = "of ${DashboardFormatters.formatKcal(content.profile.dailyActiveCalorieGoal.toDouble())}",
                size = ringSize,
            )
            TelemetryRingItem(
                progress = content.stepsProgress,
                color = PulseTheme.colors.steps,
                centerValue = DashboardFormatters.formatSteps(content.todaySteps),
                centerLabel = "steps",
                caption = "of ${DashboardFormatters.formatSteps(content.profile.dailyStepGoal)}",
                size = ringSize,
            )
            TelemetryRingItem(
                progress = content.hydrationBreakdown.progressFraction,
                color = PulseTheme.colors.hydration,
                centerValue = DashboardFormatters.formatVolumeShort(
                    content.hydrationBreakdown.consumedEffectiveMl,
                    content.unitSystem,
                ),
                centerLabel = "fluid",
                caption = "of ${
                    DashboardFormatters.formatVolumeShort(
                        content.hydrationBreakdown.totalGoalMl,
                        content.unitSystem,
                    )
                }",
                size = ringSize,
            )
        }

        Spacer(modifier = Modifier.height(PulseSpacing.md))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            QuickJumpChip(
                label = "Track",
                icon = Icons.Outlined.PlayArrow,
                accentColor = PulseTheme.colors.calories,
                onClick = onNavigateToTracking,
                modifier = if (fontScale < 1.3f) Modifier.weight(1f) else Modifier,
            )
            QuickJumpChip(
                label = "Hydrate",
                icon = Icons.Outlined.WaterDrop,
                accentColor = PulseTheme.colors.hydration,
                onClick = onNavigateToHydration,
                modifier = if (fontScale < 1.3f) Modifier.weight(1f) else Modifier,
            )
            QuickJumpChip(
                label = "Utility",
                icon = Icons.Outlined.Timer,
                accentColor = PulseTheme.colors.utilityViolet,
                onClick = onNavigateToUtility,
                modifier = if (fontScale < 1.3f) Modifier.weight(1f) else Modifier,
            )
        }
    }
}

@Composable
private fun TelemetryRingItem(
    progress: Float,
    color: Color,
    centerValue: String,
    centerLabel: String,
    caption: String,
    size: androidx.compose.ui.unit.Dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        TelemetryRing(
            progress = progress,
            color = color,
            centerValue = centerValue,
            centerLabel = centerLabel,
            size = size,
            strokeWidth = 8.dp,
        )
        Text(
            text = caption,
            style = PulseTheme.metricTypography.metricLabel,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickJumpChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        contentPadding = PaddingValues(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xs),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = accentColor.copy(alpha = 0.14f),
            contentColor = accentColor,
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(PulseSpacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun InsightsBannerCard(
    insights: ImmutableList<CrossMetricInsight>,
    modifier: Modifier = Modifier,
) {
    PulseCard(modifier = modifier) {
        CardHeaderRow(
            title = "Cross-Metric Insights",
            icon = Icons.Outlined.AutoAwesome,
            accentColor = PulseTheme.colors.utilityAmber,
            trailingText = "7-DAY ENGINE",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
            insights.forEachIndexed { index, insight ->
                InsightRow(insight = insight)
                if (index < insights.lastIndex) {
                    HorizontalDivider(color = PulseTheme.colors.cardBorder)
                }
            }
        }
    }
}

@Composable
private fun InsightRow(
    insight: CrossMetricInsight,
) {
    val (accent, icon) = when (insight.severity) {
        InsightSeverity.POSITIVE -> PulseTheme.colors.elevation to Icons.AutoMirrored.Outlined.TrendingUp
        InsightSeverity.WARNING -> PulseTheme.colors.utilityAmber to Icons.Outlined.WarningAmber
        InsightSeverity.INFO -> PulseTheme.colors.hydration to Icons.Outlined.Info
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
        ) {
            StatusPill(text = insight.metricTag, color = accent)
            Text(
                text = insight.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = insight.description,
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.mutedText,
            )
        }
    }
}

@Composable
fun CaloriesSummaryCard(
    content: DashboardContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.calories
    val pct = (content.caloriesProgress * 100f).roundToInt()

    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Calories & Energy",
            icon = Icons.Outlined.LocalFireDepartment,
            accentColor = accent,
            trailingText = "$pct%",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
        ) {
            MetricReadout(
                label = "Active Burn",
                value = DashboardFormatters.formatKcal(content.todayActiveCaloriesKcal),
                unit = "kcal",
                accentColor = accent,
                supportingText = "Goal ${DashboardFormatters.formatKcal(content.profile.dailyActiveCalorieGoal.toDouble())} kcal",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "BMR / TDEE",
                value = DashboardFormatters.formatKcal(content.dailyBmrKcal),
                unit = "kcal",
                accentColor = PulseTheme.colors.mutedText,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "TDEE ${DashboardFormatters.formatKcal(content.dailyTdeeKcal)} kcal",
                showAccentDot = false,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        LinearProgressIndicator(
            progress = { content.caloriesProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = accent,
            trackColor = accent.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NutritionSummaryCard(
    content: DashboardContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.calories
    val breakdown = content.calorieBreakdown
    val isOver = breakdown.remainingKcal < 0.0
    val pct = (breakdown.progressFraction * 100f).roundToInt()
    val statusColor = if (isOver) PulseTheme.colors.utilityAmber else PulseTheme.colors.elevation
    val fontScale = LocalDensity.current.fontScale

    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Nutrition & Calories",
            icon = Icons.Outlined.Restaurant,
            accentColor = accent,
            trailingText = "$pct%",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
        ) {
            MetricReadout(
                label = "Eaten",
                value = DashboardFormatters.formatKcal(breakdown.consumedKcal),
                unit = "kcal",
                accentColor = accent,
                supportingText = "Target ${DashboardFormatters.formatKcal(breakdown.totalGoalKcal)} kcal",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = if (isOver) "Over" else "Remaining",
                value = DashboardFormatters.formatKcal(abs(breakdown.remainingKcal)),
                unit = "kcal",
                accentColor = statusColor,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = breakdown.goalMode.displayName,
                showAccentDot = false,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        LinearProgressIndicator(
            progress = { breakdown.progressFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (isOver) PulseTheme.colors.utilityAmber else accent,
            trackColor = accent.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        if (fontScale >= 1.3f) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                MacroSummaryPill(
                    label = "P",
                    consumedGrams = breakdown.consumedProteinGrams,
                    goalGrams = breakdown.proteinGoalGrams,
                    color = PulseTheme.colors.hydration,
                )
                MacroSummaryPill(
                    label = "C",
                    consumedGrams = breakdown.consumedCarbsGrams,
                    goalGrams = breakdown.carbsGoalGrams,
                    color = PulseTheme.colors.utilityAmber,
                )
                MacroSummaryPill(
                    label = "F",
                    consumedGrams = breakdown.consumedFatGrams,
                    goalGrams = breakdown.fatGoalGrams,
                    color = PulseTheme.colors.utilityViolet,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                MacroSummaryPill(
                    label = "P",
                    consumedGrams = breakdown.consumedProteinGrams,
                    goalGrams = breakdown.proteinGoalGrams,
                    color = PulseTheme.colors.hydration,
                    modifier = Modifier.weight(1f),
                )
                MacroSummaryPill(
                    label = "C",
                    consumedGrams = breakdown.consumedCarbsGrams,
                    goalGrams = breakdown.carbsGoalGrams,
                    color = PulseTheme.colors.utilityAmber,
                    modifier = Modifier.weight(1f),
                )
                MacroSummaryPill(
                    label = "F",
                    consumedGrams = breakdown.consumedFatGrams,
                    goalGrams = breakdown.fatGoalGrams,
                    color = PulseTheme.colors.utilityViolet,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MacroSummaryPill(
    label: String,
    consumedGrams: Double,
    goalGrams: Double,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = PulseSpacing.xs, vertical = PulseSpacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$label ${consumedGrams.coerceAtLeast(0.0).roundToInt()}/${goalGrams.coerceAtLeast(0.0).roundToInt()}g",
            style = PulseTheme.metricTypography.metricLabel.copy(color = color),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StepsDistanceCard(
    content: DashboardContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.steps
    val (distVal, distUnit) = DashboardFormatters.formatDistanceCompact(
        content.todayDistanceMeters,
        content.unitSystem,
    )
    val pct = (content.stepsProgress * 100f).roundToInt()

    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Steps & Distance",
            icon = Icons.AutoMirrored.Outlined.DirectionsRun,
            accentColor = accent,
            trailingText = "$pct%",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
        ) {
            MetricReadout(
                label = "Today's Steps",
                value = DashboardFormatters.formatSteps(content.todaySteps),
                accentColor = accent,
                supportingText = "Goal ${DashboardFormatters.formatSteps(content.profile.dailyStepGoal)}",
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "Distance",
                value = distVal,
                unit = distUnit,
                accentColor = accent,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                supportingText = "Stride ${DashboardFormatters.formatStride(content.adaptiveStrideCm, content.unitSystem)}",
                showAccentDot = false,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        LinearProgressIndicator(
            progress = { content.stepsProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = accent,
            trackColor = accent.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HydrationProgressCard(
    content: DashboardContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.hydration
    val breakdown = content.hydrationBreakdown
    val pct = (breakdown.progressFraction * 100f).roundToInt()

    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Hydration Progress",
            icon = Icons.Outlined.WaterDrop,
            accentColor = accent,
            trailingText = "$pct%",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        MetricReadout(
            label = "Effective Intake",
            value = DashboardFormatters.formatVolume(breakdown.consumedEffectiveMl, content.unitSystem),
            accentColor = accent,
            supportingText = "${DashboardFormatters.formatVolume(breakdown.remainingMl, content.unitSystem)} remaining of ${
                DashboardFormatters.formatVolume(breakdown.totalGoalMl, content.unitSystem)
            }",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        LinearProgressIndicator(
            progress = { breakdown.progressFraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = accent,
            trackColor = accent.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            StatusPill(
                text = "Base ${DashboardFormatters.formatVolumeShort(breakdown.baseGoalMl, content.unitSystem)}",
                color = accent,
            )
            if (breakdown.activityBonusMl > 0) {
                StatusPill(
                    text = "+${DashboardFormatters.formatVolumeShort(breakdown.activityBonusMl, content.unitSystem)} exertion",
                    color = PulseTheme.colors.calories,
                )
            }
            if (breakdown.altitudeBonusMl > 0) {
                StatusPill(
                    text = "+${DashboardFormatters.formatVolumeShort(breakdown.altitudeBonusMl, content.unitSystem)} climb",
                    color = PulseTheme.colors.elevation,
                )
            }
        }
    }
}

@Composable
fun ElevationGainCard(
    content: DashboardContent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.elevation
    val (todayVal, unit) = DashboardFormatters.formatElevationCompact(
        content.todayElevationGainMeters,
        content.unitSystem,
    )
    val (weekVal, _) = DashboardFormatters.formatElevationCompact(
        content.weekElevationGainMeters,
        content.unitSystem,
    )

    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Elevation Gain",
            icon = Icons.Outlined.Terrain,
            accentColor = accent,
            trailingText = "BARO / GPS",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
        ) {
            MetricReadout(
                label = "Today's Climb",
                value = todayVal,
                unit = unit,
                accentColor = accent,
                modifier = Modifier.weight(1f),
            )
            MetricReadout(
                label = "7-Day Total",
                value = weekVal,
                unit = unit,
                accentColor = accent,
                valueStyle = PulseTheme.metricTypography.metricTitle,
                showAccentDot = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun RecentWorkoutCard(
    session: TrackingSession?,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.calories
    PulseCard(onClick = onClick, modifier = modifier) {
        CardHeaderRow(
            title = "Recent Workout",
            icon = Icons.AutoMirrored.Outlined.DirectionsRun,
            accentColor = accent,
            trailingText = session?.activityType?.displayName?.uppercase() ?: "READY",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (session == null) {
            Text(
                text = "No workouts recorded yet. Tap to launch GPS & step tracking.",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTheme.colors.mutedText,
            )
        } else {
            val (distVal, distUnit) = DashboardFormatters.formatDistanceCompact(
                session.distanceMeters,
                unitSystem,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
            ) {
                MetricReadout(
                    label = "Distance",
                    value = distVal,
                    unit = distUnit,
                    accentColor = accent,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = DashboardFormatters.formatDuration(session.activeDurationMs),
                    modifier = Modifier.weight(1f),
                )
                MetricReadout(
                    label = "Avg Pace",
                    value = DashboardFormatters.formatPace(session.averagePaceSecPerKm, unitSystem),
                    accentColor = PulseTheme.colors.steps,
                    valueStyle = PulseTheme.metricTypography.metricTitle,
                    supportingText = "${DashboardFormatters.formatKcal(session.activeCaloriesKcal)} kcal · +${
                        DashboardFormatters.formatElevation(session.elevationGainMeters, unitSystem)
                    }",
                    showAccentDot = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun PersonalRecordsCard(
    summary: PersonalRecordsSummary,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val pr = summary.records
    val (distVal, distUnit) = DashboardFormatters.formatDistanceCompact(
        pr.longestDistanceMeters,
        unitSystem,
    )
    val (elevVal, elevUnit) = DashboardFormatters.formatElevationCompact(
        pr.highestElevationGainMeters,
        unitSystem,
    )

    PulseCard(modifier = modifier) {
        CardHeaderRow(
            title = "Personal Records",
            icon = Icons.Outlined.EmojiEvents,
            accentColor = PulseTheme.colors.utilityAmber,
            trailingText = "${summary.totalSessionsCompleted} SESSIONS",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                PrTile(
                    label = "Longest Distance",
                    value = "$distVal $distUnit",
                    accentColor = PulseTheme.colors.calories,
                    modifier = Modifier.weight(1f),
                )
                PrTile(
                    label = "Highest Climb",
                    value = "$elevVal $elevUnit",
                    accentColor = PulseTheme.colors.elevation,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                PrTile(
                    label = "Fastest Pace",
                    value = DashboardFormatters.formatPace(pr.fastestPaceSecPerKm, unitSystem),
                    accentColor = PulseTheme.colors.steps,
                    modifier = Modifier.weight(1f),
                )
                PrTile(
                    label = "Most Steps",
                    value = DashboardFormatters.formatSteps(pr.mostStepsInSession),
                    accentColor = PulseTheme.colors.steps,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                PrTile(
                    label = "Hydration Streak",
                    value = "${pr.longestHydrationStreakDays} d",
                    accentColor = PulseTheme.colors.hydration,
                    modifier = Modifier.weight(1f),
                )
                PrTile(
                    label = "Step Streak",
                    value = "${summary.longestStepStreakDays} d",
                    accentColor = PulseTheme.colors.utilityViolet,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PrTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PulseTheme.colors.elevatedSurface)
            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(PulseSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        Text(
            text = label,
            style = PulseTheme.metricTypography.metricLabel,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = PulseTheme.metricTypography.metricTitle,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickUtilityLauncherCard(
    pinnedUtilityCount: Int,
    onNavigateToUtility: () -> Unit,
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = PulseTheme.colors.utilityViolet
    PulseCard(onClick = onNavigateToUtility, modifier = modifier) {
        CardHeaderRow(
            title = "Quick Utility Launcher",
            icon = Icons.Outlined.Timer,
            accentColor = accent,
            trailingText = "$pinnedUtilityCount PINNED",
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        Text(
            text = "Jump directly into HIIT timers, lap stopwatches, habit counters, or live telemetry.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Button(
                onClick = onNavigateToUtility,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(PulseSpacing.xs))
                Text("Utility Studio", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onNavigateToTracking,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Start Run", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onNavigateToHydration,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Log Drink", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeDashboardSheet(
    cards: ImmutableList<DashboardCardConfig>,
    onToggleVisibility: (DashboardCardType, Boolean) -> Unit,
    onMoveUp: (DashboardCardType) -> Unit,
    onMoveDown: (DashboardCardType) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PulseTheme.colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PulseSpacing.md)
                .padding(bottom = PulseSpacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Dashboard",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Toggle card visibility or reorder your daily grid.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTheme.colors.mutedText,
                    )
                }
                TextButton(
                    onClick = onResetDefaults,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                    Text("Reset")
                }
            }

            Spacer(modifier = Modifier.height(PulseSpacing.sm))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                itemsIndexed(
                    items = cards,
                    key = { _, item -> item.type.name },
                    contentType = { _, _ -> "customize_card_row" },
                ) { index, config ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PulseTheme.colors.elevatedSurface)
                            .border(1.dp, PulseTheme.colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = PulseSpacing.sm, vertical = PulseSpacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = config.type.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(
                            onClick = { onMoveUp(config.type) },
                            enabled = index > 0,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = "Move ${config.type.displayName} up",
                            )
                        }
                        IconButton(
                            onClick = { onMoveDown(config.type) },
                            enabled = index < cards.lastIndex,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDownward,
                                contentDescription = "Move ${config.type.displayName} down",
                            )
                        }
                        Switch(
                            checked = config.visible,
                            onCheckedChange = { checked -> onToggleVisibility(config.type, checked) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(PulseSpacing.md))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Done")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardHeaderRow(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    trailingText: String? = null,
) {
    val fontScale = LocalDensity.current.fontScale
    if (fontScale >= 1.3f && !trailingText.isNullOrBlank()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(text = trailingText, color = accentColor)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!trailingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(PulseSpacing.xs))
                StatusPill(text = trailingText, color = accentColor)
            }
        }
    }
}

@Composable
internal fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = PulseSpacing.xs, vertical = PulseSpacing.xxs),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
