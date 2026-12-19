package com.pulsetrack.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import com.pulsetrack.feature.dashboard.DashboardRoute
import com.pulsetrack.feature.dashboard.OnboardingRoute
import com.pulsetrack.feature.dashboard.ProfileSettingsRoute
import com.pulsetrack.feature.dashboard.TutorialPermissionsRoute
import com.pulsetrack.feature.hydration.HydrationRoute
import com.pulsetrack.feature.nutrition.FoodSearchRoute
import com.pulsetrack.feature.nutrition.NutritionRoute
import com.pulsetrack.feature.tracking.SessionDetailRoute
import com.pulsetrack.feature.tracking.TrackingRoute
import com.pulsetrack.feature.utility.UtilityStudioRoute
import kotlin.reflect.KClass

@Immutable
enum class TopLevelDestination(
    val label: String,
    val route: Any,
    val routeClass: KClass<*>,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD(
        label = "Home",
        route = DashboardRoute,
        routeClass = DashboardRoute::class,
        selectedIcon = Icons.Rounded.SpaceDashboard,
        unselectedIcon = Icons.Outlined.SpaceDashboard,
    ),
    TRACK(
        label = "Track",
        route = TrackingRoute,
        routeClass = TrackingRoute::class,
        selectedIcon = Icons.AutoMirrored.Rounded.DirectionsRun,
        unselectedIcon = Icons.AutoMirrored.Outlined.DirectionsRun,
    ),
    HYDRATION(
        label = "Water",
        route = HydrationRoute,
        routeClass = HydrationRoute::class,
        selectedIcon = Icons.Rounded.WaterDrop,
        unselectedIcon = Icons.Outlined.WaterDrop,
    ),
    FOOD(
        label = "Food",
        route = NutritionRoute,
        routeClass = NutritionRoute::class,
        selectedIcon = Icons.Rounded.Restaurant,
        unselectedIcon = Icons.Outlined.Restaurant,
    ),
    STUDIO(
        label = "Studio",
        route = UtilityStudioRoute,
        routeClass = UtilityStudioRoute::class,
        selectedIcon = Icons.Rounded.Timer,
        unselectedIcon = Icons.Outlined.Timer,
    ),
}

val TopLevelRouteClasses: Set<KClass<*>> = TopLevelDestination.entries
    .map { it.routeClass }
    .toSet()

val HiddenBottomBarRouteClasses: Set<KClass<*>> = setOf(
    OnboardingRoute::class,
    TutorialPermissionsRoute::class,
    ProfileSettingsRoute::class,
    SessionDetailRoute::class,
    FoodSearchRoute::class,
)

fun shouldShowBottomBarForRoute(routeClass: KClass<*>?): Boolean =
    routeClass != null &&
        routeClass in TopLevelRouteClasses &&
        routeClass !in HiddenBottomBarRouteClasses

fun shouldShowBottomBar(currentDestination: NavDestination?): Boolean {
    if (currentDestination == null) return false
    val isHidden = HiddenBottomBarRouteClasses.any { hiddenRoute ->
        currentDestination.hierarchy.any { it.hasRoute(hiddenRoute) }
    }
    if (isHidden) return false
    return TopLevelDestination.entries.any { destination ->
        currentDestination.hierarchy.any { it.hasRoute(destination.routeClass) }
    }
}

fun isTopLevelDestinationSelected(
    currentDestination: NavDestination?,
    destination: TopLevelDestination,
): Boolean = currentDestination?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

fun NavHostController.navigateToTopLevelDestination(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(DashboardRoute) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
