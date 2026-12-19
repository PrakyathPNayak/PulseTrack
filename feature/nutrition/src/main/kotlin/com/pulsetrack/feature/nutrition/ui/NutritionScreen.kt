package com.pulsetrack.feature.nutrition.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.component.PulseCard
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.component.TelemetryRing
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.CalorieGoalBreakdown
import com.pulsetrack.core.model.MealType
import com.pulsetrack.core.model.NutritionLog
import com.pulsetrack.core.model.UiState
import com.pulsetrack.feature.nutrition.MealSectionUiModel
import com.pulsetrack.feature.nutrition.NutritionAction
import com.pulsetrack.feature.nutrition.NutritionContentState
import com.pulsetrack.feature.nutrition.NutritionFormatters
import kotlin.math.abs

@Composable
fun NutritionScreen(
    uiState: UiState<NutritionContentState>,
    onAction: (NutritionAction) -> Unit,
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
                    PulseLoadingState(message = "Calculating calorie balance...")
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
                        title = "Nutrition unavailable",
                        message = uiState.message,
                        onRetry = if (uiState.retryable) {
                            { onAction(NutritionAction.Retry) }
                        } else {
                            null
                        },
                    )
                }
            }

            is UiState.Success -> {
                NutritionSuccessContent(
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
private fun NutritionSuccessContent(
    state: NutritionContentState,
    onAction: (NutritionAction) -> Unit,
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
        item(key = "header", contentType = "nutrition_header") {
            NutritionTopBar(
                dateLabel = state.dateLabel,
                isToday = state.isToday,
                onPreviousDay = { onAction(NutritionAction.PreviousDay) },
                onNextDay = { onAction(NutritionAction.NextDay) },
                onGoToToday = { onAction(NutritionAction.GoToToday) },
                onOpenSearch = { onAction(NutritionAction.OpenSearch(null)) },
                onOpenSettings = { onAction(NutritionAction.OpenSettings) },
            )
        }

        item(key = "calorie_hero", contentType = "calorie_hero") {
            CalorieBalanceHeroCard(
                breakdown = state.breakdown,
                largeFontMode = largeFontMode,
                onOpenSettings = { onAction(NutritionAction.OpenSettings) },
            )
        }

        item(key = "macros_card", contentType = "macros_card") {
            MacrosAndMicrosCard(
                breakdown = state.breakdown,
                largeFontMode = largeFontMode,
            )
        }

        item(key = "quick_actions", contentType = "quick_actions") {
            QuickActionsStrip(
                largeFontMode = largeFontMode,
                onSearchFood = { onAction(NutritionAction.OpenSearch(null)) },
                onLookupId = { onAction(NutritionAction.OpenIdLookup) },
                onQuickAdd = { onAction(NutritionAction.OpenQuickAdd(MealType.SNACKS)) },
                onCustomFood = { onAction(NutritionAction.OpenCustomFood(MealType.SNACKS)) },
            )
        }

        if (shouldShowApiBanner(state.apiStatus)) {
            item(key = "api_banner", contentType = "api_banner") {
                FatSecretStatusBanner(
                    status = state.apiStatus,
                    onCopyIp = { ip -> onAction(NutritionAction.IpCopied(ip)) },
                    onOpenSettings = { onAction(NutritionAction.OpenSettings) },
                    onRetry = { onAction(NutritionAction.RetryApiConnection) },
                )
            }
        }

        items(
            items = state.mealSections,
            key = { "meal_${it.mealType.name}" },
            contentType = { "meal_section" },
        ) { section ->
            MealSectionCard(
                section = section,
                onAddToMeal = { onAction(NutritionAction.OpenSearch(section.mealType)) },
                onEditLog = { log -> onAction(NutritionAction.OpenEditLog(log)) },
                onDeleteLog = { log -> onAction(NutritionAction.DeleteLog(log)) },
            )
        }

        item(key = "weekly_trend", contentType = "weekly_trend") {
            NutritionWeeklyTrendChart(
                summaries = state.weeklySummaries,
                targetKcal = state.breakdown.totalGoalKcal,
                weeklyAverageKcal = state.weeklyAverageKcal,
                selectedEpochDay = state.selectedEpochDay,
            )
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(PulseSpacing.md))
        }
    }

    state.quickAddSheet?.let { sheet ->
        QuickAddBottomSheet(
            state = sheet,
            onUpdate = { onAction(NutritionAction.UpdateQuickAdd(it)) },
            onDismiss = { onAction(NutritionAction.DismissQuickAdd) },
            onSubmit = { onAction(NutritionAction.SubmitQuickAdd) },
        )
    }

    state.customFoodSheet?.let { sheet ->
        CustomFoodBottomSheet(
            state = sheet,
            onUpdate = { onAction(NutritionAction.UpdateCustomFood(it)) },
            onDismiss = { onAction(NutritionAction.DismissCustomFood) },
            onSubmit = { onAction(NutritionAction.SubmitCustomFood) },
        )
    }

    state.editingLogSheet?.let { sheet ->
        EditNutritionLogBottomSheet(
            state = sheet,
            onUpdate = { text, meal -> onAction(NutritionAction.UpdateEditLog(text, meal)) },
            onDismiss = { onAction(NutritionAction.DismissEditLog) },
            onSubmit = { onAction(NutritionAction.SubmitEditLog) },
        )
    }

    state.foodDetailSheet?.let { sheet ->
        FoodDetailBottomSheet(
            state = sheet,
            onDismiss = { onAction(NutritionAction.DismissFoodDetail) },
            onSelectServing = { onAction(NutritionAction.SelectFoodDetailServing(it)) },
            onQuantityTextChange = { onAction(NutritionAction.UpdateFoodDetailQuantity(it)) },
            onStepQuantity = { onAction(NutritionAction.StepFoodDetailQuantity(it)) },
            onSelectMeal = { onAction(NutritionAction.SelectFoodDetailMeal(it)) },
            onToggleFavorite = { onAction(NutritionAction.ToggleFoodDetailFavorite) },
            onConfirmLog = { onAction(NutritionAction.ConfirmLogFoodDetail) },
        )
    }

    state.idLookupDialog?.let { dialog ->
        IdLookupDialog(
            state = dialog,
            onTextChange = { onAction(NutritionAction.UpdateIdLookupText(it)) },
            onDismiss = { onAction(NutritionAction.DismissIdLookup) },
            onSubmit = { onAction(NutritionAction.SubmitIdLookup) },
        )
    }

    state.settingsSheet?.let { sheet ->
        NutritionSettingsBottomSheet(
            state = sheet,
            onUpdate = { onAction(NutritionAction.UpdateSettings(it)) },
            onDismiss = { onAction(NutritionAction.DismissSettings) },
            onSubmit = { onAction(NutritionAction.SubmitSettings) },
        )
    }
}

