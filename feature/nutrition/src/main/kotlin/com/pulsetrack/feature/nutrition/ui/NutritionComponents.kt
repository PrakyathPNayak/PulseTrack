package com.pulsetrack.feature.nutrition.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.FoodSource
import com.pulsetrack.core.model.NutritionDailySummary
import com.pulsetrack.feature.nutrition.NutritionFormatters
import com.pulsetrack.feature.nutrition.data.FatSecretApiStatus
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.max

@Composable
fun FoodSourceBadge(
    source: FoodSource,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, label) = when (source) {
        FoodSource.FATSECRET -> Triple(
            PulseTheme.colors.calories.copy(alpha = 0.14f),
            PulseTheme.colors.calories,
            "FatSecret",
        )
        FoodSource.OFFLINE_CATALOG -> Triple(
            PulseTheme.colors.utilityAmber.copy(alpha = 0.14f),
            PulseTheme.colors.utilityAmber,
            "Offline",
        )
        FoodSource.CUSTOM -> Triple(
            PulseTheme.colors.utilityViolet.copy(alpha = 0.16f),
            PulseTheme.colors.utilityViolet,
            "Custom",
        )
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FatSecretStatusBanner(
    status: FatSecretApiStatus,
    onCopyIp: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    val showBanner = status is FatSecretApiStatus.IpNotAllowlisted ||
        status is FatSecretApiStatus.InvalidCredentials ||
        status is FatSecretApiStatus.Offline ||
        status is FatSecretApiStatus.RateLimited ||
        status is FatSecretApiStatus.NotConfigured ||
        status is FatSecretApiStatus.Error
    if (!showBanner) return

    val clipboardManager = LocalClipboardManager.current
    val accent = when (status) {
        is FatSecretApiStatus.IpNotAllowlisted,
        is FatSecretApiStatus.RateLimited,
        -> PulseTheme.colors.utilityAmber
        is FatSecretApiStatus.InvalidCredentials,
        is FatSecretApiStatus.Error,
        -> MaterialTheme.colorScheme.error
        is FatSecretApiStatus.Offline,
        FatSecretApiStatus.NotConfigured,
        -> PulseTheme.colors.hydration
        else -> PulseTheme.colors.mutedText
    }
    val icon = when (status) {
        is FatSecretApiStatus.IpNotAllowlisted -> Icons.Outlined.WarningAmber
        is FatSecretApiStatus.InvalidCredentials,
        FatSecretApiStatus.NotConfigured,
        -> Icons.Outlined.Key
        is FatSecretApiStatus.Offline -> Icons.Outlined.CloudOff
        else -> Icons.Outlined.WarningAmber
    }
    val title = when (status) {
        is FatSecretApiStatus.IpNotAllowlisted -> "FatSecret IP not allowlisted"
        is FatSecretApiStatus.InvalidCredentials -> "FatSecret credentials rejected"
        is FatSecretApiStatus.RateLimited -> "FatSecret rate limit reached"
        is FatSecretApiStatus.Offline -> "FatSecret offline mode"
        FatSecretApiStatus.NotConfigured -> "FatSecret API not configured"
        is FatSecretApiStatus.Error -> "FatSecret API issue"
        else -> ""
    }
    val body = when (status) {
        is FatSecretApiStatus.IpNotAllowlisted -> {
            val ipText = status.detectedIp?.let { "IP $it is blocked by FatSecret's allowlist (code 21). " }.orEmpty()
            "${ipText}Offline catalog (60+ foods), cached items, and custom foods remain fully usable."
        }
        is FatSecretApiStatus.InvalidCredentials ->
            "${status.message} Check Client ID & Secret in Settings. Offline catalog remains active."
        is FatSecretApiStatus.RateLimited ->
            "Temporarily paused live requests. Offline catalog and cached foods work immediately."
        is FatSecretApiStatus.Offline ->
            "Showing offline catalog and cached foods. Reconnect to search FatSecret live."
        FatSecretApiStatus.NotConfigured ->
            "Using built-in offline catalog. Add FatSecret credentials or a proxy URL in Settings for live v5 lookup."
        is FatSecretApiStatus.Error ->
            "${status.message} Offline catalog and custom foods remain available."
        else -> ""
    }

    PulseCard(
        modifier = modifier,
        containerColor = accent.copy(alpha = 0.08f),
        borderColor = accent.copy(alpha = 0.4f),
        contentPadding = PaddingValues(PulseSpacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                )
                if (status is FatSecretApiStatus.IpNotAllowlisted && !status.detectedIp.isNullOrBlank()) {
                    Surface(
                        color = PulseTheme.colors.elevatedSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = status.detectedIp,
                            style = PulseTheme.metricTypography.metricLabel.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
        ) {
            if (status is FatSecretApiStatus.IpNotAllowlisted && !status.detectedIp.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(status.detectedIp))
                        onCopyIp(status.detectedIp)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Copy IP", maxLines = 1)
                }
            }

            if (onOpenSettings != null) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Settings", maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 48.dp),
                border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Retry", maxLines = 1)
            }
        }
    }
}

