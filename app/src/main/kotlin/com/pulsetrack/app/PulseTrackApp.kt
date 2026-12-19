package com.pulsetrack.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pulsetrack.app.navigation.TopLevelDestination
import com.pulsetrack.app.navigation.isTopLevelDestinationSelected
import com.pulsetrack.app.navigation.navigateToTopLevelDestination
import com.pulsetrack.app.navigation.shouldShowBottomBar
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.MealType
import com.pulsetrack.feature.dashboard.DashboardRoute
import com.pulsetrack.feature.dashboard.OnboardingRoute
import com.pulsetrack.feature.dashboard.ProfileSettingsRoute
import com.pulsetrack.feature.dashboard.TutorialPermissionsRoute
import com.pulsetrack.feature.dashboard.dashboardNavGraph
import com.pulsetrack.feature.hydration.hydrationNavGraph
import com.pulsetrack.feature.nutrition.FoodSearchRoute
import com.pulsetrack.feature.nutrition.nutritionNavGraph
import com.pulsetrack.feature.tracking.SessionDetailRoute
import com.pulsetrack.feature.tracking.trackingNavGraph
import com.pulsetrack.feature.utility.utilityNavGraph

private val OledNavBarContainerColor = Color(0xFF0B0D0F)

@Composable
fun PulseTrackApp(
    onboardingCompleted: Boolean,
    modifier: Modifier = Modifier,
    openHealthConnectSettings: Boolean = false,
    navController: NavHostController = rememberNavController(),
) {
    val startDestination = remember { resolveStartDestination(onboardingCompleted) }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = shouldShowBottomBar(currentDestination)

    LaunchedEffect(openHealthConnectSettings, onboardingCompleted) {
        if (openHealthConnectSettings && onboardingCompleted) {
            navController.navigate(ProfileSettingsRoute) {
                launchSingleTop = true
            }
        }
    }

    val navigateToTopLevel: (TopLevelDestination) -> Unit = remember(navController) {
        { destination -> navController.navigateToTopLevelDestination(destination) }
    }
    val navigateToTracking: () -> Unit = remember(navController) {
        { navController.navigateToTopLevelDestination(TopLevelDestination.TRACK) }
    }
    val navigateToHydration: () -> Unit = remember(navController) {
        { navController.navigateToTopLevelDestination(TopLevelDestination.HYDRATION) }
    }
    val navigateToNutrition: () -> Unit = remember(navController) {
        { navController.navigateToTopLevelDestination(TopLevelDestination.FOOD) }
    }
    val navigateToFoodSearch: (MealType?) -> Unit = remember(navController) {
        { mealType ->
            navController.navigate(FoodSearchRoute(mealType = mealType?.name)) {
                launchSingleTop = true
            }
        }
    }
    val navigateToUtility: () -> Unit = remember(navController) {
        { navController.navigateToTopLevelDestination(TopLevelDestination.STUDIO) }
    }
    val navigateToProfile: () -> Unit = remember(navController) {
        {
            navController.navigate(ProfileSettingsRoute) {
                launchSingleTop = true
            }
        }
    }
    val navigateToSessionDetail: (Long) -> Unit = remember(navController) {
        { sessionId ->
            navController.navigate(SessionDetailRoute(sessionId = sessionId)) {
                launchSingleTop = true
            }
        }
    }
    val navigateBack: () -> Unit = remember(navController) {
        { navController.navigateUp() }
    }
    val finishOnboarding: () -> Unit = remember(navController) {
        {
            navController.navigate(TutorialPermissionsRoute) {
                popUpTo<OnboardingRoute> {
                    inclusive = true
                }
                launchSingleTop = true
            }
        }
    }
    val openTutorial: () -> Unit = remember(navController) {
        {
            navController.navigate(TutorialPermissionsRoute) {
                launchSingleTop = true
            }
        }
    }
    val finishTutorial: () -> Unit = remember(navController) {
        {
            if (navController.previousBackStackEntry != null) {
                navController.navigateUp()
            } else {
                navController.navigate(DashboardRoute) {
                    popUpTo<TutorialPermissionsRoute> {
                        inclusive = true
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                PulseTrackBottomBar(
                    selectedDestination = TopLevelDestination.entries.firstOrNull { destination ->
                        isTopLevelDestinationSelected(currentDestination, destination)
                    },
                    onSelectDestination = navigateToTopLevel,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            dashboardNavGraph(
                onNavigateToTracking = navigateToTracking,
                onNavigateToHydration = navigateToHydration,
                onNavigateToNutrition = navigateToNutrition,
                onNavigateToUtility = navigateToUtility,
                onNavigateToProfile = navigateToProfile,
                onNavigateBack = navigateBack,
                onOnboardingFinished = finishOnboarding,
                onOpenTutorial = openTutorial,
                onTutorialFinished = finishTutorial,
            )
            trackingNavGraph(
                onNavigateToSessionDetail = navigateToSessionDetail,
                onNavigateBack = navigateBack,
            )
            hydrationNavGraph()
            nutritionNavGraph(
                onNavigateToSearch = navigateToFoodSearch,
                onNavigateBack = navigateBack,
            )
            utilityNavGraph()
        }
    }
}

@Composable
fun PulseTrackBottomBar(
    selectedDestination: TopLevelDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pulseColors = PulseTheme.colors
    val containerColor = if (pulseColors.isOledDark) {
        OledNavBarContainerColor
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(modifier = modifier) {
        HorizontalDivider(
            thickness = 1.dp,
            color = pulseColors.cardBorder,
        )
        NavigationBar(
            containerColor = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == selectedDestination
                val accentColor = when (destination) {
                    TopLevelDestination.DASHBOARD -> pulseColors.calories
                    TopLevelDestination.TRACK -> pulseColors.steps
                    TopLevelDestination.HYDRATION -> pulseColors.hydration
                    TopLevelDestination.FOOD -> pulseColors.calories
                    TopLevelDestination.STUDIO -> pulseColors.utilityViolet
                }

                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectDestination(destination) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    icon = {
                        Icon(
                            imageVector = if (selected) {
                                destination.selectedIcon
                            } else {
                                destination.unselectedIcon
                            },
                            contentDescription = destination.label,
                        )
                    },
                    label = {
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = accentColor,
                        selectedTextColor = accentColor,
                        indicatorColor = accentColor.copy(alpha = 0.16f),
                        unselectedIconColor = pulseColors.mutedText,
                        unselectedTextColor = pulseColors.mutedText,
                    ),
                )
            }
        }
    }
}
