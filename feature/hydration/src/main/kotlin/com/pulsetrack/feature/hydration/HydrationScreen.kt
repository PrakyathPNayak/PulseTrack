package com.pulsetrack.feature.hydration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.biometrics.HydrationCalculator
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.SectionHeader
import com.pulsetrack.core.designsystem.component.TelemetryRing
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.DrinkType
import com.pulsetrack.core.model.HydrationGoalBreakdown
import com.pulsetrack.core.model.HydrationLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.core.model.UnitSystem
import com.pulsetrack.core.model.VesselPreset
import kotlin.math.roundToInt

@Composable
fun HydrationScreen(
    uiState: UiState<HydrationContentState>,
    onAction: (HydrationAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when (uiState) {
            UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    PulseLoadingState(message = "Calculating live hydration goal...")
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(PulseSpacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    PulseErrorState(
                        title = "Hydration unavailable",
                        message = uiState.message,
                        onRetry = if (uiState.retryable) {
                            { onAction(HydrationAction.Retry) }
                        } else {
                            null
                        },
                    )
                }
            }

            is UiState.Success -> {
                HydrationSuccessContent(
                    state = uiState.data,
                    onAction = onAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun HydrationSuccessContent(
    state: HydrationContentState,
    onAction: (HydrationAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeFontMode = LocalDensity.current.fontScale >= 1.3f

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = PulseSpacing.md,
            vertical = PulseSpacing.sm,
        ),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        item(key = "header", contentType = "hydration_header") {
            HydrationHeader(
                largeFontMode = largeFontMode,
                onOpenCustomLog = { onAction(HydrationAction.OpenCustomLog) },
            )
        }

        item(key = "hero_goal", contentType = "hydration_goal_card") {
            DynamicGoalHeroCard(
                breakdown = state.breakdown,
                unitSystem = state.unitSystem,
                activeCaloriesKcal = state.activeCaloriesKcal,
                elevationGainMeters = state.elevationGainMeters,
                largeFontMode = largeFontMode,
            )
        }

        item(key = "vessels_header", contentType = "section_header") {
            SectionHeader(
                title = "Quick-Log Vessels",
                subtitle = if (state.overrideDrinkType == null) {
                    "One tap logs vessel default drink type"
                } else {
                    "Override active: ${state.overrideDrinkType.displayName} (${HydrationFormatters.formatMultiplier(state.overrideDrinkType)})"
                },
                actionLabel = "+ Vessel",
                onActionClick = { onAction(HydrationAction.OpenAddVessel) },
            )
        }

        item(key = "drink_type_selector", contentType = "drink_type_selector") {
            DrinkTypeMultiplierStrip(
                selectedOverride = state.overrideDrinkType,
                onToggleDrinkType = { onAction(HydrationAction.ToggleDrinkTypeOverride(it)) },
            )
        }

        item(key = "vessels_grid", contentType = "vessels_grid") {
            VesselQuickLogGrid(
                vessels = state.vessels,
                overrideDrinkType = state.overrideDrinkType,
                unitSystem = state.unitSystem,
                largeFontMode = largeFontMode,
                onQuickLog = { onAction(HydrationAction.QuickLogVessel(it)) },
                onEditVessel = { onAction(HydrationAction.OpenEditVessel(it)) },
                onAddVessel = { onAction(HydrationAction.OpenAddVessel) },
                onOpenCustomLog = { onAction(HydrationAction.OpenCustomLog) },
            )
        }

        item(key = "reminders_card", contentType = "reminders_card") {
            SmartRemindersCard(
                enabled = state.reminderEnabled,
                intervalMinutes = state.reminderIntervalMinutes,
                onToggleEnabled = { onAction(HydrationAction.ToggleReminders(it)) },
                onSelectInterval = { onAction(HydrationAction.SelectReminderInterval(it)) },
            )
        }

        item(key = "logs_header", contentType = "section_header") {
            val totalFormatted = HydrationFormatters.formatVolume(
                ml = state.breakdown.consumedEffectiveMl,
                unitSystem = state.unitSystem,
            )
            SectionHeader(
                title = "Today's Intake",
                subtitle = "${state.todayLogs.size} logs · $totalFormatted net",
            )
        }

        if (state.todayLogs.isEmpty()) {
            item(key = "logs_empty", contentType = "empty_logs") {
                PulseEmptyState(
                    title = "No drinks logged yet",
                    description = "Tap a vessel above or log a custom drink to track net hydration.",
                    icon = Icons.Outlined.WaterDrop,
                    actionLabel = "Log Custom Amount",
                    onAction = { onAction(HydrationAction.OpenCustomLog) },
                )
            }
        } else {
            items(
                items = state.todayLogs,
                key = { it.id },
                contentType = { "hydration_log_row" },
            ) { log ->
                HydrationLogRow(
                    log = log,
                    unitSystem = state.unitSystem,
                    onDelete = { onAction(HydrationAction.DeleteLog(log)) },
                )
            }
        }
    }

    state.vesselEditor?.let { editorState ->
        VesselEditorBottomSheet(
            state = editorState,
            unitSystem = state.unitSystem,
            onAction = onAction,
        )
    }

    state.customLogModal?.let { customState ->
        CustomLogBottomSheet(
            state = customState,
            unitSystem = state.unitSystem,
            onAction = onAction,
        )
    }
}

@Composable
private fun HydrationHeader(
    largeFontMode: Boolean,
    onOpenCustomLog: () -> Unit,
) {
    val colors = PulseTheme.colors
    if (largeFontMode) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            Text(
                text = "Hydration",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Dynamic target from biometrics, calories & climb",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText,
            )
            OutlinedButton(
                onClick = onOpenCustomLog,
                border = BorderStroke(1.dp, colors.hydration.copy(alpha = 0.6f)),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = colors.hydration,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(PulseSpacing.xxs))
                Text(
                    text = "Custom Log",
                    color = colors.hydration,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Hydration",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Dynamic target from biometrics & exertion",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            OutlinedButton(
                onClick = onOpenCustomLog,
                border = BorderStroke(1.dp, colors.hydration.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = colors.hydration,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Custom",
                    color = colors.hydration,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DynamicGoalHeroCard(
    breakdown: HydrationGoalBreakdown,
    unitSystem: UnitSystem,
    activeCaloriesKcal: Double,
    elevationGainMeters: Double,
    largeFontMode: Boolean,
) {
    val colors = PulseTheme.colors
    val percent = remember(breakdown.consumedEffectiveMl, breakdown.totalGoalMl) {
        if (breakdown.totalGoalMl <= 0) {
            0
        } else {
            ((breakdown.consumedEffectiveMl.toFloat() / breakdown.totalGoalMl.toFloat()) * 100f)
                .roundToInt()
                .coerceAtLeast(0)
        }
    }
    val consumedText = HydrationFormatters.formatVolume(breakdown.consumedEffectiveMl, unitSystem)
    val targetText = HydrationFormatters.formatVolume(breakdown.totalGoalMl, unitSystem)
    val remainingText = if (breakdown.remainingMl == 0) {
        "Daily target reached"
    } else {
        "${HydrationFormatters.formatVolume(breakdown.remainingMl, unitSystem)} remaining"
    }
    val rawDiffers = breakdown.consumedRawMl != breakdown.consumedEffectiveMl

    PulseCard(
        borderColor = colors.hydration.copy(alpha = 0.35f),
    ) {
        if (largeFontMode) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                TelemetryRing(
                    progress = breakdown.progressFraction,
                    color = colors.hydration,
                    centerValue = "$percent%",
                    centerLabel = "net goal",
                    size = 112.dp,
                    strokeWidth = 11.dp,
                )
                HeroReadoutText(
                    consumedText = consumedText,
                    targetText = targetText,
                    remainingText = remainingText,
                    goalMet = breakdown.remainingMl == 0,
                    rawText = if (rawDiffers) {
                        "Raw logged: ${HydrationFormatters.formatVolume(breakdown.consumedRawMl, unitSystem)}"
                    } else {
                        null
                    },
                    centered = true,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TelemetryRing(
                    progress = breakdown.progressFraction,
                    color = colors.hydration,
                    centerValue = "$percent%",
                    centerLabel = "net goal",
                    size = 108.dp,
                    strokeWidth = 10.dp,
                )
                HeroReadoutText(
                    consumedText = consumedText,
                    targetText = targetText,
                    remainingText = remainingText,
                    goalMet = breakdown.remainingMl == 0,
                    rawText = if (rawDiffers) {
                        "Raw: ${HydrationFormatters.formatVolume(breakdown.consumedRawMl, unitSystem)}"
                    } else {
                        null
                    },
                    centered = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)
        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        Text(
            text = "DYNAMIC TARGET BREAKDOWN",
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedText,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))

        val baseValue = HydrationFormatters.formatVolume(breakdown.baseGoalMl, unitSystem)
        val activityValue = HydrationFormatters.formatSignedBonus(breakdown.activityBonusMl, unitSystem)
        val elevationValue = HydrationFormatters.formatSignedBonus(breakdown.altitudeBonusMl, unitSystem)
        val liveTargetValue = HydrationFormatters.formatVolume(breakdown.totalGoalMl, unitSystem)
        val kcalDetail = "${activeCaloriesKcal.roundToInt()} kcal · +1 ml/kcal"
        val climbDetail = "${elevationGainMeters.roundToInt()} m · +2 ml/m"

        if (largeFontMode) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                BreakdownRowItem(
                    label = "Base Goal",
                    detail = "Body weight & profile",
                    value = baseValue,
                    accentColor = colors.mutedText,
                )
                BreakdownRowItem(
                    label = "Activity Bonus",
                    detail = kcalDetail,
                    value = activityValue,
                    accentColor = colors.calories,
                )
                BreakdownRowItem(
                    label = "Elevation Bonus",
                    detail = climbDetail,
                    value = elevationValue,
                    accentColor = colors.elevation,
                )
                BreakdownRowItem(
                    label = "Live Target",
                    detail = "Base + Activity + Climb",
                    value = liveTargetValue,
                    accentColor = colors.hydration,
                    highlighted = true,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    BreakdownChipTile(
                        label = "Base Goal",
                        detail = "Profile baseline",
                        value = baseValue,
                        accentColor = colors.mutedText,
                        modifier = Modifier.weight(1f),
                    )
                    BreakdownChipTile(
                        label = "Activity Bonus",
                        detail = kcalDetail,
                        value = activityValue,
                        accentColor = colors.calories,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    BreakdownChipTile(
                        label = "Elevation Bonus",
                        detail = climbDetail,
                        value = elevationValue,
                        accentColor = colors.elevation,
                        modifier = Modifier.weight(1f),
                    )
                    BreakdownChipTile(
                        label = "Live Target",
                        detail = "Total net goal",
                        value = liveTargetValue,
                        accentColor = colors.hydration,
                        highlighted = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroReadoutText(
    consumedText: String,
    targetText: String,
    remainingText: String,
    goalMet: Boolean,
    rawText: String?,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = PulseTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.hydration),
            )
            Text(
                text = "NET HYDRATION",
                style = PulseTheme.metricTypography.metricLabel,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = consumedText,
            style = PulseTheme.metricTypography.metricDisplayMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "of $targetText target",
            style = PulseTheme.metricTypography.metricLabel,
            color = colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            color = if (goalMet) colors.elevation.copy(alpha = 0.16f) else colors.hydration.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                text = remainingText,
                style = MaterialTheme.typography.labelSmall,
                color = if (goalMet) colors.elevation else colors.hydration,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (!rawText.isNullOrBlank()) {
            Text(
                text = rawText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BreakdownChipTile(
    label: String,
    detail: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = PulseTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) colors.hydration.copy(alpha = 0.12f) else colors.elevatedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) colors.hydration.copy(alpha = 0.45f) else colors.cardBorder,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlighted) colors.hydration else colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) colors.hydration else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BreakdownRowItem(
    label: String,
    detail: String,
    value: String,
    accentColor: Color,
    highlighted: Boolean = false,
) {
    val colors = PulseTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) colors.hydration.copy(alpha = 0.12f) else colors.elevatedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) colors.hydration.copy(alpha = 0.45f) else colors.cardBorder,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (highlighted) colors.hydration else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = value,
                    style = PulseTheme.metricTypography.metricTitle,
                    color = if (highlighted) colors.hydration else MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrinkTypeMultiplierStrip(
    selectedOverride: DrinkType?,
    onToggleDrinkType: (DrinkType) -> Unit,
) {
    val colors = PulseTheme.colors
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        DrinkType.entries.forEach { drinkType ->
            val selected = selectedOverride == drinkType
            FilterChip(
                selected = selected,
                onClick = { onToggleDrinkType(drinkType) },
                label = {
                    Text(
                        text = "${HydrationFormatters.formatDrinkShortLabel(drinkType)} · ${HydrationFormatters.formatMultiplier(drinkType)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.hydration.copy(alpha = 0.2f),
                    selectedLabelColor = colors.hydration,
                ),
            )
        }
    }
}

@Composable
private fun VesselQuickLogGrid(
    vessels: List<VesselPreset>,
    overrideDrinkType: DrinkType?,
    unitSystem: UnitSystem,
    largeFontMode: Boolean,
    onQuickLog: (VesselPreset) -> Unit,
    onEditVessel: (VesselPreset) -> Unit,
    onAddVessel: () -> Unit,
    onOpenCustomLog: () -> Unit,
) {
    val colors = PulseTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        if (vessels.isEmpty()) {
            PulseEmptyState(
                title = "No vessels saved",
                description = "Add your favorite bottle, glass, or mug for instant one-tap logging.",
                icon = Icons.Outlined.WaterDrop,
                actionLabel = "Add Vessel",
                onAction = onAddVessel,
            )
        } else if (largeFontMode) {
            vessels.forEach { vessel ->
                VesselQuickLogCard(
                    vessel = vessel,
                    activeDrinkType = overrideDrinkType ?: vessel.defaultDrinkType,
                    unitSystem = unitSystem,
                    onQuickLog = { onQuickLog(vessel) },
                    onEdit = { onEditVessel(vessel) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            val rows = remember(vessels) { vessels.chunked(2) }
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    pair.forEach { vessel ->
                        VesselQuickLogCard(
                            vessel = vessel,
                            activeDrinkType = overrideDrinkType ?: vessel.defaultDrinkType,
                            unitSystem = unitSystem,
                            onQuickLog = { onQuickLog(vessel) },
                            onEdit = { onEditVessel(vessel) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenCustomLog,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = colors.hydration,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            Text(
                text = "Log Custom Amount & Multiplier",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun VesselQuickLogCard(
    vessel: VesselPreset,
    activeDrinkType: DrinkType,
    unitSystem: UnitSystem,
    onQuickLog: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PulseTheme.colors
    val netMl = remember(vessel.volumeMl, activeDrinkType) {
        HydrationCalculator.calculateNetHydrationMl(vessel.volumeMl, activeDrinkType)
    }
    val rawText = HydrationFormatters.formatVolume(vessel.volumeMl, unitSystem)
    val netText = HydrationFormatters.formatVolume(netMl, unitSystem)
    val factorText = HydrationFormatters.formatMultiplier(activeDrinkType)
    val badgeColor = when {
        activeDrinkType.hydrationFactor > 1.0f -> colors.elevation
        activeDrinkType.hydrationFactor < 1.0f -> colors.utilityAmber
        else -> colors.hydration
    }

    PulseCard(
        modifier = modifier
            .heightIn(min = 96.dp)
            .semantics {
                contentDescription = "Log ${vessel.name}, $rawText, $netText net hydration"
            },
        onClick = onQuickLog,
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.hydration.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VesselIcons.resolve(vessel.iconKey),
                    contentDescription = null,
                    tint = colors.hydration,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit ${vessel.name}",
                    tint = colors.mutedText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Column(
            modifier = Modifier.padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = vessel.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = rawText,
                style = PulseTheme.metricTypography.metricTitle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "+$netText net · $factorText",
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartRemindersCard(
    enabled: Boolean,
    intervalMinutes: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectInterval: (Int) -> Unit,
) {
    val colors = PulseTheme.colors
    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.hydration.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = colors.hydration,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Smart Reminders",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (enabled) {
                            "Every $intervalMinutes min & post-workout"
                        } else {
                            "Reminders paused"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText,
                    )
                }
            }
            Spacer(modifier = Modifier.width(PulseSpacing.xs))
            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                    checkedTrackColor = colors.hydration,
                ),
            )
        }

        if (enabled) {
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.xxs),
            ) {
                HydrationReminderPolicy.supportedIntervalsMinutes.forEach { optionMinutes ->
                    val selected = intervalMinutes == optionMinutes
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectInterval(optionMinutes) },
                        label = {
                            Text(
                                text = "$optionMinutes min",
                                style = PulseTheme.metricTypography.metricLabel,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.hydration.copy(alpha = 0.2f),
                            selectedLabelColor = colors.hydration,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PulseSpacing.xxs))
            Text(
                text = "Also notifies after high-exertion workouts (>= 250 kcal or 150 m climb) when behind target.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText,
            )
        }
    }
}

@Composable
private fun HydrationLogRow(
    log: HydrationLog,
    unitSystem: UnitSystem,
    onDelete: () -> Unit,
) {
    val colors = PulseTheme.colors
    val title = log.vesselName?.takeIf { it.isNotBlank() }
        ?: HydrationFormatters.formatDrinkShortLabel(log.drinkType)
    val rawText = HydrationFormatters.formatVolume(log.amountMl, unitSystem)
    val netText = HydrationFormatters.formatVolume(log.effectiveMl, unitSystem)
    val timeText = remember(log.loggedAtEpochMs) {
        HydrationFormatters.formatTime(log.loggedAtEpochMs)
    }
    val multiplierText = HydrationFormatters.formatMultiplier(log.drinkType)
    val badgeColor = when {
        log.drinkType.hydrationFactor > 1.0f -> colors.elevation
        log.drinkType.hydrationFactor < 1.0f -> colors.utilityAmber
        else -> colors.hydration
    }

    PulseCard(
        contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = VesselIcons.resolveForDrinkType(log.drinkType),
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = multiplierText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                val volumeSummary = if (log.amountMl != log.effectiveMl) {
                    "$rawText raw · $netText net"
                } else {
                    "$netText net"
                }
                Text(
                    text = "$volumeSummary · $timeText",
                    style = PulseTheme.metricTypography.metricLabel,
                    color = colors.mutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete $title log",
                    tint = colors.mutedText,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