@Composable
fun ApiStatusPill(
    status: FatSecretApiStatus,
    modifier: Modifier = Modifier,
) {
    val (color, label) = when (status) {
        FatSecretApiStatus.Ready -> PulseTheme.colors.hydration to "FatSecret v5 Ready"
        is FatSecretApiStatus.Live -> PulseTheme.colors.elevation to "FatSecret Live"
        is FatSecretApiStatus.IpNotAllowlisted -> PulseTheme.colors.utilityAmber to
            (status.detectedIp?.let { "IP Blocked: $it" } ?: "IP Blocked")
        is FatSecretApiStatus.InvalidCredentials -> MaterialTheme.colorScheme.error to "Invalid Key"
        is FatSecretApiStatus.RateLimited -> PulseTheme.colors.utilityAmber to "Rate Limited"
        is FatSecretApiStatus.Offline -> PulseTheme.colors.hydration to "Offline Mode"
        FatSecretApiStatus.NotConfigured -> PulseTheme.colors.mutedText to "Offline Catalog"
        is FatSecretApiStatus.Error -> MaterialTheme.colorScheme.error to "API Error"
    }

    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun MacroProgressBar(
    label: String,
    consumedGrams: Double,
    goalGrams: Double,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val safeGoal = if (goalGrams > 0.0) goalGrams else 1.0
    val fraction = (consumedGrams / safeGoal).toFloat().coerceIn(0f, 1f)
    val isOver = consumedGrams > goalGrams && goalGrams > 0.0
    val barColor = if (isOver) PulseTheme.colors.calories else color

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "${NutritionFormatters.formatGrams(consumedGrams, showDecimalWhenSmall = false)} / ${NutritionFormatters.formatGrams(goalGrams, showDecimalWhenSmall = false)}",
                style = PulseTheme.metricTypography.metricLabel,
                color = if (isOver) PulseTheme.colors.calories else PulseTheme.colors.mutedText,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color.copy(alpha = 0.16f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
fun MicroSummaryChips(
    fiberGrams: Double,
    sugarGrams: Double,
    sodiumMg: Double,
    potassiumMg: Double,
    modifier: Modifier = Modifier,
    largeFontMode: Boolean = false,
) {
    val items = listOf(
        "Fiber" to NutritionFormatters.formatGrams(fiberGrams),
        "Sugar" to NutritionFormatters.formatGrams(sugarGrams),
        "Sodium" to NutritionFormatters.formatMilligrams(sodiumMg),
        "Potassium" to NutritionFormatters.formatMilligrams(potassiumMg),
    )

    if (largeFontMode) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                MicroStatTile(items[0].first, items[0].second, Modifier.weight(1f))
                MicroStatTile(items[1].first, items[1].second, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                MicroStatTile(items[2].first, items[2].second, Modifier.weight(1f))
                MicroStatTile(items[3].first, items[3].second, Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { (label, value) ->
                MicroStatTile(label, value, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MicroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = PulseTheme.colors.elevatedSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = PulseTheme.metricTypography.metricLabel.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PulseTheme.colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun NutritionWeeklyTrendChart(
    summaries: ImmutableList<NutritionDailySummary>,
    targetKcal: Double,
    weeklyAverageKcal: Double,
    selectedEpochDay: Long,
    modifier: Modifier = Modifier,
) {
    val onTargetColor = PulseTheme.colors.steps
    val overTargetColor = PulseTheme.colors.calories
    val emptyBarColor = PulseTheme.colors.cardBorder
    val targetLineColor = PulseTheme.colors.mutedText

    val maxDataKcal = summaries.maxOfOrNull { it.totalCaloriesKcal } ?: 0.0
    val scaleMax = max(maxDataKcal, targetKcal).coerceAtLeast(1000.0) * 1.12

    PulseCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "7-Day Calorie Trend",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Target ${NutritionFormatters.formatKcal(targetKcal)} kcal/day",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTheme.colors.mutedText,
                    maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (weeklyAverageKcal > 0.0) {
                        NutritionFormatters.formatKcal(weeklyAverageKcal)
                    } else {
                        "—"
                    },
                    style = PulseTheme.metricTypography.metricTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = "avg kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = PulseTheme.colors.mutedText,
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp),
        ) {
            if (summaries.isEmpty()) return@Canvas
            val count = summaries.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.56f).coerceAtLeast(12f)
            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            summaries.forEachIndexed { index, day ->
                val centerX = slotWidth * index + slotWidth / 2f
                val fraction = (day.totalCaloriesKcal / scaleMax).toFloat().coerceIn(0f, 1f)
                val barHeight = if (day.totalCaloriesKcal > 0.0) {
                    (size.height * fraction).coerceAtLeast(6.dp.toPx())
                } else {
                    4.dp.toPx()
                }
                val color = when {
                    day.totalCaloriesKcal <= 0.0 -> emptyBarColor
                    day.totalCaloriesKcal > targetKcal -> overTargetColor
                    else -> onTargetColor
                }
                val alpha = if (day.dateEpochDay == selectedEpochDay) 1f else 0.72f
                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(x = centerX - barWidth / 2f, y = size.height - barHeight),
                    size = Size(width = barWidth, height = barHeight),
                    cornerRadius = corner,
                )
            }

            val targetY = (size.height * (1f - (targetKcal / scaleMax).toFloat()))
                .coerceIn(0f, size.height)
            drawLine(
                color = targetLineColor.copy(alpha = 0.75f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            summaries.forEach { day ->
                val isSelected = day.dateEpochDay == selectedEpochDay
                Text(
                    text = NutritionFormatters.formatShortDay(day.dateEpochDay),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        PulseTheme.colors.mutedText
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