private fun shouldShowApiBanner(status: com.pulsetrack.feature.nutrition.data.FatSecretApiStatus): Boolean =
    status is com.pulsetrack.feature.nutrition.data.FatSecretApiStatus.IpNotAllowlisted ||
        status is com.pulsetrack.feature.nutrition.data.FatSecretApiStatus.InvalidCredentials ||
        status is com.pulsetrack.feature.nutrition.data.FatSecretApiStatus.Offline ||
        status is com.pulsetrack.feature.nutrition.data.FatSecretApiStatus.RateLimited

@Composable
private fun NutritionTopBar(
    dateLabel: String,
    isToday: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onGoToToday: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Nutrition",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search foods",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Nutrition & FatSecret settings",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Compact date selector bar
        Surface(
            color = PulseTheme.colors.cardSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPreviousDay,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = "Previous day",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = !isToday, onClick = onGoToToday)
                        .padding(vertical = 8.dp),
                )
                IconButton(
                    onClick = onNextDay,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Next day",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalorieBalanceHeroCard(
    breakdown: CalorieGoalBreakdown,
    largeFontMode: Boolean,
    onOpenSettings: () -> Unit,
) {
    val remaining = breakdown.remainingKcal
    val isOver = remaining < 0.0
    val ringColor = if (isOver) PulseTheme.colors.utilityAmber else PulseTheme.colors.calories
    val modeLabel = buildString {
        append(breakdown.goalMode.displayName)
        if (breakdown.customDailyGoalOverride != null) {
            append(" · Custom")
        } else if (breakdown.targetAdjustmentKcal != 0) {
            append(" ")
            append(NutritionFormatters.formatSignedKcal(breakdown.targetAdjustmentKcal))
        }
    }

    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Energy Balance",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onOpenSettings,
                color = PulseTheme.colors.calories.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, PulseTheme.colors.calories.copy(alpha = 0.35f)),
            ) {
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = PulseTheme.colors.calories,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (largeFontMode) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
            ) {
                TelemetryRing(
                    progress = breakdown.progressFraction.coerceIn(0f, 1f),
                    color = ringColor,
                    centerValue = NutritionFormatters.formatKcal(abs(remaining)),
                    centerLabel = if (isOver) "over kcal" else "left kcal",
                    size = 112.dp,
                    strokeWidth = 10.dp,
                )
                CalorieStatRow(breakdown = breakdown, isOver = isOver)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md),
            ) {
                TelemetryRing(
                    progress = breakdown.progressFraction.coerceIn(0f, 1f),
                    color = ringColor,
                    centerValue = NutritionFormatters.formatKcal(abs(remaining)),
                    centerLabel = if (isOver) "over kcal" else "left kcal",
                    size = 116.dp,
                    strokeWidth = 10.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    HeroMetricLine(
                        label = "Budget",
                        value = NutritionFormatters.formatKcalWithUnit(breakdown.totalGoalKcal),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                    )
                    HeroMetricLine(
                        label = "Eaten",
                        value = NutritionFormatters.formatKcalWithUnit(breakdown.consumedKcal),
                        valueColor = PulseTheme.colors.calories,
                    )
                    HeroMetricLine(
                        label = "Burned",
                        value = "+${NutritionFormatters.formatKcalWithUnit(breakdown.activeCaloriesBurned)}",
                        valueColor = PulseTheme.colors.steps,
                    )
                    HeroMetricLine(
                        label = "Base TDEE",
                        value = NutritionFormatters.formatKcalWithUnit(breakdown.tdeeKcal),
                        valueColor = PulseTheme.colors.mutedText,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalorieStatRow(
    breakdown: CalorieGoalBreakdown,
    isOver: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        CompactStatColumn("Budget", NutritionFormatters.formatKcal(breakdown.totalGoalKcal), MaterialTheme.colorScheme.onSurface)
        CompactStatColumn("Eaten", NutritionFormatters.formatKcal(breakdown.consumedKcal), if (isOver) PulseTheme.colors.utilityAmber else PulseTheme.colors.calories)
        CompactStatColumn("Burned", "+${NutritionFormatters.formatKcal(breakdown.activeCaloriesBurned)}", PulseTheme.colors.steps)
    }
}

@Composable
private fun CompactStatColumn(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = PulseTheme.metricTypography.metricTitle,
            color = color,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroMetricLine(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.mutedText,
            maxLines = 1,
        )
        Text(
            text = value,
            style = PulseTheme.metricTypography.metricLabel.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun MacrosAndMicrosCard(
    breakdown: CalorieGoalBreakdown,
    largeFontMode: Boolean,
) {
    PulseCard {
        Text(
            text = "Macros & Micros",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        MacroProgressBar(
            label = "Protein",
            consumedGrams = breakdown.consumedProteinGrams,
            goalGrams = breakdown.proteinGoalGrams,
            color = PulseTheme.colors.hydration,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        MacroProgressBar(
            label = "Carbs",
            consumedGrams = breakdown.consumedCarbsGrams,
            goalGrams = breakdown.carbsGoalGrams,
            color = PulseTheme.colors.utilityAmber,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.xs))
        MacroProgressBar(
            label = "Fat",
            consumedGrams = breakdown.consumedFatGrams,
            goalGrams = breakdown.fatGoalGrams,
            color = PulseTheme.colors.utilityViolet,
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        MicroSummaryChips(
            fiberGrams = breakdown.consumedFiberGrams,
            sugarGrams = breakdown.consumedSugarGrams,
            sodiumMg = breakdown.consumedSodiumMg,
            potassiumMg = breakdown.consumedPotassiumMg,
            largeFontMode = largeFontMode,
        )
    }
}

@Composable
private fun QuickActionsStrip(
    largeFontMode: Boolean,
    onSearchFood: () -> Unit,
    onLookupId: () -> Unit,
    onQuickAdd: () -> Unit,
    onCustomFood: () -> Unit,
) {
    if (largeFontMode) {
        Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                QuickActionTile("Search Food", Icons.Outlined.Search, PulseTheme.colors.calories, onSearchFood, Modifier.weight(1f))
                QuickActionTile("Lookup ID", Icons.Outlined.Tag, PulseTheme.colors.hydration, onLookupId, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                QuickActionTile("Quick Add", Icons.Outlined.Bolt, PulseTheme.colors.utilityAmber, onQuickAdd, Modifier.weight(1f))
                QuickActionTile("Custom Food", Icons.Outlined.AddCircleOutline, PulseTheme.colors.utilityViolet, onCustomFood, Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
        ) {
            QuickActionTile("Search", Icons.Outlined.Search, PulseTheme.colors.calories, onSearchFood, Modifier.weight(1f))
            QuickActionTile("Lookup ID", Icons.Outlined.Tag, PulseTheme.colors.hydration, onLookupId, Modifier.weight(1f))
            QuickActionTile("Quick Add", Icons.Outlined.Bolt, PulseTheme.colors.utilityAmber, onQuickAdd, Modifier.weight(1f))
            QuickActionTile("Custom", Icons.Outlined.AddCircleOutline, PulseTheme.colors.utilityViolet, onCustomFood, Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 60.dp),
        color = PulseTheme.colors.cardSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PulseTheme.colors.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MealSectionCard(
    section: MealSectionUiModel,
    onAddToMeal: () -> Unit,
    onEditLog: (NutritionLog) -> Unit,
    onDeleteLog: (NutritionLog) -> Unit,
) {
    PulseCard(contentPadding = PaddingValues(PulseSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = section.mealType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = NutritionFormatters.formatKcalWithUnit(section.totalCaloriesKcal),
                        style = PulseTheme.metricTypography.metricLabel.copy(fontWeight = FontWeight.SemiBold),
                        color = if (section.totalCaloriesKcal > 0.0) {
                            PulseTheme.colors.calories
                        } else {
                            PulseTheme.colors.mutedText
                        },
                        maxLines = 1,
                    )
                }
                if (section.logs.isNotEmpty()) {
                    Text(
                        text = "P ${NutritionFormatters.formatGrams(section.proteinGrams, false)} · C ${NutritionFormatters.formatGrams(section.carbsGrams, false)} · F ${NutritionFormatters.formatGrams(section.fatGrams, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseTheme.colors.mutedText,
                        maxLines = 1,
                    )
                }
            }
            IconButton(
                onClick = onAddToMeal,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Add food to ${section.mealType.displayName}" },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = PulseTheme.colors.calories,
                )
            }
        }

        if (section.logs.isEmpty()) {
            Text(
                text = "Nothing logged yet — tap + to add food.",
                style = MaterialTheme.typography.bodySmall,
                color = PulseTheme.colors.mutedText,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            section.logs.forEachIndexed { index, log ->
                if (index > 0) {
                    HorizontalDivider(
                        color = PulseTheme.colors.cardBorder.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                NutritionLogRow(
                    log = log,
                    onClick = { onEditLog(log) },
                    onDelete = { onDeleteLog(log) },
                )
            }
        }
    }
}

@Composable
private fun NutritionLogRow(
    log: NutritionLog,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = log.foodName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val servingText = if (abs(log.servingsCount - 1.0) > 0.01) {
                "${NutritionFormatters.formatMultiplier(log.servingsCount)} ${log.servingDescription}"
            } else {
                log.servingDescription
            }
            Text(
                text = "$servingText · P ${NutritionFormatters.formatGrams(log.nutrition.proteinGrams, false)} · C ${NutritionFormatters.formatGrams(log.nutrition.carbsGrams, false)} · F ${NutritionFormatters.formatGrams(log.nutrition.fatGrams, false)}",
                style = MaterialTheme.typography.labelSmall,
                color = PulseTheme.colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = NutritionFormatters.formatKcal(log.nutrition.caloriesKcal),
            style = PulseTheme.metricTypography.metricLabel.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(2.dp))
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Delete ${log.foodName}" },
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = PulseTheme.colors.mutedText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
