package com.pulsetrack.app

import com.pulsetrack.app.navigation.TopLevelDestination
import com.pulsetrack.app.navigation.isTopLevelDestinationSelected
import com.pulsetrack.app.navigation.shouldShowBottomBar
import com.pulsetrack.app.navigation.shouldShowBottomBarForRoute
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelNavigationTest {

    @Test
    fun topLevelDestinationsMatchExpectedOrderLabelsAndRoutes() {
        val entries = TopLevelDestination.entries
        assertEquals(5, entries.size)
        assertEquals(listOf("Home", "Track", "Water", "Food", "Studio"), entries.map { it.label })
        assertEquals(
            listOf<Any>(DashboardRoute, TrackingRoute, HydrationRoute, NutritionRoute, UtilityStudioRoute),
            entries.map { it.route },
        )
    }

    @Test
    fun bottomBarIsVisibleOnlyOnTopLevelDestinations() {
        assertTrue(shouldShowBottomBarForRoute(DashboardRoute::class))
        assertTrue(shouldShowBottomBarForRoute(TrackingRoute::class))
        assertTrue(shouldShowBottomBarForRoute(HydrationRoute::class))
        assertTrue(shouldShowBottomBarForRoute(NutritionRoute::class))
        assertTrue(shouldShowBottomBarForRoute(UtilityStudioRoute::class))
    }

    @Test
    fun bottomBarIsHiddenOnOnboardingProfileSessionDetailFoodSearchAndNull() {
        assertFalse(shouldShowBottomBarForRoute(OnboardingRoute::class))
        assertFalse(shouldShowBottomBarForRoute(TutorialPermissionsRoute::class))
        assertFalse(shouldShowBottomBarForRoute(ProfileSettingsRoute::class))
        assertFalse(shouldShowBottomBarForRoute(SessionDetailRoute::class))
        assertFalse(shouldShowBottomBarForRoute(FoodSearchRoute::class))
        assertFalse(shouldShowBottomBarForRoute(null))
        assertFalse(shouldShowBottomBar(null))
        assertFalse(isTopLevelDestinationSelected(null, TopLevelDestination.DASHBOARD))
    }
}
