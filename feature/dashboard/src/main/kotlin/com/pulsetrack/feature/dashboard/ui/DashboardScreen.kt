package com.pulsetrack.feature.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.pulsetrack.core.designsystem.component.PulseEmptyState
import com.pulsetrack.core.designsystem.component.PulseErrorState
import com.pulsetrack.core.designsystem.component.PulseLoadingState
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.model.DashboardCardType
import com.pulsetrack.core.model.UiState
import com.pulsetrack.feature.dashboard.model.DashboardAction
import com.pulsetrack.feature.dashboard.model.DashboardContent
import com.pulsetrack.feature.dashboard.ui.components.CaloriesSummaryCard
import com.pulsetrack.feature.dashboard.ui.components.CustomizeDashboardSheet
import com.pulsetrack.feature.dashboard.ui.components.DailyRingsHeroCard
import com.pulsetrack.feature.dashboard.ui.components.ElevationGainCard
import com.pulsetrack.feature.dashboard.ui.components.HydrationProgressCard
import com.pulsetrack.feature.dashboard.ui.components.InsightsBannerCard
import com.pulsetrack.feature.dashboard.ui.components.NutritionSummaryCard
import com.pulsetrack.feature.dashboard.ui.components.PersonalRecordsCard
import com.pulsetrack.feature.dashboard.ui.components.QuickUtilityLauncherCard
import com.pulsetrack.feature.dashboard.ui.components.RecentWorkoutCard
import com.pulsetrack.feature.dashboard.ui.components.StepsDistanceCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: UiState<DashboardContent>,
    onAction: (DashboardAction) -> Unit,
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToUtility: () -> Unit,
    onNavigateToProfile: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToNutrition: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "PulseTrack",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = { onAction(DashboardAction.OpenCustomizeSheet) }) {
                        Icon(
                            imageVector = Icons.Outlined.DashboardCustomize,
                            contentDescription = "Customize Dashboard",
                        )
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = "Profile and Settings",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state) {
                UiState.Loading -> PulseLoadingState(
                    message = "Loading daily telemetry...",
                    modifier = Modifier.fillMaxSize(),
                )

                is UiState.Error -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(PulseSpacing.md),
                ) {
                    PulseErrorState(
                        message = state.message,
                        onRetry = if (state.retryable) {
                            { onAction(DashboardAction.Retry) }
                        } else {
                            null
                        },
                    )
                }

                is UiState.Success -> {
                    DashboardSuccessBody(
                        content = state.data,
                        onAction = onAction,
                        onNavigateToTracking = onNavigateToTracking,
                        onNavigateToHydration = onNavigateToHydration,
                        onNavigateToNutrition = onNavigateToNutrition,
                        onNavigateToUtility = onNavigateToUtility,
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardSuccessBody(
    content: DashboardContent,
    onAction: (DashboardAction) -> Unit,
    onNavigateToTracking: () -> Unit,
    onNavigateToHydration: () -> Unit,
    onNavigateToNutrition: () -> Unit,
    onNavigateToUtility: () -> Unit,
) {
    val visibleCards = remember(content.cardConfigs) {
        content.visibleCards
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = PulseSpacing.md,
            vertical = PulseSpacing.sm,
        ),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.sm),
    ) {
        item(
            key = "daily_rings_hero",
            contentType = "daily_rings_hero",
        ) {
            DailyRingsHeroCard(
                content = content,
                onNavigateToTracking = onNavigateToTracking,
                onNavigateToHydration = onNavigateToHydration,
                onNavigateToUtility = onNavigateToUtility,
            )
        }

        if (visibleCards.isEmpty()) {
            item(
                key = "empty_cards_notice",
                contentType = "empty_cards_notice",
            ) {
                PulseEmptyState(
                    title = "All dashboard cards hidden",
                    description = "Customize your dashboard to re-enable calories, steps, hydration, insights, and personal records.",
                    icon = Icons.Outlined.DashboardCustomize,
                    actionLabel = "Customize Dashboard",
                    onAction = { onAction(DashboardAction.OpenCustomizeSheet) },
                )
            }
        } else {
            items(
                items = visibleCards,
                key = { card -> card.type.name },
                contentType = { card -> card.type.name },
            ) { config ->
                when (config.type) {
                    DashboardCardType.INSIGHTS -> InsightsBannerCard(
                        insights = content.insights,
                    )

                    DashboardCardType.CALORIES -> CaloriesSummaryCard(
                        content = content,
                        onClick = onNavigateToTracking,
                    )

                    DashboardCardType.STEPS -> StepsDistanceCard(
                        content = content,
                        onClick = onNavigateToTracking,
                    )

                    DashboardCardType.HYDRATION -> HydrationProgressCard(
                        content = content,
                        onClick = onNavigateToHydration,
                    )

                    DashboardCardType.ELEVATION -> ElevationGainCard(
                        content = content,
                        onClick = onNavigateToTracking,
                    )

                    DashboardCardType.RECENT_WORKOUT -> RecentWorkoutCard(
                        session = content.recentSession,
                        unitSystem = content.unitSystem,
                        onClick = onNavigateToTracking,
                    )

                    DashboardCardType.PERSONAL_RECORDS -> PersonalRecordsCard(
                        summary = content.personalRecords,
                        unitSystem = content.unitSystem,
                    )

                    DashboardCardType.QUICK_UTILITY -> QuickUtilityLauncherCard(
                        pinnedUtilityCount = content.pinnedUtilityCount,
                        onNavigateToUtility = onNavigateToUtility,
                        onNavigateToTracking = onNavigateToTracking,
                        onNavigateToHydration = onNavigateToHydration,
                    )

                    DashboardCardType.NUTRITION -> NutritionSummaryCard(
                        content = content,
                        onClick = onNavigateToNutrition,
                    )
                }
            }
        }
    }

    if (content.isCustomizeSheetOpen) {
        CustomizeDashboardSheet(
            cards = content.cardConfigs,
            onToggleVisibility = { type, visible ->
                onAction(DashboardAction.ToggleCardVisibility(type, visible))
            },
            onMoveUp = { type -> onAction(DashboardAction.MoveCardUp(type)) },
            onMoveDown = { type -> onAction(DashboardAction.MoveCardDown(type)) },
            onResetDefaults = { onAction(DashboardAction.ResetCardDefaults) },
            onDismiss = { onAction(DashboardAction.CloseCustomizeSheet) },
        )
    }
}
